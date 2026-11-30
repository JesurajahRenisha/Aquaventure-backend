package com.example.aquaventure.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.booking.BookingDto;
import com.example.aquaventure.dto.booking.CreateBookingRequest;
import com.example.aquaventure.dto.booking.EquipmentLineItemRequest;
import com.example.aquaventure.dto.portal.Summary;
import com.example.aquaventure.entity.ActivityType;
import com.example.aquaventure.entity.Booking;
import com.example.aquaventure.entity.BookingEquipmentItem;
import com.example.aquaventure.entity.BookingStatus;
import com.example.aquaventure.entity.Equipment;
import com.example.aquaventure.entity.Instructor;
import com.example.aquaventure.entity.InstructorStatus;
import com.example.aquaventure.entity.LessonSlot;
import com.example.aquaventure.entity.LessonSlotStatus;
import com.example.aquaventure.entity.NotificationType;
import com.example.aquaventure.entity.RentalUnit;
import com.example.aquaventure.entity.Review;
import com.example.aquaventure.entity.SchoolStatus;
import com.example.aquaventure.entity.SurfSchool;
import com.example.aquaventure.entity.User;
import com.example.aquaventure.exception.ConflictException;
import com.example.aquaventure.exception.InvalidStateTransitionException;
import com.example.aquaventure.exception.OwnershipViolationException;
import com.example.aquaventure.exception.ResourceNotFoundException;
import com.example.aquaventure.exception.SchoolNotApprovedException;
import com.example.aquaventure.mapper.BookingMapper;
import com.example.aquaventure.repository.BookingEquipmentItemRepository;
import com.example.aquaventure.repository.BookingRepository;
import com.example.aquaventure.repository.EquipmentRepository;
import com.example.aquaventure.repository.InstructorRepository;
import com.example.aquaventure.repository.LessonSlotRepository;
import com.example.aquaventure.repository.ReviewRepository;
import com.example.aquaventure.repository.UserRepository;
import com.example.aquaventure.repository.spec.Specs;

@Service
public class BookingService {

    private static final Map<BookingStatus, Set<BookingStatus>> ALLOWED_TRANSITIONS = new EnumMap<>(BookingStatus.class);

