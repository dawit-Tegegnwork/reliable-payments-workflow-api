package com.dawit.payments.web;

import com.dawit.payments.domain.Transaction;
import com.dawit.payments.domain.User;
import com.dawit.payments.domain.Wallet;
import com.dawit.payments.domain.AuditEvent;
import com.dawit.payments.web.dto.AccountResponse;
import com.dawit.payments.web.dto.AuditEventResponse;
import com.dawit.payments.web.dto.TransactionResponse;
import com.dawit.payments.web.dto.UserResponse;
import com.dawit.payments.web.dto.WalletResponse;

public final class DtoMapper {

    private DtoMapper() {
    }

    public static UserResponse toUserResponse(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getRole(), user.getCreatedAt());
    }

    public static WalletResponse toWalletResponse(Wallet wallet) {
        return new WalletResponse(wallet.getId(), wallet.getUserId(), wallet.getBalanceCents(), wallet.getCurrency());
    }

    public static AccountResponse toAccountResponse(User user, Wallet wallet) {
        return new AccountResponse(toUserResponse(user), toWalletResponse(wallet));
    }

    public static TransactionResponse toTransactionResponse(Transaction transaction) {
        return new TransactionResponse(
                transaction.getId(),
                transaction.getType(),
                transaction.getStatus(),
                transaction.getAmountCents(),
                transaction.getSourceWalletId(),
                transaction.getDestWalletId(),
                transaction.getInitiatedBy(),
                transaction.getIdempotencyKey(),
                transaction.getFailureReason(),
                transaction.getCreatedAt(),
                transaction.getCompletedAt());
    }

    public static AuditEventResponse toAuditEventResponse(AuditEvent event) {
        return new AuditEventResponse(
                event.getId(),
                event.getActorUserId(),
                event.getAction(),
                event.getEntityType(),
                event.getEntityId(),
                event.getMetadata(),
                event.getCreatedAt());
    }
}
