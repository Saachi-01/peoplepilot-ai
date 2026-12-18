package com.peoplepilot.ai.orchestrator;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AgentExecutionRepository extends JpaRepository<AgentExecution, UUID> {
    Optional<AgentExecution> findByIdAndOrganizationId(UUID id, UUID organizationId);
    List<AgentExecution> findByOrganizationIdOrderByStartedAtDesc(UUID organizationId);
    List<AgentExecution> findByOrganizationIdAndInitiatedByUserIdOrderByStartedAtDesc(UUID organizationId, UUID userId);
    long countByOrganizationIdAndStartedAtAfter(UUID organizationId, Instant since);
    long countByOrganizationIdAndAgentNameAndStatus(UUID organizationId, String agentName, AgentExecutionStatus status);
}
