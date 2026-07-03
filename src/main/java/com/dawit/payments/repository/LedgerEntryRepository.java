package com.dawit.payments.repository;

import com.dawit.payments.domain.LedgerEntry;
import com.dawit.payments.domain.LedgerDirection;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {

    List<LedgerEntry> findByWalletIdOrderByCreatedAtAsc(UUID walletId);

    @Query("""
            SELECT COALESCE(SUM(e.amountCents), 0) FROM LedgerEntry e
            WHERE e.walletId = :walletId
              AND e.direction = :direction
              AND e.createdAt >= :from
              AND e.createdAt <= :to
            """)
    long sumAmountByWalletDirectionAndPeriod(
            @Param("walletId") UUID walletId,
            @Param("direction") LedgerDirection direction,
            @Param("from") Instant from,
            @Param("to") Instant to);

    @Query("""
            SELECT COALESCE(SUM(CASE WHEN e.direction = 'CREDIT' THEN e.amountCents ELSE -e.amountCents END), 0)
            FROM LedgerEntry e
            WHERE e.walletId = :walletId
            """)
    long netLedgerBalance(@Param("walletId") UUID walletId);
}
