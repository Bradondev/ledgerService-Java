package com.Brandon.ledger_service.budget.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

// Body of POST /api/budgets and PUT /api/budgets/{id}.
// The category can't change on PUT; create a new budget instead.
public record BudgetRequest(
        @Size(max = 50) String category,

        @NotNull(message = "monthlyLimit is required")
        @DecimalMin(value = "0.01", message = "monthlyLimit must be at least 0.01")
        @Digits(integer = 15, fraction = 4)
        BigDecimal monthlyLimit,

        @Pattern(regexp = "^[A-Z]{3}$", message = "currency must be a 3-letter ISO code")
        String currency
) {
}
