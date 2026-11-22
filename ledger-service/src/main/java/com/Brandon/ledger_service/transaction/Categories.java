package com.Brandon.ledger_service.transaction;

import java.util.List;

// Spending categories. These match Plaid's "personal_finance_category.primary"
// values so imported and hand-entered transactions share one vocabulary.
public final class Categories {

    public static final String INCOME = "INCOME";
    public static final String TRANSFER = "TRANSFER";
    public static final String OTHER = "OTHER";

    public static final List<String> ALL = List.of(
            INCOME,
            "FOOD_AND_DRINK",
            "GENERAL_MERCHANDISE",
            "RENT_AND_UTILITIES",
            "TRANSPORTATION",
            "TRAVEL",
            "ENTERTAINMENT",
            "PERSONAL_CARE",
            "MEDICAL",
            "HOME_IMPROVEMENT",
            "GENERAL_SERVICES",
            "GOVERNMENT_AND_NON_PROFIT",
            "LOAN_PAYMENTS",
            "BANK_FEES",
            TRANSFER,
            OTHER
    );

    private Categories() {
    }

    public static String normalize(String category) {
        if (category == null || category.isBlank()) {
            return OTHER;
        }
        String upper = category.trim().toUpperCase();
        // Plaid splits transfers into TRANSFER_IN / TRANSFER_OUT.
        if (upper.startsWith("TRANSFER")) {
            return TRANSFER;
        }
        return ALL.contains(upper) ? upper : OTHER;
    }
}
