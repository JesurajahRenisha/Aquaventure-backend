package com.example.aquaventure.service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.portal.Summary;
import com.example.aquaventure.dto.school.LessonSlotDto;
import com.example.aquaventure.dto.school.UpsertLessonSlotRequest;
import com.example.aquaventure.entity.ActivityType;
import com.example.aquaventure.entity.Instructor;
import com.example.aquaventure.entity.InstructorStatus;
import com.example.aquaventure.entity.Lesson;
import com.example.aquaventure.entity.LessonSlot;
import com.example.aquaventure.entity.LessonSlotStatus;
import com.example.aquaventure.entity.SurfSchool;
import com.example.aquaventure.exception.ConflictException;
import com.example.aquaventure.exception.OwnershipViolationException;
import com.example.aquaventure.exception.ResourceNotFoundException;
import com.example.aquaventure.mapper.LessonSlotMapper;
import com.example.aquaventure.repository.BookingRepository;
import com.example.aquaventure.repository.InstructorRepository;
import com.example.aquaventure.repository.LessonSlotRepository;
import com.example.aquaventure.repository.spec.Specs;

@Service
public class LessonSlotService {

    private final LessonSlotRepository lessonSlotRepository;
    private final InstructorRepository instructorRepository;
    private final SurfSchoolService surfSchoolService;
    private final LessonService lessonService;
    private final SurfLocationService surfLocationService;
    private final BookingRepository bookingRepository;
    private final ActivityLogService activityLogService;

    public LessonSlotService(LessonSlotRepository lessonSlotRepository, InstructorRepository instructorRepository,
                              SurfSchoolService surfSchoolService, LessonService lessonService,
                              SurfLocationService surfLocationService, BookingRepository bookingRepository,
                              ActivityLogService activityLogService) {
        this.lessonSlotRepository = lessonSlotRepository;
        this.instructorRepository = instructorRepository;
        this.surfSchoolService = surfSchoolService;
        this.lessonService = lessonService;
        this.surfLocationService = surfLocationService;
        this.bookingRepository = bookingRepository;
        this.activityLogService = activityLogService;
    }

