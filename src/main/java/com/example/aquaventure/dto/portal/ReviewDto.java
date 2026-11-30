package com.example.aquaventure.dto.portal;

import java.time.Instant;

import com.example.aquaventure.entity.Review;

public record ReviewDto(Long id, Long bookingId, String bookingRef, Long schoolId, String schoolName, Long lessonId,
                        String lessonTitle, String instructorName, Long surferId, String surferName,
                        String surferPictureUrl, int rating, String comment, boolean hidden, Instant createdAt) {

    public static ReviewDto of(Review r) {
        return new ReviewDto(r.getId(), r.getBooking().getId(), r.getBooking().getBookingRef(), r.getSchool().getId(),
                r.getSchool().getName(), r.getLesson() != null ? r.getLesson().getId() : null,
                r.getLesson() != null ? r.getLesson().getTitle() : null,
                r.getInstructor() != null ? r.getInstructor().getName() : null, r.getSurfer().getId(),
                (r.getSurfer().getFirstname() + " " + r.getSurfer().getLastname()).trim(),
                r.getSurfer().getProfilePictureUrl(), r.getRating(), r.getComment(), r.isHidden(), r.getCreatedAt());
    }
}
