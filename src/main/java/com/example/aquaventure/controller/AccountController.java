package com.example.aquaventure.controller;

import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.aquaventure.dto.common.ApiResponse;
import com.example.aquaventure.security.UserPrincipal;
import com.example.aquaventure.service.AccountService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Personal account of whoever is signed in (used by the provider Profile and Settings pages). */
@RestController
@RequestMapping("/api/account/me")
@PreAuthorize("isAuthenticated()")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    public ApiResponse<Map<String, Object>> get(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(accountService.get(principal.getId()));
    }

    @PutMapping
    public ApiResponse<Map<String, Object>> update(@AuthenticationPrincipal UserPrincipal principal,
                                                   @Valid @RequestBody UpdateAccountRequest r) {
        return ApiResponse.ok(accountService.update(principal.getId(), r.firstname(), r.lastname(), r.phone(), r.country(),
                r.profilePictureUrl()));
    }

    @PatchMapping("/password")
    public ApiResponse<Void> changePassword(@AuthenticationPrincipal UserPrincipal principal,
                                            @Valid @RequestBody ChangePasswordRequest r) {
        accountService.changePassword(principal.getId(), r.currentPassword(), r.newPassword());
        return ApiResponse.ok(null);
    }

    public record UpdateAccountRequest(
            @NotBlank @Size(min = 2, max = 50) @Pattern(regexp = "^[a-zA-Z\\s]+$", message = "Letters and spaces only") String firstname,
            @NotBlank @Size(min = 2, max = 50) @Pattern(regexp = "^[a-zA-Z\\s]+$", message = "Letters and spaces only") String lastname,
            @Size(max = 30) String phone,
            @Size(max = 100) String country,
            @Size(max = 500) String profilePictureUrl) {
    }

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 8, max = 100)
            @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d).+$", message = "Use upper and lower case letters and a number")
            String newPassword) {
    }
}
