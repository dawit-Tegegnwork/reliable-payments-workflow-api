package com.dawit.payments;

import com.dawit.payments.web.dto.AuthResponse;
import com.dawit.payments.web.dto.LoginRequest;
import com.dawit.payments.web.dto.RegisterRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

class AuthIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private TestRestTemplate restTemplate;

    @Test
    void registerLoginAndAccessProtectedEndpoint() {
        RegisterRequest registerRequest = new RegisterRequest("user1@example.com", "Password123!");
        ResponseEntity<AuthResponse> registerResponse =
                restTemplate.postForEntity("/api/v1/auth/register", registerRequest, AuthResponse.class);
        assertThat(registerResponse.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(registerResponse.getBody().accessToken()).isNotBlank();

        LoginRequest loginRequest = new LoginRequest("user1@example.com", "Password123!");
        ResponseEntity<AuthResponse> loginResponse =
                restTemplate.postForEntity("/api/v1/auth/login", loginRequest, AuthResponse.class);
        assertThat(loginResponse.getStatusCode()).isEqualTo(HttpStatus.OK);

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(loginResponse.getBody().accessToken());
        ResponseEntity<String> accountResponse = restTemplate.exchange(
                "/api/v1/accounts/me", HttpMethod.GET, new HttpEntity<>(headers), String.class);
        assertThat(accountResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(accountResponse.getBody()).contains("user1@example.com");
    }

    @Test
    void protectedEndpointRequiresAuthentication() {
        ResponseEntity<String> response = restTemplate.getForEntity("/api/v1/accounts/me", String.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void userCannotAccessAdminEndpoints() {
        RegisterRequest registerRequest = new RegisterRequest("user2@example.com", "Password123!");
        ResponseEntity<AuthResponse> registerResponse =
                restTemplate.postForEntity("/api/v1/auth/register", registerRequest, AuthResponse.class);

        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(registerResponse.getBody().accessToken());
        ResponseEntity<String> adminResponse = restTemplate.exchange(
                "/api/v1/admin/audit", HttpMethod.GET, new HttpEntity<>(headers), String.class);
        assertThat(adminResponse.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
