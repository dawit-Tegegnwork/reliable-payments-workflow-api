package com.dawit.payments.web.dto;

import jakarta.validation.constraints.NotNull;

public record ReviewRequest(@NotNull boolean approved, String reason) {
}
