package com.dawit.payments.web.dto;

import com.dawit.payments.domain.TransactionStatus;
import com.dawit.payments.domain.TransactionType;
import java.time.Instant;
import java.util.UUID;

public record TransactionResponse(
        UUID id,
        TransactionType type,
        TransactionStatus status,
        long amountCents,
        UUID sourceWalletId,
        UUID destWalletId,
        UUID initiatedBy,
        String idempotencyKey,
        String failureReason,
        Instant createdAt,
        Instant completedAt) {
}
