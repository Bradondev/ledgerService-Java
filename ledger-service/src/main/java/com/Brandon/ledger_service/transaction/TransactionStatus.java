package com.Brandon.ledger_service.transaction;

public enum TransactionStatus {
    PENDING,
    POSTED,
    // Cancelled by a REVERSAL transaction; its ledger entries are offset, never deleted.
    REVERSED
}
