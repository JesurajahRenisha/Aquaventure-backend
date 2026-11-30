package com.example.aquaventure.service;

import java.time.Instant;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.portal.Summary;
import com.example.aquaventure.dto.school.LessonDto;
import com.example.aquaventure.dto.school.UpsertLessonRequest;
import com.example.aquaventure.entity.ActivityType;
import com.example.aquaventure.entity.Currency;
import com.example.aquaventure.entity.Lesson;
import com.example.aquaventure.entity.LessonType;
import com.example.aquaventure.entity.SkillLevel;
import com.example.aquaventure.entity.SurfSchool;
import com.example.aquaventure.exception.ConflictException;
import com.example.aquaventure.exception.OwnershipViolationException;
import com.example.aquaventure.exception.ResourceNotFoundException;
import com.example.aquaventure.mapper.LessonMapper;
import com.example.aquaventure.repository.BookingRepository;
import com.example.aquaventure.repository.LessonRepository;
import com.example.aquaventure.repository.LessonSlotRepository;
import com.example.aquaventure.repository.ReviewRepository;
import com.example.aquaventure.repository.spec.Specs;

@Service
public class LessonService {

    private final LessonRepository lessonRepository;
    private final SurfSchoolService surfSchoolService;
    private final SurfLocationService surfLocationService;
    private final BookingRepository bookingRepository;
    private final LessonSlotRepository lessonSlotRepository;
    private final ReviewRepository reviewRepository;
    private final ActivityLogService activityLogService;

    public LessonService(LessonRepository lessonRepository, SurfSchoolService surfSchoolService,
                          SurfLocationService surfLocationService, BookingRepository bookingRepository,
                          LessonSlotRepository lessonSlotRepository, ReviewRepository reviewRepository,
                          ActivityLogService activityLogService) {
        this.lessonRepository = lessonRepository;
        this.surfSchoolService = surfSchoolService;
        this.surfLocationService = surfLocationService;
        this.bookingRepository = bookingRepository;
        this.lessonSlotRepository = lessonSlotRepository;
        this.reviewRepository = reviewRepository;
        this.activityLogService = activityLogService;
    }

    @Transactional(readOnly = true)
    public Page<LessonDto> list(Long ownerId, Pageable pageable) {
        return list(ownerId, null, null, null, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<LessonDto> list(Long ownerId, LessonType type, SkillLevel skillLevel, String status, String q,
                                Pageable pageable) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        Specification<Lesson> spec = Specs.<Lesson>eq("school.id", school.getId())
                .and(Specs.eq("lessonType", type))
                .and(Specs.eq("skillLevel", skillLevel))
                .and(Specs.search(q, "title", "description"));
        if (status != null && !status.isBlank()) {
            spec = spec.and(Specs.eq("active", "ACTIVE".equalsIgnoreCase(status)));
        }
        return lessonRepository.findAll(spec, pageable).map(this::toDtoWithStats);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> summary(Long ownerId) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        long total = lessonRepository.count(Specs.eq("school.id", school.getId()));
        long active = lessonRepository.count(Specs.<Lesson>eq("school.id", school.getId()).and(Specs.eq("active", true)));
        return Summary.of("totalLessons", total, "activeLessons", active,
                "totalBookings", bookingRepository.countBySchoolId(school.getId()),
                "averageRating", round(reviewRepository.averageForSchool(school.getId())));
    }

    @Transactional(readOnly = true)
    public LessonDto get(Long ownerId, Long lessonId) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        return toDtoWithStats(getOwnedOrThrow(lessonId, school.getId()));
    }

    @Transactional
    public LessonDto create(Long ownerId, UpsertLessonRequest request) {
        SurfSchool school = surfSchoolService.getOwnedApprovedSchoolOrThrow(ownerId);
        Lesson lesson = new Lesson();
        lesson.setSchool(school);
        apply(lesson, request);
        lesson = lessonRepository.save(lesson);
        activityLogService.log(ActivityType.LESSON_CREATED, "New lesson \"" + lesson.getTitle() + "\" added",
                school.getOwner(), school, null, "LESSON", lesson.getId());
        return LessonMapper.toDto(lesson);
    }

