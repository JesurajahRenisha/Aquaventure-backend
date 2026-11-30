package com.example.aquaventure.mapper;

import com.example.aquaventure.dto.surfer.SurferProfileDto;
import com.example.aquaventure.entity.SurferProfile;

public final class SurferProfileMapper {

    private SurferProfileMapper() {
    }

    public static SurferProfileDto toDto(SurferProfile profile) {
        SurferProfileDto dto = new SurferProfileDto();
        dto.setId(profile.getId());
        dto.setSkillLevel(profile.getSkillLevel());
        if (profile.getPreferredLocation() != null) {
            dto.setPreferredLocationId(profile.getPreferredLocation().getId());
            dto.setPreferredLocationName(profile.getPreferredLocation().getName());
        }
        dto.setPreferredLessonType(profile.getPreferredLessonType());
        dto.setBudgetMin(profile.getBudgetMin());
        dto.setBudgetMax(profile.getBudgetMax());
        dto.setBoardTypePreference(profile.getBoardTypePreference());
        dto.setBio(profile.getBio());
        dto.setSurfingExperience(profile.getSurfingExperience());
        dto.setEmergencyContactName(profile.getEmergencyContactName());
        dto.setEmergencyContactNumber(profile.getEmergencyContactNumber());
        dto.setEmergencyContactRelationship(profile.getEmergencyContactRelationship());
        var user = profile.getUser();
        if (user != null) {
            dto.setFirstname(user.getFirstname());
            dto.setLastname(user.getLastname());
            dto.setFullName((user.getFirstname() + " " + user.getLastname()).trim());
            dto.setEmail(user.getEmail());
            dto.setPhone(user.getPhone());
            dto.setCountry(user.getCountry() != null ? user.getCountry() : user.getNationality());
            dto.setProfilePictureUrl(user.getProfilePictureUrl());
        }
        dto.setCompleteness(completeness(profile));
        return dto;
    }

    /** Percentage of the profile fields that are filled in (used for the completeness indicator). */
    public static int completeness(SurferProfile profile) {
        var user = profile.getUser();
        Object[] fields = {
                user != null ? user.getPhone() : null,
                user != null ? (user.getCountry() != null ? user.getCountry() : user.getNationality()) : null,
                user != null ? user.getProfilePictureUrl() : null,
                profile.getSkillLevel(), profile.getSurfingExperience(), profile.getPreferredLocation(),
                profile.getPreferredLessonType(), profile.getBudgetMin(), profile.getBudgetMax(),
                profile.getBoardTypePreference(), profile.getBio(), profile.getEmergencyContactName()
        };
        long filled = java.util.Arrays.stream(fields)
                .filter(f -> f != null && !(f instanceof String str && str.isBlank())).count();
        return (int) Math.round(filled * 100.0 / fields.length);
    }
}
