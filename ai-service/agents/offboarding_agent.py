from datetime import date, timedelta
from guardrails.safety import has_any_role
from memory.execution_memory import ExecutionMemory
from orchestration.models import AgentResult, AiToolTrace, ToolCallStatus
from tools.backend_tool_client import BackendToolClient


class OffboardingAgent:
    NAME = "OFFBOARDING_AGENT"

    def run(self, entities: dict, memory: ExecutionMemory, tools: BackendToolClient) -> AgentResult:
        traces: list[AiToolTrace] = []
        if not has_any_role(memory.user_roles, {"SUPER_ADMIN", "HR_ADMIN", "HR_MANAGER"}):
            return AgentResult(
                agent_name=self.NAME,
                success=False,
                summary="Unauthorized: only HR Administrators or HR Managers can initiate offboarding.",
                error="FORBIDDEN",
                tool_calls=traces,
            )

        emp_code = entities.get("employee_code")
        if not emp_code:
            return AgentResult(
                agent_name=self.NAME,
                success=False,
                summary="Employee code (e.g. EMP-102) is required to initiate offboarding.",
                error="MISSING_EMPLOYEE_CODE",
                tool_calls=traces,
            )

        ok_search, search_body, search_trace = tools.invoke(
            self.NAME, "hr-database-mcp", "search_employees",
            "GET", "/internal/ai/tools/employees/search",
            memory.organization_id, memory.user_id,
            params={"search": emp_code},
        )
        traces.append(search_trace)
        items = (search_body.get("data") or {}).get("items", []) if ok_search else []
        match = next((e for e in items if e.get("employeeCode", "").upper() == emp_code.upper()), None)
        if not match:
            return AgentResult(
                agent_name=self.NAME,
                success=False,
                summary=f"Employee {emp_code} was not found in your organization.",
                error="EMPLOYEE_NOT_FOUND",
                tool_calls=traces,
            )

        ok_off, off_body, off_trace = tools.invoke(
            self.NAME, "hr-database-mcp", "start_offboarding",
            "POST", "/internal/ai/tools/offboarding",
            memory.organization_id, memory.user_id,
            payload={
                "employeeId": match["id"],
                "exitType": "RESIGNATION",
                "exitReason": "Initiated via AI Supervisor request",
                "resignationDate": date.today().isoformat(),
                "lastWorkingDay": (date.today() + timedelta(days=14)).isoformat(),
            },
            idempotency_key=f"off-{memory.execution_id}",
        )
        traces.append(off_trace)
        if not ok_off:
            return AgentResult(agent_name=self.NAME, success=False, summary="Failed to initiate offboarding.", error=off_body.get("error"), tool_calls=traces)

        # Explicitly record that account deactivation is paused behind human approval
        traces.append(AiToolTrace(
            agentName=self.NAME,
            mcpServer="it-operations-mcp",
            toolName="request_account_deactivation",
            arguments={"employeeId": match["id"], "employeeCode": emp_code},
            resultSummary={"status": "AWAITING_HUMAN_APPROVAL", "note": "Account deactivation requires explicit human approval."},
            status=ToolCallStatus.BLOCKED_BY_APPROVAL,
            idempotencyKey=f"deact-gate-{memory.execution_id}",
            durationMs=1,
        ))

        wf = off_body["data"]
        memory.checkpoint("offboarding_started", {"workflow": wf})
        return AgentResult(
            agent_name=self.NAME,
            success=True,
            awaiting_approval=True,
            summary=f"Initiated offboarding for {match['fullName']} ({emp_code}). Account deactivation and final clearance are awaiting human approval.",
            data={"workflow": wf},
            tool_calls=traces,
        )
