package com.dawit.payments.service;

import com.dawit.payments.domain.IdempotencyRecord;
import com.dawit.payments.repository.IdempotencyRecordRepository;
import com.dawit.payments.web.dto.TransactionResponse;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class IdempotencyService {

    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final ObjectMapper objectMapper;

    public IdempotencyService(IdempotencyRecordRepository idempotencyRecordRepository, ObjectMapper objectMapper) {
        this.idempotencyRecordRepository = idempotencyRecordRepository;
        this.objectMapper = objectMapper;
    }

    public Optional<CachedIdempotentResponse> findCached(UUID userId, String idempotencyKey, String requestBody) {
        return idempotencyRecordRepository.findByUserIdAndIdempotencyKey(userId, idempotencyKey)
                .map(record -> {
                    String fingerprint = fingerprint(requestBody);
                    if (!record.getRequestFingerprint().equals(fingerprint)) {
                        throw new IdempotencyConflictException(
                                "Idempotency key reused with a different request payload");
                    }
                    return new CachedIdempotentResponse(record.getResponseStatus(), record.getResponseBody());
                });
    }

    @Transactional
    public void store(
            UUID userId,
            String idempotencyKey,
            String requestBody,
            int responseStatus,
            TransactionResponse response) {
        String responseBody;
        try {
            responseBody = objectMapper.writeValueAsString(response);
        } catch (JsonProcessingException e) {
            responseBody = "{}";
        }
        IdempotencyRecord record = new IdempotencyRecord(
                UUID.randomUUID(),
                userId,
                idempotencyKey,
                fingerprint(requestBody),
                responseStatus,
                responseBody,
                Instant.now());
        idempotencyRecordRepository.save(record);
    }

    public TransactionResponse deserializeTransaction(String responseBody) {
        try {
            return objectMapper.readValue(responseBody, TransactionResponse.class);
        } catch (JsonProcessingException e) {
            throw new BusinessException("IDEMPOTENCY_DESERIALIZE_ERROR", "Failed to read cached idempotent response");
        }
    }

    public String fingerprint(String requestBody) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(requestBody.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }

    public record CachedIdempotentResponse(int status, String responseBody) {
    }
}
