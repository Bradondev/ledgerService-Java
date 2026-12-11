package com.Brandon.ledger_service.budget.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record BudgetProgress(
        UUID id,
        String category,
        BigDecimal monthlyLimit,
        String currency,
        String month,
        BigDecimal spent,
        BigDecimal remaining,
        int percentUsed,
        // OK under 80%, WARNING from 80%, OVER past 100%.
        String status
) {
}
