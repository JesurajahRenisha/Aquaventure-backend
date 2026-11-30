package com.example.aquaventure.controller.admin;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import com.example.aquaventure.dto.common.ApiResponse;
import com.example.aquaventure.dto.common.PageResponse;
import com.example.aquaventure.security.UserPrincipal;

import jakarta.validation.Valid;

import com.example.aquaventure.dto.admin.ReasonRequest;
import com.example.aquaventure.dto.booking.BookingDto;
import com.example.aquaventure.dto.portal.ReviewDto;
import com.example.aquaventure.entity.BookingStatus;
import com.example.aquaventure.entity.ReportStatus;
import com.example.aquaventure.entity.ReportTargetType;
import com.example.aquaventure.service.AdminDashboardService;
import com.example.aquaventure.service.BookingService;
import com.example.aquaventure.service.ReportService;
import com.example.aquaventure.service.ReviewService;

/** Admin dashboard, analytics, platform-wide bookings, reviews and reports. */
@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'COMMUNITY_ADMIN')")
public class AdminPortalController {

    private final AdminDashboardService adminDashboardService;
    private final BookingService bookingService;
    private final ReviewService reviewService;
    private final ReportService reportService;

    public AdminPortalController(AdminDashboardService adminDashboardService, BookingService bookingService,
                                 ReviewService reviewService, ReportService reportService) {
        this.adminDashboardService = adminDashboardService;
        this.bookingService = bookingService;
        this.reviewService = reviewService;
        this.reportService = reportService;
    }

    @GetMapping("/dashboard")
    public ApiResponse<Map<String, Object>> dashboard(@RequestParam(defaultValue = "7d") String range) {
        return ApiResponse.ok(adminDashboardService.dashboard(range));
    }

    /** range: 7d | 30d | 6m | 1y */
    @GetMapping("/analytics")
    public ApiResponse<Map<String, Object>> analytics(@RequestParam(defaultValue = "30d") String range) {
        return ApiResponse.ok(adminDashboardService.analytics(range));
    }

    // --- bookings (read-only monitor) ---

    @GetMapping("/bookings")
    public ApiResponse<PageResponse<BookingDto>> bookings(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long schoolId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) String q,
            Pageable pageable) {
        BookingStatus parsed = status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)
                ? null : BookingStatus.valueOf(status.toUpperCase());
        return ApiResponse.ok(PageResponse.of(bookingService.listAll(parsed, schoolId, from, to, q, pageable)));
    }

    @GetMapping("/bookings/{id}")
    public ApiResponse<BookingDto> booking(@PathVariable Long id) {
        return ApiResponse.ok(bookingService.getAny(id));
    }

    // --- reviews ---

    @GetMapping("/reviews")
    public ApiResponse<PageResponse<ReviewDto>> reviews(@RequestParam(required = false) Long schoolId,
                                                        @RequestParam(required = false) Integer rating,
                                                        @RequestParam(required = false) Boolean hidden,
                                                        @RequestParam(required = false) String q,
                                                        Pageable pageable) {
        return ApiResponse.ok(PageResponse.of(reviewService.listForAdmin(schoolId, rating, hidden, q, pageable)));
    }

    @PatchMapping("/reviews/{id}/hide")
    public ApiResponse<ReviewDto> hideReview(@PathVariable Long id) {
        return ApiResponse.ok(reviewService.setHidden(id, true));
    }

    @PatchMapping("/reviews/{id}/unhide")
    public ApiResponse<ReviewDto> unhideReview(@PathVariable Long id) {
        return ApiResponse.ok(reviewService.setHidden(id, false));
    }

    @DeleteMapping("/reviews/{id}")
    public ApiResponse<Void> deleteReview(@PathVariable Long id) {
        reviewService.delete(id);
        return ApiResponse.ok(null);
    }

    // --- reports ---

    @GetMapping("/reports")
    public ApiResponse<PageResponse<Map<String, Object>>> reports(@RequestParam(required = false) ReportStatus status,
                                                                  @RequestParam(required = false) ReportTargetType targetType,
                                                                  Pageable pageable) {
        return ApiResponse.ok(PageResponse.of(reportService.list(status, targetType, pageable)));
    }

    @GetMapping("/reports/summary")
    public ApiResponse<Map<String, Object>> reportSummary() {
        return ApiResponse.ok(reportService.summary());
    }

    @PatchMapping("/reports/{id}/status")
    public ApiResponse<Map<String, Object>> updateReport(@PathVariable Long id, @RequestParam ReportStatus status,
                                                         @Valid @RequestBody(required = false) ReasonRequest request) {
        return ApiResponse.ok(reportService.updateStatus(id, status, request != null ? request.reason() : null));
    }
}
