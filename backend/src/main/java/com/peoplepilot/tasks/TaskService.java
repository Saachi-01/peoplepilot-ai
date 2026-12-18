package com.peoplepilot.tasks;

import com.peoplepilot.audit.AuditService;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.exception.ConflictException;
import com.peoplepilot.common.exception.ForbiddenException;
import com.peoplepilot.common.exception.ResourceNotFoundException;
import com.peoplepilot.common.util.TenantContext;
import com.peoplepilot.employee.Employee;
import com.peoplepilot.employee.EmployeeRepository;
import com.peoplepilot.offboarding.OffboardingWorkflowRepository;
import com.peoplepilot.onboarding.OnboardingWorkflowRepository;
import com.peoplepilot.tasks.dto.CompleteTaskRequest;
import com.peoplepilot.tasks.dto.CreateTaskRequest;
import com.peoplepilot.tasks.dto.TaskDto;
import com.peoplepilot.tasks.dto.UpdateTaskRequest;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

@Service
public class TaskService {

    private static final Set<String> HR_ROLES = Set.of("ROLE_SUPER_ADMIN", "ROLE_HR_ADMIN", "ROLE_HR_MANAGER");

    private final WorkflowTaskRepository taskRepository;
    private final TaskAssignmentRepository assignmentRepository;
    private final EmployeeRepository employeeRepository;
    private final OnboardingWorkflowRepository onboardingRepository;
    private final OffboardingWorkflowRepository offboardingRepository;
    private final AuditService auditService;

    public TaskService(
            WorkflowTaskRepository taskRepository,
            TaskAssignmentRepository assignmentRepository,
            EmployeeRepository employeeRepository,
            OnboardingWorkflowRepository onboardingRepository,
            OffboardingWorkflowRepository offboardingRepository,
            AuditService auditService
    ) {
        this.taskRepository = taskRepository;
        this.assignmentRepository = assignmentRepository;
        this.employeeRepository = employeeRepository;
        this.onboardingRepository = onboardingRepository;
        this.offboardingRepository = offboardingRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<TaskDto> listTasks(
            CustomUserDetails caller,
            WorkflowType workflowType,
            UUID workflowId,
            TaskStatus status
    ) {
        UUID orgId = TenantContext.requireOrganizationId();
        return taskRepository.findFiltered(orgId, workflowType, workflowId, status).stream()
                .filter(t -> canViewTask(caller, orgId, t))
                .map(TaskDto::from)
                .toList();
    }

    @Transactional
    public TaskDto createTask(CustomUserDetails caller, CreateTaskRequest request) {
        UUID orgId = TenantContext.requireOrganizationId();
        Employee employee = null;
        if (request.employeeId() != null) {
            employee = employeeRepository.findByIdAndOrganizationId(request.employeeId(), orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Employee not found in organization"));
        }

        if (!hasAnyRole(caller, HR_ROLES)) {
            if (hasRole(caller, "ROLE_IT_ADMIN") && request.category() != TaskCategory.IT) {
                throw new ForbiddenException("IT Admin may only create IT category tasks");
            }
            if (hasRole(caller, "ROLE_MANAGER") && !hasRole(caller, "ROLE_IT_ADMIN") && employee != null) {
                boolean isDirectReport = employee.getReportingManager() != null
                        && employee.getReportingManager().getUser() != null
                        && employee.getReportingManager().getUser().getId().equals(caller.getUserId());
                if (!isDirectReport) {
                    throw new ForbiddenException("Managers may only create tasks for direct reports");
                }
            }
        }

        WorkflowTask saved = createWorkflowTask(
                orgId,
                request.workflowType(),
                request.workflowId(),
                employee,
                request.title().trim(),
                request.description() != null ? request.description().trim() : null,
                request.category(),
                request.mandatory(),
                request.dueDate(),
                request.assigneeUserId(),
                request.assigneeRole(),
                caller.getUserId()
        );
        recalculateWorkflowProgress(orgId, saved.getWorkflowType(), saved.getWorkflowId());
        return TaskDto.from(saved);
    }

    @Transactional
    public WorkflowTask createWorkflowTask(
            UUID orgId,
            WorkflowType workflowType,
            UUID workflowId,
            Employee employee,
            String title,
            String description,
            TaskCategory category,
            boolean mandatory,
            LocalDate dueDate,
            UUID assigneeUserId,
            String assigneeRole,
            UUID assignedBy
    ) {
        WorkflowTask task = new WorkflowTask();
        task.setOrganizationId(orgId);
        task.setWorkflowType(workflowType);
        task.setWorkflowId(workflowId);
        task.setEmployee(employee);
        task.setTitle(title);
        task.setDescription(description);
        task.setCategory(category);
        task.setMandatory(mandatory);
        task.setStatus(TaskStatus.PENDING);
        task.setDueDate(dueDate);
        task = taskRepository.saveAndFlush(task);

        if (assigneeUserId != null || (assigneeRole != null && !assigneeRole.isBlank())) {
            TaskAssignment assignment = new TaskAssignment();
            assignment.setOrganizationId(orgId);
            assignment.setTask(task);
            assignment.setAssigneeUserId(assigneeUserId);
            assignment.setAssigneeRole(assigneeRole);
            assignment.setAssignedBy(assignedBy);
            assignmentRepository.save(assignment);
        }

        return task;
    }

    @Transactional
    public TaskDto updateTask(CustomUserDetails caller, UUID taskId, UpdateTaskRequest request) {
        UUID orgId = TenantContext.requireOrganizationId();
        WorkflowTask task = taskRepository.findByIdAndOrganizationId(taskId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));

        if (!Objects.equals(task.getVersion(), request.version())) {
            throw new ObjectOptimisticLockingFailureException(WorkflowTask.class, taskId);
        }
        enforceTaskMutationAccess(caller, orgId, task);

        task.setTitle(request.title().trim());
        task.setDescription(request.description() != null ? request.description().trim() : null);
        task.setCategory(request.category());
        task.setMandatory(request.mandatory());
        task.setDueDate(request.dueDate());
        task.setStatus(request.status());
        if (request.status() == TaskStatus.COMPLETED) {
            task.setCompletedAt(Instant.now());
            task.setCompletedBy(caller.getUserId());
        } else {
            task.setCompletedAt(null);
            task.setCompletedBy(null);
        }

        task = taskRepository.saveAndFlush(task);
        recalculateWorkflowProgress(orgId, task.getWorkflowType(), task.getWorkflowId());
        return TaskDto.from(task);
    }

    @Transactional
    public TaskDto completeTask(CustomUserDetails caller, UUID taskId, CompleteTaskRequest request) {
        UUID orgId = TenantContext.requireOrganizationId();
        WorkflowTask task = taskRepository.findByIdAndOrganizationId(taskId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));

        if (!Objects.equals(task.getVersion(), request.version())) {
            throw new ObjectOptimisticLockingFailureException(WorkflowTask.class, taskId);
        }
        enforceTaskMutationAccess(caller, orgId, task);

        if (task.getStatus() == TaskStatus.CANCELLED) {
            throw new ConflictException("Cancelled tasks cannot be completed");
        }

        task.setStatus(TaskStatus.COMPLETED);
        task.setCompletedAt(Instant.now());
        task.setCompletedBy(caller.getUserId());
        task = taskRepository.saveAndFlush(task);

        recalculateWorkflowProgress(orgId, task.getWorkflowType(), task.getWorkflowId());

        auditService.record(
                orgId,
                caller.getUserId(),
                "TASK_COMPLETED",
                "WORKFLOW_TASK",
                task.getId(),
                Map.of("title", task.getTitle(), "workflowType", task.getWorkflowType().name())
        );

        return TaskDto.from(task);
    }

