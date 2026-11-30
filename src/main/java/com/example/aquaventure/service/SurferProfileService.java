package com.example.aquaventure.service;

import java.math.BigDecimal;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.surfer.SurferProfileDto;
import com.example.aquaventure.dto.surfer.UpdateSurferProfileRequest;
import com.example.aquaventure.entity.ActivityType;
import com.example.aquaventure.entity.LessonType;
import com.example.aquaventure.entity.SkillLevel;
import com.example.aquaventure.entity.SurfLocation;
import com.example.aquaventure.entity.SurferProfile;
import com.example.aquaventure.entity.User;
import com.example.aquaventure.exception.ConflictException;
import com.example.aquaventure.exception.ResourceNotFoundException;
import com.example.aquaventure.mapper.SurferProfileMapper;
import com.example.aquaventure.repository.SurferProfileRepository;
import com.example.aquaventure.repository.UserRepository;

@Service
public class SurferProfileService {

    private final SurferProfileRepository surferProfileRepository;
    private final UserRepository userRepository;
    private final SurfLocationService surfLocationService;
    private ActivityLogService activityLogService;
    private ProgressTrackerService progressTrackerService;

    public SurferProfileService(SurferProfileRepository surferProfileRepository, UserRepository userRepository,
                                 SurfLocationService surfLocationService) {
        this.surferProfileRepository = surferProfileRepository;
        this.userRepository = userRepository;
        this.surfLocationService = surfLocationService;
    }

    @Autowired(required = false)
    public void setCollaborators(ActivityLogService activityLogService, ProgressTrackerService progressTrackerService) {
        this.activityLogService = activityLogService;
        this.progressTrackerService = progressTrackerService;
    }

    @Transactional
    public SurferProfileDto getOrCreateDefault(Long userId) {
        return SurferProfileMapper.toDto(getOrCreateEntity(userId));
    }

    @Transactional
    public SurferProfileDto update(Long userId, UpdateSurferProfileRequest request) {
        SurferProfile profile = getOrCreateEntity(userId);
        User user = profile.getUser();
        SkillLevel oldLevel = profile.getSkillLevel();
        validate(request.getSkillLevel(), request.getBudgetMin(), request.getBudgetMax());

        // 01 Account information (only touched when sent)
        if (user != null) {
            applyAccount(user, request);
        }

        // 02 Surfing profile
        profile.setSkillLevel(request.getSkillLevel());
        profile.setSurfingExperience(request.getSurfingExperience());
        profile.setPreferredLocation(resolveLocation(request.getPreferredLocationId()));
        profile.setPreferredLessonType(request.getPreferredLessonType());
        profile.setBudgetMin(request.getBudgetMin());
        profile.setBudgetMax(request.getBudgetMax());
        profile.setBoardTypePreference(request.getBoardTypePreference());
        profile.setBio(request.getBio());

        // 03 Emergency contact (optional)
        profile.setEmergencyContactName(blankToNull(request.getEmergencyContactName()));
        profile.setEmergencyContactNumber(blankToNull(request.getEmergencyContactNumber()));
        profile.setEmergencyContactRelationship(blankToNull(request.getEmergencyContactRelationship()));

        profile = surferProfileRepository.save(profile);
        if (user != null) {
            afterChange(user, oldLevel, profile.getSkillLevel(), "Profile updated");
        }
        return SurferProfileMapper.toDto(profile);
    }

    /** Saves only the recommendation preferences (PUT /api/surfer/me/preferences). */
    @Transactional
    public SurferProfileDto updatePreferences(Long userId, SkillLevel skillLevel, Long locationId, LessonType lessonType,
                                              BigDecimal budgetMin, BigDecimal budgetMax) {
        SurferProfile profile = getOrCreateEntity(userId);
        SkillLevel oldLevel = profile.getSkillLevel();
        SkillLevel level = skillLevel != null ? skillLevel : oldLevel;
        validate(level, budgetMin, budgetMax);
        profile.setSkillLevel(level);
        profile.setPreferredLocation(resolveLocation(locationId));
        profile.setPreferredLessonType(lessonType);
        profile.setBudgetMin(budgetMin);
        profile.setBudgetMax(budgetMax);
        profile = surferProfileRepository.save(profile);
        afterChange(profile.getUser(), oldLevel, level, "Surf preferences updated");
        return SurferProfileMapper.toDto(profile);
    }

    private void applyAccount(User user, UpdateSurferProfileRequest request) {
        if (request.getFullName() != null && !request.getFullName().isBlank()) {
            String[] parts = request.getFullName().trim().split("\\s+", 2);
            user.setFirstname(parts[0]);
            user.setLastname(parts.length > 1 ? parts[1] : user.getLastname());
        }
        if (request.getPhone() != null) {
            user.setPhone(request.getPhone().isBlank() ? null : request.getPhone().trim());
        }
        if (request.getCountry() != null) {
            user.setCountry(request.getCountry().isBlank() ? null : request.getCountry().trim());
        }
        if (request.getProfilePictureUrl() != null) {
            user.setProfilePictureUrl(request.getProfilePictureUrl().isBlank() ? null : request.getProfilePictureUrl());
        }
        userRepository.save(user);
    }

    private void afterChange(User user, SkillLevel oldLevel, SkillLevel newLevel, String message) {
        if (activityLogService != null) {
            activityLogService.log(ActivityType.PROFILE_UPDATED, message, user, null, user, "SURFER", user.getId());
        }
        if (progressTrackerService != null && oldLevel != newLevel) {
            progressTrackerService.onSkillLevelChanged(user, oldLevel, newLevel);
        }
    }

    private void validate(SkillLevel level, BigDecimal min, BigDecimal max) {
        if (level == SkillLevel.ALL_LEVELS) {
            throw new ConflictException("INVALID_SKILL_LEVEL", "Choose Beginner, Intermediate or Advanced");
        }
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw new ConflictException("INVALID_BUDGET", "Minimum budget cannot be higher than the maximum budget");
        }
    }

    private SurfLocation resolveLocation(Long locationId) {
        if (locationId == null) {
            return null;
        }
        SurfLocation location = surfLocationService.getByIdOrThrow(locationId);
        if (!location.isActive()) {
            throw new ConflictException("LOCATION_INACTIVE", "This surf spot is no longer available");
        }
        return location;
    }

    private SurferProfile getOrCreateEntity(Long userId) {
        return surferProfileRepository.findByUserId(userId).orElseGet(() -> {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
            SurferProfile profile = new SurferProfile();
            profile.setUser(user);
            return surferProfileRepository.save(profile);
        });
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
