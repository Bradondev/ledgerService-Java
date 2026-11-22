package com.Brandon.ledger_service.plaid;

import com.Brandon.ledger_service.account.Account;
import com.Brandon.ledger_service.account.AccountRepository;
import com.Brandon.ledger_service.account.AccountService;
import com.Brandon.ledger_service.account.AccountSource;
import com.Brandon.ledger_service.account.AccountSubtype;
import com.Brandon.ledger_service.account.AccountType;
import com.Brandon.ledger_service.events.LedgerEvent;
import com.Brandon.ledger_service.exception.BadRequestException;
import com.Brandon.ledger_service.exception.ConflictException;
import com.Brandon.ledger_service.exception.ExternalServiceException;
import com.Brandon.ledger_service.exception.ResourceNotFoundException;
import com.Brandon.ledger_service.plaid.dto.ConnectionResponse;
import com.Brandon.ledger_service.plaid.dto.SyncResult;
import com.Brandon.ledger_service.transaction.Categories;
import com.Brandon.ledger_service.transaction.Transaction;
import com.Brandon.ledger_service.transaction.TransactionRepository;
import com.Brandon.ledger_service.transaction.TransactionService;
import com.Brandon.ledger_service.transaction.TransactionSource;
import com.Brandon.ledger_service.transaction.TransactionStatus;
import com.Brandon.ledger_service.transaction.TransactionType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

// Links banks through Plaid and keeps their accounts and transactions in
// sync with our ledger.
//
// HTTP calls to Plaid happen *outside* DB transactions; each sync then
// applies everything it fetched in one DB transaction, so a failed sync
// never leaves a half-imported state behind.
@Service
public class PlaidService {

    private static final Logger log = LoggerFactory.getLogger(PlaidService.class);
    private static final int MAX_SYNC_PAGES = 20;

    private final PlaidClient plaidClient;
    private final PlaidConnectionRepository connectionRepository;
    private final AccountRepository accountRepository;
    private final AccountService accountService;
    private final TransactionRepository transactionRepository;
    private final TransactionService transactionService;
    private final TokenCipher tokenCipher;
    private final TransactionTemplate tx;
    private final ApplicationEventPublisher events;

    public PlaidService(PlaidClient plaidClient,
                        PlaidConnectionRepository connectionRepository,
                        AccountRepository accountRepository,
                        AccountService accountService,
                        TransactionRepository transactionRepository,
                        TransactionService transactionService,
                        TokenCipher tokenCipher,
                        TransactionTemplate transactionTemplate,
                        ApplicationEventPublisher events) {
        this.plaidClient = plaidClient;
        this.connectionRepository = connectionRepository;
        this.accountRepository = accountRepository;
        this.accountService = accountService;
        this.transactionRepository = transactionRepository;
        this.transactionService = transactionService;
        this.tokenCipher = tokenCipher;
        this.tx = transactionTemplate;
        this.events = events;
    }

    public Map<String, Object> createLinkToken(UUID ownerId) {
        JsonNode response = plaidClient.createLinkToken(ownerId.toString(), "Ledger");
        return Map.of(
                "linkToken", response.path("link_token").asString(),
                "expiration", response.path("expiration").asString());
    }

    // Step 2 of Plaid Link: trade the short-lived public token for a
    // permanent access token, store it encrypted, then run the first sync.
    public SyncResult exchangePublicToken(UUID ownerId, String publicToken) {
        JsonNode exchange = plaidClient.exchangePublicToken(publicToken);
        String itemId = exchange.path("item_id").asString();
        String accessToken = exchange.path("access_token").asString();

        if (connectionRepository.findByItemId(itemId).isPresent()) {
            throw new ConflictException("This bank login is already connected");
        }

        JsonNode accounts = plaidClient.getAccounts(accessToken);
        String institutionId = text(accounts.path("item"), "institution_id");
        String institutionName = lookupInstitutionName(institutionId);

        PlaidConnection connection = new PlaidConnection(ownerId, itemId, tokenCipher.encrypt(accessToken));
        connection.setInstitutionId(institutionId);
        connection.setInstitutionName(institutionName);
        PlaidConnection saved = tx.execute(status -> connectionRepository.save(connection));
        return sync(saved);
    }

