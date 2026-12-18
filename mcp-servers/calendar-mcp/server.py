import sys
from pathlib import Path
from uuid import UUID
from mcp.server.mcpserver import MCPServer
from pydantic import BaseModel, Field

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from shared.mcp_runtime import CallerContext, McpBackendClient  # noqa: E402


class AvailabilityInput(BaseModel):
    context: CallerContext
    date: str = Field(..., pattern=r"^\d{4}-\d{2}-\d{2}$")


class CreateEventInput(BaseModel):
    context: CallerContext
    title: str = Field(..., min_length=2, max_length=200)
    start_time_iso: str = Field(..., min_length=10)
    duration_minutes: int = Field(default=30, ge=15, le=240)
    attendees: list[str] = Field(default_factory=list)
    idempotency_key: str = Field(..., min_length=4)


class RescheduleEventInput(BaseModel):
    context: CallerContext
    event_id: UUID
    new_start_time_iso: str = Field(..., min_length=10)


class CancelEventInput(BaseModel):
    context: CallerContext
    event_id: UUID


def build_server(client: McpBackendClient | None = None) -> MCPServer:
    mcp = MCPServer("calendar-mcp")
    backend = client or McpBackendClient("calendar-mcp")

    @mcp.tool(description="Check available calendar slots for orientation or exit interviews.")
    def check_calendar_availability(args: AvailabilityInput) -> dict:
        return backend.call(
            args.context,
            "check_calendar_availability",
            "GET",
            "/internal/mcp/calendar/availability",
            params={"date": args.date},
        )

    @mcp.tool(description="Schedule an orientation or interview calendar event.")
    def create_calendar_event(args: CreateEventInput) -> dict:
        return backend.call(
            args.context,
            "create_calendar_event",
            "POST",
            "/internal/mcp/calendar/events",
            payload={
                "title": args.title,
                "startTimeIso": args.start_time_iso,
                "durationMinutes": args.duration_minutes,
                "attendees": args.attendees,
                "idempotencyKey": args.idempotency_key,
            },
            idempotency_key=args.idempotency_key,
        )

    @mcp.tool(description="Reschedule an existing calendar event.")
    def reschedule_event(args: RescheduleEventInput) -> dict:
        return backend.call(
            args.context,
            "reschedule_event",
            "PUT",
            f"/internal/mcp/calendar/events/{args.event_id}",
            payload={"startTimeIso": args.new_start_time_iso},
        )

    @mcp.tool(description="Cancel an existing calendar event.")
    def cancel_event(args: CancelEventInput) -> dict:
        return backend.call(args.context, "cancel_event", "DELETE", f"/internal/mcp/calendar/events/{args.event_id}")

    return mcp


if __name__ == "__main__":
    transport = "streamable-http" if "--http" in sys.argv else "stdio"
    build_server().run(transport=transport)
