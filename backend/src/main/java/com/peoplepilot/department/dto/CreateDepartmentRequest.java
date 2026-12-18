package com.peoplepilot.department.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public record CreateDepartmentRequest(
        @NotBlank(message = "Department name is required")
        @Size(min = 2, max = 120)
        String name,

        @NotBlank(message = "Department code is required")
        @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "Code may only contain letters, numbers, hyphens, and underscores")
        @Size(min = 2, max = 40)
        String code,

        @Size(max = 500)
        String description,

        UUID headUserId
) {
}
