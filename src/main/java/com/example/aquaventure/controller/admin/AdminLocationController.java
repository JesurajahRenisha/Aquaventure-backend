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

import com.example.aquaventure.dto.location.LocationDto;
import com.example.aquaventure.dto.location.UpsertLocationRequest;
import com.example.aquaventure.service.SurfLocationService;

/** Surf locations are never hard-deleted: deactivating hides them from surfers but keeps the record. */
@RestController
@RequestMapping("/api/admin/locations")
@PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'COMMUNITY_ADMIN')")
public class AdminLocationController {

    private final SurfLocationService surfLocationService;

    public AdminLocationController(SurfLocationService surfLocationService) {
        this.surfLocationService = surfLocationService;
    }

    /**
     * Without a {@code page} parameter this returns the full list (legacy behaviour); with one it returns a
     * page. status: ALL | ACTIVE | INACTIVE.
     */
    @GetMapping
    public ApiResponse<?> list(@RequestParam(required = false) String status,
                               @RequestParam(required = false) String region,
                               @RequestParam(required = false) String q,
                               @RequestParam(required = false) Integer page,
                               Pageable pageable) {
        if (page == null && status == null && region == null && q == null) {
            return ApiResponse.ok(surfLocationService.listAll());
        }
        return ApiResponse.ok(PageResponse.of(surfLocationService.search(status, region, q, pageable)));
    }

    @GetMapping("/summary")
    public ApiResponse<Map<String, Object>> summary() {
        return ApiResponse.ok(surfLocationService.summary());
    }

    @GetMapping("/{id}")
    public ApiResponse<LocationDto> get(@PathVariable Long id) {
        return ApiResponse.ok(surfLocationService.getDto(id));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<LocationDto>> create(@Valid @RequestBody UpsertLocationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(surfLocationService.create(request)));
    }

    @PutMapping("/{id}")
    public ApiResponse<LocationDto> update(@PathVariable Long id, @Valid @RequestBody UpsertLocationRequest request) {
        return ApiResponse.ok(surfLocationService.update(id, request));
    }

    @PatchMapping("/{id}/deactivate")
    public ApiResponse<LocationDto> deactivate(@PathVariable Long id) {
        return ApiResponse.ok(surfLocationService.setActive(id, false));
    }

    @PatchMapping("/{id}/reactivate")
    public ApiResponse<LocationDto> reactivate(@PathVariable Long id) {
        return ApiResponse.ok(surfLocationService.setActive(id, true));
    }

    /** Legacy: same as deactivate. */
    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id) {
        surfLocationService.softDelete(id);
        return ApiResponse.ok(null);
    }
}