    @Transactional(readOnly = true)
    public Page<LessonSlotDto> list(Long ownerId, Pageable pageable) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        return lessonSlotRepository.findByLessonSchoolId(school.getId(), pageable).map(LessonSlotMapper::toDto);
    }

    @Transactional(readOnly = true)
    public Page<LessonSlotDto> list(Long ownerId, Long lessonId, Long instructorId, LocalDate from, LocalDate to,
                                    String availability, String q, Pageable pageable) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        Specification<LessonSlot> spec = Specs.<LessonSlot>eq("lesson.school.id", school.getId())
                .and(Specs.eq("lesson.id", lessonId))
                .and(Specs.eq("instructor.id", instructorId))
                .and(Specs.between("startTime", from, to))
                .and(Specs.search(q, "lesson.title", "instructor.name"))
                .and((root, query, cb) -> cb.notEqual(root.get("status"), LessonSlotStatus.CANCELLED));
        if ("FULL".equalsIgnoreCase(availability)) {
            spec = spec.and((root, query, cb) -> cb.greaterThanOrEqualTo(root.get("bookedCount"), root.get("capacity")));
        } else if ("AVAILABLE".equalsIgnoreCase(availability)) {
            spec = spec.and((root, query, cb) -> cb.lessThan(root.get("bookedCount"), root.get("capacity")));
        }
        return lessonSlotRepository.findAll(spec, pageable).map(LessonSlotMapper::toDto);
    }

    /** Summary over the school's upcoming (not yet started) slots. */
    @Transactional(readOnly = true)
    public Map<String, Object> summary(Long ownerId) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        Instant now = Instant.now();
        List<LessonSlot> upcoming = lessonSlotRepository.findAll(Specs.<LessonSlot>eq("lesson.school.id", school.getId())
                .and((root, query, cb) -> cb.greaterThan(root.get("startTime"), now))
                .and((root, query, cb) -> cb.notEqual(root.get("status"), LessonSlotStatus.CANCELLED)));
        long full = upcoming.stream().filter(s -> s.getBookedCount() >= s.getCapacity()).count();
        int booked = upcoming.stream().mapToInt(LessonSlot::getBookedCount).sum();
        int capacity = upcoming.stream().mapToInt(LessonSlot::getCapacity).sum();
        return Summary.of("totalSlots", (long) upcoming.size(), "availableSlots", upcoming.size() - full,
                "bookedParticipants", booked, "totalCapacity", capacity, "fullyBookedSlots", full);
    }

    @Transactional(readOnly = true)
    public LessonSlotDto get(Long ownerId, Long slotId) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        return LessonSlotMapper.toDto(getOwnedOrThrow(slotId, school.getId()));
    }

    @Transactional
    public LessonSlotDto create(Long ownerId, UpsertLessonSlotRequest request) {
        SurfSchool school = surfSchoolService.getOwnedApprovedSchoolOrThrow(ownerId);
        validateTimeRange(request);
        Lesson lesson = lessonService.getOwnedOrThrow(request.getLessonId(), school.getId());
        Instructor instructor = getOwnedActiveInstructorOrThrow(request.getInstructorId(), school.getId());
        checkNoOverlap(instructor.getId(), request.getStartTime(), request.getEndTime(), null);

        LessonSlot slot = new LessonSlot();
        slot.setLesson(lesson);
        slot.setInstructor(instructor);
        slot.setLocation(request.getLocationId() != null
                ? surfLocationService.getByIdOrThrow(request.getLocationId()) : lesson.getLocation());
        slot.setStartTime(request.getStartTime());
        slot.setEndTime(request.getEndTime());
        slot.setCapacity(request.getCapacity());
        slot = lessonSlotRepository.save(slot);
        activityLogService.log(ActivityType.SLOT_CREATED, "New slot added for \"" + lesson.getTitle() + "\"",
                school.getOwner(), school, null, "SLOT", slot.getId());
        return LessonSlotMapper.toDto(slot);
    }

    @Transactional
    public LessonSlotDto update(Long ownerId, Long slotId, UpsertLessonSlotRequest request) {
        SurfSchool school = surfSchoolService.getOwnedApprovedSchoolOrThrow(ownerId);
        validateTimeRange(request);
        LessonSlot slot = getOwnedOrThrow(slotId, school.getId());
        Lesson lesson = lessonService.getOwnedOrThrow(request.getLessonId(), school.getId());
        Instructor instructor = slot.getInstructor().getId().equals(request.getInstructorId())
                ? slot.getInstructor() : getOwnedActiveInstructorOrThrow(request.getInstructorId(), school.getId());
        checkNoOverlap(instructor.getId(), request.getStartTime(), request.getEndTime(), slot.getId());
        if (request.getCapacity() < slot.getBookedCount()) {
            throw new ConflictException("CAPACITY_BELOW_BOOKED",
                    "Capacity cannot be lower than the " + slot.getBookedCount() + " participants already booked");
        }
        if (slot.getBookedCount() > 0 && !slot.getLesson().getId().equals(lesson.getId())) {
            throw new ConflictException("SLOT_HAS_BOOKINGS", "Cannot change the lesson of a slot that already has bookings");
        }

        slot.setLesson(lesson);
        slot.setInstructor(instructor);
        slot.setLocation(request.getLocationId() != null
                ? surfLocationService.getByIdOrThrow(request.getLocationId()) : lesson.getLocation());
        slot.setStartTime(request.getStartTime());
        slot.setEndTime(request.getEndTime());
        slot.setCapacity(request.getCapacity());
        if (slot.getStatus() != LessonSlotStatus.CANCELLED) {
            slot.setStatus(slot.getBookedCount() >= slot.getCapacity() ? LessonSlotStatus.FULL : LessonSlotStatus.OPEN);
        }
        return LessonSlotMapper.toDto(lessonSlotRepository.save(slot));
    }

    @Transactional
    public void delete(Long ownerId, Long slotId) {
        SurfSchool school = surfSchoolService.getOwnedApprovedSchoolOrThrow(ownerId);
        LessonSlot slot = getOwnedOrThrow(slotId, school.getId());
        if (slot.getBookedCount() > 0 || bookingRepository.exists(Specs.eq("lessonSlot.id", slot.getId()))) {
            throw new ConflictException("SLOT_HAS_BOOKINGS", "Cannot delete a slot that already has bookings");
        }
        lessonSlotRepository.delete(slot);
    }

    private LessonSlot getOwnedOrThrow(Long slotId, Long schoolId) {
        LessonSlot slot = lessonSlotRepository.findById(slotId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson slot not found: " + slotId));
        if (!slot.getLesson().getSchool().getId().equals(schoolId)) {
            throw new OwnershipViolationException("This lesson slot does not belong to your school");
        }
        return slot;
    }

    private Instructor getOwnedActiveInstructorOrThrow(Long instructorId, Long schoolId) {
        Instructor instructor = instructorRepository.findByIdAndSchoolId(instructorId, schoolId)
                .orElseThrow(() -> new OwnershipViolationException("This instructor does not belong to your school"));
        if (instructor.getStatus() != InstructorStatus.ACTIVE) {
            throw new ConflictException("INSTRUCTOR_NOT_ACTIVE",
                    instructor.getName() + " is not active and cannot be assigned to slots");
        }
        return instructor;
    }

    private void validateTimeRange(UpsertLessonSlotRequest request) {
        if (!request.getEndTime().isAfter(request.getStartTime())) {
            throw new ConflictException("INVALID_TIME_RANGE", "End time must be after start time");
        }
    }

    private void checkNoOverlap(Long instructorId, Instant start, Instant end, Long excludeId) {
        if (lessonSlotRepository.existsOverlap(instructorId, start, end, excludeId)) {
            throw new ConflictException("SLOT_OVERLAP", "This instructor already has an overlapping slot at that time");
        }
    }
}
