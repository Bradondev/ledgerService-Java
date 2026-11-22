package com.Brandon.ledger_service.plaid.dto;

import java.time.Instant;
import java.util.UUID;

public record SyncResult(
        UUID connectionId,
        String institutionName,
        int accountsSynced,
        int transactionsAdded,
        int transactionsModified,
        int transactionsRemoved,
        int balanceAdjustments,
        Instant syncedAt
) {
}
