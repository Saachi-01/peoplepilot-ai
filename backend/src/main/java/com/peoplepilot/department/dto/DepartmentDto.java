package com.peoplepilot.department.dto;

import java.time.Instant;
import java.util.UUID;

public record DepartmentDto(
        UUID id,
        String name,
        String code,
        String description,
        UUID headUserId,
        String headUserName,
        long employeeCount,
        Instant createdAt
) {
}
