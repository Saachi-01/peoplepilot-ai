# PeoplePilot AI — System Architecture

## 1. Architectural Overview

PeoplePilot AI uses a **Modular Monolith + Isolated AI & MCP Tool Plane**:

- **Frontend (`frontend/`)**: React 18, TypeScript, Vite, Tailwind CSS, TanStack Query, Recharts. Communicates exclusively with the Spring Boot REST API using Bearer JWTs and refresh rotation.
- **Core Backend (`backend/`)**: Spring Boot 3 modular monolith enforcing authentication, 6-role RBAC, organization-level multi-tenancy (`TenantContext`), Flyway schema management, workflow state machines, approval gates, and audit logging.
- **AI Service (`ai-service/`)** *(Phase 3+)*: Python FastAPI orchestration service running the Supervisor Agent and 6 specialized agents backed by the Claude API.
- **MCP Servers (`mcp-servers/`)** *(Phase 4+)*: Six independent Model Context Protocol tool providers communicating with Spring Boot authorized APIs and external/mock integration adapters.

## 2. Security & Multi-Tenancy Model

- Every tenant-owned entity carries `organization_id`.
- `JwtAuthenticationFilter` validates the signed JWT, extracts `userId`, `organizationId`, and granted `ROLE_*` authorities, and binds `TenantContext` for the request lifecycle (cleared in a `finally` block).
- Repository queries always filter by `organizationId`, preventing cross-tenant data leakage even if an authenticated user supplies a valid UUID belonging to another organization.
- Role hierarchy:
  - `SUPER_ADMIN`: Platform & organization administration.
  - `HR_ADMIN`: Full organization HR management, onboarding/offboarding initiation, document review, approvals.
  - `HR_MANAGER`: Assigned employee workflow review and approvals.
  - `IT_ADMIN`: IT provisioning, asset management, access revocation workflows.
  - `MANAGER`: Team visibility, onboarding/offboarding manager tasks and approvals.
  - `EMPLOYEE`: Self-service profile, document upload, task progress, HR copilot Q&A.
