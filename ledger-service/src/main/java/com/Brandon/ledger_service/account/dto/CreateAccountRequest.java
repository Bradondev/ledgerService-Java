package com.Brandon.ledger_service.account.dto;

import com.Brandon.ledger_service.account.AccountSubtype;
import com.Brandon.ledger_service.account.AccountType;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;

// Body of POST /api/accounts. The owner comes from the JWT, not the body.
public record CreateAccountRequest(
        @NotBlank(message = "name is required")
        @Size(max = 255)
        String name,

        @NotNull(message = "subtype is required")
        AccountSubtype subtype,

        // Optional: defaults from subtype (CREDIT_CARD -> LIABILITY, etc.).
        AccountType accountType,

        // Optional, defaults to USD.
        @Pattern(regexp = "^[A-Z]{3}$", message = "currency must be a 3-letter ISO code")
        String currency,

        @Size(max = 255) String institution,
        @Size(max = 10) String mask,

        // What the account shows today. For credit cards and loans, the
        // amount owed as a positive number.
        @Digits(integer = 15, fraction = 4, message = "openingBalance has too many digits")
        BigDecimal openingBalance,

        // Optional: when that balance was true (defaults to now). Back-dating
        // it makes net-worth history start from the right place.
        @PastOrPresent(message = "openingBalanceAt can't be in the future")
        Instant openingBalanceAt
) {
}
