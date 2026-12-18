package com.peoplepilot.onboarding.dto;

import com.peoplepilot.onboarding.OnboardingStatus;
import jakarta.validation.constraints.NotNull;

public record OnboardingTransitionRequest(
        @NotNull(message = "Target status is required")
        OnboardingStatus targetStatus,

        @NotNull(message = "Version is required for optimistic locking")
        Long version
) {
}
