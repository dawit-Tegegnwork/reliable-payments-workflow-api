package com.dawit.payments.service;

import com.dawit.payments.domain.LedgerDirection;
import com.dawit.payments.domain.Wallet;
import com.dawit.payments.repository.LedgerEntryRepository;
import com.dawit.payments.repository.WalletRepository;
import com.dawit.payments.web.dto.ReconciliationReportResponse;
import com.dawit.payments.web.dto.ReconciliationReportResponse.WalletReconciliation;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReconciliationService {

    private final WalletRepository walletRepository;
    private final LedgerEntryRepository ledgerEntryRepository;

    public ReconciliationService(WalletRepository walletRepository, LedgerEntryRepository ledgerEntryRepository) {
        this.walletRepository = walletRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
    }

    @Transactional(readOnly = true)
    public ReconciliationReportResponse buildReport(Instant from, Instant to) {
        List<Wallet> wallets = walletRepository.findAll();
        List<WalletReconciliation> rows = new ArrayList<>();

        for (Wallet wallet : wallets) {
            long credits = ledgerEntryRepository.sumAmountByWalletDirectionAndPeriod(
                    wallet.getId(), LedgerDirection.CREDIT, from, to);
            long debits = ledgerEntryRepository.sumAmountByWalletDirectionAndPeriod(
                    wallet.getId(), LedgerDirection.DEBIT, from, to);
            long ledgerNet = ledgerEntryRepository.netLedgerBalance(wallet.getId());
            long closing = wallet.getBalanceCents();
            long opening = closing - credits + debits;
            boolean balanced = ledgerNet == closing;

            rows.add(new WalletReconciliation(
                    wallet.getId(),
                    wallet.getUserId(),
                    opening,
                    credits,
                    debits,
                    closing,
                    ledgerNet,
                    balanced));
        }

        return new ReconciliationReportResponse(from, to, rows);
    }
}
