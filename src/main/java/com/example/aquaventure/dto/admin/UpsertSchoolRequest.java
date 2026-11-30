package com.example.aquaventure.dto.admin;

import java.time.LocalTime;
import java.util.List;

import com.example.aquaventure.entity.SchoolCategory;
import com.example.aquaventure.entity.SchoolStatus;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Admin "Add School" / "Edit School". On create, either {@code existingOwnerId} links an existing user
 * or the owner* fields create a new SCHOOL_ADMIN account.
 */
public record UpsertSchoolRequest(
        @NotBlank @Size(max = 150) String name,
        SchoolCategory category,
        @Size(max = 100) String region,
        List<Long> locationIds,
        @Size(max = 255) String address,
        @Size(max = 2000) String description,
        @Size(max = 150) String contactPersonName,
        @Size(max = 30) String contactPhone,
        @Email @Size(max = 100) String contactEmail,
        @Size(max = 100) String businessRegistrationNumber,
        @Size(max = 500) String logoUrl,
        @Size(max = 500) String coverImageUrl,
        @Size(max = 255) @Pattern(regexp = "^$|^https?://.+", message = "Must be a valid http(s) URL") String instagramUrl,
        @Size(max = 255) @Pattern(regexp = "^$|^https?://.+", message = "Must be a valid http(s) URL") String facebookUrl,
        @Size(max = 255) @Pattern(regexp = "^$|^https?://.+", message = "Must be a valid http(s) URL") String websiteUrl,
        LocalTime openingTime,
        LocalTime closingTime,
        SchoolStatus status,
        Long existingOwnerId,
        @Size(max = 50) String ownerFirstname,
        @Size(max = 50) String ownerLastname,
        @Email @Size(max = 100) String ownerEmail,
        @Size(min = 8, max = 100) String ownerPassword) {
}
