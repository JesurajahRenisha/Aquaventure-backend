package com.example.aquaventure.service;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.portal.ReviewDto;
import com.example.aquaventure.entity.ActivityType;
import com.example.aquaventure.entity.Booking;
import com.example.aquaventure.entity.BookingStatus;
import com.example.aquaventure.entity.Review;
import com.example.aquaventure.exception.ConflictException;
import com.example.aquaventure.exception.OwnershipViolationException;
import com.example.aquaventure.exception.ResourceNotFoundException;
import com.example.aquaventure.repository.BookingRepository;
import com.example.aquaventure.repository.ReviewRepository;
import com.example.aquaventure.repository.spec.Specs;

@Service
public class ReviewService {

    private final ReviewRepository reviewRepository;
    private final BookingRepository bookingRepository;
    private final ActivityLogService activityLogService;

    public ReviewService(ReviewRepository reviewRepository, BookingRepository bookingRepository,
                         ActivityLogService activityLogService) {
        this.reviewRepository = reviewRepository;
        this.bookingRepository = bookingRepository;
        this.activityLogService = activityLogService;
    }

    /** A booking can be rated once, by its surfer, and only after it is COMPLETED. */
    @Transactional
    public ReviewDto create(Long surferId, Long bookingId, int rating, String comment) {
        Booking booking = bookingRepository.findById(bookingId)
                .orElseThrow(() -> new ResourceNotFoundException("Booking not found: " + bookingId));
        if (!booking.getSurfer().getId().equals(surferId)) {
            throw new OwnershipViolationException("This booking does not belong to you");
        }
        if (booking.getStatus() != BookingStatus.COMPLETED) {
            throw new ConflictException("BOOKING_NOT_COMPLETED", "You can only rate a lesson after it is completed");
        }
        if (reviewRepository.existsByBookingId(bookingId)) {
            throw new ConflictException("ALREADY_RATED", "You have already rated this lesson");
        }
        if (rating < 1 || rating > 5) {
            throw new ConflictException("INVALID_RATING", "Rating must be between 1 and 5");
        }
        Review review = new Review();
        review.setBooking(booking);
        review.setSurfer(booking.getSurfer());
        review.setSchool(booking.getSchool());
        review.setLesson(booking.getLessonSlot().getLesson());
        review.setInstructor(booking.getInstructor());
        review.setRating(rating);
        review.setComment(comment);
        review = reviewRepository.save(review);
        activityLogService.log(ActivityType.REVIEW_ADDED, booking.getSurfer().getFirstname() + " rated \""
                        + booking.getLessonSlot().getLesson().getTitle() + "\" " + rating + "/5",
                booking.getSurfer(), booking.getSchool(), booking.getSurfer(), "REVIEW", review.getId());
        return ReviewDto.of(review);
    }

    @Transactional(readOnly = true)
    public Page<ReviewDto> listForAdmin(Long schoolId, Integer rating, Boolean hidden, String q, Pageable pageable) {
        Specification<Review> spec = Specs.<Review>eq("school.id", schoolId)
                .and(Specs.eq("rating", rating))
                .and(Specs.eq("hidden", hidden))
                .and(Specs.search(q, "comment", "school.name", "surfer.firstname", "surfer.lastname"));
        return reviewRepository.findAll(spec, pageable).map(ReviewDto::of);
    }

    @Transactional(readOnly = true)
    public Page<ReviewDto> listPublicForSchool(Long schoolId, Pageable pageable) {
        return reviewRepository.findBySchoolIdAndHiddenFalse(schoolId, pageable).map(ReviewDto::of);
    }

    @Transactional
    public ReviewDto setHidden(Long id, boolean hidden) {
        Review review = reviewRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Review not found: " + id));
        review.setHidden(hidden);
        return ReviewDto.of(reviewRepository.save(review));
    }

    @Transactional
    public void delete(Long id) {
        Review review = reviewRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Review not found: " + id));
        reviewRepository.delete(review);
    }
}
