from enum import Enum
from typing import Any
from pydantic import BaseModel, Field


class AgentExecutionStatus(str, Enum):
    QUEUED = "QUEUED"
    RUNNING = "RUNNING"
    AWAITING_APPROVAL = "AWAITING_APPROVAL"
    COMPLETED = "COMPLETED"
    FAILED = "FAILED"
    CANCELLED = "CANCELLED"


class ToolCallStatus(str, Enum):
    SUCCESS = "SUCCESS"
    FAILED = "FAILED"
    TIMEOUT = "TIMEOUT"
    BLOCKED_BY_APPROVAL = "BLOCKED_BY_APPROVAL"


class AiOrchestrationCommand(BaseModel):
    executionId: str
    organizationId: str
    userId: str
    roles: list[str] = Field(default_factory=list)
    prompt: str
    workflowHint: str | None = None


class AiToolTrace(BaseModel):
    agentName: str
    mcpServer: str
    toolName: str
    arguments: dict[str, Any] = Field(default_factory=dict)
    resultSummary: dict[str, Any] = Field(default_factory=dict)
    status: ToolCallStatus
    idempotencyKey: str | None = None
    durationMs: int = 0


class AiOrchestrationResult(BaseModel):
    agentName: str
    status: AgentExecutionStatus
    executionPlanJson: str
    currentStep: str
    approvalId: str | None = None
    summary: str
    errorMessage: str | None = None
    toolCalls: list[AiToolTrace] = Field(default_factory=list)


class AgentResult(BaseModel):
    agent_name: str
    success: bool
    awaiting_approval: bool = False
    approval_id: str | None = None
    summary: str
    error: str | None = None
    data: dict[str, Any] = Field(default_factory=dict)
    tool_calls: list[AiToolTrace] = Field(default_factory=list)
