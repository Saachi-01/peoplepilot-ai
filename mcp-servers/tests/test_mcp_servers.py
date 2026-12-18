import asyncio
import importlib.util
import json
from pathlib import Path
from uuid import uuid4
import httpx
import pytest
from mcp.server.mcpserver.exceptions import ToolError

from shared.mcp_runtime import McpBackendClient

MCP_ROOT = Path(__file__).resolve().parents[1]
VALID_TOKEN = "test-mcp-token-secret"
ORG_ID = str(uuid4())
USER_ID = str(uuid4())


def _load_server_module(folder_name: str):
    path = MCP_ROOT / folder_name / "server.py"
    spec = importlib.util.spec_from_file_location(f"{folder_name}_server", path)
    assert spec and spec.loader
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


def _ctx(token: str = VALID_TOKEN) -> dict:
    return {"organization_id": ORG_ID, "user_id": USER_ID, "auth_token": token}


def _call_tool_json(server, name: str, arguments: dict) -> dict:
    result = asyncio.run(server.call_tool(name, {"args": arguments}))
    return json.loads(result.content[0].text)


def test_all_six_mcp_servers_expose_exact_required_tools():
    expected = {
        "hr-database-mcp": {
            "create_employee", "get_employee", "update_employee", "search_employees",
            "get_employee_status", "get_onboarding_status", "get_offboarding_status",
        },
        "email-mcp": {"create_email_draft", "send_email", "send_reminder", "get_email_status"},
        "calendar-mcp": {"check_calendar_availability", "create_calendar_event", "reschedule_event", "cancel_event"},
        "document-mcp": {"generate_document", "upload_document", "retrieve_document", "classify_document", "get_document_status"},
        "it-operations-mcp": {
            "create_it_ticket", "request_laptop_allocation", "request_email_account",
            "request_software_access", "create_asset_return_request",
            "request_account_deactivation", "get_it_ticket_status",
        },
        "task-management-mcp": {"create_task", "assign_task", "update_task_status", "get_pending_tasks", "get_overdue_tasks"},
    }

    for folder, required_tools in expected.items():
        mod = _load_server_module(folder)
        server = mod.build_server(McpBackendClient(folder, expected_token=VALID_TOKEN))
        tools = asyncio.run(server.list_tools())
        names = {t.name for t in tools}
        assert names == required_tools, f"Tool mismatch in {folder}: {names} != {required_tools}"
        for tool in tools:
            assert tool.input_schema is not None


def test_mcp_auth_schema_validation_idempotency_and_retries():
    calls = 0

    def handler(request: httpx.Request) -> httpx.Response:
        nonlocal calls
        calls += 1
        if calls == 1:
            return httpx.Response(503, json={"success": False, "error": {"message": "Temporary outage"}})
        body = json.loads(request.content)
        return httpx.Response(201, json={"success": True, "data": {
            "id": str(uuid4()),
            "employeeCode": body["employeeCode"],
            "fullName": body["fullName"],
        }})

    hr_mod = _load_server_module("hr-database-mcp")
    client = McpBackendClient(
        "hr-database-mcp",
        expected_token=VALID_TOKEN,
        max_retries=2,
        client=httpx.Client(transport=httpx.MockTransport(handler)),
    )
    server = hr_mod.build_server(client)

    # 1. Invalid MCP token rejected without hitting backend
    unauth = _call_tool_json(server, "search_employees", {"context": _ctx("wrong-token-123")})
    assert unauth["ok"] is False
    assert unauth["error_code"] == "MCP_UNAUTHORIZED"
    assert calls == 0

    # 2. Invalid schema argument (bad email) rejected by Pydantic validation
    with pytest.raises(ToolError):
        _call_tool_json(server, "create_employee", {
            "context": _ctx(),
            "employee_code": "EMP-701",
            "full_name": "Rahul Sharma",
            "email": "not-an-email",
            "designation": "Developer",
            "joining_date": "2026-12-30",
            "idempotency_key": "key-bad",
        })

    # 3. Transient 503 retries safely with idempotency key, then replay hits local cache without extra HTTP calls
    payload = {
        "context": _ctx(),
        "employee_code": "EMP-701",
        "full_name": "Rahul Sharma",
        "email": "rahul@acme.io",
        "designation": "Backend Developer",
        "joining_date": "2026-12-30",
        "idempotency_key": "key-create-701",
    }
    res1 = _call_tool_json(server, "create_employee", payload)
    assert res1["ok"] is True
    assert res1["data"]["employeeCode"] == "EMP-701"
    assert calls == 2  # 1 transient 503 + 1 retry success

    res2 = _call_tool_json(server, "create_employee", payload)
    assert res2["ok"] is True
    assert calls == 2  # Replayed from idempotency cache, zero duplicate HTTP requests


def test_mcp_timeout_approval_gate_and_document_safety():
    # Timeout handling
    def timeout_handler(request: httpx.Request) -> httpx.Response:
        raise httpx.ReadTimeout("Simulated timeout")

    cal_mod = _load_server_module("calendar-mcp")
    cal_server = cal_mod.build_server(McpBackendClient(
        "calendar-mcp",
        expected_token=VALID_TOKEN,
        max_retries=0,
        client=httpx.Client(transport=httpx.MockTransport(timeout_handler)),
    ))
    timeout_res = _call_tool_json(cal_server, "check_calendar_availability", {
        "context": _ctx(),
        "date": "2026-12-28",
    })
    assert timeout_res["ok"] is False
    assert timeout_res["status"] == "TIMEOUT"

    # Email approval gate surfaced cleanly
    def approval_handler(request: httpx.Request) -> httpx.Response:
        return httpx.Response(403, json={"success": False, "error": {
            "code": "FORBIDDEN",
            "message": "Sending external email via MCP requires an APPROVED EXTERNAL_EMAIL_SEND approval",
        }})

    email_mod = _load_server_module("email-mcp")
    email_server = email_mod.build_server(McpBackendClient(
        "email-mcp",
        expected_token=VALID_TOKEN,
        client=httpx.Client(transport=httpx.MockTransport(approval_handler)),
    ))
    email_res = _call_tool_json(email_server, "send_email", {
        "context": _ctx(),
        "recipient_email": "rahul@acme.io",
        "template_name": "WELCOME_EMAIL",
        "idempotency_key": "send-1",
    })
    assert email_res["ok"] is False
    assert email_res["status"] == "APPROVAL_REQUIRED"

    # Document classification never claims legal identity verification
    doc_mod = _load_server_module("document-mcp")
    doc_server = doc_mod.build_server(McpBackendClient("document-mcp", expected_token=VALID_TOKEN))
    doc_res = _call_tool_json(doc_server, "classify_document", {
        "context": _ctx(),
        "file_name": "passport_scan.pdf",
        "extracted_text": "Republic of India Passport sample text",
    })
    assert doc_res["ok"] is True
    assert doc_res["data"]["classifiedType"] == "GOVERNMENT_ID"
    assert doc_res["data"]["legalIdentityVerified"] is False
    assert doc_res["data"]["requiresHumanReview"] is True
