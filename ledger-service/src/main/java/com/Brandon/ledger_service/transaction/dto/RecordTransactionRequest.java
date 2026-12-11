package com.Brandon.ledger_service.transaction.dto;

import com.Brandon.ledger_service.transaction.TransactionType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

// Body of POST /api/transactions: money in or out of one of your accounts.
public record RecordTransactionRequest(
        @NotNull(message = "accountId is required") UUID accountId,

        // INCOME or EXPENSE.
        @NotNull(message = "type is required") TransactionType type,

        @NotNull(message = "amount is required")
        @DecimalMin(value = "0.01", message = "amount must be at least 0.01")
        @Digits(integer = 15, fraction = 4, message = "amount has too many digits")
        BigDecimal amount,

        @Size(max = 50) String category,
        @Size(max = 500) String description,
        @Size(max = 255) String merchantName,
        Instant occurredAt,
        @Size(max = 255) String idempotencyKey
) {
}
