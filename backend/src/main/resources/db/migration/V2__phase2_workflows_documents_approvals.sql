-- PeoplePilot AI — Phase 2 HR Workflows, Documents, Tasks, Approvals & IT/Assets
-- Compatible with PostgreSQL 16 and H2 (MODE=PostgreSQL)

CREATE TABLE onboarding_workflows (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    employee_id UUID NOT NULL REFERENCES employees(id),
    status VARCHAR(40) NOT NULL,
    initiated_by UUID NOT NULL REFERENCES users(id),
    target_joining_date DATE NOT NULL,
    mandatory_task_config_json TEXT,
    progress_percent INT NOT NULL DEFAULT 0,
    started_at TIMESTAMP WITH TIME ZONE,
    completed_at TIMESTAMP WITH TIME ZONE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_onboarding_org_status ON onboarding_workflows(organization_id, status);
CREATE INDEX idx_onboarding_org_emp ON onboarding_workflows(organization_id, employee_id);

CREATE TABLE offboarding_workflows (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    employee_id UUID NOT NULL REFERENCES employees(id),
    status VARCHAR(40) NOT NULL,
    exit_type VARCHAR(40) NOT NULL,
    exit_reason VARCHAR(500) NOT NULL,
    resignation_date DATE NOT NULL,
    last_working_day DATE NOT NULL,
    reporting_manager_id UUID REFERENCES employees(id),
    initiated_by UUID NOT NULL REFERENCES users(id),
    progress_percent INT NOT NULL DEFAULT 0,
    manager_cleared BOOLEAN NOT NULL DEFAULT FALSE,
    asset_returned BOOLEAN NOT NULL DEFAULT FALSE,
    it_cleared BOOLEAN NOT NULL DEFAULT FALSE,
    hr_cleared BOOLEAN NOT NULL DEFAULT FALSE,
    started_at TIMESTAMP WITH TIME ZONE,
    completed_at TIMESTAMP WITH TIME ZONE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_offboarding_org_status ON offboarding_workflows(organization_id, status);
CREATE INDEX idx_offboarding_org_emp ON offboarding_workflows(organization_id, employee_id);

CREATE TABLE workflow_tasks (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    workflow_type VARCHAR(30) NOT NULL,
    workflow_id UUID,
    employee_id UUID REFERENCES employees(id),
    title VARCHAR(200) NOT NULL,
    description VARCHAR(1000),
    category VARCHAR(40) NOT NULL,
    is_mandatory BOOLEAN NOT NULL DEFAULT TRUE,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    due_date DATE,
    completed_at TIMESTAMP WITH TIME ZONE,
    completed_by UUID REFERENCES users(id),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_tasks_org_status ON workflow_tasks(organization_id, status);
CREATE INDEX idx_tasks_org_workflow ON workflow_tasks(organization_id, workflow_type, workflow_id);

CREATE TABLE task_assignments (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    task_id UUID NOT NULL REFERENCES workflow_tasks(id) ON DELETE CASCADE,
    assignee_user_id UUID REFERENCES users(id),
    assignee_role VARCHAR(40),
    assigned_by UUID REFERENCES users(id),
    assigned_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_task_assign_org_user ON task_assignments(organization_id, assignee_user_id);

CREATE TABLE employee_documents (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    employee_id UUID NOT NULL REFERENCES employees(id),
    document_type VARCHAR(60) NOT NULL,
    file_name VARCHAR(255) NOT NULL,
    storage_key VARCHAR(500) NOT NULL,
    mime_type VARCHAR(120) NOT NULL,
    file_size_bytes BIGINT NOT NULL,
    sha256_checksum VARCHAR(64) NOT NULL,
    status VARCHAR(40) NOT NULL DEFAULT 'UPLOADED',
    notes VARCHAR(500),
    reviewed_by UUID REFERENCES users(id),
    reviewed_at TIMESTAMP WITH TIME ZONE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_docs_org_emp ON employee_documents(organization_id, employee_id);

CREATE TABLE approvals (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    action_type VARCHAR(60) NOT NULL,
    target_entity_type VARCHAR(60) NOT NULL,
    target_entity_id UUID NOT NULL,
    workflow_type VARCHAR(30),
    workflow_id UUID,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    requested_by UUID NOT NULL REFERENCES users(id),
    approving_user_id UUID REFERENCES users(id),
    reason VARCHAR(500) NOT NULL,
    decision_notes VARCHAR(500),
    payload_json TEXT,
    execution_result_json TEXT,
    requested_at TIMESTAMP WITH TIME ZONE NOT NULL,
    decided_at TIMESTAMP WITH TIME ZONE,
    expires_at TIMESTAMP WITH TIME ZONE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_approvals_org_status ON approvals(organization_id, status);
CREATE INDEX idx_approvals_org_target ON approvals(organization_id, target_entity_type, target_entity_id);

CREATE TABLE it_tickets (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    employee_id UUID NOT NULL REFERENCES employees(id),
    workflow_type VARCHAR(30),
    workflow_id UUID,
    ticket_type VARCHAR(50) NOT NULL,
    external_ref VARCHAR(80),
    status VARCHAR(40) NOT NULL,
    priority VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    details_json TEXT,
    approval_id UUID REFERENCES approvals(id),
    idempotency_key VARCHAR(120),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_it_tickets_org_idemp UNIQUE (organization_id, idempotency_key)
);

CREATE INDEX idx_it_tickets_org_emp ON it_tickets(organization_id, employee_id);

CREATE TABLE assets (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    asset_tag VARCHAR(80) NOT NULL,
    asset_type VARCHAR(60) NOT NULL,
    model VARCHAR(120) NOT NULL,
    serial_number VARCHAR(120),
    status VARCHAR(30) NOT NULL DEFAULT 'AVAILABLE',
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_assets_org_tag UNIQUE (organization_id, asset_tag)
);

CREATE TABLE asset_assignments (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    asset_id UUID NOT NULL REFERENCES assets(id),
    employee_id UUID NOT NULL REFERENCES employees(id),
    assigned_at TIMESTAMP WITH TIME ZONE NOT NULL,
    returned_at TIMESTAMP WITH TIME ZONE,
    condition_notes VARCHAR(500)
);

CREATE TABLE notifications (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    recipient_user_id UUID NOT NULL REFERENCES users(id),
    title VARCHAR(200) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'INFO',
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    link_url VARCHAR(255),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_notifications_org_recipient ON notifications(organization_id, recipient_user_id, is_read);
