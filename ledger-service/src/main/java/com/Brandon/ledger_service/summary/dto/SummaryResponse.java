package com.Brandon.ledger_service.summary.dto;

import com.Brandon.ledger_service.account.AccountSubtype;
import com.Brandon.ledger_service.account.AccountType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

// Everything the dashboard needs in one call, converted into baseCurrency.
public record SummaryResponse(
        String baseCurrency,
        BigDecimal netWorth,
        BigDecimal totalAssets,
        BigDecimal totalLiabilities,
        List<AccountSlice> accounts,
        List<InstitutionTotal> institutions,
        String month,
        BigDecimal monthIncome,
        BigDecimal monthExpenses,
        List<CategoryTotal> monthSpendingByCategory,
        List<MonthCashflow> cashflow,
        LocalDate fxRateDate,
        // Currencies Frankfurter couldn't convert; those accounts are left out of totals.
        List<String> unconvertedCurrencies,
        Instant generatedAt
) {
    public record AccountSlice(UUID id, String name, AccountType accountType, AccountSubtype subtype,
                               String institution, String currency, BigDecimal balance, BigDecimal convertedBalance) {
    }

    public record InstitutionTotal(String institution, BigDecimal total, int accountCount) {
    }

    public record CategoryTotal(String category, BigDecimal amount) {
    }

    public record MonthCashflow(String month, BigDecimal income, BigDecimal expenses, BigDecimal net) {
    }
}
