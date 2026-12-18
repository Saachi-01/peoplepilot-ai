import hmac
import logging
import os
import re
import time
from typing import Any
from uuid import UUID
import httpx
from pydantic import BaseModel, Field, field_validator

logger = logging.getLogger("peoplepilot.mcp")
logging.basicConfig(level=logging.INFO)

SENSITIVE_KEYS = {"password", "token", "secret", "auth_token", "apikey", "phone", "ssn"}


def redact_args(data: dict[str, Any]) -> dict[str, Any]:
    out: dict[str, Any] = {}
    for k, v in data.items():
        norm = re.sub(r"[^a-z0-9_]", "", k.lower())
        out[k] = "[REDACTED]" if norm in SENSITIVE_KEYS else v
    return out


class CallerContext(BaseModel):
    organization_id: str = Field(..., description="Tenant organization UUID")
    user_id: str = Field(..., description="Authenticated caller user UUID")
    auth_token: str = Field(..., min_length=8, description="MCP client authentication token")

    @field_validator("organization_id", "user_id")
    @classmethod
    def validate_uuid(cls, value: str) -> str:
        UUID(value)
        return value


class McpToolResponse(BaseModel):
    ok: bool
    status: str
    data: Any = None
    error_code: str | None = None
    error_message: str | None = None
    idempotency_key: str | None = None
    duration_ms: int = 0


class McpBackendClient:
    """
    Shared MCP execution client enforcing:
    1. MCP client token authentication (`X-MCP-Auth`)
    2. Caller UUID validation & backend RBAC delegation
    3. Per-request timeouts & bounded safe retries (only when idempotent)
    4. Local idempotency cache + structured error envelopes
    5. Redacted tool call logging
    """

    def __init__(
        self,
        server_name: str,
        base_url: str | None = None,
        expected_token: str | None = None,
        timeout_sec: float = 10.0,
        max_retries: int = 2,
        client: httpx.Client | None = None,
    ) -> None:
        self.server_name = server_name
        self.base_url = (base_url or os.getenv("BACKEND_BASE_URL", "http://localhost:8080")).rstrip("/")
        self.expected_token = expected_token or os.getenv("MCP_SERVICE_TOKEN", "dev-only-mcp-service-token-change-in-prod")
        self.timeout_sec = timeout_sec
        self.max_retries = max_retries
        self._injected_client = client
        self._idempotency_cache: dict[str, McpToolResponse] = {}

    def verify_client_auth(self, ctx: CallerContext) -> McpToolResponse | None:
        if not self.expected_token or not hmac.compare_digest(ctx.auth_token, self.expected_token):
            return McpToolResponse(
                ok=False,
                status="UNAUTHORIZED",
                error_code="MCP_UNAUTHORIZED",
                error_message="Invalid MCP client authentication token",
            )
        return None

    def call(
        self,
        ctx: CallerContext,
        tool_name: str,
        method: str,
        path: str,
        payload: dict[str, Any] | None = None,
        params: dict[str, Any] | None = None,
        idempotency_key: str | None = None,
    ) -> dict[str, Any]:
        start = time.monotonic()
        auth_err = self.verify_client_auth(ctx)
        if auth_err is not None:
            return auth_err.model_dump()

        cache_key = f"{ctx.organization_id}:{tool_name}:{idempotency_key}" if idempotency_key else None
        if cache_key and cache_key in self._idempotency_cache:
            cached = self._idempotency_cache[cache_key]
            logger.info("[%s] Idempotent replay tool=%s key=%s", self.server_name, tool_name, idempotency_key)
            return cached.model_dump()

        headers = {
            "X-MCP-Auth": ctx.auth_token,
            "X-Org-Id": ctx.organization_id,
            "X-User-Id": ctx.user_id,
        }
        if idempotency_key:
            headers["Idempotency-Key"] = idempotency_key

        can_retry = method.upper() == "GET" or bool(idempotency_key)
        attempts = (self.max_retries + 1) if can_retry else 1

        last_response: McpToolResponse | None = None
        for attempt in range(attempts):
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
                    result = McpToolResponse(
                        ok=True,
                        status="SUCCESS",
                        data=body.get("data", body),
                        idempotency_key=idempotency_key,
                        duration_ms=duration_ms,
                    )
                    if cache_key:
                        self._idempotency_cache[cache_key] = result
                    logger.info("[%s] tool=%s status=SUCCESS ms=%d args=%s",
                                self.server_name, tool_name, duration_ms, redact_args(payload or params or {}))
                    return result.model_dump()

                err = body.get("error") or {}
                err_code = err.get("code") or f"HTTP_{resp.status_code}"
                err_msg = err.get("message") or f"Backend returned status {resp.status_code}"
                status_str = "APPROVAL_REQUIRED" if resp.status_code == 403 and "approval" in err_msg.lower() else "FAILED"
                last_response = McpToolResponse(
                    ok=False,
                    status=status_str,
                    error_code=err_code,
                    error_message=err_msg,
                    idempotency_key=idempotency_key,
                    duration_ms=duration_ms,
                )
                # Retry only on 5xx transient server errors
                if resp.status_code < 500 or attempt == attempts - 1:
                    break
            except httpx.TimeoutException:
                duration_ms = int((time.monotonic() - start) * 1000)
                last_response = McpToolResponse(
                    ok=False,
                    status="TIMEOUT",
                    error_code="TIMEOUT",
                    error_message=f"Tool '{tool_name}' timed out after {self.timeout_sec}s",
                    idempotency_key=idempotency_key,
                    duration_ms=duration_ms,
                )
                if attempt == attempts - 1:
                    break
            except Exception as exc:
                duration_ms = int((time.monotonic() - start) * 1000)
                last_response = McpToolResponse(
                    ok=False,
                    status="FAILED",
                    error_code="MCP_INTERNAL_ERROR",
                    error_message=str(exc),
                    idempotency_key=idempotency_key,
                    duration_ms=duration_ms,
                )
                break

        assert last_response is not None
        logger.warning("[%s] tool=%s status=%s code=%s", self.server_name, tool_name, last_response.status, last_response.error_code)
        return last_response.model_dump()
