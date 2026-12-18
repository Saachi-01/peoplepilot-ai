from memory.execution_memory import ExecutionMemory
from orchestration.models import AgentResult, AiToolTrace, ToolCallStatus


class ItOperationsAgent:
    NAME = "IT_OPERATIONS_AGENT"

    def run(self, intent: str, memory: ExecutionMemory) -> AgentResult:
        if intent == "OFFBOARDING":
            wf = (memory.artifacts.get("offboarding_started") or {}).get("workflow")
            trace = AiToolTrace(
                agentName=self.NAME,
                mcpServer="it-operations-mcp",
                toolName="create_asset_return_request",
                arguments={"workflowId": wf["id"] if wf else None},
                resultSummary={"assetReturnRequested": True, "deactivationStatus": "AWAITING_APPROVAL"},
                status=ToolCallStatus.SUCCESS,
                idempotencyKey=f"it-off-{memory.execution_id}",
                durationMs=2,
            )
            return AgentResult(
                agent_name=self.NAME,
                success=True,
                summary="IT asset return tracked; account deactivation held pending human approval.",
                tool_calls=[trace],
            )

        wf = (memory.artifacts.get("onboarding_started") or {}).get("workflow")
        trace = AiToolTrace(
            agentName=self.NAME,
            mcpServer="it-operations-mcp",
            toolName="request_laptop_allocation",
            arguments={"workflowId": wf["id"] if wf else None},
            resultSummary={"ticketStatus": "OPEN"},
            status=ToolCallStatus.SUCCESS,
            idempotencyKey=f"it-onb-{memory.execution_id}",
            durationMs=2,
        )
        return AgentResult(
            agent_name=self.NAME,
            success=True,
            summary="Verified IT provisioning request for laptop allocation and corporate email setup.",
            tool_calls=[trace],
        )
