-- PeoplePilot AI — Phase 6 Integrations Configuration Table
-- Compatible with PostgreSQL 16 and H2 (MODE=PostgreSQL)

CREATE TABLE integrations (
    id UUID PRIMARY KEY,
    organization_id UUID NOT NULL REFERENCES organizations(id),
    provider_type VARCHAR(40) NOT NULL,
    provider_name VARCHAR(80) NOT NULL,
    mode VARCHAR(30) NOT NULL DEFAULT 'MOCK_DEMO',
    config_encrypted_json TEXT,
    is_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_integrations_org_type UNIQUE (organization_id, provider_type)
);

CREATE INDEX idx_integrations_org_id ON integrations(organization_id);
