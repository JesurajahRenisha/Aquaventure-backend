package com.example.aquaventure.controller.school;

import java.time.LocalDate;
import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.aquaventure.dto.booking.BookingDto;
import com.example.aquaventure.dto.booking.RespondBookingRequest;
import com.example.aquaventure.dto.common.ApiResponse;
import com.example.aquaventure.dto.common.PageResponse;
import com.example.aquaventure.entity.BookingStatus;
import com.example.aquaventure.security.UserPrincipal;
import com.example.aquaventure.service.BookingService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

@RestController
@RequestMapping("/api/school/me/bookings")
@PreAuthorize("hasRole('SCHOOL_ADMIN')")
public class SchoolBookingController {

    private final BookingService bookingService;

    public SchoolBookingController(BookingService bookingService) {
        this.bookingService = bookingService;
    }

    /** status=ALL (or omitted) returns every booking. q matches surfer name/email, booking ID or lesson. */
    @GetMapping
    public ApiResponse<PageResponse<BookingDto>> list(@AuthenticationPrincipal UserPrincipal principal,
                                                        @RequestParam(required = false) String status,
                                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                        @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                        @RequestParam(required = false) Long lessonId,
                                                        @RequestParam(required = false) String q,
                                                        Pageable pageable) {
        BookingStatus parsed = status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)
                ? null : BookingStatus.valueOf(status.toUpperCase());
        Page<BookingDto> page = bookingService.listForSchool(principal.getId(), parsed, from, to, lessonId, q, pageable);
        return ApiResponse.ok(PageResponse.of(page));
    }

    @GetMapping("/summary")
    public ApiResponse<Map<String, Object>> summary(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(bookingService.schoolSummary(principal.getId()));
    }

    @GetMapping("/{id}")
    public ApiResponse<BookingDto> get(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
        return ApiResponse.ok(bookingService.getForSchool(principal.getId(), id));
    }

    @PatchMapping("/{id}/accept")
    public ApiResponse<BookingDto> accept(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
        return ApiResponse.ok(bookingService.accept(principal.getId(), id));
    }

    @PatchMapping("/{id}/reject")
    public ApiResponse<BookingDto> reject(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id,
                                           @Valid @RequestBody RespondBookingRequest request) {
        String reason = request.getReason() != null ? request.getReason() : request.getNote();
        return ApiResponse.ok(bookingService.reject(principal.getId(), id, reason));
    }

    @PatchMapping("/{id}/complete")
    public ApiResponse<BookingDto> complete(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
        return ApiResponse.ok(bookingService.complete(principal.getId(), id));
    }

    @PatchMapping("/{id}/instructor")
    public ApiResponse<BookingDto> changeInstructor(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id,
                                                     @Valid @RequestBody ChangeInstructorRequest request) {
        return ApiResponse.ok(bookingService.changeInstructor(principal.getId(), id, request.instructorId()));
    }

    public record ChangeInstructorRequest(@NotNull Long instructorId) {
    }
}
