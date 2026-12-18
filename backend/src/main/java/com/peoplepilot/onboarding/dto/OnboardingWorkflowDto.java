package com.peoplepilot.onboarding.dto;

import com.peoplepilot.onboarding.OnboardingStatus;
import com.peoplepilot.onboarding.OnboardingWorkflow;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record OnboardingWorkflowDto(
        UUID id,
        UUID employeeId,
        String employeeCode,
        String employeeName,
        String departmentName,
        String designation,
        OnboardingStatus status,
        LocalDate targetJoiningDate,
        int progressPercent,
        Instant startedAt,
        Instant completedAt,
        Long version,
        Instant createdAt
) {
    public static OnboardingWorkflowDto from(OnboardingWorkflow w) {
        return new OnboardingWorkflowDto(
                w.getId(),
                w.getEmployee().getId(),
                w.getEmployee().getEmployeeCode(),
                w.getEmployee().getFullName(),
                w.getEmployee().getDepartment() != null ? w.getEmployee().getDepartment().getName() : null,
                w.getEmployee().getDesignation(),
                w.getStatus(),
                w.getTargetJoiningDate(),
                w.getProgressPercent(),
                w.getStartedAt(),
                w.getCompletedAt(),
                w.getVersion(),
                w.getCreatedAt()
        );
    }
}
