package com.dawit.payments;

import com.dawit.payments.web.dto.AccountResponse;
import com.dawit.payments.web.dto.AuthResponse;
import com.dawit.payments.web.dto.DepositRequest;
import com.dawit.payments.web.dto.RegisterRequest;
import com.dawit.payments.web.dto.TransactionResponse;
import com.dawit.payments.web.dto.TransferRequest;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class IdempotencyIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void duplicateTransferReturnsCachedResponseWithoutDoubleDebit() {
        AuthResponse sender = register("idem-sender@example.com");
        AuthResponse receiver = register("idem-receiver@example.com");

        AccountResponse senderAccount = getAccount(sender.accessToken());
        AccountResponse receiverAccount = getAccount(receiver.accessToken());

        deposit(sender.accessToken(), senderAccount.wallet().id(), 20_000L, UUID.randomUUID().toString());

        String idempotencyKey = UUID.randomUUID().toString();
        TransferRequest transferRequest = new TransferRequest(receiverAccount.wallet().id(), 5_000L);

        ResponseEntity<TransactionResponse> first = transfer(sender.accessToken(), transferRequest, idempotencyKey);
        ResponseEntity<TransactionResponse> second = transfer(sender.accessToken(), transferRequest, idempotencyKey);

        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(second.getBody().id()).isEqualTo(first.getBody().id());

        AccountResponse senderAfter = getAccount(sender.accessToken());
        AccountResponse receiverAfter = getAccount(receiver.accessToken());
        assertThat(senderAfter.wallet().balanceCents()).isEqualTo(15_000L);
        assertThat(receiverAfter.wallet().balanceCents()).isEqualTo(5_000L);
    }

    private AuthResponse register(String email) {
        RegisterRequest request = new RegisterRequest(email, "Password123!");
        ResponseEntity<AuthResponse> response =
                restTemplate.postForEntity("/api/v1/auth/register", request, AuthResponse.class);
        return response.getBody();
    }

    private AccountResponse getAccount(String token) {
        HttpHeaders headers = authHeaders(token);
        ResponseEntity<AccountResponse> response = restTemplate.exchange(
                "/api/v1/accounts/me", HttpMethod.GET, new HttpEntity<>(headers), AccountResponse.class);
        return response.getBody();
    }

    private void deposit(String token, UUID walletId, long amountCents, String idempotencyKey) {
        HttpHeaders headers = authHeaders(token);
        headers.set("Idempotency-Key", idempotencyKey);
        DepositRequest request = new DepositRequest(walletId, amountCents);
        restTemplate.exchange(
                "/api/v1/transactions/deposit",
                HttpMethod.POST,
                new HttpEntity<>(request, headers),
                TransactionResponse.class);
    }

    private ResponseEntity<TransactionResponse> transfer(
            String token, TransferRequest request, String idempotencyKey) {
        HttpHeaders headers = authHeaders(token);
        headers.set("Idempotency-Key", idempotencyKey);
        return restTemplate.exchange(
                "/api/v1/transactions/transfer",
                HttpMethod.POST,
                new HttpEntity<>(request, headers),
                TransactionResponse.class);
    }

    private HttpHeaders authHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }
}
