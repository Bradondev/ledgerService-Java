package com.Brandon.ledger_service.plaid.dto;

import com.Brandon.ledger_service.plaid.PlaidConnection;

import java.time.Instant;
import java.util.UUID;

// Never includes the access token.
public record ConnectionResponse(
        UUID id,
        String institutionName,
        PlaidConnection.Status status,
        String lastError,
        Instant lastSyncedAt,
        int accountCount,
        Instant createdAt
) {
    public static ConnectionResponse fromEntity(PlaidConnection c, int accountCount) {
        return new ConnectionResponse(c.getId(), c.getInstitutionName(), c.getStatus(), c.getLastError(),
                c.getLastSyncedAt(), accountCount, c.getCreatedAt());
    }
}
