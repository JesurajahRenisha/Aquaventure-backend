package com.example.aquaventure.dto.admin;

import com.example.aquaventure.entity.Role;
import com.example.aquaventure.entity.UserStatus;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Admin "Add User" / "Edit User". The password is only used on create (temporary password). */
public record UpsertUserRequest(
        @NotBlank @Size(min = 2, max = 50) @Pattern(regexp = "^[a-zA-Z\\s]+$", message = "First name can only contain letters and spaces") String firstname,
        @NotBlank @Size(min = 2, max = 50) @Pattern(regexp = "^[a-zA-Z\\s]+$", message = "Last name can only contain letters and spaces") String lastname,
        @NotBlank @Email @Size(max = 100) String email,
        @Size(max = 30) String phone,
        @Size(max = 100) String country,
        @NotNull Role role,
        UserStatus status,
        @Size(min = 8, max = 100) String password,
        Long schoolId) {
}
