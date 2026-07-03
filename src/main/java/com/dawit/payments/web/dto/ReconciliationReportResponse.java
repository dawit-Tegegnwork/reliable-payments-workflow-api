package com.dawit.payments.web.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record ReconciliationReportResponse(Instant from, Instant to, List<WalletReconciliation> wallets) {

    public record WalletReconciliation(
            UUID walletId,
            UUID userId,
            long openingBalanceCents,
            long totalCreditsCents,
            long totalDebitsCents,
            long closingBalanceCents,
            long ledgerNetCents,
            boolean balanced) {
    }
}
