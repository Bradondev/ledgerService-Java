package com.Brandon.ledger_service.events;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class LedgerEventListener {

    private final EventStreamService eventStreamService;

    public LedgerEventListener(EventStreamService eventStreamService) {
        this.eventStreamService = eventStreamService;
    }

    // AFTER_COMMIT (the default phase) means clients are only told about data
    // they can actually re-fetch; a rolled-back change sends nothing.
    // fallbackExecution covers events published outside a transaction.
    @TransactionalEventListener(fallbackExecution = true)
    public void onLedgerEvent(LedgerEvent event) {
        eventStreamService.publish(event);
    }
}
