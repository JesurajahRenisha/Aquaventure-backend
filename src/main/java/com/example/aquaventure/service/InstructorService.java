package com.example.aquaventure.service;

import java.time.Instant;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.portal.Summary;
import com.example.aquaventure.dto.school.InstructorDto;
import com.example.aquaventure.dto.school.UpsertInstructorRequest;
import com.example.aquaventure.entity.ActivityType;
import com.example.aquaventure.entity.Instructor;
import com.example.aquaventure.entity.InstructorStatus;
import com.example.aquaventure.entity.SkillLevel;
import com.example.aquaventure.entity.SurfSchool;
import com.example.aquaventure.exception.ConflictException;
import com.example.aquaventure.exception.OwnershipViolationException;
import com.example.aquaventure.exception.ResourceNotFoundException;
import com.example.aquaventure.mapper.InstructorMapper;
import com.example.aquaventure.repository.BookingRepository;
import com.example.aquaventure.repository.InstructorRepository;
import com.example.aquaventure.repository.LessonSlotRepository;
import com.example.aquaventure.repository.spec.Specs;

@Service
public class InstructorService {

    private final InstructorRepository instructorRepository;
    private final SurfSchoolService surfSchoolService;
    private final BookingRepository bookingRepository;
    private final LessonSlotRepository lessonSlotRepository;
    private final ActivityLogService activityLogService;

    public InstructorService(InstructorRepository instructorRepository, SurfSchoolService surfSchoolService,
                              BookingRepository bookingRepository, LessonSlotRepository lessonSlotRepository,
                              ActivityLogService activityLogService) {
        this.instructorRepository = instructorRepository;
        this.surfSchoolService = surfSchoolService;
        this.bookingRepository = bookingRepository;
        this.lessonSlotRepository = lessonSlotRepository;
        this.activityLogService = activityLogService;
    }

    @Transactional(readOnly = true)
    public Page<InstructorDto> list(Long ownerId, Pageable pageable) {
        return list(ownerId, null, null, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<InstructorDto> list(Long ownerId, InstructorStatus status, SkillLevel skillLevel, String q,
                                    Pageable pageable) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        Specification<Instructor> spec = Specs.<Instructor>eq("school.id", school.getId())
                .and(Specs.eq("status", status))
                .and(Specs.search(q, "name", "email", "phone"));
        if (skillLevel != null) {
            spec = spec.and((root, query, cb) -> cb.isMember(skillLevel, root.get("skillLevelsTaught")));
        }
        return instructorRepository.findAll(spec, pageable).map(InstructorMapper::toDto);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> summary(Long ownerId) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        Specification<Instructor> base = Specs.eq("school.id", school.getId());
        long total = instructorRepository.count(base);
        long active = instructorRepository.count(base.and(Specs.eq("status", InstructorStatus.ACTIVE)));
        long onLeave = instructorRepository.count(base.and(Specs.eq("status", InstructorStatus.ON_LEAVE)));
        return Summary.of("totalInstructors", total, "activeInstructors", active,
                "inactiveInstructors", total - active, "onLeaveInstructors", onLeave);
    }

    @Transactional(readOnly = true)
    public InstructorDto get(Long ownerId, Long instructorId) {
        SurfSchool school = surfSchoolService.getOwnedSchoolOrThrow(ownerId);
        return InstructorMapper.toDto(getOwnedOrThrow(instructorId, school.getId()));
    }

    @Transactional
    public InstructorDto create(Long ownerId, UpsertInstructorRequest request) {
        SurfSchool school = surfSchoolService.getOwnedApprovedSchoolOrThrow(ownerId);
        Instructor instructor = new Instructor();
        instructor.setSchool(school);
        apply(instructor, request);
        instructor = instructorRepository.save(instructor);
        activityLogService.log(ActivityType.INSTRUCTOR_ADDED, "Instructor " + instructor.getName() + " joined the team",
                school.getOwner(), school, null, "INSTRUCTOR", instructor.getId());
        return InstructorMapper.toDto(instructor);
    }

    @Transactional
    public InstructorDto update(Long ownerId, Long instructorId, UpsertInstructorRequest request) {
        SurfSchool school = surfSchoolService.getOwnedApprovedSchoolOrThrow(ownerId);
        Instructor instructor = getOwnedOrThrow(instructorId, school.getId());
        apply(instructor, request);
        instructor = instructorRepository.save(instructor);
        activityLogService.log(ActivityType.INSTRUCTOR_UPDATED, "Instructor " + instructor.getName() + " updated",
                school.getOwner(), school, null, "INSTRUCTOR", instructor.getId());
        return InstructorMapper.toDto(instructor);
    }

    /** Deletes an instructor; one who already has slots is set INACTIVE instead so history stays intact. */
    @Transactional
    public Map<String, Object> delete(Long ownerId, Long instructorId) {
        SurfSchool school = surfSchoolService.getOwnedApprovedSchoolOrThrow(ownerId);
        Instructor instructor = getOwnedOrThrow(instructorId, school.getId());
        if (bookingRepository.existsFutureActiveForInstructor(instructor.getId(), Instant.now())) {
            throw new ConflictException("INSTRUCTOR_HAS_BOOKINGS",
                    "This instructor has upcoming bookings. Reassign them before removing the instructor.");
        }
        if (lessonSlotRepository.exists(Specs.eq("instructor.id", instructor.getId()))) {
            instructor.setStatus(InstructorStatus.INACTIVE);
            instructorRepository.save(instructor);
            return Summary.of("deleted", false, "deactivated", true,
                    "message", "The instructor has lesson history, so they were set to inactive instead of deleted.");
        }
        instructorRepository.delete(instructor);
        return Summary.of("deleted", true, "deactivated", false);
    }

    private Instructor getOwnedOrThrow(Long instructorId, Long schoolId) {
        Instructor instructor = instructorRepository.findById(instructorId)
                .orElseThrow(() -> new ResourceNotFoundException("Instructor not found: " + instructorId));
        if (!instructor.getSchool().getId().equals(schoolId)) {
            throw new OwnershipViolationException("This instructor does not belong to your school");
        }
        return instructor;
    }

    private void apply(Instructor instructor, UpsertInstructorRequest request) {
        instructor.setName(request.getName());
        instructor.setBio(request.getBio());
        instructor.setPhotoUrl(request.getPhotoUrl());
        instructor.setExperienceYears(request.getExperienceYears());
        instructor.setPhone(request.getPhone());
        instructor.setEmail(request.getEmail());
        if (request.getCertifications() != null) {
            instructor.setCertifications(new java.util.ArrayList<>(request.getCertifications()));
        }
        if (request.getLanguages() != null) {
            instructor.setLanguages(new java.util.ArrayList<>(request.getLanguages()));
        }
        if (request.getSkillLevelsTaught() != null) {
            instructor.setSkillLevelsTaught(new java.util.HashSet<>(request.getSkillLevelsTaught()));
        }
        if (request.getStatus() != null) {
            instructor.setStatus(request.getStatus());
        } else {
            instructor.setActive(request.isActive());
        }
    }
}
