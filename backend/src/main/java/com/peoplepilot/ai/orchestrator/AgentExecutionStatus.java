package com.peoplepilot.ai.orchestrator;

public enum AgentExecutionStatus {
    QUEUED,
    RUNNING,
    AWAITING_APPROVAL,
    COMPLETED,
    FAILED,
    CANCELLED
}
