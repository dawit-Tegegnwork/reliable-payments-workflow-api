package com.dawit.payments.repository;

import com.dawit.payments.domain.Transaction;
import com.dawit.payments.domain.TransactionStatus;
import com.dawit.payments.domain.TransactionType;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

    Page<Transaction> findByInitiatedByOrderByCreatedAtDesc(UUID initiatedBy, Pageable pageable);

    @Query("""
            SELECT t FROM Transaction t
            WHERE (:status IS NULL OR t.status = :status)
              AND (:type IS NULL OR t.type = :type)
              AND (:from IS NULL OR t.createdAt >= :from)
              AND (:to IS NULL OR t.createdAt <= :to)
            ORDER BY t.createdAt DESC
            """)
    Page<Transaction> findAdminTransactions(
            @Param("status") TransactionStatus status,
            @Param("type") TransactionType type,
            @Param("from") Instant from,
            @Param("to") Instant to,
            Pageable pageable);

    @Query("""
            SELECT t FROM Transaction t
            WHERE t.initiatedBy = :userId
               OR t.sourceWalletId IN (SELECT w.id FROM Wallet w WHERE w.userId = :userId)
               OR t.destWalletId IN (SELECT w.id FROM Wallet w WHERE w.userId = :userId)
            ORDER BY t.createdAt DESC
            """)
    Page<Transaction> findUserRelatedTransactions(@Param("userId") UUID userId, Pageable pageable);
}
