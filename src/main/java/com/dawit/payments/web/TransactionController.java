package com.dawit.payments.web;

import com.dawit.payments.domain.TransactionStatus;
import com.dawit.payments.domain.TransactionType;
import com.dawit.payments.security.AuthenticatedUser;
import com.dawit.payments.service.AuthService;
import com.dawit.payments.service.BusinessException;
import com.dawit.payments.service.IdempotencyService;
import com.dawit.payments.service.TransactionService;
import com.dawit.payments.service.WalletService;
import com.dawit.payments.web.dto.DepositRequest;
import com.dawit.payments.web.dto.TransactionResponse;
import com.dawit.payments.web.dto.TransferRequest;
import com.dawit.payments.web.dto.WithdrawRequest;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {

    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";

    private final AuthService authService;
    private final TransactionService transactionService;
    private final WalletService walletService;
    private final IdempotencyService idempotencyService;
    private final ObjectMapper objectMapper;

    public TransactionController(
            AuthService authService,
            TransactionService transactionService,
            WalletService walletService,
            IdempotencyService idempotencyService,
            ObjectMapper objectMapper) {
        this.authService = authService;
        this.transactionService = transactionService;
        this.walletService = walletService;
        this.idempotencyService = idempotencyService;
        this.objectMapper = objectMapper;
    }

    @PostMapping("/deposit")
    public ResponseEntity<TransactionResponse> deposit(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestHeader(IDEMPOTENCY_KEY_HEADER) String idempotencyKey,
            @Valid @RequestBody DepositRequest request) throws Exception {
        AuthenticatedUser user = authService.requireUser(principal);
        return executeIdempotent(user.getId(), idempotencyKey, request, () -> {
            walletService.getWallet(request.walletId());
            TransactionResponse response = transactionService.deposit(
                    user.getId(), request.walletId(), request.amountCents(), idempotencyKey);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        });
    }

    @PostMapping("/withdraw")
    public ResponseEntity<TransactionResponse> withdraw(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestHeader(IDEMPOTENCY_KEY_HEADER) String idempotencyKey,
            @Valid @RequestBody WithdrawRequest request) throws Exception {
        AuthenticatedUser user = authService.requireUser(principal);
        return executeIdempotent(user.getId(), idempotencyKey, request, () -> {
            UUID walletId = walletService.getWalletForUser(user.getId()).getId();
            TransactionResponse response = transactionService.withdraw(
                    user.getId(), walletId, request.amountCents(), idempotencyKey);
            HttpStatus status = response.status() == TransactionStatus.PENDING
                    ? HttpStatus.ACCEPTED
                    : HttpStatus.CREATED;
            return ResponseEntity.status(status).body(response);
        });
    }

    @PostMapping("/transfer")
    public ResponseEntity<TransactionResponse> transfer(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @RequestHeader(IDEMPOTENCY_KEY_HEADER) String idempotencyKey,
            @Valid @RequestBody TransferRequest request) throws Exception {
        AuthenticatedUser user = authService.requireUser(principal);
        return executeIdempotent(user.getId(), idempotencyKey, request, () -> {
            UUID sourceWalletId = walletService.getWalletForUser(user.getId()).getId();
            TransactionResponse response = transactionService.transfer(
                    user.getId(),
                    sourceWalletId,
                    request.destinationWalletId(),
                    request.amountCents(),
                    idempotencyKey);
            return ResponseEntity.status(HttpStatus.CREATED).body(response);
        });
    }

    @GetMapping
    public Page<TransactionResponse> list(
            @AuthenticationPrincipal AuthenticatedUser principal, Pageable pageable) {
        AuthenticatedUser user = authService.requireUser(principal);
        return transactionService.listUserTransactions(user.getId(), pageable);
    }

    @GetMapping("/{id}")
    public TransactionResponse get(
            @AuthenticationPrincipal AuthenticatedUser principal, @PathVariable UUID id) {
        AuthenticatedUser user = authService.requireUser(principal);
        boolean isAdmin = user.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
        return transactionService.getTransaction(id, user.getId(), isAdmin);
    }

    private ResponseEntity<TransactionResponse> executeIdempotent(
            UUID userId,
            String idempotencyKey,
            Object request,
            IdempotentOperation operation) throws Exception {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BusinessException("IDEMPOTENCY_KEY_REQUIRED", "Idempotency-Key header is required");
        }
        String requestBody = objectMapper.writeValueAsString(request);
        var cached = idempotencyService.findCached(userId, idempotencyKey, requestBody);
        if (cached.isPresent()) {
            TransactionResponse body = idempotencyService.deserializeTransaction(cached.get().responseBody());
            return ResponseEntity.status(cached.get().status()).body(body);
        }

        ResponseEntity<TransactionResponse> response = operation.execute();
        idempotencyService.store(
                userId,
                idempotencyKey,
                requestBody,
                response.getStatusCode().value(),
                response.getBody());
        return response;
    }

    @FunctionalInterface
    private interface IdempotentOperation {
        ResponseEntity<TransactionResponse> execute() throws Exception;
    }
}