    public SyncResult sandboxConnect(UUID ownerId, String institutionId) {
        if (!plaidClient.isSandbox()) {
            throw new BadRequestException("Sandbox shortcut is only available when PLAID_ENV=sandbox");
        }
        String publicToken = plaidClient.sandboxCreatePublicToken(institutionId).path("public_token").asString();
        return exchangePublicToken(ownerId, publicToken);
    }

    public List<ConnectionResponse> listConnections(UUID ownerId) {
        return connectionRepository.findByOwnerIdOrderByCreatedAtAsc(ownerId).stream()
                .map(c -> ConnectionResponse.fromEntity(c, accountRepository.findByConnectionId(c.getId()).size()))
                .toList();
    }

    public SyncResult syncConnection(UUID ownerId, UUID connectionId) {
        return sync(requireOwned(ownerId, connectionId));
    }

    // Unlinks a bank: tells Plaid to revoke the access token, keeps the
    // imported history (accounts become archived manual accounts).
    public void removeConnection(UUID ownerId, UUID connectionId) {
        PlaidConnection connection = requireOwned(ownerId, connectionId);
        try {
            plaidClient.removeItem(tokenCipher.decrypt(connection.getEncryptedAccessToken()));
        } catch (ExternalServiceException e) {
            // Still remove locally; the token is useless to us either way.
            log.warn("Plaid item/remove failed for connection {}: {}", connectionId, e.getMessage());
        }
        tx.executeWithoutResult(status -> {
            for (Account account : accountRepository.findByConnectionId(connectionId)) {
                account.setArchived(true);
                account.setConnectionId(null);
            }
            connectionRepository.deleteById(connectionId);
            events.publishEvent(new LedgerEvent(ownerId, "connection.removed", Map.of("connectionId", connectionId)));
        });
    }

    // Used by the scheduler and the admin "sync all" endpoint.
    public List<SyncResult> syncAll() {
        List<SyncResult> results = new ArrayList<>();
        for (PlaidConnection connection : connectionRepository.findAll()) {
            try {
                results.add(sync(connection));
            } catch (RuntimeException e) {
                log.warn("Scheduled sync failed for connection {}: {}", connection.getId(), e.getMessage());
            }
        }
        return results;
    }

    public boolean isConfigured() {
        return plaidClient.isConfigured();
    }

    // --- Sync ---

    private SyncResult sync(PlaidConnection connection) {
        String accessToken = tokenCipher.decrypt(connection.getEncryptedAccessToken());
        JsonNode accountsResponse;
        List<JsonNode> added = new ArrayList<>();
        List<JsonNode> modified = new ArrayList<>();
        List<JsonNode> removed = new ArrayList<>();
        String cursor = connection.getSyncCursor();

        try {
            accountsResponse = plaidClient.getAccounts(accessToken);
            for (int page = 0; page < MAX_SYNC_PAGES; page++) {
                JsonNode response = plaidClient.syncTransactions(accessToken, cursor);
                response.path("added").forEach(added::add);
                response.path("modified").forEach(modified::add);
                response.path("removed").forEach(removed::add);
                cursor = response.path("next_cursor").asString(cursor);
                if (!response.path("has_more").asBoolean(false)) {
                    break;
                }
            }
        } catch (ExternalServiceException e) {
            markError(connection.getId(), e.getMessage());
            throw e;
        }

        String nextCursor = cursor;
        SyncResult result;
        try {
            result = tx.execute(status ->
                    applySync(connection.getId(), accountsResponse, added, modified, removed, nextCursor));
        } catch (RuntimeException e) {
            // The import rolled back; flag the connection so the user sees it.
            markError(connection.getId(), "Import failed: " + e.getClass().getSimpleName());
            throw e;
        }
        events.publishEvent(new LedgerEvent(connection.getOwnerId(), "sync.completed", Map.of(
                "connectionId", connection.getId(),
                "institution", Objects.toString(connection.getInstitutionName(), ""),
                "added", result.transactionsAdded(),
                "modified", result.transactionsModified(),
                "removed", result.transactionsRemoved())));
        return result;
    }

