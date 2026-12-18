package com.peoplepilot.employee.dto;

import com.peoplepilot.employee.EmploymentType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

public record CreateEmployeeRequest(
        @NotBlank(message = "Employee ID code is required")
        @Pattern(regexp = "^[A-Za-z0-9_-]+$", message = "Employee code may only contain letters, numbers, hyphens, and underscores")
        @Size(min = 2, max = 50)
        String employeeCode,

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
        String location
) {
}
