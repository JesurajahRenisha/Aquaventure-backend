package com.example.aquaventure.dto.admin;

import com.example.aquaventure.entity.UserStatus;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record UserStatusRequest(@NotNull UserStatus status, @Size(max = 1000) String reason) {
}
