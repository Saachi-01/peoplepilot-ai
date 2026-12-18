import sys
from datetime import date
from pathlib import Path
from typing import Literal
from uuid import UUID
from mcp.server.mcpserver import MCPServer
from pydantic import BaseModel, Field

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from shared.mcp_runtime import CallerContext, McpBackendClient  # noqa: E402


class CreateTaskInput(BaseModel):
    context: CallerContext
    workflow_type: Literal["ONBOARDING", "OFFBOARDING", "GENERAL"] = "GENERAL"
    workflow_id: UUID | None = None
    employee_id: UUID | None = None
    title: str = Field(..., min_length=2, max_length=200)
    description: str | None = None
    category: Literal["HR", "IT", "MANAGER", "DOCUMENT", "COMMUNICATION"] = "HR"
    mandatory: bool = True
    due_date: str | None = Field(default=None, pattern=r"^\d{4}-\d{2}-\d{2}$")
    assignee_user_id: UUID | None = None
    assignee_role: str | None = None
    idempotency_key: str = Field(..., min_length=4)


class AssignTaskInput(BaseModel):
    context: CallerContext
    workflow_type: Literal["ONBOARDING", "OFFBOARDING", "GENERAL"] = "GENERAL"
    employee_id: UUID | None = None
    title: str = Field(..., min_length=2, max_length=200)
    category: Literal["HR", "IT", "MANAGER", "DOCUMENT", "COMMUNICATION"] = "HR"
    assignee_user_id: UUID
    due_date: str | None = None
    idempotency_key: str = Field(..., min_length=4)


class UpdateTaskStatusInput(BaseModel):
    context: CallerContext
    task_id: UUID
    title: str = Field(..., min_length=2, max_length=200)
    category: Literal["HR", "IT", "MANAGER", "DOCUMENT", "COMMUNICATION"] = "HR"
    status: Literal["PENDING", "IN_PROGRESS", "COMPLETED", "CANCELLED"]
    mandatory: bool = True
    version: int = Field(..., ge=0)


class ListTasksInput(BaseModel):
    context: CallerContext


def build_server(client: McpBackendClient | None = None) -> MCPServer:
    mcp = MCPServer("task-management-mcp")
    backend = client or McpBackendClient("task-management-mcp")

    @mcp.tool(description="Create a workflow task through the authorized task service.")
    def create_task(args: CreateTaskInput) -> dict:
        return backend.call(
            args.context,
            "create_task",
            "POST",
            "/internal/mcp/tasks",
            payload={
                "workflowType": args.workflow_type,
                "workflowId": str(args.workflow_id) if args.workflow_id else None,
                "employeeId": str(args.employee_id) if args.employee_id else None,
                "title": args.title,
                "description": args.description,
                "category": args.category,
                "mandatory": args.mandatory,
                "dueDate": args.due_date,
                "assigneeUserId": str(args.assignee_user_id) if args.assignee_user_id else None,
                "assigneeRole": args.assignee_role,
            },
            idempotency_key=args.idempotency_key,
        )

    @mcp.tool(description="Create and assign a task directly to a user.")
    def assign_task(args: AssignTaskInput) -> dict:
        return backend.call(
            args.context,
            "assign_task",
            "POST",
            "/internal/mcp/tasks",
            payload={
                "workflowType": args.workflow_type,
                "employeeId": str(args.employee_id) if args.employee_id else None,
                "title": args.title,
                "category": args.category,
                "mandatory": True,
                "dueDate": args.due_date,
                "assigneeUserId": str(args.assignee_user_id),
            },
            idempotency_key=args.idempotency_key,
        )

    @mcp.tool(description="Update task status with optimistic locking version.")
    def update_task_status(args: UpdateTaskStatusInput) -> dict:
        if args.status == "COMPLETED":
            return backend.call(
                args.context,
                "update_task_status",
                "POST",
                f"/internal/mcp/tasks/{args.task_id}/complete",
                payload={"version": args.version},
            )
        return backend.call(
            args.context,
            "update_task_status",
            "PUT",
            f"/internal/mcp/tasks/{args.task_id}",
            payload={
                "title": args.title,
                "category": args.category,
                "status": args.status,
                "mandatory": args.mandatory,
                "version": args.version,
            },
        )

    @mcp.tool(description="List pending tasks visible to caller.")
    def get_pending_tasks(args: ListTasksInput) -> dict:
        return backend.call(args.context, "get_pending_tasks", "GET", "/internal/mcp/tasks", params={"status": "PENDING"})

    @mcp.tool(description="List overdue tasks visible to caller.")
    def get_overdue_tasks(args: ListTasksInput) -> dict:
        res = backend.call(args.context, "get_overdue_tasks", "GET", "/internal/mcp/tasks")
        if res["ok"] and isinstance(res["data"], list):
            today_str = date.today().isoformat()
            res["data"] = [
                t for t in res["data"]
                if t.get("status") not in ("COMPLETED", "CANCELLED")
                and t.get("dueDate") and t["dueDate"] < today_str
            ]
        return res

    return mcp


if __name__ == "__main__":
    transport = "streamable-http" if "--http" in sys.argv else "stdio"
    build_server().run(transport=transport)
