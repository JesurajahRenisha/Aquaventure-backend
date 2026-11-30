package com.example.aquaventure.mapper;

import com.example.aquaventure.dto.admin.UserSummaryDto;
import com.example.aquaventure.entity.User;

public final class UserMapper {

    private UserMapper() {
    }

    public static UserSummaryDto toSummaryDto(User user) {
        UserSummaryDto dto = new UserSummaryDto(
                user.getId(),
                user.getFirstname(),
                user.getLastname(),
                user.getEmail(),
                user.getRole(),
                user.getStatus(),
                user.getPhone(),
                user.getNationality());
        dto.setCountry(user.getCountry() != null ? user.getCountry() : user.getNationality());
        dto.setProfilePictureUrl(user.getProfilePictureUrl());
        dto.setCreatedAt(user.getCreatedAt());
        dto.setLastLoginAt(user.getLastLoginAt());
        dto.setStatusReason(user.getStatusReason());
        dto.setFullName((user.getFirstname() + " " + (user.getLastname() != null ? user.getLastname() : "")).trim());
        return dto;
    }
}
