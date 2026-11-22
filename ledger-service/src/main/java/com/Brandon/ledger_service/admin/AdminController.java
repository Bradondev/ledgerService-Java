package com.Brandon.ledger_service.admin;

import com.Brandon.ledger_service.account.AccountRepository;
import com.Brandon.ledger_service.account.AccountSource;
import com.Brandon.ledger_service.events.EventStreamService;
import com.Brandon.ledger_service.plaid.PlaidConnection;
import com.Brandon.ledger_service.plaid.PlaidConnectionRepository;
import com.Brandon.ledger_service.plaid.PlaidService;
import com.Brandon.ledger_service.plaid.dto.SyncResult;
import com.Brandon.ledger_service.transaction.TransactionRepository;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// Admins operate the system but deliberately get only aggregate numbers
// here, not anyone's balances or transactions: it's personal financial data.
@RestController
@RequestMapping("/api/admin/ledger")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final PlaidConnectionRepository connectionRepository;
    private final EventStreamService eventStreamService;
    private final PlaidService plaidService;

    public AdminController(AccountRepository accountRepository,
                           TransactionRepository transactionRepository,
                           PlaidConnectionRepository connectionRepository,
                           EventStreamService eventStreamService,
                           PlaidService plaidService) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.connectionRepository = connectionRepository;
        this.eventStreamService = eventStreamService;
        this.plaidService = plaidService;
    }

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> stats() {
        // LinkedHashMap keeps a stable field order in the JSON.
        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("usersWithAccounts", accountRepository.countDistinctOwners());
        stats.put("accounts", accountRepository.countBySourceNot(AccountSource.SYSTEM));
        stats.put("transactions", transactionRepository.count());
        stats.put("bankConnections", connectionRepository.count());
        stats.put("bankConnectionsInError", connectionRepository.countByStatus(PlaidConnection.Status.ERROR));
        stats.put("liveEventStreams", eventStreamService.openStreamCount());
        stats.put("plaidConfigured", plaidService.isConfigured());
        return ResponseEntity.ok(stats);
    }

    @PostMapping("/plaid/sync-all")
    public ResponseEntity<List<SyncResult>> syncAll() {
        return ResponseEntity.ok(plaidService.syncAll());
    }
}
