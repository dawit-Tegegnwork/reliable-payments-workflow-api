package com.dawit.payments.service;

import com.dawit.payments.domain.AuditEvent;
import com.dawit.payments.repository.AuditEventRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditEventRepository auditEventRepository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditEventRepository auditEventRepository, ObjectMapper objectMapper) {
        this.auditEventRepository = auditEventRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public void record(UUID actorUserId, String action, String entityType, UUID entityId, Map<String, Object> metadata) {
        String metadataJson = toJson(metadata);
        AuditEvent event = new AuditEvent(
                UUID.randomUUID(),
                actorUserId,
                action,
                entityType,
                entityId,
                metadataJson,
                Instant.now());
        auditEventRepository.save(event);
        log.info(
                "audit action={} entityType={} entityId={} actorUserId={}",
                action,
                entityType,
                entityId,
                actorUserId);
    }

    private String toJson(Map<String, Object> metadata) {
        try {
            return objectMapper.writeValueAsString(metadata);
        } catch (JsonProcessingException e) {
            return "{}";
        }
    }
}
