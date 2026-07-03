package com.dawit.payments.service;

import com.dawit.payments.config.AppProperties;
import com.dawit.payments.domain.LedgerDirection;
import com.dawit.payments.domain.LedgerEntry;
import com.dawit.payments.domain.Transaction;
import com.dawit.payments.domain.TransactionStatus;
import com.dawit.payments.domain.TransactionType;
import com.dawit.payments.domain.Wallet;
import com.dawit.payments.repository.LedgerEntryRepository;
import com.dawit.payments.repository.TransactionRepository;
import com.dawit.payments.repository.WalletRepository;
import com.dawit.payments.web.DtoMapper;
import com.dawit.payments.web.dto.ReviewRequest;
import com.dawit.payments.web.dto.TransactionResponse;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final WalletRepository walletRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final AuditService auditService;
    private final TransactionFailureRecorder failureRecorder;
    private final long withdrawalReviewThresholdCents;

    public TransactionService(
            TransactionRepository transactionRepository,
            WalletRepository walletRepository,
            LedgerEntryRepository ledgerEntryRepository,
            AuditService auditService,
            TransactionFailureRecorder failureRecorder,
            AppProperties appProperties) {
        this.transactionRepository = transactionRepository;
        this.walletRepository = walletRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.auditService = auditService;
        this.failureRecorder = failureRecorder;
        this.withdrawalReviewThresholdCents = appProperties.withdrawalReviewThresholdCents();
    }

    @Transactional
    public TransactionResponse deposit(UUID actorUserId, UUID walletId, long amountCents, String idempotencyKey) {
        Wallet wallet = walletRepository.findByIdForUpdate(walletId)
                .orElseThrow(() -> new BusinessException("WALLET_NOT_FOUND", "Wallet not found"));

        Instant now = Instant.now();
        Transaction transaction = new Transaction(
                UUID.randomUUID(),
                TransactionType.DEPOSIT,
                TransactionStatus.COMPLETED,
                amountCents,
                null,
                wallet.getId(),
                actorUserId,
                idempotencyKey,
                null,
                now,
                now);
        transactionRepository.save(transaction);

        creditWallet(wallet, amountCents, transaction.getId(), now);

        auditService.record(
                actorUserId,
                "DEPOSIT_COMPLETED",
                "transaction",
                transaction.getId(),
                Map.of("amountCents", amountCents, "walletId", wallet.getId().toString()));

        return DtoMapper.toTransactionResponse(transaction);
    }

    @Transactional
    public TransactionResponse withdraw(UUID actorUserId, UUID walletId, long amountCents, String idempotencyKey) {
        Wallet wallet = walletRepository.findByIdForUpdate(walletId)
                .orElseThrow(() -> new BusinessException("WALLET_NOT_FOUND", "Wallet not found"));

        if (!wallet.getUserId().equals(actorUserId)) {
            throw new BusinessException("FORBIDDEN_WALLET", "Cannot withdraw from another user's wallet");
        }

        Instant now = Instant.now();
        boolean requiresReview = amountCents > withdrawalReviewThresholdCents;

        if (requiresReview) {
            if (wallet.getBalanceCents() < amountCents) {
                return failWithdrawal(actorUserId, wallet, amountCents, idempotencyKey, now, "Insufficient balance");
            }
            Transaction transaction = new Transaction(
                    UUID.randomUUID(),
                    TransactionType.WITHDRAWAL,
                    TransactionStatus.PENDING,
                    amountCents,
                    wallet.getId(),
                    null,
                    actorUserId,
                    idempotencyKey,
                    null,
                    now,
                    null);
            transactionRepository.save(transaction);
            auditService.record(
                    actorUserId,
                    "WITHDRAWAL_PENDING_REVIEW",
                    "transaction",
                    transaction.getId(),
                    Map.of("amountCents", amountCents, "walletId", wallet.getId().toString()));
            return DtoMapper.toTransactionResponse(transaction);
        }

        if (wallet.getBalanceCents() < amountCents) {
            return failWithdrawal(actorUserId, wallet, amountCents, idempotencyKey, now, "Insufficient balance");
        }

        Transaction transaction = new Transaction(
                UUID.randomUUID(),
                TransactionType.WITHDRAWAL,
                TransactionStatus.COMPLETED,
                amountCents,
                wallet.getId(),
                null,
                actorUserId,
                idempotencyKey,
                null,
                now,
                now);
        transactionRepository.save(transaction);
        debitWallet(wallet, amountCents, transaction.getId(), now);
        auditService.record(
                actorUserId,
                "WITHDRAWAL_COMPLETED",
                "transaction",
                transaction.getId(),
                Map.of("amountCents", amountCents, "walletId", wallet.getId().toString()));
        return DtoMapper.toTransactionResponse(transaction);
    }

    @Transactional
    public TransactionResponse transfer(
            UUID actorUserId,
            UUID sourceWalletId,
            UUID destWalletId,
            long amountCents,
            String idempotencyKey) {
        if (sourceWalletId.equals(destWalletId)) {
            throw new BusinessException("INVALID_TRANSFER", "Source and destination wallets must differ");
        }

        Wallet source = walletRepository.findByIdForUpdate(sourceWalletId)
                .orElseThrow(() -> new BusinessException("WALLET_NOT_FOUND", "Source wallet not found"));
        if (!source.getUserId().equals(actorUserId)) {
            throw new BusinessException("FORBIDDEN_WALLET", "Cannot transfer from another user's wallet");
        }

        Wallet dest = walletRepository.findByIdForUpdate(destWalletId)
                .orElseThrow(() -> new BusinessException("WALLET_NOT_FOUND", "Destination wallet not found"));

        Instant now = Instant.now();
        if (source.getBalanceCents() < amountCents) {
            Transaction failed = new Transaction(
                    UUID.randomUUID(),
                    TransactionType.TRANSFER,
                    TransactionStatus.FAILED,
                    amountCents,
                    source.getId(),
                    dest.getId(),
                    actorUserId,
                    idempotencyKey,
                    "Insufficient balance",
                    now,
                    now);
            failureRecorder.recordFailure(failed, actorUserId, "TRANSFER_FAILED");
            throw new BusinessException("INSUFFICIENT_BALANCE", "Insufficient balance for transfer");
        }

        Transaction transaction = new Transaction(
                UUID.randomUUID(),
                TransactionType.TRANSFER,
                TransactionStatus.COMPLETED,
                amountCents,
                source.getId(),
                dest.getId(),
                actorUserId,
                idempotencyKey,
                null,
                now,
                now);
        transactionRepository.save(transaction);

        debitWallet(source, amountCents, transaction.getId(), now);
        creditWallet(dest, amountCents, transaction.getId(), now);

        auditService.record(
                actorUserId,
                "TRANSFER_COMPLETED",
                "transaction",
                transaction.getId(),
                Map.of(
                        "amountCents", amountCents,
                        "sourceWalletId", source.getId().toString(),
                        "destWalletId", dest.getId().toString()));

        return DtoMapper.toTransactionResponse(transaction);
    }

    @Transactional
    public TransactionResponse reviewWithdrawal(UUID adminUserId, UUID transactionId, ReviewRequest request) {
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new BusinessException("TRANSACTION_NOT_FOUND", "Transaction not found"));

        if (transaction.getType() != TransactionType.WITHDRAWAL || transaction.getStatus() != TransactionStatus.PENDING) {
            throw new BusinessException("INVALID_REVIEW", "Only pending withdrawals can be reviewed");
        }

        Instant now = Instant.now();
        if (!request.approved()) {
            transaction.setStatus(TransactionStatus.REJECTED);
            transaction.setFailureReason(request.reason() != null ? request.reason() : "Rejected by admin");
            transaction.setCompletedAt(now);
            transactionRepository.save(transaction);
            auditService.record(
                    adminUserId,
                    "WITHDRAWAL_REJECTED",
                    "transaction",
                    transaction.getId(),
                    Map.of("reason", transaction.getFailureReason()));
            return DtoMapper.toTransactionResponse(transaction);
        }

        Wallet wallet = walletRepository.findByIdForUpdate(transaction.getSourceWalletId())
                .orElseThrow(() -> new BusinessException("WALLET_NOT_FOUND", "Wallet not found"));

        if (wallet.getBalanceCents() < transaction.getAmountCents()) {
            transaction.setStatus(TransactionStatus.FAILED);
            transaction.setFailureReason("Insufficient balance at approval time");
            transaction.setCompletedAt(now);
            transactionRepository.save(transaction);
            auditService.record(
                    adminUserId,
                    "WITHDRAWAL_APPROVAL_FAILED",
                    "transaction",
                    transaction.getId(),
                    Map.of("reason", "Insufficient balance at approval time"));
            throw new BusinessException("INSUFFICIENT_BALANCE", "Insufficient balance at approval time");
        }

        debitWallet(wallet, transaction.getAmountCents(), transaction.getId(), now);
        transaction.setStatus(TransactionStatus.COMPLETED);
        transaction.setCompletedAt(now);
        transactionRepository.save(transaction);

        auditService.record(
                adminUserId,
                "WITHDRAWAL_APPROVED",
                "transaction",
                transaction.getId(),
                Map.of("amountCents", transaction.getAmountCents()));

        return DtoMapper.toTransactionResponse(transaction);
    }

    @Transactional(readOnly = true)
    public TransactionResponse getTransaction(UUID transactionId, UUID requesterId, boolean isAdmin) {
        Transaction transaction = transactionRepository.findById(transactionId)
                .orElseThrow(() -> new BusinessException("TRANSACTION_NOT_FOUND", "Transaction not found"));

        if (!isAdmin && !transaction.getInitiatedBy().equals(requesterId)) {
            Wallet userWallet = walletRepository.findByUserId(requesterId).orElse(null);
            if (userWallet == null
                    || (!userWallet.getId().equals(transaction.getSourceWalletId())
                            && !userWallet.getId().equals(transaction.getDestWalletId()))) {
                throw new BusinessException("FORBIDDEN", "Cannot access this transaction");
            }
        }
        return DtoMapper.toTransactionResponse(transaction);
    }

    @Transactional(readOnly = true)
    public Page<TransactionResponse> listUserTransactions(UUID userId, Pageable pageable) {
        return transactionRepository.findUserRelatedTransactions(userId, pageable).map(DtoMapper::toTransactionResponse);
    }

    @Transactional(readOnly = true)
    public Page<TransactionResponse> listAdminTransactions(
            TransactionStatus status,
            TransactionType type,
            Instant from,
            Instant to,
            Pageable pageable) {
        return transactionRepository
                .findAdminTransactions(status, type, from, to, pageable)
                .map(DtoMapper::toTransactionResponse);
    }

    private TransactionResponse failWithdrawal(
            UUID actorUserId,
            Wallet wallet,
            long amountCents,
            String idempotencyKey,
            Instant now,
            String reason) {
        Transaction failed = new Transaction(
                UUID.randomUUID(),
                TransactionType.WITHDRAWAL,
                TransactionStatus.FAILED,
                amountCents,
                wallet.getId(),
                null,
                actorUserId,
                idempotencyKey,
                reason,
                now,
                now);
        failureRecorder.recordFailure(failed, actorUserId, "WITHDRAWAL_FAILED");
        throw new BusinessException("INSUFFICIENT_BALANCE", reason);
    }

    private void creditWallet(Wallet wallet, long amountCents, UUID transactionId, Instant now) {
        long newBalance = wallet.getBalanceCents() + amountCents;
        wallet.setBalanceCents(newBalance);
        wallet.setUpdatedAt(now);
        walletRepository.save(wallet);
        ledgerEntryRepository.save(new LedgerEntry(
                UUID.randomUUID(),
                transactionId,
                wallet.getId(),
                LedgerDirection.CREDIT,
                amountCents,
                newBalance,
                now));
    }

    private void debitWallet(Wallet wallet, long amountCents, UUID transactionId, Instant now) {
        long newBalance = wallet.getBalanceCents() - amountCents;
        wallet.setBalanceCents(newBalance);
        wallet.setUpdatedAt(now);
        walletRepository.save(wallet);
        ledgerEntryRepository.save(new LedgerEntry(
                UUID.randomUUID(),
                transactionId,
                wallet.getId(),
                LedgerDirection.DEBIT,
                amountCents,
                newBalance,
                now));
    }
}