    @Transactional
    public LessonDto update(Long ownerId, Long lessonId, UpsertLessonRequest request) {
        SurfSchool school = surfSchoolService.getOwnedApprovedSchoolOrThrow(ownerId);
        Lesson lesson = getOwnedOrThrow(lessonId, school.getId());
        apply(lesson, request);
        lesson = lessonRepository.save(lesson);
        activityLogService.log(ActivityType.LESSON_UPDATED, "Lesson \"" + lesson.getTitle() + "\" updated",
                school.getOwner(), school, null, "LESSON", lesson.getId());
        return toDtoWithStats(lesson);
    }

    /**
     * Deletes a lesson. Blocked while it has upcoming accepted/pending bookings. A lesson with booking
     * history cannot be removed without losing that history, so it is deactivated instead.
     */
    @Transactional
    public Map<String, Object> delete(Long ownerId, Long lessonId) {
        SurfSchool school = surfSchoolService.getOwnedApprovedSchoolOrThrow(ownerId);
        Lesson lesson = getOwnedOrThrow(lessonId, school.getId());
        if (bookingRepository.existsFutureActiveForLesson(lesson.getId(), Instant.now())) {
            throw new ConflictException("LESSON_HAS_BOOKINGS",
                    "This lesson has upcoming bookings and cannot be deleted. Deactivate it instead.");
        }
        boolean hasHistory = bookingRepository.exists(Specs.eq("lessonSlot.lesson.id", lesson.getId()));
        activityLogService.log(ActivityType.LESSON_DELETED,
                "Lesson \"" + lesson.getTitle() + "\" " + (hasHistory ? "deactivated" : "deleted"),
                school.getOwner(), school, null, "LESSON", lesson.getId());
        if (hasHistory) {
            lesson.setActive(false);
            lessonRepository.save(lesson);
            return Summary.of("deleted", false, "deactivated", true,
                    "message", "The lesson has booking history, so it was deactivated instead of deleted.");
        }
        lessonSlotRepository.deleteAll(lessonSlotRepository.findAll(Specs.eq("lesson.id", lesson.getId())));
        lessonRepository.delete(lesson);
        return Summary.of("deleted", true, "deactivated", false);
    }

    Lesson getOwnedOrThrow(Long lessonId, Long schoolId) {
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException("Lesson not found: " + lessonId));
        if (!lesson.getSchool().getId().equals(schoolId)) {
            throw new OwnershipViolationException("This lesson does not belong to your school");
        }
        return lesson;
    }

    private LessonDto toDtoWithStats(Lesson lesson) {
        LessonDto dto = LessonMapper.toDto(lesson);
        dto.setTotalBookings(bookingRepository.count(Specs.eq("lessonSlot.lesson.id", lesson.getId())));
        dto.setAverageRating(round(reviewRepository.averageForLesson(lesson.getId())));
        return dto;
    }

    private static Double round(Double value) {
        return value == null ? null : Math.round(value * 10) / 10.0;
    }

    private void apply(Lesson lesson, UpsertLessonRequest request) {
        lesson.setTitle(request.getTitle());
        lesson.setDescription(request.getDescription());
        lesson.setLessonType(request.getLessonType());
        lesson.setSkillLevel(request.getSkillLevel());
        lesson.setDurationMinutes(request.getDurationMinutes());
        lesson.setPrice(request.getPrice());
        lesson.setCurrency(request.getCurrency() != null ? request.getCurrency() : Currency.LKR);
        lesson.setMaxParticipants(request.getMaxParticipants());
        lesson.setIncludesEquipment(request.isIncludesEquipment());
        lesson.setLocation(request.getLocationId() != null
                ? surfLocationService.getByIdOrThrow(request.getLocationId()) : null);
        lesson.setActive(request.isActive());
        lesson.setImageUrl(request.getImageUrl());
    }
}
