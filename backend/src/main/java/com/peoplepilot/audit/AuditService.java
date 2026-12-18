package com.peoplepilot.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditLogRepository auditLogRepository, ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void record(UUID orgId, UUID actorUserId, String action, String entityType, UUID entityId, Map<String, Object> details) {
        AuditLog entry = new AuditLog();
        entry.setOrganizationId(orgId);
        entry.setActorUserId(actorUserId);
        entry.setActorType(actorUserId == null ? "SYSTEM" : "USER");
        entry.setAction(action);
        entry.setEntityType(entityType);
        entry.setEntityId(entityId);
        if (details != null && !details.isEmpty()) {
            try {
                entry.setDetailsJson(objectMapper.writeValueAsString(details));
            } catch (JsonProcessingException ex) {
                log.warn("Failed to serialize audit details for action={}", action, ex);
            }
        }
        auditLogRepository.save(entry);
    }
}
