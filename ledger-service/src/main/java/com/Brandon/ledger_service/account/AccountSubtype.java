package com.Brandon.ledger_service.account;

// The everyday kind of account, shown in the UI. AccountType (ASSET,
// LIABILITY, ...) is still what the ledger and net-worth math use.
public enum AccountSubtype {
    CHECKING(AccountType.ASSET),
    SAVINGS(AccountType.ASSET),
    CASH(AccountType.ASSET),
    INVESTMENT(AccountType.ASSET),
    RETIREMENT(AccountType.ASSET),
    CRYPTO(AccountType.ASSET),
    CREDIT_CARD(AccountType.LIABILITY),
    LOAN(AccountType.LIABILITY),
    MORTGAGE(AccountType.LIABILITY),
    OTHER(AccountType.ASSET);

    private final AccountType defaultType;

    AccountSubtype(AccountType defaultType) {
        this.defaultType = defaultType;
    }

    public AccountType getDefaultType() {
        return defaultType;
    }

    // Only these can be overdrawn-checked: money physically sitting in them.
    public boolean isSpendableCash() {
        return this == CHECKING || this == SAVINGS || this == CASH;
    }
}
