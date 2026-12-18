package com.peoplepilot.dashboard;

import com.peoplepilot.ai.dto.AgentExecutionDto;
import com.peoplepilot.ai.orchestrator.AgentExecutionRepository;
import com.peoplepilot.ai.orchestrator.AgentExecutionStatus;
import com.peoplepilot.ai.orchestrator.AiOrchestratorService;
import com.peoplepilot.approvals.ApprovalRepository;
import com.peoplepilot.approvals.ApprovalStatus;
import com.peoplepilot.audit.AuditLogRepository;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.util.TenantContext;
import com.peoplepilot.dashboard.dto.DashboardSummaryDto;
import com.peoplepilot.dashboard.dto.DashboardSummaryDto.DepartmentHeadcountItem;
import com.peoplepilot.dashboard.dto.DashboardSummaryDto.RecentEmployeeActivityItem;
import com.peoplepilot.dashboard.dto.DashboardSummaryDto.StatusBreakdownItem;
import com.peoplepilot.department.DepartmentRepository;
import com.peoplepilot.employee.Employee;
import com.peoplepilot.employee.EmployeeLifecycleStatus;
import com.peoplepilot.employee.EmployeeRepository;
import com.peoplepilot.offboarding.OffboardingService;
import com.peoplepilot.offboarding.dto.OffboardingWorkflowDto;
import com.peoplepilot.onboarding.OnboardingService;
import com.peoplepilot.onboarding.OnboardingStatus;
import com.peoplepilot.onboarding.dto.OnboardingWorkflowDto;
import com.peoplepilot.tasks.TaskService;
import com.peoplepilot.tasks.TaskStatus;
import com.peoplepilot.tasks.WorkflowTaskRepository;
import com.peoplepilot.tasks.dto.TaskDto;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.TextStyle;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class DashboardService {

    private static final Set<String> ORG_WIDE_DASHBOARD_ROLES = Set.of(
            "ROLE_SUPER_ADMIN",
            "ROLE_HR_ADMIN",
            "ROLE_HR_MANAGER",
            "ROLE_IT_ADMIN"
    );

    private final EmployeeRepository employeeRepository;
    private final DepartmentRepository departmentRepository;
    private final ApprovalRepository approvalRepository;
    private final WorkflowTaskRepository taskRepository;
    private final AgentExecutionRepository agentExecutionRepository;
    private final OnboardingService onboardingService;
    private final OffboardingService offboardingService;
    private final AiOrchestratorService aiOrchestratorService;
    private final TaskService taskService;
    private final AuditLogRepository auditLogRepository;

    public DashboardService(
            EmployeeRepository employeeRepository,
            DepartmentRepository departmentRepository,
            ApprovalRepository approvalRepository,
            WorkflowTaskRepository taskRepository,
            AgentExecutionRepository agentExecutionRepository,
            OnboardingService onboardingService,
            OffboardingService offboardingService,
            AiOrchestratorService aiOrchestratorService,
            TaskService taskService,
            AuditLogRepository auditLogRepository
    ) {
        this.employeeRepository = employeeRepository;
        this.departmentRepository = departmentRepository;
        this.approvalRepository = approvalRepository;
        this.taskRepository = taskRepository;
        this.agentExecutionRepository = agentExecutionRepository;
        this.onboardingService = onboardingService;
        this.offboardingService = offboardingService;
        this.aiOrchestratorService = aiOrchestratorService;
        this.taskService = taskService;
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(readOnly = true)
    public DashboardSummaryDto getSummary(CustomUserDetails caller) {
        UUID orgId = TenantContext.requireOrganizationId();
        boolean orgWide = caller.getAuthorities().stream()
                .anyMatch(a -> ORG_WIDE_DASHBOARD_ROLES.contains(a.getAuthority()));

        long totalDepartments = departmentRepository.countByOrganizationId(orgId);
        if (!orgWide) {
            UUID managerUserId = caller.getUserId();
            long teamTotal = employeeRepository.countDirectReports(orgId, managerUserId);
            long teamOnboarding =
                    employeeRepository.countDirectReportsByStatus(orgId, managerUserId, EmployeeLifecycleStatus.PRE_ONBOARDING)
                            + employeeRepository.countDirectReportsByStatus(orgId, managerUserId, EmployeeLifecycleStatus.ONBOARDING);
            long teamOffboarding =
                    employeeRepository.countDirectReportsByStatus(orgId, managerUserId, EmployeeLifecycleStatus.OFFBOARDING);

            return new DashboardSummaryDto(
                    teamTotal,
                    totalDepartments,
                    teamOnboarding,
                    teamOffboarding,
                    0L,
                    0L,
                    0L,
                    mapDepartmentCounts(employeeRepository.countDirectReportsByDepartment(orgId, managerUserId)),
                    mapStatusCounts(employeeRepository.countDirectReportsByLifecycleStatus(orgId, managerUserId)),
                    mapRecentEmployees(employeeRepository.findDirectReportsTop(orgId, managerUserId, PageRequest.of(0, 5)))
            );
        }

        long totalEmployees = employeeRepository.countByOrganizationId(orgId);
        long activeOnboarding =
                employeeRepository.countByOrganizationIdAndLifecycleStatus(orgId, EmployeeLifecycleStatus.PRE_ONBOARDING)
                        + employeeRepository.countByOrganizationIdAndLifecycleStatus(orgId, EmployeeLifecycleStatus.ONBOARDING);
        long activeOffboarding =
                employeeRepository.countByOrganizationIdAndLifecycleStatus(orgId, EmployeeLifecycleStatus.OFFBOARDING);
        long pendingApprovals = approvalRepository.countByOrganizationIdAndStatus(orgId, ApprovalStatus.PENDING);
        long overdueTasks = taskRepository.countByOrganizationIdAndStatusNotInAndDueDateBefore(
                orgId, List.of(TaskStatus.COMPLETED, TaskStatus.CANCELLED), LocalDate.now()
        );
        long agentExecutionsToday = agentExecutionRepository.countByOrganizationIdAndStartedAtAfter(
                orgId, Instant.now().truncatedTo(ChronoUnit.DAYS)
        );

        return new DashboardSummaryDto(
                totalEmployees,
                totalDepartments,
                activeOnboarding,
                activeOffboarding,
                pendingApprovals,
                overdueTasks,
                agentExecutionsToday,
                mapDepartmentCounts(employeeRepository.countByDepartment(orgId)),
                mapStatusCounts(employeeRepository.countByLifecycleStatus(orgId)),
                mapRecentEmployees(employeeRepository.findTop5ByOrganizationIdOrderByCreatedAtDesc(orgId))
        );
    }

    private List<DepartmentHeadcountItem> mapDepartmentCounts(List<Object[]> rows) {
        return rows.stream()
                .map(row -> new DepartmentHeadcountItem((String) row[0], ((Number) row[1]).longValue()))
                .toList();
    }

    private List<StatusBreakdownItem> mapStatusCounts(List<Object[]> rows) {
        return rows.stream()
                .map(row -> new StatusBreakdownItem(String.valueOf(row[0]), ((Number) row[1]).longValue()))
                .toList();
    }

    private List<RecentEmployeeActivityItem> mapRecentEmployees(List<Employee> employees) {
        return employees.stream()
                .map(e -> new RecentEmployeeActivityItem(
                        e.getId(),
                        e.getEmployeeCode(),
                        e.getFullName(),
                        e.getDesignation(),
                        e.getDepartment() != null ? e.getDepartment().getName() : "Unassigned",
                        e.getLifecycleStatus().name(),
                        e.getUpdatedAt()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getOnboardingAnalytics(CustomUserDetails caller) {
        List<OnboardingWorkflowDto> items = onboardingService.list(caller);
        double avgProgress = items.stream().mapToInt(OnboardingWorkflowDto::progressPercent).average().orElse(0.0);
        List<StatusBreakdownItem> byStatus = items.stream()
                .collect(Collectors.groupingBy(w -> w.status().name(), Collectors.counting()))
                .entrySet().stream()
                .map(e -> new StatusBreakdownItem(e.getKey(), e.getValue()))
                .toList();
        return Map.of(
                "total", items.size(),
                "averageProgressPercent", Math.round(avgProgress),
                "byStatus", byStatus,
                "workflows", items
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getOffboardingAnalytics(CustomUserDetails caller) {
        List<OffboardingWorkflowDto> items = offboardingService.list(caller);
        List<StatusBreakdownItem> byStatus = items.stream()
                .collect(Collectors.groupingBy(w -> w.status().name(), Collectors.counting()))
                .entrySet().stream()
                .map(e -> new StatusBreakdownItem(e.getKey(), e.getValue()))
                .toList();
        return Map.of(
                "total", items.size(),
                "managerClearedCount", items.stream().filter(OffboardingWorkflowDto::managerCleared).count(),
                "assetReturnedCount", items.stream().filter(OffboardingWorkflowDto::assetReturned).count(),
                "itClearedCount", items.stream().filter(OffboardingWorkflowDto::itCleared).count(),
                "hrClearedCount", items.stream().filter(OffboardingWorkflowDto::hrCleared).count(),
                "byStatus", byStatus,
                "workflows", items
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getAgentActivityAnalytics(CustomUserDetails caller) {
        List<AgentExecutionDto> executions = aiOrchestratorService.listExecutions(caller);
        List<StatusBreakdownItem> byStatus = executions.stream()
                .collect(Collectors.groupingBy(e -> e.status().name(), Collectors.counting()))
                .entrySet().stream()
                .map(e -> new StatusBreakdownItem(e.getKey(), e.getValue()))
                .toList();
        return Map.of(
                "totalExecutions", executions.size(),
                "byStatus", byStatus,
                "agents", aiOrchestratorService.listAgents(),
                "recentExecutions", executions.stream().limit(10).toList()
        );
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getInsights(CustomUserDetails caller) {
        UUID orgId = TenantContext.requireOrganizationId();
        List<OnboardingWorkflowDto> onboardings = onboardingService.list(caller);
        long completedOnboarding = onboardings.stream()
                .filter(w -> w.status() == OnboardingStatus.COMPLETED)
                .count();
        long avgOnboardingPercent = Math.round(
                onboardings.stream().mapToInt(OnboardingWorkflowDto::progressPercent).average().orElse(0.0)
        );

        List<TaskDto> tasks = taskService.listTasks(caller, null, null, null);
        LocalDate today = LocalDate.now();
        long completedTasks = tasks.stream().filter(t -> t.status() == TaskStatus.COMPLETED).count();
        long overdueTasks = tasks.stream()
                .filter(t -> t.status() != TaskStatus.COMPLETED && t.status() != TaskStatus.CANCELLED
                        && t.dueDate() != null && t.dueDate().isBefore(today))
                .count();
        long openTasks = tasks.stream()
                .filter(t -> t.status() == TaskStatus.PENDING || t.status() == TaskStatus.IN_PROGRESS)
                .count();

        List<AgentExecutionDto> executions = aiOrchestratorService.listExecutions(caller);
        long completedExec = executions.stream().filter(e -> e.status() == AgentExecutionStatus.COMPLETED).count();
        long agentSuccessRate = executions.isEmpty() ? 0 : Math.round((completedExec * 100.0) / executions.size());

        // 6-month hiring trend derived from tenant employees' joining dates
        List<Employee> orgEmployees = caller.getAuthorities().stream().anyMatch(a -> ORG_WIDE_DASHBOARD_ROLES.contains(a.getAuthority()))
                ? employeeRepository.searchEmployees(orgId, null, null, null, PageRequest.of(0, 500)).getContent()
                : employeeRepository.findDirectReportsTop(orgId, caller.getUserId(), PageRequest.of(0, 200));

        YearMonth currentYm = YearMonth.now();
        Map<YearMonth, Long> hiringBuckets = new LinkedHashMap<>();
        for (int i = 5; i >= 0; i--) {
            hiringBuckets.put(currentYm.minusMonths(i), 0L);
        }
        for (Employee emp : orgEmployees) {
            if (emp.getJoiningDate() != null) {
                YearMonth ym = YearMonth.from(emp.getJoiningDate());
                if (hiringBuckets.containsKey(ym)) {
                    hiringBuckets.put(ym, hiringBuckets.get(ym) + 1L);
                }
            }
        }
        List<Map<String, Object>> monthlyHiringTrends = new ArrayList<>();
        for (Map.Entry<YearMonth, Long> entry : hiringBuckets.entrySet()) {
            monthlyHiringTrends.add(Map.of(
                    "month", entry.getKey().getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH),
                    "hires", entry.getValue()
            ));
        }

        List<Map<String, Object>> recentActivities = auditLogRepository
                .findByOrganizationIdOrderByCreatedAtDesc(orgId, PageRequest.of(0, 8))
                .getContent()
                .stream()
                .map(log -> Map.<String, Object>of(
                        "id", log.getId(),
                        "actorType", log.getActorType(),
                        "action", log.getAction(),
                        "entityType", log.getEntityType(),
                        "detailsJson", log.getDetailsJson() != null ? log.getDetailsJson() : "{}",
                        "createdAt", log.getCreatedAt()
                ))
                .toList();

        return Map.of(
                "completedOnboardingCount", completedOnboarding,
                "averageOnboardingProgress", avgOnboardingPercent,
                "agentSuccessRatePercent", agentSuccessRate,
                "taskStats", List.of(
                        Map.of("label", "Completed", "count", completedTasks),
                        Map.of("label", "Open", "count", openTasks),
                        Map.of("label", "Overdue", "count", overdueTasks)
                ),
                "monthlyHiringTrends", monthlyHiringTrends,
                "recentActivities", recentActivities
        );
    }
}
