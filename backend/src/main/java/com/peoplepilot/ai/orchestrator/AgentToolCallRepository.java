package com.peoplepilot.ai.orchestrator;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface AgentToolCallRepository extends JpaRepository<AgentToolCall, UUID> {
    List<AgentToolCall> findByOrganizationIdAndExecutionIdOrderByCalledAtAsc(UUID organizationId, UUID executionId);
}
