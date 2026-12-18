from memory.execution_memory import ExecutionMemory
from orchestration.models import AgentResult, AiToolTrace, ToolCallStatus


class DocumentAgent:
    NAME = "DOCUMENT_AGENT"

    def run(self, entities: dict, memory: ExecutionMemory) -> AgentResult:
        emp = (memory.artifacts.get("onboarding_started") or {}).get("employee")
        required_docs = ["GOVERNMENT_ID", "TAX_FORM", "OFFER_LETTER"]
        trace = AiToolTrace(
            agentName=self.NAME,
            mcpServer="document-mcp",
            toolName="generate_document_checklist",
            arguments={"employeeCode": emp["employeeCode"] if emp else "REQUEST"},
            resultSummary={
                "requiredDocuments": required_docs,
                "legalVerificationClaimed": False,
                "autoRejectAllowed": False,
            },
            status=ToolCallStatus.SUCCESS,
            idempotencyKey=f"doc-check-{memory.execution_id}",
            durationMs=2,
        )
        return AgentResult(
            agent_name=self.NAME,
            success=True,
            summary=f"Generated document checklist ({', '.join(required_docs)}). Automated checks do not substitute legal identity verification.",
            data={"requiredDocuments": required_docs},
            tool_calls=[trace],
        )
