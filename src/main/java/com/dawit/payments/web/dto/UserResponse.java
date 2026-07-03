package com.dawit.payments.web.dto;

import com.dawit.payments.domain.UserRole;
import java.time.Instant;
import java.util.UUID;

public record UserResponse(UUID id, String email, UserRole role, Instant createdAt) {
}
