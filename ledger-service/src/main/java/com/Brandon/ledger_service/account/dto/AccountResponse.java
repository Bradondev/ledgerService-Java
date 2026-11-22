package com.Brandon.ledger_service.account.dto;

import com.Brandon.ledger_service.account.Account;
import com.Brandon.ledger_service.account.AccountSource;
import com.Brandon.ledger_service.account.AccountSubtype;
import com.Brandon.ledger_service.account.AccountType;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

// `balance` follows the ledger's sign rule: positive is money you have,
// negative is money you owe (a credit card with $300 owed shows -300.00).
public record AccountResponse(
        UUID id,
        UUID ownerId,
        String name,
        AccountType accountType,
        AccountSubtype subtype,
        String currency,
        String institution,
        String mask,
        AccountSource source,
        UUID connectionId,
        boolean archived,
        BigDecimal balance,
        Instant createdAt
) {
    // Converts a JPA entity into this API-facing DTO.
    // Keeping this conversion here (rather than in the entity or service)
    // keeps the mapping logic colocated with the shape it's producing.
    public static AccountResponse fromEntity(Account account, BigDecimal balance) {
        return new AccountResponse(
                account.getId(),
                account.getOwnerId(),
                account.getName(),
                account.getAccountType(),
                account.getSubtype(),
                account.getCurrency(),
                account.getInstitution(),
                account.getMask(),
                account.getSource(),
                account.getConnectionId(),
                account.isArchived(),
                balance == null ? null : balance.setScale(2, RoundingMode.HALF_UP),
                account.getCreatedAt()
        );
    }
}
