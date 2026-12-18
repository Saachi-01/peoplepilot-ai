package com.peoplepilot.offboarding.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;

public record CreateOffboardingRequest(
        @NotNull(message = "Employee ID is required")
        UUID employeeId,

        @NotBlank(message = "Exit type is required")
        String exitType,

        @NotBlank(message = "Exit reason is required")
        @Size(min = 3, max = 500)
        String exitReason,

        @NotNull(message = "Resignation date is required")
        LocalDate resignationDate,

        @NotNull(message = "Last working day is required")
        LocalDate lastWorkingDay,

        UUID reportingManagerId
) {
}
