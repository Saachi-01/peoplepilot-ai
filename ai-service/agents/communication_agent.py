from memory.execution_memory import ExecutionMemory
from orchestration.models import AgentResult, AiToolTrace
from tools.backend_tool_client import BackendToolClient


class CommunicationAgent:
    NAME = "COMMUNICATION_AGENT"

    def run(self, intent: str, memory: ExecutionMemory, tools: BackendToolClient) -> AgentResult:
        emp = (memory.artifacts.get("onboarding_started") or {}).get("employee")
        recipient = emp["email"] if emp else "hr-notifications@company.example"
        template = "EXIT_COMMUNICATION" if intent == "OFFBOARDING" else "WELCOME_EMAIL"
        variables = {
            "employeeName": emp["fullName"] if emp else "Team Member",
            "designation": emp["designation"] if emp else "Role",
            "joiningDate": emp["joiningDate"] if emp else "",
        }

        ok, body, trace = tools.invoke(
            self.NAME, "email-mcp", "create_email_draft",
            "POST", "/internal/ai/tools/email/draft",
            memory.organization_id, memory.user_id,
            payload={
                "recipientEmail": recipient,
                "templateName": template,
                "variables": variables,
                "idempotencyKey": f"email-{memory.execution_id}",
            },
            idempotency_key=f"email-{memory.execution_id}",
        )
        traces: list[AiToolTrace] = [trace]
        if not ok:
            return AgentResult(agent_name=self.NAME, success=False, summary="Failed to draft templated communication.", error=body.get("error"), tool_calls=traces)

        data = body.get("data") or {}
        return AgentResult(
            agent_name=self.NAME,
            success=True,
            summary=f"Drafted {template} communication ({data.get('status', 'DRAFT')}) via {data.get('providerMode', 'MOCK_DEMO_EMAIL')}.",
            data=data,
            tool_calls=traces,
        )
