package com.peoplepilot.onboarding;

import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.response.ApiResponse;
import com.peoplepilot.onboarding.dto.*;
import com.peoplepilot.tasks.dto.TaskDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/onboarding")
@Tag(name = "Onboarding", description = "Employee onboarding workflow lifecycle and task verification")
public class OnboardingController {

    private final OnboardingService onboardingService;

    public OnboardingController(OnboardingService onboardingService) {
        this.onboardingService = onboardingService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER')")
    @Operation(summary = "Create a new onboarding workflow in DRAFT status")
    public ResponseEntity<ApiResponse<OnboardingWorkflowDto>> create(
            @AuthenticationPrincipal CustomUserDetails caller,
            @Valid @RequestBody CreateOnboardingRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(onboardingService.create(caller, request)));
    }

    @GetMapping
    @Operation(summary = "List onboarding workflows visible to the authenticated user")
    public ResponseEntity<ApiResponse<List<OnboardingWorkflowDto>>> list(
            @AuthenticationPrincipal CustomUserDetails caller
    ) {
        return ResponseEntity.ok(ApiResponse.ok(onboardingService.list(caller)));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get onboarding workflow details")
    public ResponseEntity<ApiResponse<OnboardingWorkflowDto>> getById(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(onboardingService.getById(caller, id)));
    }

    @GetMapping("/{id}/tasks")
    @Operation(summary = "List tasks associated with an onboarding workflow")
    public ResponseEntity<ApiResponse<List<TaskDto>>> getTasks(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(onboardingService.getTasks(caller, id)));
    }

    @PostMapping("/{id}/start")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER')")
    @Operation(summary = "Start onboarding workflow and provision initial tasks and IT request")
    public ResponseEntity<ApiResponse<OnboardingWorkflowDto>> start(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Long> body
    ) {
        Long version = body != null ? body.get("version") : null;
        return ResponseEntity.ok(ApiResponse.ok(onboardingService.start(caller, id, version)));
    }

    @PostMapping("/{id}/transition")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER')")
    @Operation(summary = "Transition onboarding workflow to a valid next state")
    public ResponseEntity<ApiResponse<OnboardingWorkflowDto>> transition(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id,
            @Valid @RequestBody OnboardingTransitionRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(onboardingService.transition(caller, id, request)));
    }

    @GetMapping("/{id}/progress")
    @Operation(summary = "Get onboarding progress summary")
    public ResponseEntity<ApiResponse<OnboardingProgressDto>> progress(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(onboardingService.getProgress(caller, id)));
    }
}
