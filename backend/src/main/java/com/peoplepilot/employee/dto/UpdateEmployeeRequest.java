package com.peoplepilot.employee.dto;

import com.peoplepilot.employee.EmployeeLifecycleStatus;
import com.peoplepilot.employee.EmploymentType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

public record UpdateEmployeeRequest(
        @NotBlank(message = "Full name is required")
        @Size(min = 2, max = 150)
        String fullName,

        @NotBlank(message = "Email is required")
        @Email(message = "Valid email is required")
        String email,

        @Size(max = 40)
        String phone,

        UUID departmentId,

        @NotBlank(message = "Designation is required")
        @Size(min = 2, max = 120)
        String designation,

        UUID reportingManagerId,

        @NotNull(message = "Joining date is required")
        LocalDate joiningDate,

        @NotNull(message = "Employment type is required")
        EmploymentType employmentType,

        @Size(max = 120)
        String location,

        EmployeeLifecycleStatus lifecycleStatus,

        @NotNull(message = "Version is required for optimistic locking")
        Long version
) {
}
