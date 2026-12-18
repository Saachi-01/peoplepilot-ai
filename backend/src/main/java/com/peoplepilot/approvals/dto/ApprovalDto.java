package com.peoplepilot.approvals.dto;

import com.peoplepilot.approvals.Approval;
import com.peoplepilot.approvals.ApprovalActionType;
import com.peoplepilot.approvals.ApprovalStatus;

import java.time.Instant;
import java.util.UUID;

public record ApprovalDto(
        UUID id,
        ApprovalActionType actionType,
        String targetEntityType,
        UUID targetEntityId,
        String workflowType,
        UUID workflowId,
        ApprovalStatus status,
        UUID requestedBy,
        UUID approvingUserId,
        String reason,
        String decisionNotes,
        String payloadJson,
        String executionResultJson,
        Instant requestedAt,
        Instant decidedAt,
        Instant expiresAt,
        Long version
) {
    public static ApprovalDto from(Approval a) {
        return new ApprovalDto(
                a.getId(),
                a.getActionType(),
                a.getTargetEntityType(),
                a.getTargetEntityId(),
                a.getWorkflowType(),
                a.getWorkflowId(),
                a.getStatus(),
                a.getRequestedBy(),
                a.getApprovingUserId(),
                a.getReason(),
                a.getDecisionNotes(),
                a.getPayloadJson(),
                a.getExecutionResultJson(),
                a.getRequestedAt(),
                a.getDecidedAt(),
                a.getExpiresAt(),
                a.getVersion()
        );
    }
}
