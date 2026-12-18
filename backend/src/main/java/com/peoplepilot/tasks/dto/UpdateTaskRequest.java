package com.peoplepilot.tasks.dto;

import com.peoplepilot.tasks.TaskCategory;
import com.peoplepilot.tasks.TaskStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record UpdateTaskRequest(
        @NotBlank(message = "Task title is required")
        @Size(min = 2, max = 200)
        String title,

        @Size(max = 1000)
        String description,

        @NotNull(message = "Category is required")
        TaskCategory category,

        @NotNull(message = "Status is required")
        TaskStatus status,

        boolean mandatory,
        LocalDate dueDate,

        @NotNull(message = "Version is required for optimistic locking")
        Long version
) {
}
