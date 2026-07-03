package com.dawit.payments.web.dto;

import java.util.UUID;

public record WalletResponse(UUID id, UUID userId, long balanceCents, String currency) {
}
