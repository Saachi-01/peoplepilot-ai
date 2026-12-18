import hmac
import os
from fastapi import FastAPI, Header, HTTPException
from agents.supervisor_agent import SupervisorAgent
from orchestration.models import AiOrchestrationCommand, AiOrchestrationResult

app = FastAPI(title="PeoplePilot AI Orchestration Service", version="0.1.0")
supervisor = SupervisorAgent()


def _verify_service_token(provided: str | None) -> None:
    expected = os.getenv("AI_SERVICE_TOKEN", "dev-only-ai-service-token-change-in-prod")
    if not provided or not expected or not hmac.compare_digest(provided, expected):
        raise HTTPException(status_code=401, detail="Invalid X-AI-Service-Token")


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "UP", "service": "peoplepilot-ai-service"}


@app.post("/v1/workflows/execute", response_model=AiOrchestrationResult)
def execute_workflow(
    command: AiOrchestrationCommand,
    x_ai_service_token: str | None = Header(default=None),
) -> AiOrchestrationResult:
    _verify_service_token(x_ai_service_token)
    return supervisor.execute(command)
