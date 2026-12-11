package com.Brandon.ledger_service.account;

public enum AccountSource {
    // Created by hand through POST /api/accounts.
    MANUAL,
    // Imported from a bank through Plaid; kept in sync automatically.
    PLAID,
    // Internal bookkeeping account (see AccountService.getOrCreateExternalAccount).
    SYSTEM
}
