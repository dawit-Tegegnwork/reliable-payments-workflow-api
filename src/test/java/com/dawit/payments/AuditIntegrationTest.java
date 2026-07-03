package com.dawit.payments;

import com.dawit.payments.repository.AuditEventRepository;
import com.dawit.payments.web.dto.AccountResponse;
import com.dawit.payments.web.dto.AuthResponse;
import com.dawit.payments.web.dto.DepositRequest;
import com.dawit.payments.web.dto.RegisterRequest;
import com.dawit.payments.web.dto.TransactionResponse;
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

class AuditIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private AuditEventRepository auditEventRepository;

    @Test
    void depositCreatesAuditEvent() {
        long before = auditEventRepository.count();

        AuthResponse user = register("audit-user@example.com");
        AccountResponse account = getAccount(user.accessToken());

        HttpHeaders headers = authHeaders(user.accessToken());
        headers.set("Idempotency-Key", UUID.randomUUID().toString());
        DepositRequest depositRequest = new DepositRequest(account.wallet().id(), 1_000L);
        ResponseEntity<TransactionResponse> response = restTemplate.exchange(
                "/api/v1/transactions/deposit",
                HttpMethod.POST,
                new HttpEntity<>(depositRequest, headers),
                TransactionResponse.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(auditEventRepository.count()).isGreaterThan(before);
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

    private HttpHeaders authHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        return headers;
    }
}
