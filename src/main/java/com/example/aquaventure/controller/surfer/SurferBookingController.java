package com.example.aquaventure.controller.surfer;

import java.util.Map;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.aquaventure.dto.admin.ReasonRequest;
import com.example.aquaventure.dto.booking.BookingDto;
import com.example.aquaventure.dto.common.ApiResponse;
import com.example.aquaventure.dto.common.PageResponse;
import com.example.aquaventure.dto.portal.ReviewDto;
import com.example.aquaventure.security.UserPrincipal;
import com.example.aquaventure.service.BookingService;
import com.example.aquaventure.service.ReceiptService;
import com.example.aquaventure.service.ReviewService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/api/surfer/me/bookings")
@PreAuthorize("hasRole('SURFER')")
public class SurferBookingController {

    private final BookingService bookingService;
    private final ReviewService reviewService;
    private final ReceiptService receiptService;

    public SurferBookingController(BookingService bookingService, ReviewService reviewService,
                                   ReceiptService receiptService) {
        this.bookingService = bookingService;
        this.reviewService = reviewService;
        this.receiptService = receiptService;
    }

    /** status: ALL | UPCOMING | COMPLETED | CANCELLED (or any booking status name). */
    @GetMapping
    public ApiResponse<PageResponse<BookingDto>> list(@AuthenticationPrincipal UserPrincipal principal,
                                                        @RequestParam(required = false) String status,
                                                        Pageable pageable) {
        Page<BookingDto> page = bookingService.listForSurfer(principal.getId(), status, pageable);
        return ApiResponse.ok(PageResponse.of(page));
    }

    @GetMapping("/summary")
    public ApiResponse<Map<String, Object>> summary(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(bookingService.surferSummary(principal.getId()));
    }

    @GetMapping("/{id}")
    public ApiResponse<BookingDto> get(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
        return ApiResponse.ok(bookingService.getForSurfer(principal.getId(), id));
    }

    @PatchMapping("/{id}/cancel")
    public ApiResponse<BookingDto> cancel(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id,
                                          @Valid @RequestBody(required = false) ReasonRequest request) {
        return ApiResponse.ok(bookingService.cancel(principal.getId(), id, request != null ? request.reason() : null));
    }

    @PostMapping("/{id}/review")
    public ResponseEntity<ApiResponse<ReviewDto>> review(@AuthenticationPrincipal UserPrincipal principal,
                                                         @PathVariable Long id,
                                                         @Valid @RequestBody ReviewRequest request) {
        ReviewDto dto = reviewService.create(principal.getId(), id, request.rating(), request.comment());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(dto));
    }

    @GetMapping(value = "/{id}/receipt", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> receipt(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
        String html = receiptService.render(bookingService.getEntityForSurfer(principal.getId(), id));
        return ResponseEntity.ok().contentType(MediaType.TEXT_HTML).body(html);
    }

    public record ReviewRequest(@NotNull @Min(1) @Max(5) Integer rating, @Size(max = 2000) String comment) {
    }
}