    public void recalculateWorkflowProgress(UUID orgId, WorkflowType workflowType, UUID workflowId) {
        if (workflowId == null || workflowType == WorkflowType.GENERAL) {
            return;
        }
        List<WorkflowTask> tasks = taskRepository
                .findByOrganizationIdAndWorkflowTypeAndWorkflowIdOrderByCreatedAtAsc(orgId, workflowType, workflowId);
        if (tasks.isEmpty()) {
            return;
        }
        long completed = tasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
        int percent = (int) Math.round((completed * 100.0) / tasks.size());

        if (workflowType == WorkflowType.ONBOARDING) {
            onboardingRepository.findByIdAndOrganizationId(workflowId, orgId).ifPresent(wf -> {
                wf.setProgressPercent(percent);
                onboardingRepository.save(wf);
            });
        } else if (workflowType == WorkflowType.OFFBOARDING) {
            offboardingRepository.findByIdAndOrganizationId(workflowId, orgId).ifPresent(wf -> {
                wf.setProgressPercent(percent);
                offboardingRepository.save(wf);
            });
        }
    }

    private boolean canViewTask(CustomUserDetails caller, UUID orgId, WorkflowTask task) {
        if (hasAnyRole(caller, HR_ROLES)) {
            return true;
        }
        if (assignmentRepository.existsByOrganizationIdAndTaskIdAndAssigneeUserId(orgId, task.getId(), caller.getUserId())) {
            return true;
        }
        if (hasRole(caller, "ROLE_IT_ADMIN") && task.getCategory() == TaskCategory.IT) {
            return true;
        }
        Employee emp = task.getEmployee();
        if (emp == null) {
            return false;
        }
        boolean isSelf = emp.getUser() != null && emp.getUser().getId().equals(caller.getUserId());
        if (hasRole(caller, "ROLE_MANAGER")) {
            boolean isDirectReport = emp.getReportingManager() != null
                    && emp.getReportingManager().getUser() != null
                    && emp.getReportingManager().getUser().getId().equals(caller.getUserId());
            return isSelf || isDirectReport;
        }
        return isSelf;
    }

    private void enforceTaskMutationAccess(CustomUserDetails caller, UUID orgId, WorkflowTask task) {
        if (hasAnyRole(caller, HR_ROLES)) {
            return;
        }
        if (assignmentRepository.existsByOrganizationIdAndTaskIdAndAssigneeUserId(orgId, task.getId(), caller.getUserId())) {
            return;
        }
        if (hasRole(caller, "ROLE_IT_ADMIN") && task.getCategory() == TaskCategory.IT) {
            return;
        }
        if (hasRole(caller, "ROLE_MANAGER") && task.getEmployee() != null) {
            Employee emp = task.getEmployee();
            boolean isDirectReport = emp.getReportingManager() != null
                    && emp.getReportingManager().getUser() != null
                    && emp.getReportingManager().getUser().getId().equals(caller.getUserId());
            if (isDirectReport && (task.getCategory() == TaskCategory.MANAGER || task.getCategory() == TaskCategory.HR)) {
                return;
            }
        }
        throw new ForbiddenException("You are not authorized to modify or complete this task");
    }

    private boolean hasRole(CustomUserDetails caller, String role) {
        return caller.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals(role));
    }

    private boolean hasAnyRole(CustomUserDetails caller, Set<String> roles) {
        return caller.getAuthorities().stream().anyMatch(a -> roles.contains(a.getAuthority()));
    }
}