    private SyncResult applySync(UUID connectionId, JsonNode accountsResponse, List<JsonNode> added,
                                 List<JsonNode> modified, List<JsonNode> removed, String nextCursor) {
        PlaidConnection connection = connectionRepository.findById(connectionId)
                .orElseThrow(() -> new ResourceNotFoundException("Connection", connectionId));
        UUID ownerId = connection.getOwnerId();

        // 1. Accounts: create new ones, refresh names/masks on existing ones.
        Map<String, Account> accountsByPlaidId = new HashMap<>();
        Map<String, BigDecimal> currentBalances = new HashMap<>();
        for (JsonNode a : accountsResponse.path("accounts")) {
            String plaidId = a.path("account_id").asString();
            Account account = upsertAccount(connection, a);
            accountsByPlaidId.put(plaidId, account);
            JsonNode current = a.path("balances").path("current");
            if (current.isNumber()) {
                currentBalances.put(plaidId, current.decimalValue());
            }
        }

        // 2. Transactions.
        int addedCount = 0;
        for (JsonNode t : added) {
            if (importTransaction(ownerId, t, accountsByPlaidId)) {
                addedCount++;
            }
        }
        int modifiedCount = 0;
        for (JsonNode t : modified) {
            if (applyModification(ownerId, t, accountsByPlaidId)) {
                modifiedCount++;
            }
        }
        int removedCount = 0;
        for (JsonNode r : removed) {
            Optional<Transaction> existing = transactionRepository.findByExternalIdAndOwnerId(r.path("transaction_id").asString(), ownerId);
            if (existing.isPresent() && existing.get().getStatus() == TransactionStatus.POSTED) {
                transactionService.reverse(existing.get());
                removedCount++;
            }
        }

        // 3. Reconcile: make each ledger balance match what the bank reports.
        // Plaid only returns recent history, so the first reconciliation is
        // booked as an opening balance just before the oldest imported
        // transaction; later ones (fees, interest, pending clears) as of now.
        int adjustments = 0;
        for (Map.Entry<String, BigDecimal> e : currentBalances.entrySet()) {
            Account account = accountsByPlaidId.get(e.getKey());
            BigDecimal target = PlaidAccountMapper.ledgerBalance(account.getAccountType(), e.getValue());
            BigDecimal delta = target.subtract(accountService.balanceOf(account.getId()));
            if (delta.abs().compareTo(new BigDecimal("0.005")) < 0) {
                continue;
            }
            boolean hasOpening = transactionRepository.existsByToAccountIdAndTypeAndSource(
                    account.getId(), TransactionType.ADJUSTMENT, TransactionSource.PLAID)
                    || transactionRepository.existsByFromAccountIdAndTypeAndSource(
                    account.getId(), TransactionType.ADJUSTMENT, TransactionSource.PLAID);
            Instant when = hasOpening ? Instant.now()
                    : accountService.earliestEntry(account.getId())
                    .map(t -> t.minus(Duration.ofDays(1))).orElse(Instant.now());
            String institution = Objects.toString(connection.getInstitutionName(), "bank");
            transactionService.adjustBalance(ownerId, account, delta, when,
                    hasOpening ? "Balance sync with " + institution : "Opening balance from " + institution,
                    TransactionSource.PLAID);
            adjustments++;
        }

        connection.setSyncCursor(nextCursor);
        connection.setLastSyncedAt(Instant.now());
        connection.setStatus(PlaidConnection.Status.ACTIVE);
        connection.setLastError(null);

        return new SyncResult(connection.getId(), connection.getInstitutionName(), accountsByPlaidId.size(),
                addedCount, modifiedCount, removedCount, adjustments, connection.getLastSyncedAt());
    }

