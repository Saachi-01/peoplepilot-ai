package com.peoplepilot.onboarding.dto;

import com.peoplepilot.onboarding.OnboardingStatus;
import java.util.UUID;

public record OnboardingProgressDto(
        UUID workflowId,
        OnboardingStatus status,
        int progressPercent,
        long totalTasks,
        long completedTasks,
        long mandatoryPendingTasks
) {
}
