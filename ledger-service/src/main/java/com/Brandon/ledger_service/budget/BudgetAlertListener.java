package com.Brandon.ledger_service.budget;

import com.Brandon.ledger_service.events.LedgerEvent;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

// Re-checks budgets once a new expense (or a bank sync) has been committed.
@Component
public class BudgetAlertListener {

    private final BudgetService budgetService;

    public BudgetAlertListener(BudgetService budgetService) {
        this.budgetService = budgetService;
    }

    @TransactionalEventListener(fallbackExecution = true)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onLedgerEvent(LedgerEvent event) {
        boolean newExpense = event.type().equals("transaction.created") && "EXPENSE".equals(event.data().get("type"));
        if (newExpense || event.type().equals("sync.completed")) {
            budgetService.checkAlerts(event.ownerId());
        }
    }
}
