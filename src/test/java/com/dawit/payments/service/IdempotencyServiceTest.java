package com.dawit.payments.service;

import com.dawit.payments.domain.IdempotencyRecord;
import com.dawit.payments.repository.IdempotencyRecordRepository;
import com.dawit.payments.web.dto.TransactionResponse;
import com.dawit.payments.domain.TransactionStatus;
import com.dawit.payments.domain.TransactionType;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {

    @Mock
    private IdempotencyRecordRepository idempotencyRecordRepository;

    private IdempotencyService idempotencyService;

    private final ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());

    @BeforeEach
    void setUp() {
        idempotencyService = new IdempotencyService(idempotencyRecordRepository, objectMapper);
    }

    @Test
    void findCachedReturnsStoredResponseForMatchingFingerprint() throws Exception {
        UUID userId = UUID.randomUUID();
        String key = "key-1";
        String body = "{\"walletId\":\"abc\",\"amountCents\":100}";
        String fingerprint = idempotencyService.fingerprint(body);

        TransactionResponse tx = new TransactionResponse(
                UUID.randomUUID(),
                TransactionType.DEPOSIT,
                TransactionStatus.COMPLETED,
                100L,
                null,
                UUID.randomUUID(),
                userId,
                key,
                null,
                Instant.now(),
                Instant.now());
        String responseJson =
                """
                {"id":"%s","type":"DEPOSIT","status":"COMPLETED","amountCents":100,\
                "sourceWalletId":null,"destWalletId":"%s","initiatedBy":"%s",\
                "idempotencyKey":"key-1","failureReason":null,\
                "createdAt":"2026-01-01T00:00:00Z","completedAt":"2026-01-01T00:00:00Z"}\
                """
                        .formatted(tx.id(), tx.destWalletId(), userId);

        IdempotencyRecord record = new IdempotencyRecord(
                UUID.randomUUID(), userId, key, fingerprint, 201, responseJson, Instant.now());
        when(idempotencyRecordRepository.findByUserIdAndIdempotencyKey(userId, key))
                .thenReturn(Optional.of(record));

        Optional<IdempotencyService.CachedIdempotentResponse> cached =
                idempotencyService.findCached(userId, key, body);
        assertThat(cached).isPresent();
        assertThat(cached.get().status()).isEqualTo(201);
    }

    @Test
    void storePersistsRecord() {
        UUID userId = UUID.randomUUID();
        TransactionResponse tx = new TransactionResponse(
                UUID.randomUUID(),
                TransactionType.TRANSFER,
                TransactionStatus.COMPLETED,
                500L,
                UUID.randomUUID(),
                UUID.randomUUID(),
                userId,
                "key-2",
                null,
                Instant.now(),
                Instant.now());

        idempotencyService.store(userId, "key-2", "{\"amountCents\":500}", 201, tx);

        ArgumentCaptor<IdempotencyRecord> captor = ArgumentCaptor.forClass(IdempotencyRecord.class);
        verify(idempotencyRecordRepository).save(captor.capture());
        assertThat(captor.getValue().getIdempotencyKey()).isEqualTo("key-2");
    }
}
