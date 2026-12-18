import httpx
from agents.supervisor_agent import SupervisorAgent
from orchestration.models import AgentExecutionStatus, AiOrchestrationCommand
from tools.backend_tool_client import BackendToolClient


def test_hr_knowledge_agent_cites_approved_sources():
    def handler(request: httpx.Request) -> httpx.Response:
        if request.url.path == "/internal/ai/tools/knowledge/search":
            return httpx.Response(200, json={"success": True, "data": [{
                "title": "[DEMO] Annual & Sick Leave Policy",
                "category": "LEAVE_POLICY",
                "sourceFile": "demo-leave-policy.md",
                "contentChunk": "Full-time employees receive 20 days of paid annual leave per year.",
                "relevanceScore": 0.9,
            }]})
        return httpx.Response(404, json={"success": False})

    supervisor = SupervisorAgent(tool_client=BackendToolClient(client=httpx.Client(transport=httpx.MockTransport(handler))))
    res = supervisor.execute(AiOrchestrationCommand(
        executionId="rag-1",
        organizationId="org-1",
        userId="u-1",
        roles=["EMPLOYEE"],
        prompt="What is our annual leave policy?",
    ))

    assert res.status == AgentExecutionStatus.COMPLETED
    assert "20 days" in res.summary
    assert "[Source: [DEMO] Annual & Sick Leave Policy" in res.summary


def test_hr_knowledge_agent_refuses_to_invent_missing_policy():
    def handler(request: httpx.Request) -> httpx.Response:
        return httpx.Response(200, json={"success": True, "data": []})

    supervisor = SupervisorAgent(tool_client=BackendToolClient(client=httpx.Client(transport=httpx.MockTransport(handler))))
    res = supervisor.execute(AiOrchestrationCommand(
        executionId="rag-2",
        organizationId="org-1",
        userId="u-1",
        roles=["EMPLOYEE"],
        prompt="What is the company sabbatical policy for yacht travel?",
    ))

    assert res.status == AgentExecutionStatus.COMPLETED
    assert "cannot invent" in res.summary.lower()
    assert "hr" in res.summary.lower()


def test_supervisor_handles_natural_language_onboarding_status_query():
    def handler(request: httpx.Request) -> httpx.Response:
        if request.url.path == "/internal/ai/tools/onboarding/status":
            return httpx.Response(200, json={"success": True, "data": [
                {"id": "w1", "employeeName": "Rahul Sharma", "status": "IN_PROGRESS", "progressPercent": 50},
                {"id": "w2", "employeeName": "Ananya Verma", "status": "COMPLETED", "progressPercent": 100},
            ]})
        return httpx.Response(404, json={"success": False})

    supervisor = SupervisorAgent(tool_client=BackendToolClient(client=httpx.Client(transport=httpx.MockTransport(handler))))
    res = supervisor.execute(AiOrchestrationCommand(
        executionId="status-1",
        organizationId="org-1",
        userId="u-1",
        roles=["HR_ADMIN"],
        prompt="Show all employees whose onboarding is incomplete.",
    ))

    assert res.status == AgentExecutionStatus.COMPLETED
    assert "Rahul Sharma" in res.summary
    assert "1 active/incomplete" in res.summary
