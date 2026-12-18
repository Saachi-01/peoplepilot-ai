package com.peoplepilot.ai.memory;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.UUID;

public interface HrKnowledgeDocumentRepository extends JpaRepository<HrKnowledgeDocument, UUID> {
    List<HrKnowledgeDocument> findByOrganizationIdAndApprovedTrueOrderByTitleAscChunkIndexAsc(UUID organizationId);
}
