package com.peoplepilot.ai.orchestrator;

import com.peoplepilot.approvals.ApprovalActionType;
import com.peoplepilot.approvals.ApprovalService;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.exception.ResourceNotFoundException;
import com.peoplepilot.common.response.ApiResponse;
import com.peoplepilot.common.response.PageResponse;
import com.peoplepilot.common.util.TenantContext;
import com.peoplepilot.documents.DocumentService;
import com.peoplepilot.documents.dto.DocumentDto;
import com.peoplepilot.employee.EmployeeLifecycleStatus;
import com.peoplepilot.employee.EmployeeService;
import com.peoplepilot.employee.dto.CreateEmployeeRequest;
import com.peoplepilot.employee.dto.EmployeeDto;
import com.peoplepilot.employee.dto.UpdateEmployeeRequest;
import com.peoplepilot.integrations.*;
import com.peoplepilot.offboarding.OffboardingService;
import com.peoplepilot.offboarding.dto.OffboardingWorkflowDto;
import com.peoplepilot.onboarding.OnboardingService;
import com.peoplepilot.onboarding.dto.OnboardingWorkflowDto;
import com.peoplepilot.tasks.TaskService;
import com.peoplepilot.tasks.TaskStatus;
import com.peoplepilot.tasks.dto.CompleteTaskRequest;
import com.peoplepilot.tasks.dto.CreateTaskRequest;
import com.peoplepilot.tasks.dto.TaskDto;
import com.peoplepilot.tasks.dto.UpdateTaskRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Authorized internal tool gateway for all 6 independent MCP servers.
 * Enforces RBAC, tenant isolation, approval gates, and idempotency via domain services.
 */
@RestController
@RequestMapping("/internal/mcp")
public class InternalMcpToolController {

    private final EmployeeService employeeService;
    private final OnboardingService onboardingService;
    private final OffboardingService offboardingService;
    private final DocumentService documentService;
    private final TaskService taskService;
    private final ApprovalService approvalService;
    private final MockDemoEmailAdapter emailAdapter;
    private final EmailLogRepository emailLogRepository;
    private final MockDemoCalendarAdapter calendarAdapter;
    private final ItProvisioningAdapter itProvisioningAdapter;
    private final ItTicketRepository itTicketRepository;

    public InternalMcpToolController(
            EmployeeService employeeService,
            OnboardingService onboardingService,
            OffboardingService offboardingService,
            DocumentService documentService,
            TaskService taskService,
            ApprovalService approvalService,
            MockDemoEmailAdapter emailAdapter,
            EmailLogRepository emailLogRepository,
            MockDemoCalendarAdapter calendarAdapter,
            ItProvisioningAdapter itProvisioningAdapter,
            ItTicketRepository itTicketRepository
    ) {
        this.employeeService = employeeService;
        this.onboardingService = onboardingService;
        this.offboardingService = offboardingService;
        this.documentService = documentService;
        this.taskService = taskService;
        this.approvalService = approvalService;
        this.emailAdapter = emailAdapter;
        this.emailLogRepository = emailLogRepository;
        this.calendarAdapter = calendarAdapter;
        this.itProvisioningAdapter = itProvisioningAdapter;
        this.itTicketRepository = itTicketRepository;
    }

