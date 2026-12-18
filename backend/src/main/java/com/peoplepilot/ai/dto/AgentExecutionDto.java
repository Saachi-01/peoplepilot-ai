package com.peoplepilot.ai.dto;

import com.peoplepilot.ai.orchestrator.AgentExecution;
import com.peoplepilot.ai.orchestrator.AgentExecutionStatus;

import java.time.Instant;
import java.util.UUID;

public record AgentExecutionDto(
        UUID id,
        String agentName,
        UUID initiatedByUserId,
        String originalRequest,
        String executionPlanJson,
        String currentStep,
        AgentExecutionStatus status,
        UUID approvalId,
        String summary,
        String errorMessage,
        Instant startedAt,
        Instant completedAt,
        Long version
) {
    public static AgentExecutionDto from(AgentExecution e) {
        return new AgentExecutionDto(
                e.getId(),
                e.getAgentName(),
                e.getInitiatedByUserId(),
                e.getOriginalRequest(),
                e.getExecutionPlanJson(),
                e.getCurrentStep(),
                e.getStatus(),
                e.getApprovalId(),
                e.getSummary(),
                e.getErrorMessage(),
                e.getStartedAt(),
                e.getCompletedAt(),
                e.getVersion()
        );
    }
}
