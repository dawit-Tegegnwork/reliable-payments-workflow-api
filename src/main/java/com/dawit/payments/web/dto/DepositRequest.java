package com.dawit.payments.web.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record DepositRequest(
        @NotNull UUID walletId,
        @Min(1) long amountCents) {
}
