-- PeoplePilot AI — Phase 1 Core Schema
-- Compatible with PostgreSQL 16 and H2 (MODE=PostgreSQL)

CREATE TABLE organizations (
    id UUID PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    slug VARCHAR(80) NOT NULL UNIQUE,
    retention_policy_days INT NOT NULL DEFAULT 365,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE roles (
    id UUID PRIMARY KEY,
    name VARCHAR(40) NOT NULL UNIQUE,
    description VARCHAR(255)
);

CREATE TABLE users (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    email VARCHAR(180) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE',
    last_login_at TIMESTAMP WITH TIME ZONE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_users_org_email UNIQUE (organization_id, email)
);

CREATE INDEX idx_users_org_id ON users(organization_id);

CREATE TABLE user_roles (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role_id UUID NOT NULL REFERENCES roles(id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, role_id)
);

CREATE TABLE departments (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    name VARCHAR(120) NOT NULL,
    code VARCHAR(40) NOT NULL,
    description VARCHAR(500),
    head_user_id UUID REFERENCES users(id),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_departments_org_code UNIQUE (organization_id, code),
    CONSTRAINT uq_departments_org_name UNIQUE (organization_id, name)
);

CREATE INDEX idx_departments_org_id ON departments(organization_id);

CREATE TABLE employees (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    user_id UUID REFERENCES users(id),
    employee_code VARCHAR(50) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    email VARCHAR(180) NOT NULL,
    phone VARCHAR(40),
    department_id UUID REFERENCES departments(id),
    designation VARCHAR(120) NOT NULL,
    reporting_manager_id UUID REFERENCES employees(id),
    joining_date DATE NOT NULL,
    employment_type VARCHAR(30) NOT NULL,
    location VARCHAR(120),
    lifecycle_status VARCHAR(40) NOT NULL DEFAULT 'PRE_ONBOARDING',
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_employees_org_code UNIQUE (organization_id, employee_code),
    CONSTRAINT uq_employees_org_email UNIQUE (organization_id, email)
);

CREATE INDEX idx_employees_org_id ON employees(organization_id);
CREATE INDEX idx_employees_org_dept ON employees(organization_id, department_id);
CREATE INDEX idx_employees_org_status ON employees(organization_id, lifecycle_status);

CREATE TABLE audit_logs (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    actor_user_id UUID REFERENCES users(id),
    actor_type VARCHAR(30) NOT NULL,
    action VARCHAR(80) NOT NULL,
    entity_type VARCHAR(80) NOT NULL,
    entity_id UUID,
    details_json TEXT,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_audit_logs_org_created ON audit_logs(organization_id, created_at DESC);

-- Seed canonical RBAC roles
INSERT INTO roles (id, name, description) VALUES
    ('11111111-1111-1111-1111-111111111101', 'SUPER_ADMIN', 'Full platform and organization administration'),
    ('11111111-1111-1111-1111-111111111102', 'HR_ADMIN', 'Manage employees, onboarding, offboarding, documents, and approvals'),
    ('11111111-1111-1111-1111-111111111103', 'HR_MANAGER', 'Manage assigned employees and review/approve workflows'),
    ('11111111-1111-1111-1111-111111111104', 'IT_ADMIN', 'Manage IT provisioning, assets, and access revocation requests'),
    ('11111111-1111-1111-1111-111111111105', 'MANAGER', 'View team and complete manager onboarding/offboarding tasks'),
    ('11111111-1111-1111-1111-111111111106', 'EMPLOYEE', 'Self-service profile, document uploads, and HR copilot access');
