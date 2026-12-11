package com.Brandon.ledger_service.transaction.dto;

import jakarta.validation.constraints.Size;

// Body of PATCH /api/transactions/{id}. Only descriptive fields can change;
// to change an amount, DELETE (reverse) the transaction and record a new one.
public record UpdateTransactionRequest(
        @Size(max = 500) String description,
        @Size(max = 50) String category,
        @Size(max = 255) String merchantName
) {
}
