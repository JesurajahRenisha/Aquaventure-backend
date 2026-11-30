package com.example.aquaventure.dto.admin;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;

import com.example.aquaventure.entity.SchoolCategory;
import com.example.aquaventure.entity.SchoolStatus;

/** One row of the admin "Surf Schools" table (also used for the detail view). */
public record AdminSchoolRowDto(
        Long id, String name, String logoUrl, String coverImageUrl, SchoolCategory category, String region,
        List<String> locationNames, List<Long> locationIds, String address, String description,
        String contactPersonName, String contactPhone, String contactEmail,
        Long ownerId, String ownerName, String ownerEmail, String businessRegistrationNumber,
        String instagramUrl, String facebookUrl, String websiteUrl, LocalTime openingTime, LocalTime closingTime,
        SchoolStatus status, String rejectionReason, Instant approvedAt, Instant createdAt,
        Double averageRating, long reviewCount, long lessonCount, long bookingCount,
        List<String> allowedActions) {
}
