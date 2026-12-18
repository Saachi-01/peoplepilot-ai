from datetime import date, timedelta
import uuid
from guardrails.safety import has_any_role
from memory.execution_memory import ExecutionMemory
from orchestration.models import AgentResult, AiToolTrace
from tools.backend_tool_client import BackendToolClient


class OnboardingAgent:
    NAME = "ONBOARDING_AGENT"

    def run(self, entities: dict, memory: ExecutionMemory, tools: BackendToolClient) -> AgentResult:
        traces: list[AiToolTrace] = []
        full_name = entities.get("full_name")

        # Status query mode if no candidate name provided
        if not full_name:
            ok, body, trace = tools.invoke(
                self.NAME, "hr-database-mcp", "get_onboarding_status",
                "GET", "/internal/ai/tools/onboarding/status",
                memory.organization_id, memory.user_id,
            )
            traces.append(trace)
            if not ok:
                return AgentResult(agent_name=self.NAME, success=False, summary="Failed to retrieve onboarding status.", error=body.get("error"), tool_calls=traces)
            items = body.get("data") or []
            incomplete = [w for w in items if w.get("status") not in ("COMPLETED", "CANCELLED")]
            names = ", ".join(f"{w.get('employeeName')} ({w.get('status')}, {w.get('progressPercent', 0)}%)" for w in incomplete[:5])
            detail = f" Active/incomplete: {names}." if names else ""
            return AgentResult(
                agent_name=self.NAME,
                success=True,
                summary=f"Found {len(items)} total onboarding workflow(s) ({len(incomplete)} active/incomplete).{detail}",
                data={"workflows": items, "incompleteCount": len(incomplete)},
                tool_calls=traces,
            )

        if not has_any_role(memory.user_roles, {"SUPER_ADMIN", "HR_ADMIN", "HR_MANAGER"}):
            return AgentResult(
                agent_name=self.NAME,
                success=False,
                summary="Unauthorized: only HR Administrators or HR Managers can initiate onboarding.",
                error="FORBIDDEN",
                tool_calls=traces,
            )

        # Look up matching department
        ok_dept, dept_body, dept_trace = tools.invoke(
            self.NAME, "hr-database-mcp", "list_departments",
            "GET", "/internal/ai/tools/departments",
            memory.organization_id, memory.user_id,
        )
        traces.append(dept_trace)
        dept_id = None
        target_dept = (entities.get("department_name") or "").lower()
        if ok_dept:
            for d in dept_body.get("data") or []:
                if target_dept and target_dept in d.get("name", "").lower():
                    dept_id = d["id"]
                    break

        slug_name = full_name.lower().replace(" ", ".")
        emp_code = f"EMP-{uuid.uuid4().hex[:5].upper()}"
        joining_date = (date.today() + timedelta(days=14)).isoformat()

        ok_emp, emp_body, emp_trace = tools.invoke(
            self.NAME, "hr-database-mcp", "create_employee",
            "POST", "/internal/ai/tools/employees",
            memory.organization_id, memory.user_id,
            payload={
                "employeeCode": emp_code,
                "fullName": full_name,
                "email": f"{slug_name}.{emp_code.lower()}@company.example",
                "departmentId": dept_id,
                "designation": entities.get("designation") or "Software Engineer",
                "joiningDate": joining_date,
                "employmentType": "FULL_TIME",
                "location": "Bengaluru",
            },
            idempotency_key=f"emp-{memory.execution_id}",
        )
        traces.append(emp_trace)
        if not ok_emp:
            return AgentResult(agent_name=self.NAME, success=False, summary="Failed to create employee record.", error=emp_body.get("error"), tool_calls=traces)

        emp_data = emp_body["data"]
        ok_wf, wf_body, wf_trace = tools.invoke(
            self.NAME, "hr-database-mcp", "start_onboarding",
            "POST", "/internal/ai/tools/onboarding",
            memory.organization_id, memory.user_id,
            payload={"employeeId": emp_data["id"], "targetJoiningDate": joining_date},
            idempotency_key=f"onb-{memory.execution_id}",
        )
        traces.append(wf_trace)
        if not ok_wf:
            return AgentResult(agent_name=self.NAME, success=False, summary="Employee created, but starting onboarding failed.", error=wf_body.get("error"), tool_calls=traces)

        wf_data = wf_body["data"]
        memory.checkpoint("onboarding_started", {"employee": emp_data, "workflow": wf_data})
        return AgentResult(
            agent_name=self.NAME,
            success=True,
            summary=f"Created {emp_data['fullName']} ({emp_data['employeeCode']}) and started onboarding workflow ({wf_data['status']}).",
            data={"employee": emp_data, "workflow": wf_data},
            tool_calls=traces,
        )
