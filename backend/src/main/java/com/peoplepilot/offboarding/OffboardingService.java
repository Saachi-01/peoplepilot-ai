package com.peoplepilot.offboarding;

import com.peoplepilot.approvals.ApprovalActionType;
import com.peoplepilot.approvals.ApprovalService;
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
import com.peoplepilot.offboarding.dto.*;
import com.peoplepilot.tasks.*;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
public class OffboardingService {

    private static final Set<String> HR_ROLES = Set.of("ROLE_SUPER_ADMIN", "ROLE_HR_ADMIN", "ROLE_HR_MANAGER");
    private static final Set<String> ORG_WIDE_VIEW_ROLES = Set.of("ROLE_SUPER_ADMIN", "ROLE_HR_ADMIN", "ROLE_HR_MANAGER", "ROLE_IT_ADMIN");
    private static final List<OffboardingStatus> TERMINAL_STATUSES = List.of(
            OffboardingStatus.COMPLETED, OffboardingStatus.CANCELLED
    );

    private static final Map<OffboardingStatus, Set<OffboardingStatus>> ALLOWED_TRANSITIONS = Map.of(
            OffboardingStatus.INITIATED, Set.of(OffboardingStatus.IN_PROGRESS, OffboardingStatus.MANAGER_CLEARANCE, OffboardingStatus.CANCELLED),
            OffboardingStatus.IN_PROGRESS, Set.of(OffboardingStatus.MANAGER_CLEARANCE, OffboardingStatus.ASSET_RETURN_PENDING, OffboardingStatus.CANCELLED),
            OffboardingStatus.MANAGER_CLEARANCE, Set.of(OffboardingStatus.ASSET_RETURN_PENDING, OffboardingStatus.IT_CLEARANCE_PENDING, OffboardingStatus.CANCELLED),
            OffboardingStatus.ASSET_RETURN_PENDING, Set.of(OffboardingStatus.IT_CLEARANCE_PENDING, OffboardingStatus.HR_CLEARANCE_PENDING, OffboardingStatus.CANCELLED),
            OffboardingStatus.IT_CLEARANCE_PENDING, Set.of(OffboardingStatus.HR_CLEARANCE_PENDING, OffboardingStatus.AWAITING_FINAL_APPROVAL, OffboardingStatus.CANCELLED),
            OffboardingStatus.HR_CLEARANCE_PENDING, Set.of(OffboardingStatus.AWAITING_FINAL_APPROVAL, OffboardingStatus.COMPLETED, OffboardingStatus.CANCELLED),
            OffboardingStatus.AWAITING_FINAL_APPROVAL, Set.of(OffboardingStatus.COMPLETED, OffboardingStatus.CANCELLED),
            OffboardingStatus.COMPLETED, Set.of(),
            OffboardingStatus.CANCELLED, Set.of()
    );

    private final OffboardingWorkflowRepository offboardingRepository;
    private final EmployeeRepository employeeRepository;
    private final WorkflowTaskRepository taskRepository;
    private final TaskService taskService;
    private final ApprovalService approvalService;
    private final ItProvisioningAdapter itProvisioningAdapter;
    private final AuditService auditService;

