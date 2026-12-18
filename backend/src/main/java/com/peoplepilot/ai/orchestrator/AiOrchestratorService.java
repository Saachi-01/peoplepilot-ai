package com.peoplepilot.ai.orchestrator;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.peoplepilot.ai.dto.AgentDescriptorDto;
import com.peoplepilot.ai.dto.AgentExecutionDto;
import com.peoplepilot.ai.dto.AgentToolCallDto;
import com.peoplepilot.ai.dto.ExecuteAiWorkflowRequest;
import com.peoplepilot.ai.guardrails.PiiRedactionUtil;
import com.peoplepilot.ai.guardrails.PromptInjectionGuardrail;
import com.peoplepilot.audit.AuditService;
import com.peoplepilot.auth.CustomUserDetails;
import com.peoplepilot.common.exception.ForbiddenException;
import com.peoplepilot.common.exception.ResourceNotFoundException;
import com.peoplepilot.common.util.TenantContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class AiOrchestratorService {

    private static final Logger log = LoggerFactory.getLogger(AiOrchestratorService.class);
    private static final Set<String> ORG_WIDE_ROLES = Set.of("ROLE_SUPER_ADMIN", "ROLE_HR_ADMIN", "ROLE_HR_MANAGER", "ROLE_IT_ADMIN");

    private final AgentExecutionRepository executionRepository;
    private final AgentToolCallRepository toolCallRepository;
    private final AiServiceClient aiServiceClient;
    private final PromptInjectionGuardrail promptGuardrail;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public AiOrchestratorService(
            AgentExecutionRepository executionRepository,
            AgentToolCallRepository toolCallRepository,
            AiServiceClient aiServiceClient,
            PromptInjectionGuardrail promptGuardrail,
            AuditService auditService,
            ObjectMapper objectMapper
    ) {
        this.executionRepository = executionRepository;
        this.toolCallRepository = toolCallRepository;
        this.aiServiceClient = aiServiceClient;
        this.promptGuardrail = promptGuardrail;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    public AgentExecutionDto executeWorkflow(CustomUserDetails caller, ExecuteAiWorkflowRequest request) {
        UUID orgId = TenantContext.requireOrganizationId();
        promptGuardrail.validateSafeInput(request.prompt());

        AgentExecution execution = new AgentExecution();
        execution.setOrganizationId(orgId);
        execution.setInitiatedByUserId(caller.getUserId());
        execution.setAgentName("HR_SUPERVISOR_AGENT");
        execution.setOriginalRequest(request.prompt().trim());
        execution.setCurrentStep("SUPERVISOR_PLANNING");
        execution.setStatus(AgentExecutionStatus.RUNNING);
        execution.setStartedAt(Instant.now());
        execution = executionRepository.saveAndFlush(execution);

        List<String> roles = caller.getAuthorities().stream()
                .map(a -> a.getAuthority().replace("ROLE_", ""))
                .toList();

        try {
            AiServiceClient.AiOrchestrationResult result = aiServiceClient.executeWorkflow(
                    new AiServiceClient.AiOrchestrationCommand(
                            execution.getId(),
                            orgId,
                            caller.getUserId(),
                            roles,
                            request.prompt().trim(),
                            request.workflowHint()
                    )
            );

            if (result.agentName() != null && !result.agentName().isBlank()) {
                execution.setAgentName(result.agentName());
            }
            execution.setExecutionPlanJson(result.executionPlanJson());
            execution.setCurrentStep(result.currentStep());
            execution.setStatus(result.status() != null ? result.status() : AgentExecutionStatus.COMPLETED);
            execution.setApprovalId(result.approvalId());
            execution.setSummary(result.summary());
            execution.setErrorMessage(result.errorMessage());
            if (execution.getStatus() == AgentExecutionStatus.COMPLETED || execution.getStatus() == AgentExecutionStatus.FAILED) {
                execution.setCompletedAt(Instant.now());
            }

            if (result.toolCalls() != null) {
                for (AiServiceClient.AiToolTrace trace : result.toolCalls()) {
                    AgentToolCall call = new AgentToolCall();
                    call.setOrganizationId(orgId);
                    call.setExecutionId(execution.getId());
                    call.setAgentName(trace.agentName());
                    call.setMcpServer(trace.mcpServer());
                    call.setToolName(trace.toolName());
                    call.setArgumentsRedactedJson(serializeSafe(PiiRedactionUtil.redactMap(trace.arguments())));
                    call.setResultSummaryJson(serializeSafe(trace.resultSummary()));
                    call.setStatus(trace.status());
                    call.setIdempotencyKey(trace.idempotencyKey());
                    call.setDurationMs(trace.durationMs());
                    toolCallRepository.save(call);
                }
            }
        } catch (RuntimeException ex) {
            log.warn("AI workflow execution {} failed: {}", execution.getId(), ex.getMessage());
            execution.setStatus(AgentExecutionStatus.FAILED);
            execution.setCurrentStep("EXECUTION_FAILED");
            execution.setErrorMessage(ex.getMessage());
            execution.setCompletedAt(Instant.now());
        }

        execution = executionRepository.saveAndFlush(execution);
        auditService.record(
                orgId,
                caller.getUserId(),
                "AI_WORKFLOW_EXECUTED",
                "AGENT_EXECUTION",
                execution.getId(),
                Map.of("status", execution.getStatus().name(), "agent", execution.getAgentName())
        );

        return AgentExecutionDto.from(execution);
    }

    @Transactional(readOnly = true)
    public List<AgentDescriptorDto> listAgents() {
        UUID orgId = TenantContext.requireOrganizationId();
        return List.of(
                buildDescriptor(orgId, "HR_SUPERVISOR_AGENT", "Orchestrator", List.of("Intent routing", "Plan generation", "Approval escalation")),
                buildDescriptor(orgId, "ONBOARDING_AGENT", "Lifecycle Specialist", List.of("Onboarding checklists", "Task tracking", "Readiness verification")),
                buildDescriptor(orgId, "OFFBOARDING_AGENT", "Exit Specialist", List.of("Exit checklists", "Clearance tracking", "Approval-gated deactivation")),
                buildDescriptor(orgId, "DOCUMENT_AGENT", "Document Analyst", List.of("PDF extraction", "Document classification", "Inconsistency flagging")),
                buildDescriptor(orgId, "IT_OPERATIONS_AGENT", "IT Provisioning", List.of("Laptop allocation", "Account provisioning", "Asset return")),
                buildDescriptor(orgId, "COMMUNICATION_AGENT", "HR Communications", List.of("Templated welcome emails", "Document reminders", "Orientation invites")),
                buildDescriptor(orgId, "HR_KNOWLEDGE_AGENT", "Policy RAG Assistant", List.of("Approved policy retrieval", "Source citations", "HR escalation"))
        );
    }

    @Transactional(readOnly = true)
    public List<AgentExecutionDto> listExecutions(CustomUserDetails caller) {
        UUID orgId = TenantContext.requireOrganizationId();
        List<AgentExecution> items = hasAnyRole(caller, ORG_WIDE_ROLES)
                ? executionRepository.findByOrganizationIdOrderByStartedAtDesc(orgId)
                : executionRepository.findByOrganizationIdAndInitiatedByUserIdOrderByStartedAtDesc(orgId, caller.getUserId());
        return items.stream().map(AgentExecutionDto::from).toList();
    }

    @Transactional(readOnly = true)
    public AgentExecutionDto getExecution(CustomUserDetails caller, UUID executionId) {
        AgentExecution ex = loadAuthorizedExecution(caller, executionId);
        return AgentExecutionDto.from(ex);
    }

    @Transactional(readOnly = true)
    public List<AgentToolCallDto> getExecutionTools(CustomUserDetails caller, UUID executionId) {
        AgentExecution ex = loadAuthorizedExecution(caller, executionId);
        return toolCallRepository.findByOrganizationIdAndExecutionIdOrderByCalledAtAsc(ex.getOrganizationId(), ex.getId())
                .stream()
                .map(AgentToolCallDto::from)
                .toList();
    }

    private AgentExecution loadAuthorizedExecution(CustomUserDetails caller, UUID executionId) {
        UUID orgId = TenantContext.requireOrganizationId();
        AgentExecution ex = executionRepository.findByIdAndOrganizationId(executionId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Agent execution not found"));

        if (!hasAnyRole(caller, ORG_WIDE_ROLES) && !ex.getInitiatedByUserId().equals(caller.getUserId())) {
            throw new ForbiddenException("Not authorized to view another user's AI execution");
        }
        return ex;
    }

    private AgentDescriptorDto buildDescriptor(UUID orgId, String name, String role, List<String> capabilities) {
        long ok = executionRepository.countByOrganizationIdAndAgentNameAndStatus(orgId, name, AgentExecutionStatus.COMPLETED);
        long fail = executionRepository.countByOrganizationIdAndAgentNameAndStatus(orgId, name, AgentExecutionStatus.FAILED);
        return new AgentDescriptorDto(name, role, capabilities, ok, fail);
    }

    private String serializeSafe(Map<String, Object> data) {
        if (data == null) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(data);
        } catch (JsonProcessingException ex) {
            return "{}";
        }
    }

    private boolean hasAnyRole(CustomUserDetails caller, Set<String> roles) {
        return caller.getAuthorities().stream().anyMatch(a -> roles.contains(a.getAuthority()));
    }
}
