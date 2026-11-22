package com.Brandon.ledger_service.plaid;

import com.Brandon.ledger_service.account.AccountSubtype;
import com.Brandon.ledger_service.account.AccountType;

import java.math.BigDecimal;
import java.util.Set;

// Translates Plaid's account type/subtype vocabulary into ours.
final class PlaidAccountMapper {

    private static final Set<String> SAVINGS = Set.of("savings", "money market", "cd", "hsa");
    private static final Set<String> RETIREMENT = Set.of("401k", "403b", "457b", "ira", "roth", "roth 401k",
            "sep ira", "simple ira", "pension", "retirement");

    private PlaidAccountMapper() {
    }

    static AccountSubtype subtype(String type, String subtype) {
        String s = subtype == null ? "" : subtype.toLowerCase();
        return switch (type == null ? "" : type.toLowerCase()) {
            case "depository" -> SAVINGS.contains(s) ? AccountSubtype.SAVINGS : AccountSubtype.CHECKING;
            case "credit" -> AccountSubtype.CREDIT_CARD;
            case "loan" -> s.equals("mortgage") ? AccountSubtype.MORTGAGE : AccountSubtype.LOAN;
            case "investment", "brokerage" -> RETIREMENT.contains(s) ? AccountSubtype.RETIREMENT : AccountSubtype.INVESTMENT;
            default -> AccountSubtype.OTHER;
        };
    }

    static AccountType accountType(AccountSubtype subtype) {
        return subtype.getDefaultType();
    }

    // Plaid reports what you owe on credit/loan accounts as a positive
    // number; in our ledger money owed is negative.
    static BigDecimal ledgerBalance(AccountType type, BigDecimal plaidCurrent) {
        return type == AccountType.LIABILITY ? plaidCurrent.negate() : plaidCurrent;
    }
}
