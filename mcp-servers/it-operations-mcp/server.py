import json
import sys
from pathlib import Path
from uuid import UUID
from mcp.server.mcpserver import MCPServer
from pydantic import BaseModel, Field

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from shared.mcp_runtime import CallerContext, McpBackendClient  # noqa: E402


class CreateTicketInput(BaseModel):
    context: CallerContext
    employee_id: UUID
    ticket_type: str = Field(..., min_length=2, max_length=50)
    workflow_type: str | None = None
    workflow_id: UUID | None = None
    details: dict[str, str] = Field(default_factory=dict)
    idempotency_key: str = Field(..., min_length=4)


class LaptopRequestInput(BaseModel):
    context: CallerContext
    employee_id: UUID
    workflow_id: UUID | None = None
    hardware_profile: str = "Standard Developer Laptop"
    idempotency_key: str = Field(..., min_length=4)


class EmailAccountRequestInput(BaseModel):
    context: CallerContext
    employee_id: UUID
    workflow_id: UUID | None = None
    requested_address: str = Field(..., min_length=5)
    idempotency_key: str = Field(..., min_length=4)


class SoftwareAccessInput(BaseModel):
    context: CallerContext
    employee_id: UUID
    applications: list[str] = Field(..., min_length=1)
    idempotency_key: str = Field(..., min_length=4)


class AssetReturnInput(BaseModel):
    context: CallerContext
    employee_id: UUID
    workflow_id: UUID | None = None
    idempotency_key: str = Field(..., min_length=4)


class DeactivationRequestInput(BaseModel):
    context: CallerContext
    employee_id: UUID
    workflow_id: UUID | None = None
    reason: str = Field(..., min_length=5)
    idempotency_key: str = Field(..., min_length=4)


class TicketStatusInput(BaseModel):
    context: CallerContext
    ticket_id: UUID


def build_server(client: McpBackendClient | None = None) -> MCPServer:
    mcp = MCPServer("it-operations-mcp")
    backend = client or McpBackendClient("it-operations-mcp")

    def _submit(ctx: CallerContext, tool: str, employee_id: UUID, ticket_type: str, details: dict, idemp: str,
                workflow_type: str | None = None, workflow_id: UUID | None = None) -> dict:
        return backend.call(
            ctx,
            tool,
            "POST",
            "/internal/mcp/it/tickets",
            payload={
                "employeeId": str(employee_id),
                "workflowType": workflow_type,
                "workflowId": str(workflow_id) if workflow_id else None,
                "ticketType": ticket_type,
                "detailsJson": json.dumps(details),
                "idempotencyKey": idemp,
            },
            idempotency_key=idemp,
        )

    @mcp.tool(description="Create a general IT operations ticket.")
    def create_it_ticket(args: CreateTicketInput) -> dict:
        return _submit(args.context, "create_it_ticket", args.employee_id, args.ticket_type, args.details,
                       args.idempotency_key, args.workflow_type, args.workflow_id)

    @mcp.tool(description="Request laptop allocation for an onboarding employee.")
    def request_laptop_allocation(args: LaptopRequestInput) -> dict:
        return _submit(args.context, "request_laptop_allocation", args.employee_id, "LAPTOP",
                       {"hardwareProfile": args.hardware_profile}, args.idempotency_key, "ONBOARDING", args.workflow_id)

    @mcp.tool(description="Request corporate email account provisioning.")
    def request_email_account(args: EmailAccountRequestInput) -> dict:
        return _submit(args.context, "request_email_account", args.employee_id, "EMAIL",
                       {"requestedAddress": args.requested_address}, args.idempotency_key, "ONBOARDING", args.workflow_id)

    @mcp.tool(description="Request software application access.")
    def request_software_access(args: SoftwareAccessInput) -> dict:
        return _submit(args.context, "request_software_access", args.employee_id, "SOFTWARE",
                       {"applications": args.applications}, args.idempotency_key)

    @mcp.tool(description="Create an IT asset return request for an offboarding employee.")
    def create_asset_return_request(args: AssetReturnInput) -> dict:
        return _submit(args.context, "create_asset_return_request", args.employee_id, "ASSET_RETURN",
                       {"action": "collect_all_assigned_hardware"}, args.idempotency_key, "OFFBOARDING", args.workflow_id)

    @mcp.tool(description="Request account deactivation (always creates PENDING approval; never auto-deactivates).")
    def request_account_deactivation(args: DeactivationRequestInput) -> dict:
        return _submit(args.context, "request_account_deactivation", args.employee_id, "ACCOUNT_DEACTIVATION",
                       {"reason": args.reason}, args.idempotency_key, "OFFBOARDING", args.workflow_id)

    @mcp.tool(description="Retrieve IT ticket status by UUID.")
    def get_it_ticket_status(args: TicketStatusInput) -> dict:
        return backend.call(args.context, "get_it_ticket_status", "GET", f"/internal/mcp/it/tickets/{args.ticket_id}")

    return mcp


if __name__ == "__main__":
    transport = "streamable-http" if "--http" in sys.argv else "stdio"
    build_server().run(transport=transport)
