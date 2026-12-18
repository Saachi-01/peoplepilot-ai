# PeoplePilot AI

**Agentic HR Onboarding & Offboarding Automation Platform**

PeoplePilot AI is an enterprise HR automation platform combining a **Spring Boot 3 modular monolith**, a **React + TypeScript SaaS dashboard**, a **Python FastAPI multi-agent AI orchestration service**, and **6 independent Model Context Protocol (MCP) tool servers** with human-in-the-loop approval gates and full execution observability.

---

## Implementation Phases

- [x] **Phase 1 — Foundation**: Multi-tenant Spring Boot backend, JWT + Refresh Auth, 6-role RBAC, Flyway `V1`, Departments & Employees, React + Vite + TypeScript UI.
- [x] **Phase 2 — HR Workflows**: Onboarding/offboarding state machines, Document management (`LocalDemoStorageProvider`), Task management, Human-in-the-loop Approval engine, `V2` migration.
- [x] **Phase 3 — AI Integration**: Claude API Supervisor + specialized agents, prompt-injection & PII-redaction guardrails, `agent_executions` observability, `V3` migration.
- [x] **Phase 4 — MCP Servers**: 6 independent MCP servers (`hr-database-mcp`, `email-mcp`, `calendar-mcp`, `document-mcp`, `it-operations-mcp`, `task-management-mcp`) using `mcp` v2 `MCPServer` SDK.
- [x] **Phase 5 — AI Copilot & RAG**: Conversational `AICopilot` UI, grounded `HrKnowledgeAgent` with `[DEMO]` policy docs, private `chat_sessions`.
- [x] **Phase 6 — Analytics & Polish**: Dashboard analytics APIs, `AgentMonitor`, `Reports`, `Settings`, `integrations` table (`V4`), route-level code splitting, full documentation & scenario tests.

---

## Running the Platform Locally

### 1. Backend (`backend/`)
Uses `local-dev` profile (H2 PostgreSQL-compatibility mode + Flyway `V1`–`V4` + `[DEMO]` seed data). For PostgreSQL + Redis, set `SPRING_PROFILES_ACTIVE=postgres` and configure `.env` from `.env.example`.

```powershell
cd backend
.\mvnw.cmd spring-boot:run
```
- API: `http://localhost:8080`
- Swagger UI (`local-dev` only): `http://localhost:8080/swagger-ui.html`

### 2. AI Orchestration Service (`ai-service/`)
```powershell
cd ai-service
.\.venv\Scripts\uvicorn.exe main:app --host 0.0.0.0 --port 8001
```

### 3. MCP Servers (`mcp-servers/`)
Run any of the 6 independent MCP servers via `stdio` or `streamable-http` (`--http`):
```powershell
cd mcp-servers
.\.venv\Scripts\python.exe hr-database-mcp\server.py
```

### 4. Frontend (`frontend/`)
```powershell
cd frontend
npm install
npm run dev
```
Open `http://localhost:5173`.

---

## Demo Credentials (`local-dev` Seed Only)

| Role | Email | Password |
| :--- | :--- | :--- |
| `SUPER_ADMIN` | `super.admin@acme-demo.peoplepilot.ai` | `DemoPass123!` |
| `HR_ADMIN` | `hr.admin@acme-demo.peoplepilot.ai` | `DemoPass123!` |
| `HR_MANAGER` | `hr.manager@acme-demo.peoplepilot.ai` | `DemoPass123!` |
| `IT_ADMIN` | `it.admin@acme-demo.peoplepilot.ai` | `DemoPass123!` |
| `MANAGER` | `eng.manager@acme-demo.peoplepilot.ai` | `DemoPass123!` |
| `EMPLOYEE` | `employee@acme-demo.peoplepilot.ai` | `DemoPass123!` |

---

## Running All Test Suites

```powershell
# 1. Spring Boot Backend (JUnit + MockMvc + Flyway)
cd backend; .\mvnw.cmd test

# 2. Python AI Service (pytest)
cd ai-service; .\.venv\Scripts\python.exe -m pytest -v

# 3. MCP Servers (pytest + official MCP SDK v2)
cd mcp-servers; .\.venv\Scripts\python.exe -m pytest -v

# 4. React Frontend (Vitest + TypeScript + Vite production build)
cd frontend; npm test; npm run build
```

---

## Documentation
- [Architecture Overview](docs/architecture.md)
- [Database Schema](docs/database-schema.md)
- [API Documentation](docs/api-documentation.md)
- [Agent & MCP Workflows](docs/agent-workflows.md)
