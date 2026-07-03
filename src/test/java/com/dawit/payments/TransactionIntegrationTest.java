package com.dawit.payments;

import com.dawit.payments.web.dto.AccountResponse;
import com.dawit.payments.web.dto.AuthResponse;
import com.dawit.payments.web.dto.DepositRequest;
import com.dawit.payments.web.dto.RegisterRequest;
import com.dawit.payments.web.dto.TransactionResponse;
import com.dawit.payments.web.dto.TransferRequest;
import com.dawit.payments.web.dto.WithdrawRequest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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

class TransactionIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void depositTransferAndInsufficientBalance() {
        AuthResponse sender = register("sender@example.com");
        AuthResponse receiver = register("receiver@example.com");

        AccountResponse senderAccount = getAccount(sender.accessToken());
        AccountResponse receiverAccount = getAccount(receiver.accessToken());

        HttpHeaders senderHeaders = authHeaders(sender.accessToken());
        DepositRequest depositRequest = new DepositRequest(senderAccount.wallet().id(), 10_000L);
        senderHeaders.set("Idempotency-Key", UUID.randomUUID().toString());
        ResponseEntity<TransactionResponse> depositResponse = restTemplate.exchange(
                "/api/v1/transactions/deposit",
                HttpMethod.POST,
                new HttpEntity<>(depositRequest, senderHeaders),
                TransactionResponse.class);
        assertThat(depositResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(depositResponse.getBody().amountCents()).isEqualTo(10_000L);

        HttpHeaders transferHeaders = authHeaders(sender.accessToken());
        transferHeaders.set("Idempotency-Key", UUID.randomUUID().toString());
        TransferRequest transferRequest = new TransferRequest(receiverAccount.wallet().id(), 4_000L);
        ResponseEntity<TransactionResponse> transferResponse = restTemplate.exchange(
                "/api/v1/transactions/transfer",
                HttpMethod.POST,
                new HttpEntity<>(transferRequest, transferHeaders),
                TransactionResponse.class);
        assertThat(transferResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        AccountResponse senderAfter = getAccount(sender.accessToken());
        AccountResponse receiverAfter = getAccount(receiver.accessToken());
        assertThat(senderAfter.wallet().balanceCents()).isEqualTo(6_000L);
        assertThat(receiverAfter.wallet().balanceCents()).isEqualTo(4_000L);

        HttpHeaders withdrawHeaders = authHeaders(sender.accessToken());
        withdrawHeaders.set("Idempotency-Key", UUID.randomUUID().toString());
        WithdrawRequest withdrawRequest = new WithdrawRequest(9_000L);
        ResponseEntity<String> withdrawResponse = restTemplate.exchange(
                "/api/v1/transactions/withdraw",
                HttpMethod.POST,
                new HttpEntity<>(withdrawRequest, withdrawHeaders),
                String.class);
        assertThat(withdrawResponse.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        JsonNode error = parseJson(withdrawResponse.getBody());
        assertThat(error.get("error").asText()).isEqualTo("INSUFFICIENT_BALANCE");
    }

    private AuthResponse register(String email) {
        RegisterRequest request = new RegisterRequest(email, "Password123!");
        ResponseEntity<AuthResponse> response =
                restTemplate.postForEntity("/api/v1/auth/register", request, AuthResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        return response.getBody();
    }

    private AccountResponse getAccount(String token) {
        HttpHeaders headers = authHeaders(token);
        ResponseEntity<AccountResponse> response = restTemplate.exchange(
                "/api/v1/accounts/me", HttpMethod.GET, new HttpEntity<>(headers), AccountResponse.class);
        return response.getBody();
    }

    private HttpHeaders authHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }

    private JsonNode parseJson(String body) {
        try {
            return objectMapper.readTree(body);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }
}
