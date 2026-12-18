import os
import time
from typing import Any
import httpx
from guardrails.safety import redact_dict
from orchestration.models import AiToolTrace, ToolCallStatus


class BackendToolClient:
    """
    Authorized tool bridge into Spring Boot `/internal/ai/tools/**`.
    Enforces timeouts, idempotency keys, and PII redaction in traces.
    """

    def __init__(
        self,
        base_url: str | None = None,
        service_token: str | None = None,
        timeout_sec: float = 10.0,
        client: httpx.Client | None = None,
    ) -> None:
        self.base_url = (base_url or os.getenv("BACKEND_BASE_URL", "http://localhost:8080")).rstrip("/")
        self.service_token = service_token or os.getenv("AI_SERVICE_TOKEN", "dev-only-ai-service-token-change-in-prod")
        self.timeout_sec = timeout_sec
        self._injected_client = client

    def invoke(
        self,
        agent_name: str,
        mcp_server: str,
        tool_name: str,
        method: str,
        path: str,
        org_id: str,
        user_id: str,
        payload: dict[str, Any] | None = None,
        params: dict[str, Any] | None = None,
        idempotency_key: str | None = None,
    ) -> tuple[bool, dict[str, Any], AiToolTrace]:
        start = time.monotonic()
        headers = {
            "X-AI-Service-Token": self.service_token,
            "X-Org-Id": org_id,
            "X-User-Id": user_id,
        }
        if idempotency_key:
            headers["Idempotency-Key"] = idempotency_key

        raw_args = payload or params or {}
        redacted_args = redact_dict(raw_args)

        try:
            if self._injected_client is not None:
                resp = self._injected_client.request(
                    method, f"{self.base_url}{path}", json=payload, params=params, headers=headers, timeout=self.timeout_sec
                )
            else:
                with httpx.Client(timeout=self.timeout_sec) as http:
                    resp = http.request(method, f"{self.base_url}{path}", json=payload, params=params, headers=headers)

            duration_ms = int((time.monotonic() - start) * 1000)
            body = resp.json() if resp.content else {}

            if resp.status_code < 400 and body.get("success", True):
                data = body.get("data", body)
                summary = data if isinstance(data, dict) else {"count": len(data) if isinstance(data, list) else 1}
                trace = AiToolTrace(
                    agentName=agent_name,
                    mcpServer=mcp_server,
                    toolName=tool_name,
                    arguments=redacted_args,
                    resultSummary=summary,
                    status=ToolCallStatus.SUCCESS,
                    idempotencyKey=idempotency_key,
                    durationMs=duration_ms,
                )
                return True, body, trace

            err_msg = (body.get("error") or {}).get("message") or f"HTTP {resp.status_code}"
            status = ToolCallStatus.BLOCKED_BY_APPROVAL if resp.status_code == 403 else ToolCallStatus.FAILED
            trace = AiToolTrace(
                agentName=agent_name,
                mcpServer=mcp_server,
                toolName=tool_name,
                arguments=redacted_args,
                resultSummary={"error": err_msg, "httpStatus": resp.status_code},
                status=status,
                idempotencyKey=idempotency_key,
                durationMs=duration_ms,
            )
            return False, {"error": err_msg, "httpStatus": resp.status_code}, trace

        except httpx.TimeoutException:
            duration_ms = int((time.monotonic() - start) * 1000)
            trace = AiToolTrace(
                agentName=agent_name,
                mcpServer=mcp_server,
                toolName=tool_name,
                arguments=redacted_args,
                resultSummary={"error": "Tool call timed out"},
                status=ToolCallStatus.TIMEOUT,
                idempotencyKey=idempotency_key,
                durationMs=duration_ms,
            )
            return False, {"error": "Tool call timed out"}, trace
        except Exception as exc:
            duration_ms = int((time.monotonic() - start) * 1000)
            trace = AiToolTrace(
                agentName=agent_name,
                mcpServer=mcp_server,
                toolName=tool_name,
                arguments=redacted_args,
                resultSummary={"error": str(exc)},
                status=ToolCallStatus.FAILED,
                idempotencyKey=idempotency_key,
                durationMs=duration_ms,
            )
            return False, {"error": str(exc)}, trace