    private Account upsertAccount(PlaidConnection connection, JsonNode a) {
        String plaidId = a.path("account_id").asString();
        String name = Optional.ofNullable(text(a, "official_name")).orElse(text(a, "name"));
        String mask = text(a, "mask");

        Account account = accountRepository.findByExternalIdAndOwnerId(plaidId, connection.getOwnerId()).orElseGet(() -> {
            AccountSubtype subtype = PlaidAccountMapper.subtype(text(a, "type"), text(a, "subtype"));
            AccountType type = PlaidAccountMapper.accountType(subtype);
            String currency = Optional.ofNullable(text(a.path("balances"), "iso_currency_code")).orElse("USD");
            Account created = new Account(connection.getOwnerId(), type, subtype, currency,
                    name != null ? name : "Account", AccountSource.PLAID);
            created.setExternalId(plaidId);
            return created;
        });
        account.setConnectionId(connection.getId());
        account.setInstitution(connection.getInstitutionName());
        account.setMask(mask);
        account.setArchived(false);
        return accountRepository.save(account);
    }

    private boolean importTransaction(UUID ownerId, JsonNode t, Map<String, Account> accountsByPlaidId) {
        String externalId = t.path("transaction_id").asString();
        Account account = accountsByPlaidId.get(t.path("account_id").asString());
        // Pending transactions come back as new "added" rows once they post.
        // The unique external_id is what prevents importing the same row twice.
        if (account == null || t.path("pending").asBoolean(false)
                || transactionRepository.findByExternalIdAndOwnerId(externalId, ownerId).isPresent()) {
            return false;
        }
        BigDecimal amount = t.path("amount").decimalValue();
        if (amount.signum() == 0) {
            return false;
        }
        // Plaid: positive amount = money leaving the account.
        TransactionType type = amount.signum() > 0 ? TransactionType.EXPENSE : TransactionType.INCOME;
        String category = Categories.normalize(text(t.path("personal_finance_category"), "primary"));
        if (type == TransactionType.INCOME && category.equals(Categories.OTHER)) {
            category = Categories.INCOME;
        }
        transactionService.recordExternal(ownerId, account, type, amount.abs(), occurredAt(t),
                text(t, "name"), text(t, "merchant_name"), category, TransactionSource.PLAID, externalId, null);
        return true;
    }

    private boolean applyModification(UUID ownerId, JsonNode t, Map<String, Account> accountsByPlaidId) {
        String externalId = t.path("transaction_id").asString();
        Optional<Transaction> existing = transactionRepository.findByExternalIdAndOwnerId(externalId, ownerId);
        if (existing.isEmpty()) {
            return importTransaction(ownerId, t, accountsByPlaidId);
        }
        Transaction current = existing.get();
        BigDecimal amount = t.path("amount").decimalValue().abs();
        if (current.getAmount().compareTo(amount) != 0) {
            // Amounts are immutable: reverse the old row and import a fresh one.
            current.setExternalId(null);
            transactionService.reverse(current);
            transactionRepository.flush();
            return importTransaction(ownerId, t, accountsByPlaidId);
        }
        current.setDescription(text(t, "name"));
        current.setMerchantName(text(t, "merchant_name"));
        return true;
    }

    private static Instant occurredAt(JsonNode t) {
        String date = Optional.ofNullable(text(t, "authorized_date")).orElse(text(t, "date"));
        // Plaid gives dates without times; noon UTC keeps them on the same
        // calendar day for every US timezone.
        return date == null ? Instant.now() : LocalDate.parse(date).atTime(12, 0).toInstant(ZoneOffset.UTC);
    }

    private String lookupInstitutionName(String institutionId) {
        if (institutionId == null) {
            return "Linked bank";
        }
        try {
            return plaidClient.getInstitution(institutionId).path("institution").path("name").asString("Linked bank");
        } catch (ExternalServiceException e) {
            return "Linked bank";
        }
    }

    private void markError(UUID connectionId, String message) {
        tx.executeWithoutResult(status -> connectionRepository.findById(connectionId).ifPresent(c -> {
            c.setStatus(PlaidConnection.Status.ERROR);
            c.setLastError(message);
        }));
    }

    private PlaidConnection requireOwned(UUID ownerId, UUID id) {
        return connectionRepository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Connection", id));
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asString();
    }
}
