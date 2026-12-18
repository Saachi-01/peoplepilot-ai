package com.peoplepilot.approvals.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ApprovalDecisionRequest(
        @NotNull(message = "Version is required for optimistic locking")
        Long version,

        @Size(max = 500)
        String decisionNotes
) {
}