    static {
        ALLOWED_TRANSITIONS.put(BookingStatus.PENDING,
                Set.of(BookingStatus.ACCEPTED, BookingStatus.REJECTED, BookingStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(BookingStatus.ACCEPTED, Set.of(BookingStatus.CANCELLED, BookingStatus.COMPLETED));
        ALLOWED_TRANSITIONS.put(BookingStatus.REJECTED, Set.of());
        ALLOWED_TRANSITIONS.put(BookingStatus.CANCELLED, Set.of());
        ALLOWED_TRANSITIONS.put(BookingStatus.COMPLETED, Set.of());
    }

    private static final int MAX_LOCK_RETRIES = 3;

    private final BookingRepository bookingRepository;
    private final BookingEquipmentItemRepository bookingEquipmentItemRepository;
    private final LessonSlotRepository lessonSlotRepository;
    private final EquipmentRepository equipmentRepository;
    private final UserRepository userRepository;
    private final SurfSchoolService surfSchoolService;
    private final LessonSlotCapacityService lessonSlotCapacityService;
    private final NotificationService notificationService;
    private final ApplicationEventPublisher eventPublisher;
    private final InstructorRepository instructorRepository;
    private final ReviewRepository reviewRepository;
    private final ActivityLogService activityLogService;
    private final ProgressTrackerService progressTrackerService;
    private final long cancellationCutoffHours;

    public BookingService(BookingRepository bookingRepository, BookingEquipmentItemRepository bookingEquipmentItemRepository,
                           LessonSlotRepository lessonSlotRepository, EquipmentRepository equipmentRepository,
                           UserRepository userRepository, SurfSchoolService surfSchoolService,
                           LessonSlotCapacityService lessonSlotCapacityService, NotificationService notificationService,
                           ApplicationEventPublisher eventPublisher, InstructorRepository instructorRepository,
                           ReviewRepository reviewRepository, ActivityLogService activityLogService,
                           ProgressTrackerService progressTrackerService,
                           @Value("${app.booking.cancellation-cutoff-hours:24}") long cancellationCutoffHours) {
        this.bookingRepository = bookingRepository;
        this.bookingEquipmentItemRepository = bookingEquipmentItemRepository;
        this.lessonSlotRepository = lessonSlotRepository;
        this.equipmentRepository = equipmentRepository;
        this.userRepository = userRepository;
        this.surfSchoolService = surfSchoolService;
        this.lessonSlotCapacityService = lessonSlotCapacityService;
        this.notificationService = notificationService;
        this.eventPublisher = eventPublisher;
        this.instructorRepository = instructorRepository;
        this.reviewRepository = reviewRepository;
        this.activityLogService = activityLogService;
        this.progressTrackerService = progressTrackerService;
        this.cancellationCutoffHours = cancellationCutoffHours;
    }

    // ================================================================== surfer: create

    @Transactional
    public BookingDto create(Long surferId, CreateBookingRequest request) {
        LessonSlot slot = lessonSlotRepository.findById(request.getLessonSlotId())
                .orElseThrow(() -> new ResourceNotFoundException("Lesson slot not found: " + request.getLessonSlotId()));

        SurfSchool school = slot.getLesson().getSchool();
        if (school.getStatus() != SchoolStatus.APPROVED) {
            throw new SchoolNotApprovedException("This school is not currently accepting bookings");
        }
        if (!slot.getLesson().isActive()) {
            throw new ConflictException("LESSON_INACTIVE", "This lesson is no longer offered");
        }
        if (!slot.getStartTime().isAfter(Instant.now())) {
            throw new ConflictException("SLOT_IN_PAST", "This slot has already started");
        }
        if (slot.getStatus() != LessonSlotStatus.OPEN) {
            throw new ConflictException("SLOT_FULL", "This slot is no longer open for booking");
        }
        if (slot.getBookedCount() + request.getParticipants() > slot.getCapacity()) {
            throw new ConflictException("SLOT_FULL", "This slot does not have enough remaining capacity");
        }

        User surfer = userRepository.findById(surferId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + surferId));

        BigDecimal total = slot.getLesson().getPrice().multiply(BigDecimal.valueOf(request.getParticipants()));
        List<BookingEquipmentItem> items = new ArrayList<>();
        if (request.getEquipmentItems() != null) {
            for (EquipmentLineItemRequest line : request.getEquipmentItems()) {
                Equipment equipment = equipmentRepository.findById(line.getEquipmentId())
                        .orElseThrow(() -> new ResourceNotFoundException("Equipment not found: " + line.getEquipmentId()));
                if (!equipment.getSchool().getId().equals(school.getId())) {
                    throw new ConflictException("EQUIPMENT_NOT_AVAILABLE", "Equipment does not belong to this school");
                }
                if (!equipment.isAvailable() || line.getQuantity() > equipment.getTotalQuantity()) {
                    throw new ConflictException("EQUIPMENT_NOT_AVAILABLE",
                            "Equipment \"" + equipment.getName() + "\" is not available in the requested quantity");
                }
                BigDecimal unitPrice = line.getRentalUnit() == RentalUnit.HOUR
                        ? equipment.getRentalPricePerHour() : equipment.getRentalPricePerDay();
                if (unitPrice == null) {
                    unitPrice = BigDecimal.ZERO;
                }
                BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(line.getQuantity()));

                BookingEquipmentItem item = new BookingEquipmentItem();
                item.setEquipment(equipment);
                item.setQuantity(line.getQuantity());
                item.setRentalUnit(line.getRentalUnit());
                item.setUnitPrice(unitPrice);
                item.setLineTotal(lineTotal);
                items.add(item);
                total = total.add(lineTotal);
            }
        }

        Booking booking = new Booking();
        booking.setSurfer(surfer);
        booking.setSchool(school);
        booking.setLessonSlot(slot);
        booking.setInstructor(slot.getInstructor());
        booking.setParticipants(request.getParticipants());
        booking.setTotalPrice(total);
        booking.setCurrency(slot.getLesson().getCurrency());
        booking.setSurferNote(request.getNote());
        booking.setStatus(BookingStatus.PENDING);
        booking = bookingRepository.save(booking);
        booking.setBookingRef(BookingRules.formatRef(booking.getId()));
        booking = bookingRepository.save(booking);

        for (BookingEquipmentItem item : items) {
            item.setBooking(booking);
        }
        bookingEquipmentItemRepository.saveAll(items);

        notificationService.notify(school.getOwner(), NotificationType.BOOKING_CREATED,
                "New booking request for \"" + slot.getLesson().getTitle() + "\" from " + surfer.getFirstname());
        activityLogService.log(ActivityType.BOOKING_CREATED, "New booking " + booking.getBookingRef() + " from "
                        + fullName(surfer) + " for \"" + slot.getLesson().getTitle() + "\"",
                surfer, school, surfer, "BOOKING", booking.getId());

        return BookingMapper.toDto(booking, items);
    }

