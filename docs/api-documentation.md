# PeoplePilot AI — API Documentation

Interactive OpenAPI / Swagger UI is available in `local-dev` at `http://localhost:8080/swagger-ui.html` (OpenAPI JSON at `/v3/api-docs`). In production profiles, OpenAPI exposure is disabled unless `OPENAPI_ENABLED=true`.

## Envelope Format
All REST endpoints return `ApiResponse<T>`:
```json
{
  "success": true,
  "data": { ... },
  "error": null,
  "timestamp": "2026-12-18T07:00:00Z"
}
```

## Public & Authenticated Endpoints

### Authentication
- `POST /api/auth/login` — Authenticate with `email`, `password`, optional `organizationSlug`
- `POST /api/auth/register` — Register a new organization + initial `HR_ADMIN`
- `POST /api/auth/refresh` — Exchange refresh token for fresh access + refresh tokens
- `GET /api/auth/me` — Current authenticated user summary

### Departments & Employees
- `GET /api/departments` · `POST /api/departments` (`SUPER_ADMIN`, `HR_ADMIN`, `HR_MANAGER`)
- `GET /api/employees` · `POST /api/employees` · `GET /api/employees/{id}` · `PUT /api/employees/{id}` (requires optimistic lock `version`; `lifecycleStatus` jumps require `EMPLOYEE_STATUS_OVERRIDE` approval)

### Onboarding & Offboarding Workflows
- `POST /api/onboarding` · `GET /api/onboarding` · `GET /api/onboarding/{id}` · `GET /api/onboarding/{id}/tasks` · `POST /api/onboarding/{id}/start` · `POST /api/onboarding/{id}/transition` · `GET /api/onboarding/{id}/progress`
- `POST /api/offboarding` · `GET /api/offboarding` · `GET /api/offboarding/{id}` · `POST /api/offboarding/{id}/start` · `POST /api/offboarding/{id}/transition` · `GET /api/offboarding/{id}/progress`

### Documents, Tasks & Approvals
- `GET /api/documents` · `GET /api/employees/{employeeId}/documents` · `POST /api/documents/upload` · `GET /api/documents/{id}/download` · `POST /api/documents/{id}/review` · `POST /api/documents/{id}/override-status` (approval-gated)
- `GET /api/tasks` · `POST /api/tasks` · `PUT /api/tasks/{id}` · `POST /api/tasks/{id}/complete`
- `GET /api/approvals/pending` · `GET /api/approvals` · `POST /api/approvals` · `POST /api/approvals/{id}/approve` · `POST /api/approvals/{id}/reject`

### AI Copilot, RAG & Observability
- `POST /api/ai/chat` · `GET /api/ai/sessions` · `GET /api/ai/sessions/{sessionId}/messages`
- `POST /api/ai/knowledge` · `GET /api/ai/knowledge/search`
- `POST /api/ai/workflows/execute` · `GET /api/ai/agents` · `GET /api/ai/executions` · `GET /api/ai/executions/{id}` · `GET /api/ai/executions/{id}/tools`

### Dashboard & Integrations
- `GET /api/dashboard/summary` · `GET /api/dashboard/onboarding` · `GET /api/dashboard/offboarding` · `GET /api/dashboard/agent-activity`
- `GET /api/integrations` · `PUT /api/integrations/{providerType}` (`SUPER_ADMIN`)
