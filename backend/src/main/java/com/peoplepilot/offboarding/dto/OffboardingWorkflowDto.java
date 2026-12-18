package com.peoplepilot.offboarding.dto;

import com.peoplepilot.offboarding.OffboardingStatus;
import com.peoplepilot.offboarding.OffboardingWorkflow;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record OffboardingWorkflowDto(
        UUID id,
        UUID employeeId,
        String employeeCode,
        String employeeName,
        String departmentName,
        String designation,
        OffboardingStatus status,
        String exitType,
        String exitReason,
        LocalDate resignationDate,
        LocalDate lastWorkingDay,
        int progressPercent,
        boolean managerCleared,
        boolean assetReturned,
        boolean itCleared,
        boolean hrCleared,
        Instant startedAt,
        Instant completedAt,
        Long version,
        Instant createdAt
) {
    public static OffboardingWorkflowDto from(OffboardingWorkflow w) {
        return new OffboardingWorkflowDto(
                w.getId(),
                w.getEmployee().getId(),
                w.getEmployee().getEmployeeCode(),
                w.getEmployee().getFullName(),
                w.getEmployee().getDepartment() != null ? w.getEmployee().getDepartment().getName() : null,
                w.getEmployee().getDesignation(),
                w.getStatus(),
                w.getExitType(),
                w.getExitReason(),
                w.getResignationDate(),
                w.getLastWorkingDay(),
                w.getProgressPercent(),
                w.isManagerCleared(),
                w.isAssetReturned(),
                w.isItCleared(),
                w.isHrCleared(),
                w.getStartedAt(),
                w.getCompletedAt(),
                w.getVersion(),
                w.getCreatedAt()
        );
    }
}
