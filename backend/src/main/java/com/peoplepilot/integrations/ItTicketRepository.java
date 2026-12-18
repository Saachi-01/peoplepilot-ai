package com.peoplepilot.integrations;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ItTicketRepository extends JpaRepository<ItTicket, UUID> {
    Optional<ItTicket> findByOrganizationIdAndIdempotencyKey(UUID organizationId, String idempotencyKey);
    List<ItTicket> findByOrganizationIdAndWorkflowId(UUID organizationId, UUID workflowId);
}
