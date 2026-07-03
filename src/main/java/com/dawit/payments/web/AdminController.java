package com.dawit.payments.web;

import com.dawit.payments.domain.TransactionStatus;
import com.dawit.payments.domain.TransactionType;
import com.dawit.payments.repository.AuditEventRepository;
import com.dawit.payments.security.AuthenticatedUser;
import com.dawit.payments.service.AuditService;
import com.dawit.payments.service.AuthService;
import com.dawit.payments.service.ExportService;
import com.dawit.payments.service.ReconciliationService;
import com.dawit.payments.service.TransactionService;
import com.dawit.payments.web.dto.AuditEventResponse;
import com.dawit.payments.web.dto.ReconciliationReportResponse;
import com.dawit.payments.web.dto.ReviewRequest;
import com.dawit.payments.web.dto.TransactionResponse;
import jakarta.validation.Valid;
import java.time.Instant;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {

    private final AuthService authService;
    private final TransactionService transactionService;
    private final AuditEventRepository auditEventRepository;
    private final AuditService auditService;
    private final ReconciliationService reconciliationService;
    private final ExportService exportService;

    public AdminController(
            AuthService authService,
            TransactionService transactionService,
            AuditEventRepository auditEventRepository,
            AuditService auditService,
            ReconciliationService reconciliationService,
            ExportService exportService) {
        this.authService = authService;
        this.transactionService = transactionService;
        this.auditEventRepository = auditEventRepository;
        this.auditService = auditService;
        this.reconciliationService = reconciliationService;
        this.exportService = exportService;
    }

    @GetMapping("/transactions")
    public Page<TransactionResponse> listTransactions(
            @RequestParam(required = false) TransactionStatus status,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            Pageable pageable) {
        return transactionService.listAdminTransactions(status, type, from, to, pageable);
    }

    @PatchMapping("/transactions/{id}/review")
    public TransactionResponse review(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable java.util.UUID id,
            @Valid @RequestBody ReviewRequest request) {
        AuthenticatedUser admin = authService.requireUser(principal);
        return transactionService.reviewWithdrawal(admin.getId(), id, request);
    }

    @GetMapping("/audit")
    public Page<AuditEventResponse> audit(Pageable pageable) {
        return auditEventRepository.findAllByOrderByCreatedAtDesc(pageable).map(DtoMapper::toAuditEventResponse);
    }

    @GetMapping("/reports/reconciliation")
    public ReconciliationReportResponse reconciliation(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @AuthenticationPrincipal AuthenticatedUser principal) {
        AuthenticatedUser admin = authService.requireUser(principal);
        ReconciliationReportResponse report = reconciliationService.buildReport(from, to);
        auditService.record(
                admin.getId(),
                "RECONCILIATION_REPORT_GENERATED",
                "report",
                null,
                Map.of("from", from.toString(), "to", to.toString()));
        return report;
    }

    @GetMapping(value = "/export/transactions.csv", produces = "text/csv")
    public ResponseEntity<StreamingResponseBody> exportCsv(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestParam(required = false) TransactionStatus status,
            @RequestParam(required = false) TransactionType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to) {
        AuthenticatedUser admin = authService.requireUser(principal);
        auditService.record(
                admin.getId(),
                "TRANSACTIONS_EXPORTED",
                "export",
                null,
                Map.of("status", status != null ? status.name() : "ALL"));
        StreamingResponseBody body = exportService.exportTransactionsCsv(status, type, from, to);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=transactions.csv")
                .contentType(MediaType.parseMediaType("text/csv"))
                .body(body);
    }
}
