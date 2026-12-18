package com.peoplepilot.ai.memory;

import com.peoplepilot.audit.AuditService;
import com.peoplepilot.common.util.TenantContext;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class HrKnowledgeService {

    private final HrKnowledgeDocumentRepository repository;
    private final AuditService auditService;

    public HrKnowledgeService(HrKnowledgeDocumentRepository repository, AuditService auditService) {
        this.repository = repository;
        this.auditService = auditService;
    }

    @Transactional
    public KnowledgeDocumentDto ingestDocument(UUID actorUserId, IngestKnowledgeRequest request) {
        UUID orgId = TenantContext.requireOrganizationId();
        HrKnowledgeDocument doc = new HrKnowledgeDocument();
        doc.setOrganizationId(orgId);
        doc.setTitle(request.title().trim());
        doc.setCategory(request.category().trim().toUpperCase());
        doc.setSourceFile(request.sourceFile() != null ? request.sourceFile().trim() : null);
        doc.setContentChunk(request.content().trim());
        doc.setChunkIndex(0);
        doc.setApproved(true);
        doc = repository.saveAndFlush(doc);

        auditService.record(
                orgId,
                actorUserId,
                "HR_KNOWLEDGE_INGESTED",
                "HR_KNOWLEDGE_DOCUMENT",
                doc.getId(),
                Map.of("title", doc.getTitle(), "category", doc.getCategory())
        );

        return KnowledgeDocumentDto.from(doc);
    }

    @Transactional(readOnly = true)
    public List<KnowledgeSearchHit> searchApproved(String query, int limit) {
        UUID orgId = TenantContext.requireOrganizationId();
        List<HrKnowledgeDocument> docs = repository.findByOrganizationIdAndApprovedTrueOrderByTitleAscChunkIndexAsc(orgId);
        if (docs.isEmpty()) {
            return List.of();
        }

        Set<String> terms = tokenize(query);
        return docs.stream()
                .map(doc -> new ScoredDoc(doc, score(terms, doc)))
                .filter(sd -> sd.score > 0)
                .sorted(Comparator.comparingDouble((ScoredDoc sd) -> sd.score).reversed())
                .limit(Math.max(1, Math.min(limit, 10)))
                .map(sd -> new KnowledgeSearchHit(
                        sd.doc.getId(),
                        sd.doc.getTitle(),
                        sd.doc.getCategory(),
                        sd.doc.getSourceFile(),
                        sd.doc.getContentChunk(),
                        sd.score
                ))
                .toList();
    }

    private double score(Set<String> queryTerms, HrKnowledgeDocument doc) {
        if (queryTerms.isEmpty()) {
            return 0.0;
        }
        String haystack = (doc.getTitle() + " " + doc.getCategory() + " " + doc.getContentChunk()).toLowerCase();
        long matches = queryTerms.stream().filter(haystack::contains).count();
        return (double) matches / queryTerms.size();
    }

    private Set<String> tokenize(String text) {
        if (text == null || text.isBlank()) {
            return Set.of();
        }
        Set<String> stopWords = Set.of("the", "is", "are", "what", "how", "can", "for", "and", "our", "policy", "about", "tell", "me");
        Set<String> tokens = new LinkedHashSet<>();
        for (String raw : text.toLowerCase().split("[^a-z0-9]+")) {
            if (raw.length() >= 3 && !stopWords.contains(raw)) {
                tokens.add(raw);
            }
        }
        return tokens;
    }

    private record ScoredDoc(HrKnowledgeDocument doc, double score) {
    }

    public record IngestKnowledgeRequest(
            @NotBlank @Size(min = 2, max = 200) String title,
            @NotBlank @Size(min = 2, max = 80) String category,
            @Size(max = 255) String sourceFile,
            @NotBlank @Size(min = 10, max = 10000) String content
    ) {
    }

    public record KnowledgeDocumentDto(
            UUID id,
            String title,
            String category,
            String sourceFile,
            String contentChunk,
            boolean approved
    ) {
        public static KnowledgeDocumentDto from(HrKnowledgeDocument d) {
            return new KnowledgeDocumentDto(d.getId(), d.getTitle(), d.getCategory(), d.getSourceFile(), d.getContentChunk(), d.isApproved());
        }
    }

    public record KnowledgeSearchHit(
            UUID id,
            String title,
            String category,
            String sourceFile,
            String contentChunk,
            double relevanceScore
    ) {
    }
}
