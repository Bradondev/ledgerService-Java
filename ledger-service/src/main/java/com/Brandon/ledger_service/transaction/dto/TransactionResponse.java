package com.Brandon.ledger_service.transaction.dto;

import com.Brandon.ledger_service.transaction.Transaction;
import com.Brandon.ledger_service.transaction.TransactionSource;
import com.Brandon.ledger_service.transaction.TransactionStatus;
import com.Brandon.ledger_service.transaction.TransactionType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

public record TransactionResponse(
        UUID id,
        TransactionType type,
        TransactionStatus status,
        TransactionSource source,
        BigDecimal amount,
        String currency,
        UUID fromAccountId,
        UUID toAccountId,
        String description,
        String merchantName,
        String category,
        Instant occurredAt,
        UUID reversesTransactionId,
        Instant createdAt
) {
    public static TransactionResponse fromEntity(Transaction t) {
        return new TransactionResponse(
                t.getId(),
                t.getType(),
                t.getStatus(),
                t.getSource(),
                t.getAmount() == null ? null : t.getAmount().setScale(2, RoundingMode.HALF_UP),
                t.getCurrency(),
                t.getFromAccountId(),
                t.getToAccountId(),
                t.getDescription(),
                t.getMerchantName(),
                t.getCategory(),
                t.getOccurredAt(),
                t.getReversesTransactionId(),
                t.getCreatedAt()
        );
    }
}
