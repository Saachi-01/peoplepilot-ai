package com.peoplepilot.onboarding;

import com.peoplepilot.audit.AuditService;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.exception.ConflictException;
import com.peoplepilot.common.exception.ForbiddenException;
import com.peoplepilot.common.exception.ResourceNotFoundException;
import com.peoplepilot.common.util.TenantContext;
import com.peoplepilot.employee.Employee;
import com.peoplepilot.employee.EmployeeLifecycleStatus;
import com.peoplepilot.employee.EmployeeRepository;
import com.peoplepilot.integrations.ItProvisioningAdapter;
import com.peoplepilot.onboarding.dto.*;
import com.peoplepilot.tasks.*;
import com.peoplepilot.tasks.dto.TaskDto;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class OnboardingService {

    private static final Set<String> ORG_WIDE_ROLES = Set.of("ROLE_SUPER_ADMIN", "ROLE_HR_ADMIN", "ROLE_HR_MANAGER", "ROLE_IT_ADMIN");
    private static final List<OnboardingStatus> TERMINAL_STATUSES = List.of(
            OnboardingStatus.COMPLETED, OnboardingStatus.CANCELLED
    );

    private static final Map<OnboardingStatus, Set<OnboardingStatus>> ALLOWED_TRANSITIONS = Map.of(
            OnboardingStatus.DRAFT, Set.of(OnboardingStatus.INITIATED, OnboardingStatus.IN_PROGRESS, OnboardingStatus.CANCELLED),
            OnboardingStatus.INITIATED, Set.of(OnboardingStatus.IN_PROGRESS, OnboardingStatus.AWAITING_DOCUMENTS, OnboardingStatus.AWAITING_IT_SETUP, OnboardingStatus.CANCELLED, OnboardingStatus.FAILED),
            OnboardingStatus.IN_PROGRESS, Set.of(OnboardingStatus.AWAITING_DOCUMENTS, OnboardingStatus.AWAITING_APPROVAL, OnboardingStatus.AWAITING_IT_SETUP, OnboardingStatus.READY_FOR_JOINING, OnboardingStatus.COMPLETED, OnboardingStatus.CANCELLED, OnboardingStatus.FAILED),
            OnboardingStatus.AWAITING_DOCUMENTS, Set.of(OnboardingStatus.IN_PROGRESS, OnboardingStatus.AWAITING_IT_SETUP, OnboardingStatus.AWAITING_APPROVAL, OnboardingStatus.READY_FOR_JOINING, OnboardingStatus.CANCELLED, OnboardingStatus.FAILED),
            OnboardingStatus.AWAITING_APPROVAL, Set.of(OnboardingStatus.IN_PROGRESS, OnboardingStatus.READY_FOR_JOINING, OnboardingStatus.CANCELLED, OnboardingStatus.FAILED),
            OnboardingStatus.AWAITING_IT_SETUP, Set.of(OnboardingStatus.IN_PROGRESS, OnboardingStatus.AWAITING_DOCUMENTS, OnboardingStatus.READY_FOR_JOINING, OnboardingStatus.CANCELLED, OnboardingStatus.FAILED),
            OnboardingStatus.READY_FOR_JOINING, Set.of(OnboardingStatus.COMPLETED, OnboardingStatus.IN_PROGRESS, OnboardingStatus.CANCELLED),
            OnboardingStatus.FAILED, Set.of(OnboardingStatus.IN_PROGRESS, OnboardingStatus.CANCELLED),
            OnboardingStatus.COMPLETED, Set.of(),
            OnboardingStatus.CANCELLED, Set.of()
    );

    private final OnboardingWorkflowRepository onboardingRepository;
    private final EmployeeRepository employeeRepository;
    private final WorkflowTaskRepository taskRepository;
    private final TaskService taskService;
    private final ItProvisioningAdapter itProvisioningAdapter;
    private final AuditService auditService;

    public OnboardingService(
            OnboardingWorkflowRepository onboardingRepository,
            EmployeeRepository employeeRepository,
            WorkflowTaskRepository taskRepository,
            TaskService taskService,
            ItProvisioningAdapter itProvisioningAdapter,
            AuditService auditService
    ) {
        this.onboardingRepository = onboardingRepository;
        this.employeeRepository = employeeRepository;
        this.taskRepository = taskRepository;
        this.taskService = taskService;
        this.itProvisioningAdapter = itProvisioningAdapter;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<OnboardingWorkflowDto> list(CustomUserDetails caller) {
        UUID orgId = TenantContext.requireOrganizationId();
        List<OnboardingWorkflow> items;
        if (hasAnyRole(caller, ORG_WIDE_ROLES)) {
            items = onboardingRepository.findAllByOrganizationId(orgId);
        } else if (hasRole(caller, "ROLE_MANAGER")) {
            items = onboardingRepository.findByManagerTeam(orgId, caller.getUserId());
        } else {
            items = onboardingRepository.findBySelfUser(orgId, caller.getUserId());
        }
        return items.stream().map(OnboardingWorkflowDto::from).toList();
    }

    @Transactional(readOnly = true)
    public OnboardingWorkflowDto getById(CustomUserDetails caller, UUID id) {
        OnboardingWorkflow wf = loadAuthorizedWorkflow(caller, id);
        return OnboardingWorkflowDto.from(wf);
    }

    @Transactional(readOnly = true)
    public List<TaskDto> getTasks(CustomUserDetails caller, UUID id) {
        OnboardingWorkflow wf = loadAuthorizedWorkflow(caller, id);
        return taskRepository.findByOrganizationIdAndWorkflowTypeAndWorkflowIdOrderByCreatedAtAsc(
                wf.getOrganizationId(), WorkflowType.ONBOARDING, wf.getId()
        ).stream().map(TaskDto::from).toList();
    }

    @Transactional(readOnly = true)
    public OnboardingProgressDto getProgress(CustomUserDetails caller, UUID id) {
        OnboardingWorkflow wf = loadAuthorizedWorkflow(caller, id);
        List<WorkflowTask> tasks = taskRepository.findByOrganizationIdAndWorkflowTypeAndWorkflowIdOrderByCreatedAtAsc(
                wf.getOrganizationId(), WorkflowType.ONBOARDING, wf.getId()
        );
        long completed = tasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
        long mandatoryPending = tasks.stream()
                .filter(t -> t.isMandatory() && t.getStatus() != TaskStatus.COMPLETED && t.getStatus() != TaskStatus.CANCELLED)
                .count();
        return new OnboardingProgressDto(wf.getId(), wf.getStatus(), wf.getProgressPercent(), tasks.size(), completed, mandatoryPending);
    }

    @Transactional
    public OnboardingWorkflowDto create(CustomUserDetails caller, CreateOnboardingRequest request) {
        UUID orgId = TenantContext.requireOrganizationId();
        Employee employee = employeeRepository.findByIdAndOrganizationId(request.employeeId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found in organization"));

        if (onboardingRepository.existsByOrganizationIdAndEmployeeIdAndStatusNotIn(orgId, employee.getId(), TERMINAL_STATUSES)) {
            throw new ConflictException("An active onboarding workflow already exists for this employee");
        }

        OnboardingWorkflow wf = new OnboardingWorkflow();
        wf.setOrganizationId(orgId);
        wf.setEmployee(employee);
        wf.setStatus(OnboardingStatus.DRAFT);
        wf.setInitiatedBy(caller.getUserId());
        wf.setTargetJoiningDate(request.targetJoiningDate() != null ? request.targetJoiningDate() : employee.getJoiningDate());
        wf.setMandatoryTaskConfigJson(request.mandatoryTaskConfigJson());
        wf = onboardingRepository.saveAndFlush(wf);

        auditService.record(
                orgId,
                caller.getUserId(),
                "ONBOARDING_CREATED",
                "ONBOARDING_WORKFLOW",
                wf.getId(),
                Map.of("employeeCode", employee.getEmployeeCode())
        );
        return OnboardingWorkflowDto.from(wf);
    }

    @Transactional
    public OnboardingWorkflowDto start(CustomUserDetails caller, UUID id, Long expectedVersion) {
        UUID orgId = TenantContext.requireOrganizationId();
        OnboardingWorkflow wf = onboardingRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Onboarding workflow not found"));

        if (expectedVersion != null && !Objects.equals(wf.getVersion(), expectedVersion)) {
            throw new ObjectOptimisticLockingFailureException(OnboardingWorkflow.class, id);
        }

        if (wf.getStatus() != OnboardingStatus.DRAFT && wf.getStatus() != OnboardingStatus.FAILED) {
            throw new ConflictException("Onboarding workflow cannot be started from status " + wf.getStatus());
        }

        wf.setStatus(OnboardingStatus.IN_PROGRESS);
        if (wf.getStartedAt() == null) {
            wf.setStartedAt(Instant.now());
        }
        Employee emp = wf.getEmployee();
        emp.setLifecycleStatus(EmployeeLifecycleStatus.ONBOARDING);
        employeeRepository.save(emp);

        List<WorkflowTask> existingTasks = taskRepository.findByOrganizationIdAndWorkflowTypeAndWorkflowIdOrderByCreatedAtAsc(
                orgId, WorkflowType.ONBOARDING, wf.getId()
        );
        if (existingTasks.isEmpty()) {
            UUID empUserId = emp.getUser() != null ? emp.getUser().getId() : null;
            UUID mgrUserId = (emp.getReportingManager() != null && emp.getReportingManager().getUser() != null)
                    ? emp.getReportingManager().getUser().getId() : null;

            taskService.createWorkflowTask(orgId, WorkflowType.ONBOARDING, wf.getId(), emp,
                    "Collect & verify identity and tax documents",
                    "Upload Government ID, Tax Form, and signed Offer Letter.",
                    TaskCategory.DOCUMENT, true, wf.getTargetJoiningDate().minusDays(2), empUserId, "EMPLOYEE", caller.getUserId());
            taskService.createWorkflowTask(orgId, WorkflowType.ONBOARDING, wf.getId(), emp,
                    "Provision laptop and corporate email account",
                    "Allocate workstation and provision corporate SSO/email.",
                    TaskCategory.IT, true, wf.getTargetJoiningDate().minusDays(1), null, "IT_ADMIN", caller.getUserId());
            taskService.createWorkflowTask(orgId, WorkflowType.ONBOARDING, wf.getId(), emp,
                    "Schedule Day-1 HR orientation session",
                    "Confirm orientation calendar invite and welcome kit.",
                    TaskCategory.HR, true, wf.getTargetJoiningDate(), caller.getUserId(), "HR_ADMIN", caller.getUserId());
            taskService.createWorkflowTask(orgId, WorkflowType.ONBOARDING, wf.getId(), emp,
                    "Prepare team onboarding plan & buddy assignment",
                    "Assign onboarding buddy and first-week sprint goals.",
                    TaskCategory.MANAGER, true, wf.getTargetJoiningDate(), mgrUserId, "MANAGER", caller.getUserId());
        }

        itProvisioningAdapter.createTicketIdempotent(
                orgId,
                emp.getId(),
                "ONBOARDING",
                wf.getId(),
                "LAPTOP_AND_EMAIL_PROVISIONING",
                "{\"employeeCode\":\"" + emp.getEmployeeCode() + "\",\"designation\":\"" + emp.getDesignation() + "\"}",
                null,
                "onboard-it-" + wf.getId()
        );

        wf = onboardingRepository.saveAndFlush(wf);
        taskService.recalculateWorkflowProgress(orgId, WorkflowType.ONBOARDING, wf.getId());

        auditService.record(
                orgId,
                caller.getUserId(),
                "ONBOARDING_STARTED",
                "ONBOARDING_WORKFLOW",
                wf.getId(),
                Map.of("employeeCode", emp.getEmployeeCode(), "status", wf.getStatus().name())
        );

        return OnboardingWorkflowDto.from(onboardingRepository.findByIdAndOrganizationId(wf.getId(), orgId).orElse(wf));
    }

    @Transactional
    public OnboardingWorkflowDto transition(CustomUserDetails caller, UUID id, OnboardingTransitionRequest request) {
        UUID orgId = TenantContext.requireOrganizationId();
        OnboardingWorkflow wf = onboardingRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Onboarding workflow not found"));

        if (!Objects.equals(wf.getVersion(), request.version())) {
            throw new ObjectOptimisticLockingFailureException(OnboardingWorkflow.class, id);
        }

        OnboardingStatus current = wf.getStatus();
        OnboardingStatus target = request.targetStatus();
        if (!ALLOWED_TRANSITIONS.getOrDefault(current, Set.of()).contains(target)) {
            throw new ConflictException("Invalid onboarding state transition from " + current + " to " + target);
        }

        if (target == OnboardingStatus.READY_FOR_JOINING || target == OnboardingStatus.COMPLETED) {
            List<WorkflowTask> tasks = taskRepository.findByOrganizationIdAndWorkflowTypeAndWorkflowIdOrderByCreatedAtAsc(
                    orgId, WorkflowType.ONBOARDING, wf.getId()
            );
            long pendingMandatory = tasks.stream()
                    .filter(t -> t.isMandatory() && t.getStatus() != TaskStatus.COMPLETED && t.getStatus() != TaskStatus.CANCELLED)
                    .count();
            if (pendingMandatory > 0) {
                throw new ConflictException("Cannot transition to " + target + " while " + pendingMandatory + " mandatory task(s) remain incomplete");
            }
        }

        wf.setStatus(target);
        Employee emp = wf.getEmployee();
        if (target == OnboardingStatus.COMPLETED) {
            wf.setCompletedAt(Instant.now());
            wf.setProgressPercent(100);
            emp.setLifecycleStatus(EmployeeLifecycleStatus.ACTIVE);
            employeeRepository.save(emp);
        } else if (target == OnboardingStatus.CANCELLED) {
            emp.setLifecycleStatus(EmployeeLifecycleStatus.CANCELLED);
            employeeRepository.save(emp);
        }

        wf = onboardingRepository.saveAndFlush(wf);

        auditService.record(
                orgId,
                caller.getUserId(),
                "ONBOARDING_STATUS_CHANGED",
                "ONBOARDING_WORKFLOW",
                wf.getId(),
                Map.of("from", current.name(), "to", target.name())
        );

        return OnboardingWorkflowDto.from(wf);
    }

    private OnboardingWorkflow loadAuthorizedWorkflow(CustomUserDetails caller, UUID id) {
        UUID orgId = TenantContext.requireOrganizationId();
        OnboardingWorkflow wf = onboardingRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Onboarding workflow not found"));

        if (hasAnyRole(caller, ORG_WIDE_ROLES)) {
            return wf;
        }
        Employee emp = wf.getEmployee();
        boolean isSelf = emp.getUser() != null && emp.getUser().getId().equals(caller.getUserId());
        if (hasRole(caller, "ROLE_MANAGER")) {
            boolean isDirectReport = emp.getReportingManager() != null
                    && emp.getReportingManager().getUser() != null
                    && emp.getReportingManager().getUser().getId().equals(caller.getUserId());
            if (isSelf || isDirectReport) {
                return wf;
            }
            throw new ForbiddenException("Managers may only access onboarding workflows for direct reports or self");
        }
        if (isSelf) {
            return wf;
        }
        throw new ForbiddenException("Employees may only view their own onboarding workflow");
    }

    private boolean hasRole(CustomUserDetails caller, String role) {
        return caller.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals(role));
    }

    private boolean hasAnyRole(CustomUserDetails caller, Set<String> roles) {
        return caller.getAuthorities().stream().anyMatch(a -> roles.contains(a.getAuthority()));
    }
}
