package com.peoplepilot.approvals;

import com.peoplepilot.approvals.dto.ApprovalDecisionRequest;
import com.peoplepilot.approvals.dto.ApprovalDto;
import com.peoplepilot.approvals.dto.CreateApprovalRequest;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.response.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/approvals")
@Tag(name = "Approvals", description = "Human-in-the-loop approval gates for sensitive HR and IT operations")
public class ApprovalController {

    private final ApprovalService approvalService;

    public ApprovalController(ApprovalService approvalService) {
        this.approvalService = approvalService;
    }

    @GetMapping("/pending")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER')")
    @Operation(summary = "List pending approvals visible to the authenticated user")
    public ResponseEntity<ApiResponse<List<ApprovalDto>>> listPending(@AuthenticationPrincipal CustomUserDetails caller) {
        return ResponseEntity.ok(ApiResponse.ok(approvalService.listApprovals(caller, ApprovalStatus.PENDING)));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER')")
    @Operation(summary = "List approvals with optional status filter")
    public ResponseEntity<ApiResponse<List<ApprovalDto>>> list(
            @AuthenticationPrincipal CustomUserDetails caller,
            @RequestParam(required = false) ApprovalStatus status
    ) {
        return ResponseEntity.ok(ApiResponse.ok(approvalService.listApprovals(caller, status)));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER')")
    @Operation(summary = "Submit a new approval request")
    public ResponseEntity<ApiResponse<ApprovalDto>> create(
            @AuthenticationPrincipal CustomUserDetails caller,
            @Valid @RequestBody CreateApprovalRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok(approvalService.createRequest(caller, request)));
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN')")
    @Operation(summary = "Approve a pending approval request")
    public ResponseEntity<ApiResponse<ApprovalDto>> approve(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id,
            @Valid @RequestBody ApprovalDecisionRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(approvalService.decide(caller, id, ApprovalStatus.APPROVED, request)));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN')")
    @Operation(summary = "Reject a pending approval request")
    public ResponseEntity<ApiResponse<ApprovalDto>> reject(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id,
            @Valid @RequestBody ApprovalDecisionRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(approvalService.decide(caller, id, ApprovalStatus.REJECTED, request)));
    }
}
