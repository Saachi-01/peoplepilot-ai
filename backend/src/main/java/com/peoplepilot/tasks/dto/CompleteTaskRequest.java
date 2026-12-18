package com.peoplepilot.tasks.dto;

import jakarta.validation.constraints.NotNull;

public record CompleteTaskRequest(
        @NotNull(message = "Version is required for optimistic locking")
        Long version
) {
}
