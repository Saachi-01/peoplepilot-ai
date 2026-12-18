package com.peoplepilot.tasks.dto;

import com.peoplepilot.tasks.TaskCategory;
import com.peoplepilot.tasks.WorkflowType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

public record CreateTaskRequest(
        @NotNull(message = "Workflow type is required")
        WorkflowType workflowType,

        UUID workflowId,
        UUID employeeId,

        @NotBlank(message = "Task title is required")
        @Size(min = 2, max = 200)
        String title,

        @Size(max = 1000)
        String description,

        @NotNull(message = "Category is required")
        TaskCategory category,

        boolean mandatory,
        LocalDate dueDate,
        UUID assigneeUserId,
        String assigneeRole
) {
}
