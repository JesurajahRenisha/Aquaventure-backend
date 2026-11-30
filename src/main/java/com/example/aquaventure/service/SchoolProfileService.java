package com.example.aquaventure.service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.portal.Summary;
import com.example.aquaventure.dto.school.SchoolProfileDto;
import com.example.aquaventure.dto.school.UpdateSchoolProfileRequest;
import com.example.aquaventure.entity.ActivityType;
import com.example.aquaventure.entity.Instructor;
import com.example.aquaventure.entity.InstructorStatus;
import com.example.aquaventure.entity.Lesson;
import com.example.aquaventure.entity.SurfLocation;
import com.example.aquaventure.entity.SurfSchool;
import com.example.aquaventure.exception.ConflictException;
import com.example.aquaventure.mapper.SurfSchoolMapper;
import com.example.aquaventure.repository.BookingRepository;
import com.example.aquaventure.repository.InstructorRepository;
import com.example.aquaventure.repository.LessonRepository;
import com.example.aquaventure.repository.ReviewRepository;
import com.example.aquaventure.repository.SurfSchoolRepository;
import com.example.aquaventure.repository.spec.Specs;

@Service
public class SchoolProfileService {

    private final SurfSchoolService surfSchoolService;
    private final SurfSchoolRepository surfSchoolRepository;
    private final SurfLocationService surfLocationService;
    private final LessonRepository lessonRepository;
    private final InstructorRepository instructorRepository;
    private final BookingRepository bookingRepository;
    private final ReviewRepository reviewRepository;
    private final ActivityLogService activityLogService;

    public SchoolProfileService(SurfSchoolService surfSchoolService, SurfSchoolRepository surfSchoolRepository,
                                 SurfLocationService surfLocationService, LessonRepository lessonRepository,
                                 InstructorRepository instructorRepository, BookingRepository bookingRepository,
                                 ReviewRepository reviewRepository, ActivityLogService activityLogService) {
        this.surfSchoolService = surfSchoolService;
        this.surfSchoolRepository = surfSchoolRepository;
        this.surfLocationService = surfLocationService;
        this.lessonRepository = lessonRepository;
        this.instructorRepository = instructorRepository;
        this.bookingRepository = bookingRepository;
        this.reviewRepository = reviewRepository;
        this.activityLogService = activityLogService;
    }

    @Transactional(readOnly = true)
    public SchoolProfileDto getOwnProfile(Long ownerId) {
        return withStats(surfSchoolService.getOwnedSchoolOrThrow(ownerId));
    }

    /**
     * Updates the provider's own profile. Allowed in every status (a pending, rejected or suspended
     * school can still fix its details); only APPROVED schools are visible to surfers.
     */
    @Transactional
    public SchoolProfileDto updateOwnProfile(Long ownerId, UpdateSchoolProfileRequest request) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        if (request.getOpeningTime() != null && request.getClosingTime() != null
                && !request.getClosingTime().isAfter(request.getOpeningTime())) {
            throw new ConflictException("INVALID_OPERATING_HOURS", "Closing time must be after opening time");
        }
        school.setName(request.getName());
        school.setDescription(request.getDescription());
        school.setAddress(request.getAddress());
        school.setContactPhone(request.getContactPhone());
        school.setContactEmail(request.getContactEmail());
        school.setLogoUrl(request.getLogoUrl());
        school.setContactPersonName(request.getContactPersonName());
        school.setInstagramUrl(blankToNull(request.getInstagramUrl()));
        school.setFacebookUrl(blankToNull(request.getFacebookUrl()));
        school.setWebsiteUrl(blankToNull(request.getWebsiteUrl()));
        school.setOpeningTime(request.getOpeningTime());
        school.setClosingTime(request.getClosingTime());
        if (request.getCategory() != null) {
            school.setCategory(request.getCategory());
        }
        if (request.getRegion() != null) {
            school.setRegion(request.getRegion());
        }
        if (request.getCoverImageUrl() != null) {
            school.setCoverImageUrl(request.getCoverImageUrl());
        }
        if (request.getImageUrls() != null) {
            school.setImageUrls(request.getImageUrls());
        }
        if (request.getLocationIds() != null) {
            List<SurfLocation> locations = request.getLocationIds().stream()
                    .map(surfLocationService::getByIdOrThrow).toList();
            Set<SurfLocation> locationSet = new HashSet<>(locations);
            school.setLocations(locationSet);
            if (request.getRegion() == null && !locations.isEmpty()) {
                school.setRegion(locations.get(0).getRegion());
            }
        }
        school = surfSchoolRepository.save(school);
        activityLogService.log(ActivityType.PROFILE_UPDATED, "School profile updated", school.getOwner(), school,
                null, "SCHOOL", school.getId());
        return withStats(school);
    }

    private SchoolProfileDto withStats(SurfSchool school) {
        SchoolProfileDto dto = SurfSchoolMapper.toProfileDto(school);
        long lessons = lessonRepository.count(Specs.<Lesson>eq("school.id", school.getId()));
        long instructors = instructorRepository.count(Specs.<Instructor>eq("school.id", school.getId())
                .and(Specs.eq("status", InstructorStatus.ACTIVE)));
        long years = school.getCreatedAt() == null ? 0
                : ChronoUnit.YEARS.between(school.getCreatedAt().atZone(Specs.ZONE).toLocalDate(), LocalDate.now(Specs.ZONE));
        Double avg = reviewRepository.averageForSchool(school.getId());
        dto.setStats(Summary.of("lessons", lessons, "instructors", instructors, "yearsActive", Math.max(1, years),
                "bookings", bookingRepository.countBySchoolId(school.getId()),
                "averageRating", avg == null ? null : Math.round(avg * 10) / 10.0,
                "reviewCount", reviewRepository.countForSchool(school.getId())));
        return dto;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
