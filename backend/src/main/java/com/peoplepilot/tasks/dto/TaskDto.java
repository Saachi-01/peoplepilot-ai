package com.peoplepilot.tasks.dto;

import com.peoplepilot.tasks.TaskCategory;
import com.peoplepilot.tasks.TaskStatus;
import com.peoplepilot.tasks.WorkflowTask;
import com.peoplepilot.tasks.WorkflowType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record TaskDto(
        UUID id,
        WorkflowType workflowType,
        UUID workflowId,
        UUID employeeId,
        String employeeName,
        String title,
        String description,
        TaskCategory category,
        boolean mandatory,
        TaskStatus status,
        LocalDate dueDate,
        Instant completedAt,
        UUID completedBy,
        Long version,
        Instant createdAt
) {
    public static TaskDto from(WorkflowTask t) {
        return new TaskDto(
                t.getId(),
                t.getWorkflowType(),
                t.getWorkflowId(),
                t.getEmployee() != null ? t.getEmployee().getId() : null,
                t.getEmployee() != null ? t.getEmployee().getFullName() : null,
                t.getTitle(),
                t.getDescription(),
                t.getCategory(),
                t.isMandatory(),
                t.getStatus(),
                t.getDueDate(),
                t.getCompletedAt(),
                t.getCompletedBy(),
                t.getVersion(),
                t.getCreatedAt()
        );
    }
}
