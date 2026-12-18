package com.peoplepilot.ai.dto;

import com.peoplepilot.ai.orchestrator.AgentToolCall;
import com.peoplepilot.ai.orchestrator.ToolCallStatus;

import java.time.Instant;
import java.util.UUID;

public record AgentToolCallDto(
        UUID id,
        UUID executionId,
        String agentName,
        String mcpServer,
        String toolName,
        String argumentsRedactedJson,
        String resultSummaryJson,
        ToolCallStatus status,
        String idempotencyKey,
        long durationMs,
        Instant calledAt
) {
    public static AgentToolCallDto from(AgentToolCall t) {
        return new AgentToolCallDto(
                t.getId(),
                t.getExecutionId(),
                t.getAgentName(),
                t.getMcpServer(),
                t.getToolName(),
                t.getArgumentsRedactedJson(),
                t.getResultSummaryJson(),
                t.getStatus(),
                t.getIdempotencyKey(),
                t.getDurationMs(),
                t.getCalledAt()
        );
    }
}