    public OffboardingService(
            OffboardingWorkflowRepository offboardingRepository,
            EmployeeRepository employeeRepository,
            WorkflowTaskRepository taskRepository,
            TaskService taskService,
            ApprovalService approvalService,
            ItProvisioningAdapter itProvisioningAdapter,
            AuditService auditService
    ) {
        this.offboardingRepository = offboardingRepository;
        this.employeeRepository = employeeRepository;
        this.taskRepository = taskRepository;
        this.taskService = taskService;
        this.approvalService = approvalService;
        this.itProvisioningAdapter = itProvisioningAdapter;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<OffboardingWorkflowDto> list(CustomUserDetails caller) {
        UUID orgId = TenantContext.requireOrganizationId();
        List<OffboardingWorkflow> items;
        if (hasAnyRole(caller, ORG_WIDE_VIEW_ROLES)) {
            items = offboardingRepository.findAllByOrganizationId(orgId);
        } else if (hasRole(caller, "ROLE_MANAGER")) {
            items = offboardingRepository.findByManagerTeam(orgId, caller.getUserId());
        } else {
            throw new ForbiddenException("Employees are not authorized to access offboarding workflows");
        }
        return items.stream().map(OffboardingWorkflowDto::from).toList();
    }

    @Transactional(readOnly = true)
    public OffboardingWorkflowDto getById(CustomUserDetails caller, UUID id) {
        return OffboardingWorkflowDto.from(loadAuthorizedWorkflow(caller, id));
    }

    @Transactional(readOnly = true)
    public OffboardingProgressDto getProgress(CustomUserDetails caller, UUID id) {
        OffboardingWorkflow wf = loadAuthorizedWorkflow(caller, id);
        List<WorkflowTask> tasks = taskRepository.findByOrganizationIdAndWorkflowTypeAndWorkflowIdOrderByCreatedAtAsc(
                wf.getOrganizationId(), WorkflowType.OFFBOARDING, wf.getId()
        );
        long completed = tasks.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
        return new OffboardingProgressDto(
                wf.getId(),
                wf.getStatus(),
                wf.getProgressPercent(),
                wf.isManagerCleared(),
                wf.isAssetReturned(),
                wf.isItCleared(),
                wf.isHrCleared(),
                tasks.size(),
                completed
        );
    }

    @Transactional
    public OffboardingWorkflowDto create(CustomUserDetails caller, CreateOffboardingRequest request) {
        UUID orgId = TenantContext.requireOrganizationId();
        Employee employee = employeeRepository.findByIdAndOrganizationId(request.employeeId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found in organization"));

        if (offboardingRepository.existsByOrganizationIdAndEmployeeIdAndStatusNotIn(orgId, employee.getId(), TERMINAL_STATUSES)) {
            throw new ConflictException("An active offboarding workflow already exists for this employee");
        }

        UUID managerId = request.reportingManagerId();
        if (managerId != null) {
            employeeRepository.findByIdAndOrganizationId(managerId, orgId)
                    .orElseThrow(() -> new ResourceNotFoundException("Reporting manager not found in organization"));
        } else if (employee.getReportingManager() != null) {
            managerId = employee.getReportingManager().getId();
        }

        OffboardingWorkflow wf = new OffboardingWorkflow();
        wf.setOrganizationId(orgId);
        wf.setEmployee(employee);
        wf.setStatus(OffboardingStatus.INITIATED);
        wf.setExitType(request.exitType().trim().toUpperCase());
        wf.setExitReason(request.exitReason().trim());
        wf.setResignationDate(request.resignationDate());
        wf.setLastWorkingDay(request.lastWorkingDay());
        wf.setReportingManagerId(managerId);
        wf.setInitiatedBy(caller.getUserId());

        employee.setLifecycleStatus(EmployeeLifecycleStatus.OFFBOARDING);
        employeeRepository.save(employee);
        wf = offboardingRepository.saveAndFlush(wf);

        auditService.record(
                orgId,
                caller.getUserId(),
                "OFFBOARDING_INITIATED",
                "OFFBOARDING_WORKFLOW",
                wf.getId(),
                Map.of("employeeCode", employee.getEmployeeCode(), "exitType", wf.getExitType())
        );

        return OffboardingWorkflowDto.from(wf);
    }

    @Transactional
    public OffboardingWorkflowDto start(CustomUserDetails caller, UUID id, Long expectedVersion) {
        UUID orgId = TenantContext.requireOrganizationId();
        OffboardingWorkflow wf = offboardingRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Offboarding workflow not found"));

        if (expectedVersion != null && !Objects.equals(wf.getVersion(), expectedVersion)) {
            throw new ObjectOptimisticLockingFailureException(OffboardingWorkflow.class, id);
        }

        if (wf.getStatus() != OffboardingStatus.INITIATED) {
            throw new ConflictException("Offboarding workflow cannot be started from status " + wf.getStatus());
        }

        wf.setStatus(OffboardingStatus.MANAGER_CLEARANCE);
        if (wf.getStartedAt() == null) {
            wf.setStartedAt(Instant.now());
        }
        Employee emp = wf.getEmployee();
        UUID mgrUserId = (emp.getReportingManager() != null && emp.getReportingManager().getUser() != null)
                ? emp.getReportingManager().getUser().getId() : null;

        List<WorkflowTask> existing = taskRepository.findByOrganizationIdAndWorkflowTypeAndWorkflowIdOrderByCreatedAtAsc(
                orgId, WorkflowType.OFFBOARDING, wf.getId()
        );
        if (existing.isEmpty()) {
            taskService.createWorkflowTask(orgId, WorkflowType.OFFBOARDING, wf.getId(), emp,
                    "Complete manager knowledge transfer & clearance",
                    "Verify project handoff and approve manager clearance.",
                    TaskCategory.MANAGER, true, wf.getLastWorkingDay().minusDays(2), mgrUserId, "MANAGER", caller.getUserId());
            taskService.createWorkflowTask(orgId, WorkflowType.OFFBOARDING, wf.getId(), emp,
                    "Collect company laptop and physical assets",
                    "Track return of assigned hardware and badges.",
                    TaskCategory.IT, true, wf.getLastWorkingDay(), null, "IT_ADMIN", caller.getUserId());
            taskService.createWorkflowTask(orgId, WorkflowType.OFFBOARDING, wf.getId(), emp,
                    "Deactivate corporate accounts (approval-gated)",
                    "Requires APPROVED OFFBOARDING_ACCOUNT_DEACTIVATION approval before execution.",
                    TaskCategory.IT, true, wf.getLastWorkingDay(), null, "IT_ADMIN", caller.getUserId());
            taskService.createWorkflowTask(orgId, WorkflowType.OFFBOARDING, wf.getId(), emp,
                    "Conduct exit interview & HR final clearance",
                    "Complete exit documentation and verify final approval.",
                    TaskCategory.HR, true, wf.getLastWorkingDay(), caller.getUserId(), "HR_ADMIN", caller.getUserId());
        }

        // Create explicit human-in-the-loop approval gates (never auto-deactivate accounts)
        var deactivationApproval = approvalService.createPendingApproval(
                orgId,
                caller.getUserId(),
                ApprovalActionType.OFFBOARDING_ACCOUNT_DEACTIVATION,
                "OFFBOARDING_WORKFLOW",
                wf.getId(),
                "OFFBOARDING",
                wf.getId(),
                "Account deactivation request for exiting employee " + emp.getEmployeeCode(),
                "{\"employeeCode\":\"" + emp.getEmployeeCode() + "\",\"lastWorkingDay\":\"" + wf.getLastWorkingDay() + "\"}"
        );

        approvalService.createPendingApproval(
                orgId,
                caller.getUserId(),
                ApprovalActionType.OFFBOARDING_FINAL_CLEARANCE,
                "OFFBOARDING_WORKFLOW",
                wf.getId(),
                "OFFBOARDING",
                wf.getId(),
                "Final HR clearance sign-off for " + emp.getEmployeeCode(),
                "{\"employeeCode\":\"" + emp.getEmployeeCode() + "\"}"
        );

        itProvisioningAdapter.createTicketIdempotent(
                orgId,
                emp.getId(),
                "OFFBOARDING",
                wf.getId(),
                "ASSET_RETURN",
                "{\"employeeCode\":\"" + emp.getEmployeeCode() + "\"}",
                null,
                "offboard-asset-" + wf.getId()
        );

        itProvisioningAdapter.createTicketIdempotent(
                orgId,
                emp.getId(),
                "OFFBOARDING",
                wf.getId(),
                "ACCOUNT_DEACTIVATION",
                "{\"employeeCode\":\"" + emp.getEmployeeCode() + "\"}",
                deactivationApproval.getId(),
                "offboard-deact-" + wf.getId()
        );

        wf = offboardingRepository.saveAndFlush(wf);
        taskService.recalculateWorkflowProgress(orgId, WorkflowType.OFFBOARDING, wf.getId());

        auditService.record(
                orgId,
                caller.getUserId(),
                "OFFBOARDING_STARTED",
                "OFFBOARDING_WORKFLOW",
                wf.getId(),
                Map.of("employeeCode", emp.getEmployeeCode(), "status", wf.getStatus().name())
        );

        return OffboardingWorkflowDto.from(offboardingRepository.findByIdAndOrganizationId(wf.getId(), orgId).orElse(wf));
    }

    @Transactional
    public OffboardingWorkflowDto transition(CustomUserDetails caller, UUID id, OffboardingTransitionRequest request) {
        UUID orgId = TenantContext.requireOrganizationId();
        OffboardingWorkflow wf = loadAuthorizedWorkflow(caller, id);

        if (!Objects.equals(wf.getVersion(), request.version())) {
            throw new ObjectOptimisticLockingFailureException(OffboardingWorkflow.class, id);
        }

        OffboardingStatus current = wf.getStatus();
        OffboardingStatus target = request.targetStatus();
        if (!ALLOWED_TRANSITIONS.getOrDefault(current, Set.of()).contains(target)) {
            throw new ConflictException("Invalid offboarding state transition from " + current + " to " + target);
        }

        enforceTransitionRoleAuthority(caller, target, request);

        if (Boolean.TRUE.equals(request.managerCleared())) {
            wf.setManagerCleared(true);
        }
        if (Boolean.TRUE.equals(request.assetReturned())) {
            wf.setAssetReturned(true);
        }
        if (Boolean.TRUE.equals(request.itCleared())) {
            approvalService.requireApprovedForWorkflow(
                    orgId,
                    wf.getId(),
                    ApprovalActionType.OFFBOARDING_ACCOUNT_DEACTIVATION,
                    "IT account deactivation / clearance cannot be completed without an APPROVED OFFBOARDING_ACCOUNT_DEACTIVATION approval"
            );
            wf.setItCleared(true);
        }
        if (Boolean.TRUE.equals(request.hrCleared())) {
            wf.setHrCleared(true);
        }

        // Leaving IT_CLEARANCE_PENDING requires approved account deactivation
        if (current == OffboardingStatus.IT_CLEARANCE_PENDING
                && target != OffboardingStatus.CANCELLED) {
            approvalService.requireApprovedForWorkflow(
                    orgId,
                    wf.getId(),
                    ApprovalActionType.OFFBOARDING_ACCOUNT_DEACTIVATION,
                    "Cannot advance past IT clearance without an APPROVED OFFBOARDING_ACCOUNT_DEACTIVATION approval"
            );
        }

        if (target == OffboardingStatus.COMPLETED) {
            if (!wf.isManagerCleared() || !wf.isAssetReturned() || !wf.isItCleared() || !wf.isHrCleared()) {
                throw new ConflictException("All clearances (manager, asset return, IT, HR) must be completed before closing offboarding");
            }
            approvalService.requireApprovedForWorkflow(
                    orgId,
                    wf.getId(),
                    ApprovalActionType.OFFBOARDING_FINAL_CLEARANCE,
                    "Final offboarding completion requires an APPROVED OFFBOARDING_FINAL_CLEARANCE approval"
            );
            List<WorkflowTask> tasks = taskRepository.findByOrganizationIdAndWorkflowTypeAndWorkflowIdOrderByCreatedAtAsc(
                    orgId, WorkflowType.OFFBOARDING, wf.getId()
            );
            long mandatoryPending = tasks.stream()
                    .filter(t -> t.isMandatory() && t.getStatus() != TaskStatus.COMPLETED && t.getStatus() != TaskStatus.CANCELLED)
                    .count();
            if (mandatoryPending > 0) {
                throw new ConflictException("Cannot complete offboarding while " + mandatoryPending + " mandatory task(s) remain incomplete");
            }

            wf.setCompletedAt(Instant.now());
            wf.setProgressPercent(100);
            Employee emp = wf.getEmployee();
            emp.setLifecycleStatus(EmployeeLifecycleStatus.EXITED);
            employeeRepository.save(emp);
        } else if (target == OffboardingStatus.CANCELLED) {
            Employee emp = wf.getEmployee();
            emp.setLifecycleStatus(EmployeeLifecycleStatus.ACTIVE);
            employeeRepository.save(emp);
        }

        wf.setStatus(target);
        wf = offboardingRepository.saveAndFlush(wf);

        auditService.record(
                orgId,
                caller.getUserId(),
                "OFFBOARDING_STATUS_CHANGED",
                "OFFBOARDING_WORKFLOW",
                wf.getId(),
                Map.of("from", current.name(), "to", target.name())
        );

        return OffboardingWorkflowDto.from(wf);
    }

    private void enforceTransitionRoleAuthority(
            CustomUserDetails caller,
            OffboardingStatus target,
            OffboardingTransitionRequest request
    ) {
        if (hasAnyRole(caller, HR_ROLES)) {
            return;
        }
        if (hasRole(caller, "ROLE_IT_ADMIN")) {
            if (target == OffboardingStatus.IT_CLEARANCE_PENDING || target == OffboardingStatus.HR_CLEARANCE_PENDING) {
                if (Boolean.TRUE.equals(request.hrCleared()) || Boolean.TRUE.equals(request.managerCleared())) {
                    throw new ForbiddenException("IT Admin cannot sign off HR or Manager clearances");
                }
                return;
            }
            throw new ForbiddenException("IT Admin may only advance asset/IT clearance steps");
        }
        if (hasRole(caller, "ROLE_MANAGER")) {
            if (target == OffboardingStatus.ASSET_RETURN_PENDING) {
                if (Boolean.TRUE.equals(request.itCleared()) || Boolean.TRUE.equals(request.hrCleared())) {
                    throw new ForbiddenException("Manager cannot sign off IT or HR clearances");
                }
                return;
            }
            throw new ForbiddenException("Manager may only complete manager clearance");
        }
        throw new ForbiddenException("Not authorized to transition offboarding workflow");
    }

    private OffboardingWorkflow loadAuthorizedWorkflow(CustomUserDetails caller, UUID id) {
        UUID orgId = TenantContext.requireOrganizationId();
        OffboardingWorkflow wf = offboardingRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Offboarding workflow not found"));

        if (hasAnyRole(caller, ORG_WIDE_VIEW_ROLES)) {
            return wf;
        }
        if (hasRole(caller, "ROLE_MANAGER")) {
            Employee emp = wf.getEmployee();
            boolean isSelf = emp.getUser() != null && emp.getUser().getId().equals(caller.getUserId());
            boolean isDirectReport = emp.getReportingManager() != null
                    && emp.getReportingManager().getUser() != null
                    && emp.getReportingManager().getUser().getId().equals(caller.getUserId());
            if (isSelf || isDirectReport) {
                return wf;
            }
        }
        throw new ForbiddenException("Not authorized to access this offboarding workflow");
    }

    private boolean hasRole(CustomUserDetails caller, String role) {
        return caller.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals(role));
    }

    private boolean hasAnyRole(CustomUserDetails caller, Set<String> roles) {
        return caller.getAuthorities().stream().anyMatch(a -> roles.contains(a.getAuthority()));
    }
}
