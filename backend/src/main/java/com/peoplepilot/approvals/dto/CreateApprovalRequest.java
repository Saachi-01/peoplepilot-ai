package com.peoplepilot.approvals.dto;

import com.peoplepilot.approvals.ApprovalActionType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CreateApprovalRequest(
        @NotNull(message = "Action type is required")
        ApprovalActionType actionType,

        @NotBlank(message = "Target entity type is required")
        String targetEntityType,

        @NotNull(message = "Target entity ID is required")
        UUID targetEntityId,

        String workflowType,
        UUID workflowId,

        @NotBlank(message = "Reason is required")
        @Size(min = 5, max = 500)
        String reason,

        String payloadJson
) {
}
