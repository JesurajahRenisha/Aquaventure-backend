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

import com.example.aquaventure.dto.admin.UpsertUserRequest;
import com.example.aquaventure.dto.admin.UserStatusRequest;
import com.example.aquaventure.dto.admin.UserSummaryDto;
import com.example.aquaventure.entity.Role;
import com.example.aquaventure.entity.UserStatus;
import com.example.aquaventure.service.UserAdminService;

@RestController
@RequestMapping("/api/admin/users")
@PreAuthorize("hasAnyRole('PLATFORM_ADMIN', 'COMMUNITY_ADMIN')")
public class AdminUserController {

    private final UserAdminService userAdminService;

    public AdminUserController(UserAdminService userAdminService) {
        this.userAdminService = userAdminService;
    }

    /** category: ALL | SURFER | SCHOOL_ADMIN | COMMUNITY. q matches name, email, phone or numeric ID. */
    @GetMapping
    public ApiResponse<PageResponse<UserSummaryDto>> list(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Role role,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            Pageable pageable) {
        return ApiResponse.ok(PageResponse.of(userAdminService.search(category, role, status, q, from, to, pageable)));
    }

    @GetMapping("/stats")
    public ApiResponse<Map<String, Object>> stats() {
        return ApiResponse.ok(userAdminService.stats());
    }

    @GetMapping("/{id}")
    public ApiResponse<UserSummaryDto> get(@PathVariable Long id) {
        return ApiResponse.ok(userAdminService.get(id));
    }

    @PostMapping
    public ResponseEntity<ApiResponse<UserSummaryDto>> create(@Valid @RequestBody UpsertUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(userAdminService.create(request)));
    }

    @PutMapping("/{id}")
    public ApiResponse<UserSummaryDto> update(@AuthenticationPrincipal UserPrincipal admin, @PathVariable Long id,
                                              @Valid @RequestBody UpsertUserRequest request) {
        return ApiResponse.ok(userAdminService.update(id, request, admin.getId()));
    }

    @PatchMapping("/{id}/status")
    public ApiResponse<UserSummaryDto> changeStatus(@AuthenticationPrincipal UserPrincipal admin, @PathVariable Long id,
                                                    @Valid @RequestBody UserStatusRequest request) {
        return ApiResponse.ok(userAdminService.changeStatus(id, request.status(), request.reason(), admin.getId()));
    }

    @PatchMapping("/{id}/suspend")
    public ApiResponse<UserSummaryDto> suspend(@AuthenticationPrincipal UserPrincipal admin, @PathVariable Long id) {
        return ApiResponse.ok(userAdminService.changeStatus(id, UserStatus.SUSPENDED, null, admin.getId()));
    }

    @PatchMapping("/{id}/reactivate")
    public ApiResponse<UserSummaryDto> reactivate(@AuthenticationPrincipal UserPrincipal admin, @PathVariable Long id) {
        return ApiResponse.ok(userAdminService.changeStatus(id, UserStatus.ACTIVE, null, admin.getId()));
    }

    @PostMapping("/{id}/reset-password")
    public ApiResponse<Map<String, Object>> resetPassword(@PathVariable Long id) {
        return ApiResponse.ok(userAdminService.resetPassword(id));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@AuthenticationPrincipal UserPrincipal admin, @PathVariable Long id) {
        userAdminService.delete(id, admin.getId());
        return ApiResponse.ok(null);
    }
}
