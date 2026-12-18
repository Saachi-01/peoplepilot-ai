package com.peoplepilot.integrations;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IntegrationConfigRepository extends JpaRepository<IntegrationConfig, UUID> {
    List<IntegrationConfig> findByOrganizationIdOrderByProviderTypeAsc(UUID organizationId);
    Optional<IntegrationConfig> findByOrganizationIdAndProviderType(UUID organizationId, String providerType);
}
