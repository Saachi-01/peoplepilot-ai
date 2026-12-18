package com.peoplepilot.dashboard.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record DashboardSummaryDto(
        long totalEmployees,
        long totalDepartments,
        long activeOnboarding,
        long activeOffboarding,
        long pendingApprovals,
        long overdueTasks,
        long agentExecutionsToday,
        List<DepartmentHeadcountItem> headcountByDepartment,
        List<StatusBreakdownItem> lifecycleBreakdown,
        List<RecentEmployeeActivityItem> recentEmployees
) {
    public record DepartmentHeadcountItem(String department, long count) {
    }

    public record StatusBreakdownItem(String status, long count) {
    }

    public record RecentEmployeeActivityItem(
            UUID id,
            String employeeCode,
            String fullName,
            String designation,
            String departmentName,
            String lifecycleStatus,
            Instant updatedAt
    ) {
    }
}
