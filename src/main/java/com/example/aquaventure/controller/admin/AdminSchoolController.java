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

import com.example.aquaventure.dto.admin.AdminSchoolRowDto;
import com.example.aquaventure.dto.admin.ReasonRequest;
import com.example.aquaventure.dto.admin.RejectSchoolRequest;
import com.example.aquaventure.dto.admin.UpsertSchoolRequest;
import com.example.aquaventure.entity.SchoolCategory;
import com.example.aquaventure.entity.SchoolStatus;
import com.example.aquaventure.service.AdminSchoolService;
import com.example.aquaventure.service.SurfSchoolService;
import com.example.aquaventure.service.UserAdminService;

/** Admin "Provider Management". Every status action writes a SchoolActivityLog entry. */
@RestController
@RequestMapping("/api/admin/schools")
@PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'COMMUNITY_ADMIN')")
public class AdminSchoolController {

    private final SurfSchoolService surfSchoolService;
    private final AdminSchoolService adminSchoolService;
    private final UserAdminService userAdminService;

    public AdminSchoolController(SurfSchoolService surfSchoolService, AdminSchoolService adminSchoolService,
                                 UserAdminService userAdminService) {
        this.surfSchoolService = surfSchoolService;
        this.adminSchoolService = adminSchoolService;
        this.userAdminService = userAdminService;
    }

    /** status=ALL or omitted for every school. Rows include allowedActions for the "..." menu. */
    @GetMapping
    public ApiResponse<PageResponse<AdminSchoolRowDto>> list(@RequestParam(required = false) String status,
                                                             @RequestParam(required = false) String q,
                                                             @RequestParam(required = false) String region,
                                                             @RequestParam(required = false) Long locationId,
                                                             @RequestParam(required = false) SchoolCategory category,
                                                             Pageable pageable) {
        SchoolStatus parsed = status == null || status.isBlank() || "ALL".equalsIgnoreCase(status)
                ? null : SchoolStatus.valueOf(status.toUpperCase());
        return ApiResponse.ok(PageResponse.of(adminSchoolService.list(parsed, q, region, locationId, category, pageable)));
    }

    @GetMapping("/summary")
    public ApiResponse<Map<String, Object>> summary() {
        return ApiResponse.ok(adminSchoolService.summary());
    }

    @GetMapping("/{id}")
    public ApiResponse<AdminSchoolRowDto> get(@PathVariable Long id) {
        return ApiResponse.ok(adminSchoolService.get(id));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<AdminSchoolRowDto>> create(@AuthenticationPrincipal UserPrincipal admin,
                                                                 @Valid @RequestBody UpsertSchoolRequest request) {
        AdminSchoolRowDto dto = adminSchoolService.create(request, userAdminService.getByIdOrThrow(admin.getId()));
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(dto));
    }

    @PutMapping("/{id}")
    public ApiResponse<AdminSchoolRowDto> update(@AuthenticationPrincipal UserPrincipal admin, @PathVariable Long id,
                                                 @Valid @RequestBody UpsertSchoolRequest request) {
        return ApiResponse.ok(adminSchoolService.update(id, request, userAdminService.getByIdOrThrow(admin.getId())));
    }

    @PatchMapping("/{id}/approve")
    public ApiResponse<AdminSchoolRowDto> approve(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal admin) {
        surfSchoolService.approve(id, userAdminService.getByIdOrThrow(admin.getId()));
        return ApiResponse.ok(adminSchoolService.get(id));
    }

    @PatchMapping("/{id}/reject")
    public ApiResponse<AdminSchoolRowDto> reject(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal admin,
                                                 @Valid @RequestBody RejectSchoolRequest request) {
        surfSchoolService.reject(id, request.getReason(), userAdminService.getByIdOrThrow(admin.getId()));
        return ApiResponse.ok(adminSchoolService.get(id));
    }

    @PatchMapping("/{id}/suspend")
    public ApiResponse<AdminSchoolRowDto> suspend(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal admin,
                                                  @Valid @RequestBody(required = false) ReasonRequest request) {
        surfSchoolService.suspend(id, request != null ? request.reason() : null,
                userAdminService.getByIdOrThrow(admin.getId()));
        return ApiResponse.ok(adminSchoolService.get(id));
    }

    @PatchMapping("/{id}/reactivate")
    public ApiResponse<AdminSchoolRowDto> reactivate(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal admin) {
        surfSchoolService.reactivate(id, userAdminService.getByIdOrThrow(admin.getId()));
        return ApiResponse.ok(adminSchoolService.get(id));
    }

    @GetMapping("/{id}/activity")
    public ApiResponse<List<Map<String, Object>>> activity(@PathVariable Long id) {
        return ApiResponse.ok(adminSchoolService.activity(id));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal admin) {
        surfSchoolService.delete(id, userAdminService.getByIdOrThrow(admin.getId()));
        return ApiResponse.ok(null);
    }
}
