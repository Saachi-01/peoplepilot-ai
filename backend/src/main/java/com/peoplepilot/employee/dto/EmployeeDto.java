package com.peoplepilot.employee.dto;

import com.peoplepilot.employee.EmployeeLifecycleStatus;
import com.peoplepilot.employee.EmploymentType;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public record EmployeeDto(
        UUID id,
        String employeeCode,
        String fullName,
        String email,
        String phone,
        UUID departmentId,
        String departmentName,
        String designation,
        UUID reportingManagerId,
        String reportingManagerName,
        LocalDate joiningDate,
        EmploymentType employmentType,
        String location,
        EmployeeLifecycleStatus lifecycleStatus,
        Long version,
        Instant createdAt,
        Instant updatedAt
) {
}
