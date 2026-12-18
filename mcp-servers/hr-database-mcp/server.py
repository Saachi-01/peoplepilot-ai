import sys
from pathlib import Path
from typing import Literal
from uuid import UUID
from mcp.server.mcpserver import MCPServer
from pydantic import BaseModel, EmailStr, Field

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from shared.mcp_runtime import CallerContext, McpBackendClient  # noqa: E402


class CreateEmployeeInput(BaseModel):
    context: CallerContext
    employee_code: str = Field(..., min_length=2, max_length=50)
    full_name: str = Field(..., min_length=2, max_length=150)
    email: EmailStr
    designation: str = Field(..., min_length=2, max_length=120)
    joining_date: str = Field(..., pattern=r"^\d{4}-\d{2}-\d{2}$")
    employment_type: Literal["FULL_TIME", "PART_TIME", "CONTRACT", "INTERN"] = "FULL_TIME"
    department_id: UUID | None = None
    location: str | None = None
    idempotency_key: str = Field(..., min_length=4)


class EmployeeLookupInput(BaseModel):
    context: CallerContext
    employee_id: UUID


class UpdateEmployeeInput(BaseModel):
    context: CallerContext
    employee_id: UUID
    full_name: str = Field(..., min_length=2, max_length=150)
    email: EmailStr
    designation: str = Field(..., min_length=2, max_length=120)
    joining_date: str = Field(..., pattern=r"^\d{4}-\d{2}-\d{2}$")
    employment_type: Literal["FULL_TIME", "PART_TIME", "CONTRACT", "INTERN"] = "FULL_TIME"
    lifecycle_status: str | None = None
    version: int = Field(..., ge=0)


class SearchEmployeesInput(BaseModel):
    context: CallerContext
    search: str | None = None
    status: str | None = None


class WorkflowStatusInput(BaseModel):
    context: CallerContext


def build_server(client: McpBackendClient | None = None) -> MCPServer:
    mcp = MCPServer("hr-database-mcp")
    backend = client or McpBackendClient("hr-database-mcp")

    @mcp.tool(description="Create a new employee record through the authorized HR service.")
    def create_employee(args: CreateEmployeeInput) -> dict:
        return backend.call(
            args.context,
            "create_employee",
            "POST",
            "/internal/mcp/hr/employees",
            payload={
                "employeeCode": args.employee_code,
                "fullName": args.full_name,
                "email": str(args.email),
                "designation": args.designation,
                "joiningDate": args.joining_date,
                "employmentType": args.employment_type,
                "departmentId": str(args.department_id) if args.department_id else None,
                "location": args.location,
            },
            idempotency_key=args.idempotency_key,
        )

    @mcp.tool(description="Retrieve an employee record by UUID within caller organization.")
    def get_employee(args: EmployeeLookupInput) -> dict:
        return backend.call(args.context, "get_employee", "GET", f"/internal/mcp/hr/employees/{args.employee_id}")

    @mcp.tool(description="Update an employee record with optimistic locking version.")
    def update_employee(args: UpdateEmployeeInput) -> dict:
        return backend.call(
            args.context,
            "update_employee",
            "PUT",
            f"/internal/mcp/hr/employees/{args.employee_id}",
            payload={
                "fullName": args.full_name,
                "email": str(args.email),
                "designation": args.designation,
                "joiningDate": args.joining_date,
                "employmentType": args.employment_type,
                "lifecycleStatus": args.lifecycle_status,
                "version": args.version,
            },
        )

    @mcp.tool(description="Search employees scoped to caller organization and RBAC.")
    def search_employees(args: SearchEmployeesInput) -> dict:
        params: dict[str, str] = {}
        if args.search:
            params["search"] = args.search
        if args.status:
            params["status"] = args.status
        return backend.call(args.context, "search_employees", "GET", "/internal/mcp/hr/employees/search", params=params)

    @mcp.tool(description="Get lifecycle status of an employee.")
    def get_employee_status(args: EmployeeLookupInput) -> dict:
        res = backend.call(args.context, "get_employee_status", "GET", f"/internal/mcp/hr/employees/{args.employee_id}")
        if res["ok"] and isinstance(res["data"], dict):
            res["data"] = {
                "employeeId": res["data"].get("id"),
                "employeeCode": res["data"].get("employeeCode"),
                "lifecycleStatus": res["data"].get("lifecycleStatus"),
            }
        return res

    @mcp.tool(description="Get onboarding workflows status list visible to caller.")
    def get_onboarding_status(args: WorkflowStatusInput) -> dict:
        return backend.call(args.context, "get_onboarding_status", "GET", "/internal/mcp/hr/onboarding/status")

    @mcp.tool(description="Get offboarding workflows status list visible to caller.")
    def get_offboarding_status(args: WorkflowStatusInput) -> dict:
        return backend.call(args.context, "get_offboarding_status", "GET", "/internal/mcp/hr/offboarding/status")

    return mcp


if __name__ == "__main__":
    transport = "streamable-http" if "--http" in sys.argv else "stdio"
    build_server().run(transport=transport)
