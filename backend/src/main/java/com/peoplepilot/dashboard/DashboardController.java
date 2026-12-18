package com.peoplepilot.dashboard;

import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.response.ApiResponse;
import com.peoplepilot.dashboard.dto.DashboardSummaryDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/dashboard")
@Tag(name = "Dashboard", description = "HR operational summary and analytics endpoints")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER')")
    @Operation(summary = "Get executive HR summary metrics and breakdown charts")
    public ResponseEntity<ApiResponse<DashboardSummaryDto>> summary(
            @AuthenticationPrincipal CustomUserDetails caller
    ) {
        return ResponseEntity.ok(ApiResponse.ok(dashboardService.getSummary(caller)));
    }

    @GetMapping("/onboarding")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER')")
    @Operation(summary = "Get onboarding workflow analytics")
    public ResponseEntity<ApiResponse<Map<String, Object>>> onboardingAnalytics(
            @AuthenticationPrincipal CustomUserDetails caller
    ) {
        return ResponseEntity.ok(ApiResponse.ok(dashboardService.getOnboardingAnalytics(caller)));
    }

    @GetMapping("/offboarding")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER')")
    @Operation(summary = "Get offboarding workflow analytics")
    public ResponseEntity<ApiResponse<Map<String, Object>>> offboardingAnalytics(
            @AuthenticationPrincipal CustomUserDetails caller
    ) {
        return ResponseEntity.ok(ApiResponse.ok(dashboardService.getOffboardingAnalytics(caller)));
    }

    @GetMapping("/agent-activity")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER')")
    @Operation(summary = "Get AI agent activity analytics")
    public ResponseEntity<ApiResponse<Map<String, Object>>> agentActivityAnalytics(
            @AuthenticationPrincipal CustomUserDetails caller
    ) {
        return ResponseEntity.ok(ApiResponse.ok(dashboardService.getAgentActivityAnalytics(caller)));
    }

    @GetMapping("/insights")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER')")
    @Operation(summary = "Get hiring trends, task stats, and recent activity feed")
    public ResponseEntity<ApiResponse<Map<String, Object>>> insights(
            @AuthenticationPrincipal CustomUserDetails caller
    ) {
        return ResponseEntity.ok(ApiResponse.ok(dashboardService.getInsights(caller)));
    }
}
