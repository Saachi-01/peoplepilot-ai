package com.peoplepilot.integrations;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface EmailLogRepository extends JpaRepository<EmailLog, UUID> {
    Optional<EmailLog> findByOrganizationIdAndIdempotencyKey(UUID organizationId, String idempotencyKey);
}
