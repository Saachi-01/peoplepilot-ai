import sys
from pathlib import Path
from uuid import UUID
from mcp.server.mcpserver import MCPServer
from pydantic import BaseModel, EmailStr, Field

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from shared.mcp_runtime import CallerContext, McpBackendClient  # noqa: E402


class EmailDraftInput(BaseModel):
    context: CallerContext
    recipient_email: EmailStr
    template_name: str = Field(..., min_length=2, max_length=80)
    variables: dict[str, str] = Field(default_factory=dict)
    idempotency_key: str = Field(..., min_length=4)


class SendEmailInput(BaseModel):
    context: CallerContext
    recipient_email: EmailStr
    template_name: str = Field(..., min_length=2, max_length=80)
    variables: dict[str, str] = Field(default_factory=dict)
    approval_target_id: UUID | None = None
    idempotency_key: str = Field(..., min_length=4)


class SendReminderInput(BaseModel):
    context: CallerContext
    recipient_email: EmailStr
    employee_name: str = Field(..., min_length=2)
    joining_date: str = ""
    approval_target_id: UUID | None = None
    idempotency_key: str = Field(..., min_length=4)


class EmailStatusInput(BaseModel):
    context: CallerContext
    email_log_id: UUID


def build_server(client: McpBackendClient | None = None) -> MCPServer:
    mcp = MCPServer("email-mcp")
    backend = client or McpBackendClient("email-mcp")

    @mcp.tool(description="Create a templated email draft via the demo/configured email provider.")
    def create_email_draft(args: EmailDraftInput) -> dict:
        return backend.call(
            args.context,
            "create_email_draft",
            "POST",
            "/internal/mcp/email/draft",
            payload={
                "recipientEmail": str(args.recipient_email),
                "templateName": args.template_name,
                "variables": args.variables,
                "idempotencyKey": args.idempotency_key,
            },
            idempotency_key=args.idempotency_key,
        )

    @mcp.tool(description="Send a templated email (requires APPROVED EXTERNAL_EMAIL_SEND approval).")
    def send_email(args: SendEmailInput) -> dict:
        return backend.call(
            args.context,
            "send_email",
            "POST",
            "/internal/mcp/email/send",
            payload={
                "recipientEmail": str(args.recipient_email),
                "templateName": args.template_name,
                "variables": args.variables,
                "approvalTargetId": str(args.approval_target_id) if args.approval_target_id else None,
                "idempotencyKey": args.idempotency_key,
            },
            idempotency_key=args.idempotency_key,
        )

    @mcp.tool(description="Send a document/task reminder email (approval-gated).")
    def send_reminder(args: SendReminderInput) -> dict:
        return backend.call(
            args.context,
            "send_reminder",
            "POST",
            "/internal/mcp/email/send",
            payload={
                "recipientEmail": str(args.recipient_email),
                "templateName": "DOCUMENT_REMINDER",
                "variables": {"employeeName": args.employee_name, "joiningDate": args.joining_date},
                "approvalTargetId": str(args.approval_target_id) if args.approval_target_id else None,
                "idempotencyKey": args.idempotency_key,
            },
            idempotency_key=args.idempotency_key,
        )

    @mcp.tool(description="Check delivery/draft status of an email log record.")
    def get_email_status(args: EmailStatusInput) -> dict:
        return backend.call(args.context, "get_email_status", "GET", f"/internal/mcp/email/{args.email_log_id}/status")

    return mcp


if __name__ == "__main__":
    transport = "streamable-http" if "--http" in sys.argv else "stdio"
    build_server().run(transport=transport)
