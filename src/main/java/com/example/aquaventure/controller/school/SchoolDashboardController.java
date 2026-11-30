package com.example.aquaventure.controller.school;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.aquaventure.dto.common.ApiResponse;
import com.example.aquaventure.dto.school.SchoolDashboardDto;
import com.example.aquaventure.security.UserPrincipal;
import com.example.aquaventure.service.SchoolDashboardService;

@RestController
@RequestMapping("/api/school/me/dashboard")
@PreAuthorize("hasRole('SCHOOL_ADMIN')")
public class SchoolDashboardController {

    private final SchoolDashboardService schoolDashboardService;
    private com.example.aquaventure.service.SchoolAnalyticsService schoolAnalyticsService;

    @org.springframework.beans.factory.annotation.Autowired
    public void setSchoolAnalyticsService(com.example.aquaventure.service.SchoolAnalyticsService schoolAnalyticsService) {
        this.schoolAnalyticsService = schoolAnalyticsService;
    }

    public SchoolDashboardController(SchoolDashboardService schoolDashboardService) {
        this.schoolDashboardService = schoolDashboardService;
    }

    @GetMapping
    public ApiResponse<SchoolDashboardDto> getDashboard(@AuthenticationPrincipal UserPrincipal principal,
                                                         @org.springframework.web.bind.annotation.RequestParam(defaultValue = "weekly") String range) {
        return ApiResponse.ok(schoolDashboardService.getDashboard(principal.getId(), range));
    }

    /** GET /api/school/me/dashboard/analytics?range=7d|30d|6m|1y */
    @GetMapping("/analytics")
    public ApiResponse<java.util.Map<String, Object>> analytics(@AuthenticationPrincipal UserPrincipal principal,
                                                                @org.springframework.web.bind.annotation.RequestParam(defaultValue = "30d") String range) {
        return ApiResponse.ok(schoolAnalyticsService.analytics(principal.getId(), range));
    }
}
