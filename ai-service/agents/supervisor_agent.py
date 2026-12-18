import json
from agents.communication_agent import CommunicationAgent
from agents.document_agent import DocumentAgent
from agents.hr_knowledge_agent import HrKnowledgeAgent
from agents.it_operations_agent import ItOperationsAgent
from agents.offboarding_agent import OffboardingAgent
from agents.onboarding_agent import OnboardingAgent
from guardrails.safety import PromptInjectionError, validate_safe_prompt
from memory.execution_memory import ExecutionMemory
from orchestration.llm_client import LlmPlannerClient
from orchestration.models import (
    AgentExecutionStatus,
    AiOrchestrationCommand,
    AiOrchestrationResult,
    AiToolTrace,
)
from tools.backend_tool_client import BackendToolClient


class SupervisorAgent:
    NAME = "HR_SUPERVISOR_AGENT"

    def __init__(
        self,
        planner: LlmPlannerClient | None = None,
        tool_client: BackendToolClient | None = None,
    ) -> None:
        self.planner = planner or LlmPlannerClient()
        self.tool_client = tool_client or BackendToolClient()
        self.onboarding_agent = OnboardingAgent()
        self.offboarding_agent = OffboardingAgent()
        self.document_agent = DocumentAgent()
        self.it_ops_agent = ItOperationsAgent()
        self.comm_agent = CommunicationAgent()
        self.knowledge_agent = HrKnowledgeAgent()

    def execute(self, cmd: AiOrchestrationCommand) -> AiOrchestrationResult:
        try:
            validate_safe_prompt(cmd.prompt)
        except PromptInjectionError as exc:
            return AiOrchestrationResult(
                agentName=self.NAME,
                status=AgentExecutionStatus.FAILED,
                executionPlanJson=json.dumps({"blocked": True}),
                currentStep="GUARDRAIL_BLOCKED",
                summary=str(exc),
                errorMessage=str(exc),
                toolCalls=[],
            )

        plan = self.planner.plan_request(cmd.prompt, cmd.workflowHint)
        intent = plan.get("intent", "STATUS_QUERY")
        entities = plan.get("extracted_entities", {})
        plan_json = json.dumps(plan)

        memory = ExecutionMemory(
            execution_id=cmd.executionId,
            organization_id=cmd.organizationId,
            user_id=cmd.userId,
            user_roles=cmd.roles,
        )

        all_traces: list[AiToolTrace] = []
        summaries: list[str] = []
        awaiting_approval = False

        if intent == "ONBOARDING":
            res = self.onboarding_agent.run(entities, memory, self.tool_client)
            all_traces.extend(res.tool_calls)
            summaries.append(res.summary)
            if not res.success:
                return self._failed(plan_json, "ONBOARDING_DELEGATION", res.summary, res.error, all_traces)

            if "onboarding_started" in memory.artifacts:
                doc_res = self.document_agent.run(entities, memory)
                all_traces.extend(doc_res.tool_calls)
                summaries.append(doc_res.summary)

                it_res = self.it_ops_agent.run(intent, memory)
                all_traces.extend(it_res.tool_calls)
                summaries.append(it_res.summary)

                comm_res = self.comm_agent.run(intent, memory, self.tool_client)
                all_traces.extend(comm_res.tool_calls)
                summaries.append(comm_res.summary)

        elif intent == "OFFBOARDING":
            res = self.offboarding_agent.run(entities, memory, self.tool_client)
            all_traces.extend(res.tool_calls)
            summaries.append(res.summary)
            if not res.success:
                return self._failed(plan_json, "OFFBOARDING_DELEGATION", res.summary, res.error, all_traces)
            awaiting_approval = res.awaiting_approval

            it_res = self.it_ops_agent.run(intent, memory)
            all_traces.extend(it_res.tool_calls)
            summaries.append(it_res.summary)

        elif intent == "DOCUMENT_REVIEW":
            doc_res = self.document_agent.run(entities, memory)
            all_traces.extend(doc_res.tool_calls)
            summaries.append(doc_res.summary)

        elif intent == "POLICY_QA":
            rag_res = self.knowledge_agent.run(entities, memory, self.tool_client)
            all_traces.extend(rag_res.tool_calls)
            summaries.append(rag_res.summary)
            if not rag_res.success:
                return self._failed(plan_json, "HR_KNOWLEDGE_RAG", rag_res.summary, rag_res.error, all_traces)

        elif intent == "COMMUNICATION":
            comm_res = self.comm_agent.run(intent, memory, self.tool_client)
            all_traces.extend(comm_res.tool_calls)
            summaries.append(comm_res.summary)
            if not comm_res.success:
                return self._failed(plan_json, "COMMUNICATION_DELEGATION", comm_res.summary, comm_res.error, all_traces)

        else:
            res = self.onboarding_agent.run({}, memory, self.tool_client)
            all_traces.extend(res.tool_calls)
            summaries.append(res.summary)
            if not res.success:
                return self._failed(plan_json, "STATUS_QUERY", res.summary, res.error, all_traces)

        final_status = AgentExecutionStatus.AWAITING_APPROVAL if awaiting_approval else AgentExecutionStatus.COMPLETED
        current_step = "AWAITING_HUMAN_APPROVAL" if awaiting_approval else "COMPLETED"
        return AiOrchestrationResult(
            agentName=self.NAME,
            status=final_status,
            executionPlanJson=plan_json,
            currentStep=current_step,
            summary=" ".join(summaries),
            toolCalls=all_traces,
        )

    def _failed(
        self,
        plan_json: str,
        step: str,
        summary: str,
        error: str | None,
        traces: list[AiToolTrace],
    ) -> AiOrchestrationResult:
        return AiOrchestrationResult(
            agentName=self.NAME,
            status=AgentExecutionStatus.FAILED,
            executionPlanJson=plan_json,
            currentStep=step,
            summary=summary,
            errorMessage=error,
            toolCalls=traces,
        )
