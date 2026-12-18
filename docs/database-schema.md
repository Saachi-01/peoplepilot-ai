# PeoplePilot AI — Database Schema (Flyway V1–V4)

All 24 core tables are managed via Flyway migrations (`V1` through `V4`) and enforce organization-level tenant isolation (`organization_id UUID NOT NULL REFERENCES organizations(id)`).

```mermaid
erDiagram
    organizations ||--o{ users : "has"
    organizations ||--o{ departments : "has"
    organizations ||--o{ employees : "employs"
    organizations ||--o{ onboarding_workflows : "tracks"
    organizations ||--o{ offboarding_workflows : "tracks"
    organizations ||--o{ approvals : "governs"
    organizations ||--o{ agent_executions : "observes"
    organizations ||--o{ integrations : "configures"
    users ||--o{ user_roles : "assigned"
    roles ||--o{ user_roles : "granted"
    employees ||--o{ employee_documents : "owns"
    employees ||--o{ it_tickets : "provisions"
    employees ||--o{ asset_assignments : "holds"
    assets ||--o{ asset_assignments : "tracked_in"
    workflow_tasks ||--o{ task_assignments : "assigned_to"
    agent_executions ||--o{ agent_tool_calls : "records"
    chat_sessions ||--o{ chat_messages : "contains"
```

### Migration Summary
- **V1 (`V1__init_phase1_core.sql`)**: `organizations`, `roles`, `users`, `user_roles`, `departments`, `employees`, `audit_logs`
- **V2 (`V2__phase2_workflows_documents_approvals.sql`)**: `onboarding_workflows`, `offboarding_workflows`, `workflow_tasks`, `task_assignments`, `employee_documents`, `approvals`, `it_tickets`, `assets`, `asset_assignments`, `notifications`
- **V3 (`V3__phase3_ai_observability.sql`)**: `agent_executions`, `agent_tool_calls`, `chat_sessions`, `chat_messages`, `email_logs`, `hr_knowledge_documents`
- **V4 (`V4__phase6_integrations.sql`)**: `integrations`
