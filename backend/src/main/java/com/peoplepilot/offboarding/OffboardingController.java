package com.peoplepilot.offboarding;

import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.response.ApiResponse;
import com.peoplepilot.offboarding.dto.*;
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
@RequestMapping("/api/offboarding")
@Tag(name = "Offboarding", description = "Employee exit workflows, clearance tracking, and approval-gated deactivation")
public class OffboardingController {

    private final OffboardingService offboardingService;

    public OffboardingController(OffboardingService offboardingService) {
        this.offboardingService = offboardingService;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER')")
    @Operation(summary = "Initiate an offboarding workflow")
    public ResponseEntity<ApiResponse<OffboardingWorkflowDto>> create(
            @AuthenticationPrincipal CustomUserDetails caller,
            @Valid @RequestBody CreateOffboardingRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(offboardingService.create(caller, request)));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER')")
    @Operation(summary = "List offboarding workflows visible to the authenticated user")
    public ResponseEntity<ApiResponse<List<OffboardingWorkflowDto>>> list(
            @AuthenticationPrincipal CustomUserDetails caller
    ) {
        return ResponseEntity.ok(ApiResponse.ok(offboardingService.list(caller)));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER')")
    @Operation(summary = "Get offboarding workflow details")
    public ResponseEntity<ApiResponse<OffboardingWorkflowDto>> getById(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(offboardingService.getById(caller, id)));
    }

    @PostMapping("/{id}/start")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER')")
    @Operation(summary = "Start offboarding workflow, tasks, IT tickets, and approval gates")
    public ResponseEntity<ApiResponse<OffboardingWorkflowDto>> start(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Long> body
    ) {
        Long version = body != null ? body.get("version") : null;
        return ResponseEntity.ok(ApiResponse.ok(offboardingService.start(caller, id, version)));
    }

    @PostMapping("/{id}/transition")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER')")
    @Operation(summary = "Advance offboarding workflow state with clearance and approval enforcement")
    public ResponseEntity<ApiResponse<OffboardingWorkflowDto>> transition(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id,
            @Valid @RequestBody OffboardingTransitionRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(offboardingService.transition(caller, id, request)));
    }

    @GetMapping("/{id}/progress")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER')")
    @Operation(summary = "Get offboarding clearance and task progress")
    public ResponseEntity<ApiResponse<OffboardingProgressDto>> progress(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(offboardingService.getProgress(caller, id)));
    }
}
