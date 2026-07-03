package com.dawit.payments.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, long withdrawalReviewThresholdCents, Seed seed) {

    public record Jwt(String secret, long expirationMs) {
    }

    public record Seed(boolean enabled) {
    }
}