    // --- HR Database MCP ---
    @PostMapping("/hr/employees")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER')")
    public ResponseEntity<ApiResponse<EmployeeDto>> createEmployee(@Valid @RequestBody CreateEmployeeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(employeeService.createEmployee(request)));
    }

    @GetMapping("/hr/employees/{id}")
    public ResponseEntity<ApiResponse<EmployeeDto>> getEmployee(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id
    ) {
        return ResponseEntity.ok(ApiResponse.ok(employeeService.getEmployee(caller, id)));
    }

    @PutMapping("/hr/employees/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER')")
    public ResponseEntity<ApiResponse<EmployeeDto>> updateEmployee(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateEmployeeRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(employeeService.updateEmployee(id, request)));
    }

    @GetMapping("/hr/employees/search")
    public ResponseEntity<ApiResponse<PageResponse<EmployeeDto>>> searchEmployees(
            @AuthenticationPrincipal CustomUserDetails caller,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) EmployeeLifecycleStatus status
    ) {
        return ResponseEntity.ok(ApiResponse.ok(employeeService.listEmployees(caller, search, null, status, 0, 20)));
    }

    @GetMapping("/hr/onboarding/status")
    public ResponseEntity<ApiResponse<List<OnboardingWorkflowDto>>> onboardingStatus(
            @AuthenticationPrincipal CustomUserDetails caller
    ) {
        return ResponseEntity.ok(ApiResponse.ok(onboardingService.list(caller)));
    }

    @GetMapping("/hr/offboarding/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER')")
    public ResponseEntity<ApiResponse<List<OffboardingWorkflowDto>>> offboardingStatus(
            @AuthenticationPrincipal CustomUserDetails caller
    ) {
        return ResponseEntity.ok(ApiResponse.ok(offboardingService.list(caller)));
    }

    // --- Email MCP ---
    @PostMapping("/email/draft")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'MANAGER')")
    public ResponseEntity<ApiResponse<EmailLog>> createEmailDraft(@Valid @RequestBody EmailToolRequest request) {
        UUID orgId = TenantContext.requireOrganizationId();
        EmailLog log = emailAdapter.createDraftOrSend(
                orgId, request.recipientEmail(), request.templateName(),
                request.variables() != null ? request.variables() : Map.of(),
                true, null, request.idempotencyKey()
        );
        return ResponseEntity.ok(ApiResponse.ok(log));
    }

    @PostMapping("/email/send")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER')")
    public ResponseEntity<ApiResponse<EmailLog>> sendEmail(@Valid @RequestBody EmailToolRequest request) {
        UUID orgId = TenantContext.requireOrganizationId();
        // Sending external email requires an APPROVED EXTERNAL_EMAIL_SEND approval for targetId
        UUID targetId = request.approvalTargetId() != null ? request.approvalTargetId() : orgId;
        var approval = approvalService.requireApprovedForTarget(
                orgId,
                ApprovalActionType.EXTERNAL_EMAIL_SEND,
                targetId,
                "Sending external email via MCP requires an APPROVED EXTERNAL_EMAIL_SEND approval"
        );
        EmailLog log = emailAdapter.createDraftOrSend(
                orgId, request.recipientEmail(), request.templateName(),
                request.variables() != null ? request.variables() : Map.of(),
                false, approval.getId(), request.idempotencyKey()
        );
        return ResponseEntity.ok(ApiResponse.ok(log));
    }

    @GetMapping("/email/{id}/status")
    public ResponseEntity<ApiResponse<EmailLog>> getEmailStatus(@PathVariable UUID id) {
        UUID orgId = TenantContext.requireOrganizationId();
        EmailLog log = emailLogRepository.findById(id)
                .filter(e -> e.getOrganizationId().equals(orgId))
                .orElseThrow(() -> new ResourceNotFoundException("Email log not found"));
        return ResponseEntity.ok(ApiResponse.ok(log));
    }

    // --- Calendar MCP ---
    @GetMapping("/calendar/availability")
    public ResponseEntity<ApiResponse<List<String>>> checkAvailability(@RequestParam String date) {
        UUID orgId = TenantContext.requireOrganizationId();
        return ResponseEntity.ok(ApiResponse.ok(calendarAdapter.checkAvailability(orgId, date)));
    }

    @PostMapping("/calendar/events")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'MANAGER')")
    public ResponseEntity<ApiResponse<MockDemoCalendarAdapter.CalendarEvent>> createEvent(
            @Valid @RequestBody CalendarCreateRequest request
    ) {
        UUID orgId = TenantContext.requireOrganizationId();
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(
                calendarAdapter.createEvent(
                        orgId, request.title(), request.startTimeIso(),
                        request.durationMinutes(), request.attendees() != null ? request.attendees() : List.of(),
                        request.idempotencyKey()
                )
        ));
    }

    @PutMapping("/calendar/events/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'MANAGER')")
    public ResponseEntity<ApiResponse<MockDemoCalendarAdapter.CalendarEvent>> rescheduleEvent(
            @PathVariable UUID id,
            @RequestBody Map<String, String> body
    ) {
        UUID orgId = TenantContext.requireOrganizationId();
        return ResponseEntity.ok(ApiResponse.ok(calendarAdapter.rescheduleEvent(orgId, id, body.get("startTimeIso"))));
    }

    @DeleteMapping("/calendar/events/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'MANAGER')")
    public ResponseEntity<ApiResponse<MockDemoCalendarAdapter.CalendarEvent>> cancelEvent(@PathVariable UUID id) {
        UUID orgId = TenantContext.requireOrganizationId();
        return ResponseEntity.ok(ApiResponse.ok(calendarAdapter.cancelEvent(orgId, id)));
    }

    // --- Document MCP ---
    @GetMapping("/documents")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'MANAGER', 'EMPLOYEE')")
    public ResponseEntity<ApiResponse<List<DocumentDto>>> listDocuments(@AuthenticationPrincipal CustomUserDetails caller) {
        return ResponseEntity.ok(ApiResponse.ok(documentService.listDocuments(caller)));
    }

    @GetMapping("/documents/employee/{employeeId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'MANAGER', 'EMPLOYEE')")
    public ResponseEntity<ApiResponse<List<DocumentDto>>> listEmployeeDocuments(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID employeeId
    ) {
        return ResponseEntity.ok(ApiResponse.ok(documentService.listForEmployee(caller, employeeId)));
    }

    // --- IT Operations MCP ---
    @PostMapping("/it/tickets")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN')")
    public ResponseEntity<ApiResponse<ItTicket>> createItTicket(
            @AuthenticationPrincipal CustomUserDetails caller,
            @Valid @RequestBody ItTicketRequest request
    ) {
        UUID orgId = TenantContext.requireOrganizationId();
        UUID approvalId = null;
        if ("ACCOUNT_DEACTIVATION".equalsIgnoreCase(request.ticketType())) {
            var approval = approvalService.createPendingApproval(
                    orgId,
                    caller.getUserId(),
                    ApprovalActionType.OFFBOARDING_ACCOUNT_DEACTIVATION,
                    "EMPLOYEE",
                    request.employeeId(),
                    request.workflowType(),
                    request.workflowId(),
                    "IT account deactivation requested via IT Operations MCP",
                    request.detailsJson()
            );
            approvalId = approval.getId();
        }
        ItTicket ticket = itProvisioningAdapter.createTicketIdempotent(
                orgId,
                request.employeeId(),
                request.workflowType(),
                request.workflowId(),
                request.ticketType().toUpperCase(),
                request.detailsJson(),
                approvalId,
                request.idempotencyKey()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(ticket));
    }

    @GetMapping("/it/tickets/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN')")
    public ResponseEntity<ApiResponse<ItTicket>> getItTicket(@PathVariable UUID id) {
        UUID orgId = TenantContext.requireOrganizationId();
        ItTicket ticket = itTicketRepository.findById(id)
                .filter(t -> t.getOrganizationId().equals(orgId))
                .orElseThrow(() -> new ResourceNotFoundException("IT ticket not found"));
        return ResponseEntity.ok(ApiResponse.ok(ticket));
    }

    // --- Task Management MCP ---
    @GetMapping("/tasks")
    public ResponseEntity<ApiResponse<List<TaskDto>>> listTasks(
            @AuthenticationPrincipal CustomUserDetails caller,
            @RequestParam(required = false) TaskStatus status
    ) {
        return ResponseEntity.ok(ApiResponse.ok(taskService.listTasks(caller, null, null, status)));
    }

    @PostMapping("/tasks")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER')")
    public ResponseEntity<ApiResponse<TaskDto>> createTask(
            @AuthenticationPrincipal CustomUserDetails caller,
            @Valid @RequestBody CreateTaskRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(taskService.createTask(caller, request)));
    }

    @PutMapping("/tasks/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'IT_ADMIN', 'MANAGER')")
    public ResponseEntity<ApiResponse<TaskDto>> updateTask(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id,
            @Valid @RequestBody UpdateTaskRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(taskService.updateTask(caller, id, request)));
    }

    @PostMapping("/tasks/{id}/complete")
    public ResponseEntity<ApiResponse<TaskDto>> completeTask(
            @AuthenticationPrincipal CustomUserDetails caller,
            @PathVariable UUID id,
            @Valid @RequestBody CompleteTaskRequest request
    ) {
        return ResponseEntity.ok(ApiResponse.ok(taskService.completeTask(caller, id, request)));
    }

    public record EmailToolRequest(
            @NotBlank @Email String recipientEmail,
            @NotBlank String templateName,
            Map<String, String> variables,
            UUID approvalTargetId,
            String idempotencyKey
    ) {
    }

    public record CalendarCreateRequest(
            @NotBlank String title,
            @NotBlank String startTimeIso,
            int durationMinutes,
            List<String> attendees,
            String idempotencyKey
    ) {
    }

    public record ItTicketRequest(
            @NotNull UUID employeeId,
            String workflowType,
            UUID workflowId,
            @NotBlank String ticketType,
            String detailsJson,
            String idempotencyKey
    ) {
    }
}
