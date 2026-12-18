package com.peoplepilot.integrations;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
        name = "integrations",
        uniqueConstraints = {
                @UniqueConstraint(name = "uq_integrations_org_type", columnNames = {"organization_id", "provider_type"})
        }
)
public class IntegrationConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false)
    private UUID organizationId;

    @Column(name = "provider_type", nullable = false, length = 40)
    private String providerType;

    @Column(name = "provider_name", nullable = false, length = 80)
    private String providerName;

    @Column(nullable = false, length = 30)
    private String mode = "MOCK_DEMO";

    @Column(name = "config_encrypted_json", columnDefinition = "TEXT")
    private String configEncryptedJson;

    @Column(name = "is_enabled", nullable = false)
    private boolean enabled = true;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public void setOrganizationId(UUID organizationId) {
        this.organizationId = organizationId;
    }

    public String getProviderType() {
        return providerType;
    }

    public void setProviderType(String providerType) {
        this.providerType = providerType;
    }

    public String getProviderName() {
        return providerName;
    }

    public void setProviderName(String providerName) {
        this.providerName = providerName;
    }

    public String getMode() {
        return mode;
    }

    public void setMode(String mode) {
        this.mode = mode;
    }

    public String getConfigEncryptedJson() {
        return configEncryptedJson;
    }

    public void setConfigEncryptedJson(String configEncryptedJson) {
        this.configEncryptedJson = configEncryptedJson;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