    // ================================================================== surfer: history

    @Transactional(readOnly = true)
    public Page<BookingDto> listForSurfer(Long surferId, BookingStatus status, Pageable pageable) {
        Page<Booking> page = status != null
                ? bookingRepository.findBySurferIdAndStatus(surferId, status, pageable)
                : bookingRepository.findBySurferId(surferId, pageable);
        return page.map(this::toSurferDto);
    }

    /** @param group ALL, UPCOMING (pending/accepted with a future slot), COMPLETED, CANCELLED, or a BookingStatus name. */
    @Transactional(readOnly = true)
    public Page<BookingDto> listForSurfer(Long surferId, String group, Pageable pageable) {
        Specification<Booking> spec = Specs.<Booking>eq("surfer.id", surferId).and(groupSpec(group));
        return bookingRepository.findAll(spec, pageable).map(this::toSurferDto);
    }

    private Specification<Booking> groupSpec(String group) {
        if (group == null || group.isBlank() || "ALL".equalsIgnoreCase(group)) {
            return Specs.all();
        }
        if ("UPCOMING".equalsIgnoreCase(group)) {
            Instant now = Instant.now();
            return (root, query, cb) -> cb.and(
                    root.get("status").in(BookingStatus.PENDING, BookingStatus.ACCEPTED),
                    cb.greaterThan(root.get("lessonSlot").get("startTime"), now));
        }
        return Specs.eq("status", BookingStatus.valueOf(group.toUpperCase()));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> surferSummary(Long surferId) {
        Specification<Booking> mine = Specs.eq("surfer.id", surferId);
        return Summary.of("total", bookingRepository.count(mine),
                "completed", bookingRepository.count(mine.and(groupSpec("COMPLETED"))),
                "upcoming", bookingRepository.count(mine.and(groupSpec("UPCOMING"))),
                "cancelled", bookingRepository.count(mine.and(groupSpec("CANCELLED"))),
                "pending", bookingRepository.count(mine.and(groupSpec("PENDING"))),
                "rejected", bookingRepository.count(mine.and(groupSpec("REJECTED"))));
    }

    @Transactional(readOnly = true)
    public BookingDto getForSurfer(Long surferId, Long bookingId) {
        return withTimeline(toSurferDto(getOwnedBySurferOrThrow(bookingId, surferId)));
    }

    @Transactional(readOnly = true)
    public Booking getEntityForSurfer(Long surferId, Long bookingId) {
        Booking booking = getOwnedBySurferOrThrow(bookingId, surferId);
        // touch lazy associations used by the receipt
        booking.getLessonSlot().getLesson().getTitle();
        booking.getSchool().getName();
        booking.getInstructor().getName();
        if (booking.getLessonSlot().getLocation() != null) {
            booking.getLessonSlot().getLocation().getName();
        }
        return booking;
    }

    @Transactional
    public BookingDto cancel(Long surferId, Long bookingId) {
        return cancel(surferId, bookingId, null);
    }

    @Transactional
    public BookingDto cancel(Long surferId, Long bookingId, String reason) {
        Booking booking = getOwnedBySurferOrThrow(bookingId, surferId);
        validateTransition(booking.getStatus(), BookingStatus.CANCELLED);
        Instant start = booking.getLessonSlot().getStartTime();
        if (!start.isAfter(Instant.now())) {
            throw new ConflictException("BOOKING_ALREADY_STARTED", "Cannot cancel a booking after its slot has started");
        }
        if (!BookingRules.canSurferCancel(booking.getStatus(), start, Instant.now(), cancellationCutoffHours)) {
            throw new ConflictException("CANCELLATION_WINDOW_CLOSED",
                    "Bookings can only be cancelled more than " + cancellationCutoffHours + " hours before the lesson starts");
        }

        if (booking.getStatus() == BookingStatus.ACCEPTED) {
            releaseCapacityWithRetry(booking.getLessonSlot().getId(), booking.getParticipants());
        }

        booking.setStatus(BookingStatus.CANCELLED);
        booking.setCancellationReason(reason);
        booking.setCancelledAt(Instant.now());
        booking = bookingRepository.save(booking);

        notificationService.notify(booking.getSchool().getOwner(), NotificationType.BOOKING_CANCELLED,
                "A booking for \"" + booking.getLessonSlot().getLesson().getTitle() + "\" was cancelled by the surfer");
        activityLogService.log(ActivityType.BOOKING_CANCELLED, "Booking " + booking.getBookingRef() + " was cancelled by "
                        + fullName(booking.getSurfer()), booking.getSurfer(), booking.getSchool(), booking.getSurfer(),
                "BOOKING", booking.getId());

        return toSurferDto(booking);
    }

    // ================================================================== school

    @Transactional(readOnly = true)
    public Page<BookingDto> listForSchool(Long ownerId, BookingStatus status, Pageable pageable) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        Page<Booking> page = status != null
                ? bookingRepository.findBySchoolIdAndStatus(school.getId(), status, pageable)
                : bookingRepository.findBySchoolId(school.getId(), pageable);
        return page.map(this::toDtoWithItems);
    }

