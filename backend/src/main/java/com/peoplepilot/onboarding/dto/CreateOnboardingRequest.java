package com.peoplepilot.onboarding.dto;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.UUID;

public record CreateOnboardingRequest(
        @NotNull(message = "Employee ID is required")
        UUID employeeId,

        LocalDate targetJoiningDate,
        String mandatoryTaskConfigJson
) {
}
