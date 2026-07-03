package com.dawit.payments.web.dto;

public record AuthResponse(String accessToken, String tokenType, UserResponse user) {
}
