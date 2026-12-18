package com.peoplepilot.ai.memory;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChatSessionRepository extends JpaRepository<ChatSession, UUID> {
    Optional<ChatSession> findByIdAndOrganizationIdAndUserId(UUID id, UUID organizationId, UUID userId);
    List<ChatSession> findByOrganizationIdAndUserIdOrderByLastMessageAtDesc(UUID organizationId, UUID userId);
}