    @Transactional(readOnly = true)
    public Page<BookingDto> listForSchool(Long ownerId, BookingStatus status, LocalDate from, LocalDate to,
                                          Long lessonId, String q, Pageable pageable) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        Specification<Booking> spec = Specs.<Booking>eq("school.id", school.getId())
                .and(filterSpec(status, from, to, lessonId, q));
        return bookingRepository.findAll(spec, pageable).map(this::toDtoWithItems);
    }

    /** Shared by the school and admin booking lists. */
    public static Specification<Booking> filterSpec(BookingStatus status, LocalDate from, LocalDate to, Long lessonId,
                                                    String q) {
        return Specs.<Booking>eq("status", status)
                .and(Specs.between("lessonSlot.startTime", from, to))
                .and(Specs.eq("lessonSlot.lesson.id", lessonId))
                .and(Specs.search(q, "bookingRef", "surfer.firstname", "surfer.lastname", "surfer.email",
                        "lessonSlot.lesson.title"));
    }

    @Transactional(readOnly = true)
    public Map<String, Object> schoolSummary(Long ownerId) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        Map<String, Object> summary = new java.util.LinkedHashMap<>();
        summary.put("ALL", bookingRepository.countBySchoolId(school.getId()));
        for (BookingStatus status : BookingStatus.values()) {
            summary.put(status.name(), bookingRepository.countBySchoolIdAndStatus(school.getId(), status));
        }
        return summary;
    }

    @Transactional(readOnly = true)
    public BookingDto getForSchool(Long ownerId, Long bookingId) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        return withTimeline(toDtoWithItems(getOwnedBySchoolOrThrow(bookingId, school.getId())));
    }

    @Transactional
    public BookingDto accept(Long ownerId, Long bookingId) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        Booking booking = getOwnedBySchoolOrThrow(bookingId, school.getId());
        validateTransition(booking.getStatus(), BookingStatus.ACCEPTED);

        incrementCapacityWithRetry(booking.getLessonSlot().getId(), booking.getParticipants());

        booking.setStatus(BookingStatus.ACCEPTED);
        booking.setRespondedAt(Instant.now());
        booking = bookingRepository.save(booking);

        notificationService.notify(booking.getSurfer(), NotificationType.BOOKING_ACCEPTED,
                "Your booking for \"" + booking.getLessonSlot().getLesson().getTitle() + "\" has been accepted");
        logStatusChange(booking, "accepted");

        return toDtoWithItems(booking);
    }

    @Transactional
    public BookingDto reject(Long ownerId, Long bookingId, String note) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        Booking booking = getOwnedBySchoolOrThrow(bookingId, school.getId());
        validateTransition(booking.getStatus(), BookingStatus.REJECTED);

        booking.setStatus(BookingStatus.REJECTED);
        booking.setSchoolResponseNote(note);
        booking.setRespondedAt(Instant.now());
        booking = bookingRepository.save(booking);

        notificationService.notify(booking.getSurfer(), NotificationType.BOOKING_REJECTED,
                "Your booking for \"" + booking.getLessonSlot().getLesson().getTitle() + "\" was rejected"
                        + (note != null && !note.isBlank() ? ": " + note : ""));
        logStatusChange(booking, "rejected");

        return toDtoWithItems(booking);
    }

    @Transactional
    public BookingDto complete(Long ownerId, Long bookingId) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        Booking booking = getOwnedBySchoolOrThrow(bookingId, school.getId());
        validateTransition(booking.getStatus(), BookingStatus.COMPLETED);
        if (booking.getLessonSlot().getStartTime().isAfter(Instant.now())) {
            throw new ConflictException("LESSON_NOT_STARTED", "A booking can only be completed after its lesson has started");
        }

        booking.setStatus(BookingStatus.COMPLETED);
        booking.setCompletedAt(Instant.now());
        booking = bookingRepository.save(booking);

        notificationService.notify(booking.getSurfer(), NotificationType.BOOKING_COMPLETED,
                "Your booking for \"" + booking.getLessonSlot().getLesson().getTitle() + "\" is complete. Rate your lesson!");
        logStatusChange(booking, "marked completed");
        progressTrackerService.onLessonCompleted(booking);
        eventPublisher.publishEvent(new BookingCompletedEvent(booking.getId()));

        return toDtoWithItems(booking);
    }

    @Transactional
    public BookingDto changeInstructor(Long ownerId, Long bookingId, Long instructorId) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        Booking booking = getOwnedBySchoolOrThrow(bookingId, school.getId());
        if (booking.getStatus() != BookingStatus.PENDING && booking.getStatus() != BookingStatus.ACCEPTED) {
            throw new InvalidStateTransitionException("The instructor can only be changed on pending or accepted bookings");
        }
        Instructor instructor = instructorRepository.findByIdAndSchoolId(instructorId, school.getId())
                .orElseThrow(() -> new OwnershipViolationException("This instructor does not belong to your school"));
        if (instructor.getStatus() != InstructorStatus.ACTIVE) {
            throw new ConflictException("INSTRUCTOR_NOT_ACTIVE", instructor.getName() + " is not currently active");
        }
        booking.setInstructor(instructor);
        booking = bookingRepository.save(booking);
        activityLogService.log(ActivityType.BOOKING_STATUS_CHANGED, "Booking " + booking.getBookingRef()
                        + " reassigned to " + instructor.getName(), school.getOwner(), school, booking.getSurfer(),
                "BOOKING", booking.getId());
        return toDtoWithItems(booking);
    }

    // ================================================================== admin

    @Transactional(readOnly = true)
    public Page<BookingDto> listAll(BookingStatus status, Long schoolId, LocalDate from, LocalDate to, String q,
                                    Pageable pageable) {
        Specification<Booking> spec = Specs.<Booking>eq("school.id", schoolId)
                .and(filterSpec(status, from, to, null, q));
        if (q != null && !q.isBlank()) {
            spec = Specs.<Booking>eq("school.id", schoolId).and(filterSpec(status, from, to, null, null))
                    .and(Specs.search(q, "bookingRef", "surfer.firstname", "surfer.lastname", "surfer.email",
                            "school.name", "lessonSlot.lesson.title"));
        }
        return bookingRepository.findAll(spec, pageable).map(this::toDtoWithItems);
    }

    @Transactional(readOnly = true)
    public BookingDto getAny(Long bookingId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found: " + bookingId));
        return withTimeline(toDtoWithItems(booking));
    }

    // ================================================================== helpers

    private void logStatusChange(Booking booking, String verb) {
        activityLogService.log(ActivityType.BOOKING_STATUS_CHANGED, "Booking " + booking.getBookingRef() + " for \""
                        + booking.getLessonSlot().getLesson().getTitle() + "\" " + verb,
                booking.getSchool().getOwner(), booking.getSchool(), booking.getSurfer(), "BOOKING", booking.getId());
    }

    private void incrementCapacityWithRetry(Long slotId, int participants) {
        int attempts = 0;
        while (true) {
            try {
                lessonSlotCapacityService.increment(slotId, participants);
                return;
            } catch (ObjectOptimisticLockingFailureException e) {
                attempts++;
                if (attempts >= MAX_LOCK_RETRIES) {
                    throw new ConflictException("CONCURRENT_MODIFICATION",
                            "This slot was modified concurrently, please retry");
                }
            }
        }
    }

    private void releaseCapacityWithRetry(Long slotId, int participants) {
        int attempts = 0;
        while (true) {
            try {
                lessonSlotCapacityService.release(slotId, participants);
                return;
            } catch (ObjectOptimisticLockingFailureException e) {
                attempts++;
                if (attempts >= MAX_LOCK_RETRIES) {
                    throw new ConflictException("CONCURRENT_MODIFICATION",
                            "This slot was modified concurrently, please retry");
                }
            }
        }
    }

    private Booking getOwnedBySchoolOrThrow(Long bookingId, Long schoolId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found: " + bookingId));
        if (!booking.getSchool().getId().equals(schoolId)) {
            throw new OwnershipViolationException("This booking does not belong to your school");
        }
        return booking;
    }

    private Booking getOwnedBySurferOrThrow(Long bookingId, Long surferId) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found: " + bookingId));
        if (!booking.getSurfer().getId().equals(surferId)) {
            throw new OwnershipViolationException("This booking does not belong to you");
        }
        return booking;
    }

    private void validateTransition(BookingStatus current, BookingStatus target) {
        if (!ALLOWED_TRANSITIONS.getOrDefault(current, Set.of()).contains(target)) {
            throw new InvalidStateTransitionException("Cannot transition booking from " + current + " to " + target);
        }
    }

    private BookingDto toDtoWithItems(Booking booking) {
        BookingDto dto = BookingMapper.toDto(booking, bookingEquipmentItemRepository.findByBookingId(booking.getId()));
        reviewRepository.findByBookingId(booking.getId()).ifPresent(r -> applyReview(dto, r));
        return dto;
    }

    private BookingDto toSurferDto(Booking booking) {
        BookingDto dto = toDtoWithItems(booking);
        dto.setCanCancel(BookingRules.canSurferCancel(booking.getStatus(), booking.getLessonSlot().getStartTime(),
                Instant.now(), cancellationCutoffHours));
        dto.setCanRate(booking.getStatus() == BookingStatus.COMPLETED && dto.getReviewRating() == null);
        return dto;
    }

    private static void applyReview(BookingDto dto, Review review) {
        dto.setReviewRating(review.getRating());
        dto.setReviewComment(review.getComment());
    }

    private static BookingDto withTimeline(BookingDto dto) {
        List<Map<String, Object>> timeline = new ArrayList<>();
        timeline.add(Summary.of("status", "REQUESTED", "label", "Booking requested", "at", dto.getCreatedAt()));
        if (dto.getRespondedAt() != null) {
            boolean rejected = dto.getStatus() == BookingStatus.REJECTED;
            timeline.add(Summary.of("status", rejected ? "REJECTED" : "ACCEPTED",
                    "label", rejected ? "Rejected by the school" : "Accepted by the school", "at", dto.getRespondedAt()));
        }
        if (dto.getCancelledAt() != null) {
            timeline.add(Summary.of("status", "CANCELLED", "label", "Cancelled by the surfer", "at", dto.getCancelledAt()));
        }
        if (dto.getCompletedAt() != null) {
            timeline.add(Summary.of("status", "COMPLETED", "label", "Lesson completed", "at", dto.getCompletedAt()));
        }
        dto.setTimeline(timeline);
        return dto;
    }

    private static String fullName(User user) {
        return (user.getFirstname() + " " + (user.getLastname() != null ? user.getLastname() : "")).trim();
    }
}
