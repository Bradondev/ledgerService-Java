package com.Brandon.ledger_service.transaction;

public enum TransactionType {
    // Between two of the user's own accounts (e.g. paying a credit card from checking).
    TRANSFER,
    // Money coming in from outside (paycheck, refund).
    INCOME,
    // Money going out (groceries, rent).
    EXPENSE,
    // Opening balances and bank-balance reconciliation.
    ADJUSTMENT,
    // The mirror image of another transaction, used to cancel it.
    REVERSAL
}
