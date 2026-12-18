package com.peoplepilot.offboarding.dto;

import com.peoplepilot.offboarding.OffboardingStatus;
import jakarta.validation.constraints.NotNull;

public record OffboardingTransitionRequest(
        @NotNull(message = "Target status is required")
        OffboardingStatus targetStatus,

        @NotNull(message = "Version is required for optimistic locking")
        Long version,

        Boolean managerCleared,
        Boolean assetReturned,
        Boolean itCleared,
        Boolean hrCleared
) {
}
