package com.Brandon.ledger_service.plaid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

// Pulls new bank activity in the background so the dashboard stays current
// without the user pressing "sync". Connected clients get a sync.completed event.
@Component
public class PlaidSyncScheduler {

    private static final Logger log = LoggerFactory.getLogger(PlaidSyncScheduler.class);

    private final PlaidService plaidService;

    public PlaidSyncScheduler(PlaidService plaidService) {
        this.plaidService = plaidService;
    }

    @Scheduled(initialDelayString = "${app.plaid.sync-interval}", fixedDelayString = "${app.plaid.sync-interval}")
    public void syncAll() {
        if (!plaidService.isConfigured()) {
            return;
        }
        log.info("Scheduled Plaid sync finished: {} connections", plaidService.syncAll().size());
    }
}
