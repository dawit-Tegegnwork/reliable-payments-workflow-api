package com.dawit.payments.web.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record TransferRequest(
        @NotNull UUID destinationWalletId,
        @Min(1) long amountCents) {
}
