package com.Brandon.ledger_service.transaction.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

// Body of POST /api/transactions/transfer.
public record TransferRequest(
        @NotNull(message = "fromAccountId is required") UUID fromAccountId,
        @NotNull(message = "toAccountId is required") UUID toAccountId,

        @NotNull(message = "amount is required")
        @DecimalMin(value = "0.01", message = "amount must be at least 0.01")
        @Digits(integer = 15, fraction = 4, message = "amount has too many digits")
        BigDecimal amount,

        @Size(max = 500) String description,
        Instant occurredAt,

        // Optional here; can also be sent as the Idempotency-Key header.
        @Size(max = 255) String idempotencyKey
) {
}
