package com.Brandon.ledger_service.events;

import java.util.Map;
import java.util.UUID;

// Something changed in one user's data. Published with Spring's
// ApplicationEventPublisher inside a DB transaction and pushed to that user's
// open browser tabs only after the transaction commits (see LedgerEventListener).
//
// type is one of: transaction.created, transaction.updated, transaction.reversed,
// account.created, account.updated, account.deleted, sync.completed,
// connection.removed, budget.exceeded
public record LedgerEvent(UUID ownerId, String type, Map<String, Object> data) {
}
