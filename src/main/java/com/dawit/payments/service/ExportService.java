package com.dawit.payments.service;

import com.dawit.payments.domain.Transaction;
import com.dawit.payments.domain.TransactionStatus;
import com.dawit.payments.domain.TransactionType;
import com.dawit.payments.repository.TransactionRepository;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@Service
public class ExportService {

    private final TransactionRepository transactionRepository;

    public ExportService(TransactionRepository transactionRepository) {
        this.transactionRepository = transactionRepository;
    }

    @Transactional(readOnly = true)
    public StreamingResponseBody exportTransactionsCsv(
            TransactionStatus status,
            TransactionType type,
            Instant from,
            Instant to) {
        return outputStream -> {
            try (Writer writer = new OutputStreamWriter(outputStream, StandardCharsets.UTF_8)) {
                writer.write("id,type,status,amount_cents,source_wallet_id,dest_wallet_id,initiated_by,created_at,completed_at\n");
                int page = 0;
                Page<Transaction> batch;
                do {
                    batch = transactionRepository.findAdminTransactions(
                            status, type, from, to, PageRequest.of(page, 200));
                    for (Transaction tx : batch.getContent()) {
                        writer.write(String.join(
                                ",",
                                csv(tx.getId()),
                                csv(tx.getType()),
                                csv(tx.getStatus()),
                                String.valueOf(tx.getAmountCents()),
                                csv(tx.getSourceWalletId()),
                                csv(tx.getDestWalletId()),
                                csv(tx.getInitiatedBy()),
                                csv(tx.getCreatedAt()),
                                csv(tx.getCompletedAt())));
                        writer.write("\n");
                    }
                    page++;
                } while (batch.hasNext());
                writer.flush();
            } catch (IOException e) {
                throw new BusinessException("EXPORT_FAILED", "Failed to export transactions");
            }
        };
    }

    private static String csv(Object value) {
        if (value == null) {
            return "";
        }
        String text = value.toString();
        if (text.contains(",") || text.contains("\"")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }
}
