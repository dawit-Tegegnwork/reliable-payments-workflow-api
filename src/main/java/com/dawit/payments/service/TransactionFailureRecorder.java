package com.dawit.payments.service;

import com.dawit.payments.domain.Transaction;
import com.dawit.payments.repository.TransactionRepository;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransactionFailureRecorder {

    private final TransactionRepository transactionRepository;
    private final AuditService auditService;

    public TransactionFailureRecorder(TransactionRepository transactionRepository, AuditService auditService) {
        this.transactionRepository = transactionRepository;
        this.auditService = auditService;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(Transaction failed, UUID actorUserId, String auditAction) {
        transactionRepository.save(failed);
        auditService.record(
                actorUserId,
                auditAction,
                "transaction",
                failed.getId(),
                Map.of(
                        "reason",
                        failed.getFailureReason() != null ? failed.getFailureReason() : "failed",
                        "amountCents",
                        failed.getAmountCents()));
    }
}
