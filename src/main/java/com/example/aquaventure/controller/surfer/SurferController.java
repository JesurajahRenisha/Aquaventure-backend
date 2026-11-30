package com.example.aquaventure.controller.surfer;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.example.aquaventure.dto.common.ApiResponse;
import com.example.aquaventure.dto.surfer.SurferProfileDto;
import com.example.aquaventure.dto.surfer.UpdateSurferProfileRequest;
import com.example.aquaventure.entity.LessonType;
import com.example.aquaventure.entity.SkillLevel;
import com.example.aquaventure.security.UserPrincipal;
import com.example.aquaventure.service.RecommendationService;
import com.example.aquaventure.service.SurferPortalService;
import com.example.aquaventure.service.SurferProfileService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/surfer/me")
@PreAuthorize("hasRole('SURFER')")
public class SurferController {

    private final SurferProfileService surferProfileService;
    private final RecommendationService recommendationService;
    private final SurferPortalService surferPortalService;

    public SurferController(SurferProfileService surferProfileService, RecommendationService recommendationService,
                            SurferPortalService surferPortalService) {
        this.surferProfileService = surferProfileService;
        this.recommendationService = recommendationService;
        this.surferPortalService = surferPortalService;
    }

    @GetMapping("/dashboard")
    public ApiResponse<Map<String, Object>> dashboard(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(surferPortalService.dashboard(principal.getId()));
    }

    @GetMapping("/profile")
    public ApiResponse<SurferProfileDto> getProfile(@AuthenticationPrincipal UserPrincipal principal) {
        return ApiResponse.ok(surferProfileService.getOrCreateDefault(principal.getId()));
    }

    @PutMapping("/profile")
    public ApiResponse<SurferProfileDto> updateProfile(@AuthenticationPrincipal UserPrincipal principal,
                                                         @Valid @RequestBody UpdateSurferProfileRequest request) {
        return ApiResponse.ok(surferProfileService.update(principal.getId(), request));
    }

    /**
     * Scored recommendations: { profileIncomplete, preferences, items[], totalMatches }. Query parameters
     * override the saved preferences for "try other preferences" without saving them.
     */
    @GetMapping("/recommendations")
    public ApiResponse<Map<String, Object>> recommendations(@AuthenticationPrincipal UserPrincipal principal,
                                                            @RequestParam(required = false) SkillLevel skillLevel,
                                                            @RequestParam(required = false) Long locationId,
                                                            @RequestParam(required = false) LessonType lessonType,
                                                            @RequestParam(required = false) BigDecimal budgetMin,
                                                            @RequestParam(required = false) BigDecimal budgetMax,
                                                            @RequestParam(defaultValue = "6") int limit) {
        return ApiResponse.ok(recommendationService.recommend(principal.getId(),
                new RecommendationService.Overrides(skillLevel, locationId, lessonType, budgetMin, budgetMax),
                Math.max(1, Math.min(limit, 24))));
    }

    @PutMapping("/preferences")
    public ApiResponse<SurferProfileDto> updatePreferences(@AuthenticationPrincipal UserPrincipal principal,
                                                           @RequestBody PreferencesRequest request) {
        return ApiResponse.ok(surferProfileService.updatePreferences(principal.getId(), request.skillLevel(),
                request.preferredLocationId(), request.preferredLessonType(), request.budgetMin(), request.budgetMax()));
    }

    public record PreferencesRequest(SkillLevel skillLevel, Long preferredLocationId, LessonType preferredLessonType,
                                     BigDecimal budgetMin, BigDecimal budgetMax) {
    }

    @GetMapping("/conditions")
    public ApiResponse<Map<String, Object>> conditions(@AuthenticationPrincipal UserPrincipal principal,
                                                       @RequestParam(required = false) Long locationId) {
        return ApiResponse.ok(surferPortalService.conditions(principal.getId(), locationId));
    }

    @GetMapping("/spots")
    public ApiResponse<List<Map<String, Object>>> spots(@RequestParam(required = false) String q,
                                                        @RequestParam(required = false) String region,
                                                        @RequestParam(required = false) SkillLevel skillLevel,
                                                        @RequestParam(required = false) String rating,
                                                        @RequestParam(required = false) String sort) {
        return ApiResponse.ok(surferPortalService.spots(q, region, skillLevel, rating, sort));
    }

    @GetMapping("/spots/{id}")
    public ApiResponse<Map<String, Object>> spot(@AuthenticationPrincipal UserPrincipal principal, @PathVariable Long id) {
        SkillLevel level = surferProfileService.getOrCreateDefault(principal.getId()).getSkillLevel();
        return ApiResponse.ok(surferPortalService.spot(id, level));
    }
}
