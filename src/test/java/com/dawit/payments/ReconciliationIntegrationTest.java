package com.dawit.payments;

import com.dawit.payments.domain.User;
import com.dawit.payments.domain.UserRole;
import com.dawit.payments.domain.Wallet;
import com.dawit.payments.repository.LedgerEntryRepository;
import com.dawit.payments.repository.UserRepository;
import com.dawit.payments.repository.WalletRepository;
import com.dawit.payments.service.ReconciliationService;
import com.dawit.payments.service.TransactionService;
import com.dawit.payments.web.dto.ReconciliationReportResponse;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

class ReconciliationIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WalletRepository walletRepository;

    @Autowired
    private TransactionService transactionService;

    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;

    @Autowired
    private ReconciliationService reconciliationService;

    @Test
    void ledgerNetMatchesWalletBalance() {
        Instant now = Instant.now();
        User user = userRepository.save(new User(
                UUID.randomUUID(), "recon@example.com", "hash", UserRole.USER, now));
        Wallet wallet = walletRepository.save(new Wallet(UUID.randomUUID(), user.getId(), 0L, "USD", now));

        transactionService.deposit(user.getId(), wallet.getId(), 12_000L, "recon-deposit");

        Wallet updated = walletRepository.findById(wallet.getId()).orElseThrow();
        long ledgerNet = ledgerEntryRepository.netLedgerBalance(wallet.getId());
        assertThat(ledgerNet).isEqualTo(updated.getBalanceCents());

        Instant from = now.minus(1, ChronoUnit.HOURS);
        Instant to = now.plus(1, ChronoUnit.HOURS);
        ReconciliationReportResponse report = reconciliationService.buildReport(from, to);
        ReconciliationReportResponse.WalletReconciliation row = report.wallets().stream()
                .filter(w -> w.walletId().equals(wallet.getId()))
                .findFirst()
                .orElseThrow();
        assertThat(row.balanced()).isTrue();
        assertThat(row.closingBalanceCents()).isEqualTo(12_000L);
    }
}
