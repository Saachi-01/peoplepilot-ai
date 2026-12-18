package com.peoplepilot.ai.orchestrator;

import com.peoplepilot.ai.memory.HrKnowledgeService;
import com.peoplepilot.ai.memory.HrKnowledgeService.KnowledgeSearchHit;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.response.ApiResponse;
import com.peoplepilot.common.response.PageResponse;
import com.peoplepilot.common.util.TenantContext;
import com.peoplepilot.department.DepartmentService;
import com.peoplepilot.department.dto.DepartmentDto;
import com.peoplepilot.employee.EmployeeService;
import com.peoplepilot.employee.dto.CreateEmployeeRequest;
import com.peoplepilot.employee.dto.EmployeeDto;
import com.peoplepilot.integrations.EmailLog;
import com.peoplepilot.integrations.MockDemoEmailAdapter;
import com.peoplepilot.offboarding.OffboardingService;
import com.peoplepilot.offboarding.dto.CreateOffboardingRequest;
import com.peoplepilot.offboarding.dto.OffboardingWorkflowDto;
import com.peoplepilot.onboarding.OnboardingService;
import com.peoplepilot.onboarding.dto.CreateOnboardingRequest;
import com.peoplepilot.onboarding.dto.OnboardingWorkflowDto;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Authorized internal tool endpoints invoked by `ai-service` / MCP servers.
 * Every operation delegates to core domain services under DB-verified RBAC and TenantContext.
 */
@RestController
@RequestMapping("/internal/ai/tools")
public class InternalAiToolController {

    private final EmployeeService employeeService;
    private final DepartmentService departmentService;
    private final OnboardingService onboardingService;
    private final OffboardingService offboardingService;
    private final MockDemoEmailAdapter emailAdapter;
    private final HrKnowledgeService knowledgeService;

    public InternalAiToolController(
            EmployeeService employeeService,
            DepartmentService departmentService,
            OnboardingService onboardingService,
            OffboardingService offboardingService,
            MockDemoEmailAdapter emailAdapter,
            HrKnowledgeService knowledgeService
    ) {
        this.employeeService = employeeService;
        this.departmentService = departmentService;
        this.onboardingService = onboardingService;
        this.offboardingService = offboardingService;
        this.emailAdapter = emailAdapter;
        this.knowledgeService = knowledgeService;
    }

    @GetMapping("/employees/search")
    public ResponseEntity<ApiResponse<PageResponse<EmployeeDto>>> searchEmployees(
            @AuthenticationPrincipal CustomUserDetails caller,
            @RequestParam(required = false) String search
    ) {
        return ResponseEntity.ok(ApiResponse.ok(employeeService.listEmployees(caller, search, null, null, 0, 20)));
    }

    @GetMapping("/departments")
    public ResponseEntity<ApiResponse<List<DepartmentDto>>> listDepartments() {
        return ResponseEntity.ok(ApiResponse.ok(departmentService.listDepartments()));
    }

    @PostMapping("/employees")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER')")
    public ResponseEntity<ApiResponse<EmployeeDto>> createEmployee(@Valid @RequestBody CreateEmployeeRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(employeeService.createEmployee(request)));
    }

    @PostMapping("/onboarding")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER')")
    public ResponseEntity<ApiResponse<OnboardingWorkflowDto>> createAndStartOnboarding(
            @AuthenticationPrincipal CustomUserDetails caller,
            @Valid @RequestBody CreateOnboardingRequest request
    ) {
        OnboardingWorkflowDto created = onboardingService.create(caller, request);
        OnboardingWorkflowDto started = onboardingService.start(caller, created.id(), created.version());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(started));
    }

    @GetMapping("/onboarding/status")
    public ResponseEntity<ApiResponse<List<OnboardingWorkflowDto>>> onboardingStatus(
            @AuthenticationPrincipal CustomUserDetails caller
    ) {
        return ResponseEntity.ok(ApiResponse.ok(onboardingService.list(caller)));
    }

    @GetMapping("/knowledge/search")
    public ResponseEntity<ApiResponse<List<KnowledgeSearchHit>>> searchKnowledge(
            @RequestParam String query,
            @RequestParam(defaultValue = "4") int limit
    ) {
        return ResponseEntity.ok(ApiResponse.ok(knowledgeService.searchApproved(query, limit)));
    }

    @PostMapping("/offboarding")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER')")
    public ResponseEntity<ApiResponse<OffboardingWorkflowDto>> createAndStartOffboarding(
            @AuthenticationPrincipal CustomUserDetails caller,
            @Valid @RequestBody CreateOffboardingRequest request
    ) {
        OffboardingWorkflowDto created = offboardingService.create(caller, request);
        OffboardingWorkflowDto started = offboardingService.start(caller, created.id(), created.version());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(started));
    }

    @PostMapping("/email/draft")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'HR_ADMIN', 'HR_MANAGER', 'MANAGER')")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createEmailDraft(
            @Valid @RequestBody DraftEmailRequest request
    ) {
        UUID orgId = TenantContext.requireOrganizationId();
        EmailLog log = emailAdapter.createDraftOrSend(
                orgId,
                request.recipientEmail(),
                request.templateName(),
                request.variables() != null ? request.variables() : Map.of(),
                true,
                null,
                request.idempotencyKey()
        );
        return ResponseEntity.ok(ApiResponse.ok(Map.of(
                "emailLogId", log.getId(),
                "status", log.getStatus(),
                "subject", log.getSubject(),
                "providerMode", log.getProviderMode()
        )));
    }

    public record DraftEmailRequest(
            @NotBlank @Email String recipientEmail,
            @NotBlank String templateName,
            Map<String, String> variables,
            String idempotencyKey
    ) {
    }
}
