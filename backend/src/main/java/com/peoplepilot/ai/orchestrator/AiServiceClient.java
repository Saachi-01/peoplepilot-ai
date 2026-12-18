package com.peoplepilot.ai.orchestrator;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public interface AiServiceClient {

    AiOrchestrationResult executeWorkflow(AiOrchestrationCommand command);

    record AiOrchestrationCommand(
            UUID executionId,
            UUID organizationId,
            UUID userId,
            List<String> roles,
            String prompt,
            String workflowHint
    ) {
    }

    record AiToolTrace(
            String agentName,
            String mcpServer,
            String toolName,
            Map<String, Object> arguments,
            Map<String, Object> resultSummary,
            ToolCallStatus status,
            String idempotencyKey,
            long durationMs
    ) {
    }

    record AiOrchestrationResult(
            String agentName,
            AgentExecutionStatus status,
            String executionPlanJson,
            String currentStep,
            UUID approvalId,
            String summary,
            String errorMessage,
            List<AiToolTrace> toolCalls
    ) {
    }
}
