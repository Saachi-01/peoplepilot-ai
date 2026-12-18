-- PeoplePilot AI — Phase 3 AI Execution Observability, Chat, Email Logs & Knowledge Base
-- Compatible with PostgreSQL 16 and H2 (MODE=PostgreSQL)

CREATE TABLE agent_executions (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    initiated_by_user_id UUID NOT NULL REFERENCES users(id),
    agent_name VARCHAR(80) NOT NULL,
    original_request TEXT NOT NULL,
    execution_plan_json TEXT,
    current_step VARCHAR(120),
    status VARCHAR(40) NOT NULL,
    approval_id UUID REFERENCES approvals(id),
    summary TEXT,
    error_message TEXT,
    started_at TIMESTAMP WITH TIME ZONE NOT NULL,
    completed_at TIMESTAMP WITH TIME ZONE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_agent_exec_org_started ON agent_executions(organization_id, started_at DESC);
CREATE INDEX idx_agent_exec_org_status ON agent_executions(organization_id, status);

CREATE TABLE agent_tool_calls (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    execution_id UUID NOT NULL REFERENCES agent_executions(id) ON DELETE CASCADE,
    agent_name VARCHAR(80) NOT NULL,
    mcp_server VARCHAR(80) NOT NULL,
    tool_name VARCHAR(100) NOT NULL,
    arguments_redacted_json TEXT,
    result_summary_json TEXT,
    status VARCHAR(40) NOT NULL,
    idempotency_key VARCHAR(120),
    duration_ms BIGINT NOT NULL DEFAULT 0,
    called_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_agent_tool_exec ON agent_tool_calls(organization_id, execution_id, called_at ASC);

CREATE TABLE chat_sessions (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    user_id UUID NOT NULL REFERENCES users(id),
    title VARCHAR(200) NOT NULL,
    last_message_at TIMESTAMP WITH TIME ZONE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_chat_sessions_org_user ON chat_sessions(organization_id, user_id, last_message_at DESC);

CREATE TABLE chat_messages (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    session_id UUID NOT NULL REFERENCES chat_sessions(id) ON DELETE CASCADE,
    sender_role VARCHAR(30) NOT NULL,
    content TEXT NOT NULL,
    execution_id UUID REFERENCES agent_executions(id),
    metadata_json TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_chat_messages_session ON chat_messages(organization_id, session_id, created_at ASC);

CREATE TABLE email_logs (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    recipient_email VARCHAR(180) NOT NULL,
    template_name VARCHAR(80) NOT NULL,
    subject VARCHAR(255) NOT NULL,
    body_preview TEXT NOT NULL,
    status VARCHAR(40) NOT NULL,
    provider_mode VARCHAR(40) NOT NULL,
    approval_id UUID REFERENCES approvals(id),
    idempotency_key VARCHAR(120),
    error_message VARCHAR(500),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_email_logs_org_idemp UNIQUE (organization_id, idempotency_key)
);

CREATE INDEX idx_email_logs_org_created ON email_logs(organization_id, created_at DESC);

CREATE TABLE hr_knowledge_documents (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    title VARCHAR(200) NOT NULL,
    category VARCHAR(80) NOT NULL,
    source_file VARCHAR(255),
    content_chunk TEXT NOT NULL,
    chunk_index INT NOT NULL DEFAULT 0,
    is_approved BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_hr_knowledge_org_approved ON hr_knowledge_documents(organization_id, is_approved);
