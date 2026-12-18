package com.peoplepilot.documents.dto;

import com.peoplepilot.documents.DocumentStatus;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record DocumentOverrideRequest(
        @NotNull(message = "New document status is required")
        DocumentStatus newStatus,

        @NotNull(message = "Version is required for optimistic locking")
        Long version,

        @Size(max = 500)
        String notes
) {
}
