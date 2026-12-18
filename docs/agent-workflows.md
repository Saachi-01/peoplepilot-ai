# PeoplePilot AI — Agentic Workflows & MCP Architecture

## 1. Supervisor & Specialized Agents (`ai-service/`)

```
User Request -> PromptInjectionGuardrail -> AiOrchestratorService -> SupervisorAgent
   ├── ONBOARDING_AGENT       (Checklists, employee creation, workflow tracking)
   ├── OFFBOARDING_AGENT      (Exit checklists, approval-gated account deactivation)
   ├── DOCUMENT_AGENT         (Checklist & classification; never claims legal verification)
   ├── IT_OPERATIONS_AGENT    (Laptop/email/software tickets & asset return)
   ├── COMMUNICATION_AGENT    (Templated emails via Mock/Live Email Adapter)
   └── HR_KNOWLEDGE_AGENT     (Grounded RAG Q&A from approved organization policy docs)
```

## 2. Human-in-the-Loop Approval Gates

Sensitive operations cannot be bypassed by any agent or MCP tool:
1. **Offboarding Account Deactivation**: `OFFBOARDING_ACCOUNT_DEACTIVATION` approval required before IT clearance completion.
2. **Offboarding Final Clearance**: `OFFBOARDING_FINAL_CLEARANCE` approval + all 4 clearances + all mandatory tasks required before closing offboarding.
3. **Document Status Override**: `DOCUMENT_STATUS_OVERRIDE` approval required before `POST /api/documents/{id}/override-status`.
4. **Employee Lifecycle Override**: `EMPLOYEE_STATUS_OVERRIDE` approval required for direct `lifecycleStatus` jumps in `PUT /api/employees/{id}`.
5. **External Email Send**: `EXTERNAL_EMAIL_SEND` approval required for `/internal/mcp/email/send`.

## 3. Independent MCP Servers (`mcp-servers/`)

All 6 MCP servers use the official `mcp` v2 `MCPServer` SDK (`stdio` and `streamable-http`), validating Pydantic input schemas, authenticating via `X-MCP-Auth`, enforcing timeouts, bounded transient retries, and idempotency keys:
- `hr-database-mcp` (7 tools)
- `email-mcp` (4 tools)
- `calendar-mcp` (4 tools)
- `document-mcp` (5 tools)
- `it-operations-mcp` (7 tools)
- `task-management-mcp` (5 tools)
