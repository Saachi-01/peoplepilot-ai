package com.peoplepilot.offboarding.dto;

import com.peoplepilot.offboarding.OffboardingStatus;
import java.util.UUID;

public record OffboardingProgressDto(
        UUID workflowId,
        OffboardingStatus status,
        int progressPercent,
        boolean managerCleared,
        boolean assetReturned,
        boolean itCleared,
        boolean hrCleared,
        long totalTasks,
        long completedTasks
) {
}
