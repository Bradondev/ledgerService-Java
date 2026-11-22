package com.Brandon.ledger_service.account;

import com.Brandon.ledger_service.account.dto.AccountResponse;
import com.Brandon.ledger_service.account.dto.BalancePoint;
import com.Brandon.ledger_service.account.dto.BalanceResponse;
import com.Brandon.ledger_service.account.dto.CreateAccountRequest;
import com.Brandon.ledger_service.account.dto.UpdateAccountRequest;
import com.Brandon.ledger_service.common.TimeRanges;
import com.Brandon.ledger_service.events.LedgerEvent;
import com.Brandon.ledger_service.exception.AccountNotFoundException;
import com.Brandon.ledger_service.exception.BadRequestException;
import com.Brandon.ledger_service.ledgerentry.LedgerEntryRepository;
import com.Brandon.ledger_service.transaction.TransactionService;
import com.Brandon.ledger_service.transaction.TransactionSource;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class AccountService {

    private final AccountRepository accountRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final TransactionService transactionService;
    private final ApplicationEventPublisher events;

    // TransactionService also depends on this class; @Lazy breaks the cycle.
    public AccountService(AccountRepository accountRepository,
                          LedgerEntryRepository ledgerEntryRepository,
                          @Lazy TransactionService transactionService,
                          ApplicationEventPublisher events) {
        this.accountRepository = accountRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.transactionService = transactionService;
        this.events = events;
    }

    @Transactional
    public AccountResponse createAccount(UUID ownerId, CreateAccountRequest request) {
        AccountType type = request.accountType() != null ? request.accountType() : request.subtype().getDefaultType();
        if (type != AccountType.ASSET && type != AccountType.LIABILITY) {
            throw new BadRequestException("accountType must be ASSET or LIABILITY");
        }
        String currency = request.currency() != null ? request.currency() : "USD";

        Account account = new Account(ownerId, type, request.subtype(), currency, request.name().trim(), AccountSource.MANUAL);
        account.setInstitution(blankToNull(request.institution()));
        account.setMask(blankToNull(request.mask()));
        Account saved = accountRepository.save(account);

        BigDecimal opening = request.openingBalance();
        if (opening != null && opening.signum() != 0) {
            // Liabilities are entered as "amount owed" but stored as negative.
            BigDecimal signed = type == AccountType.LIABILITY ? opening.abs().negate() : opening;
            transactionService.adjustBalance(ownerId, saved, signed,
                    request.openingBalanceAt() != null ? request.openingBalanceAt() : Instant.now(), "Opening balance",
                    TransactionSource.MANUAL);
        }

        events.publishEvent(new LedgerEvent(ownerId, "account.created", Map.of("accountId", saved.getId())));
        return AccountResponse.fromEntity(saved, balanceOf(saved.getId()));
    }

    public List<AccountResponse> listAccounts(UUID ownerId, boolean includeArchived) {
        List<Account> accounts = visibleAccounts(ownerId, includeArchived);
        Map<UUID, BigDecimal> balances = balancesAsOf(accounts, Instant.now());
        return accounts.stream()
                .map(a -> AccountResponse.fromEntity(a, balances.getOrDefault(a.getId(), BigDecimal.ZERO)))
                .toList();
    }

    public AccountResponse getAccount(UUID ownerId, UUID id) {
        Account account = requireOwned(ownerId, id);
        return AccountResponse.fromEntity(account, balanceOf(id));
    }

    @Transactional
    public AccountResponse updateAccount(UUID ownerId, UUID id, UpdateAccountRequest request) {
        Account account = requireOwned(ownerId, id);
        if (request.name() != null) {
            account.setName(request.name().trim());
        }
        if (request.subtype() != null) {
            if (request.subtype().getDefaultType() != account.getAccountType()) {
                throw new BadRequestException("Subtype " + request.subtype() + " doesn't fit a "
                        + account.getAccountType() + " account");
            }
            account.setSubtype(request.subtype());
        }
        if (request.institution() != null) {
            account.setInstitution(blankToNull(request.institution()));
        }
        if (request.mask() != null) {
            account.setMask(blankToNull(request.mask()));
        }
        if (request.archived() != null) {
            account.setArchived(request.archived());
        }
        events.publishEvent(new LedgerEvent(ownerId, "account.updated", Map.of("accountId", id)));
        return AccountResponse.fromEntity(account, balanceOf(id));
    }

    // Accounts with no money movement are deleted outright. Anything with
    // history is archived instead: deleting it would rewrite the other side of
    // every transfer it took part in.
    @Transactional
    public DeleteOutcome deleteAccount(UUID ownerId, UUID id) {
        Account account = requireOwned(ownerId, id);
        DeleteOutcome outcome;
        if (account.getSource() == AccountSource.MANUAL && !ledgerEntryRepository.existsByAccountId(id)) {
            accountRepository.delete(account);
            outcome = DeleteOutcome.DELETED;
        } else {
            account.setArchived(true);
            outcome = DeleteOutcome.ARCHIVED;
        }
        events.publishEvent(new LedgerEvent(ownerId, "account.deleted", Map.of("accountId", id, "outcome", outcome.name())));
        return outcome;
    }

    public BalanceResponse getBalance(UUID ownerId, UUID id, Instant asOf) {
        Account account = requireOwned(ownerId, id);
        Instant effectiveAsOf = (asOf != null) ? asOf : Instant.now();
        BigDecimal balance = ledgerEntryRepository.calculateBalance(id, effectiveAsOf);
        return new BalanceResponse(account.getId(), balance.setScale(2, RoundingMode.HALF_UP), account.getCurrency(), effectiveAsOf);
    }

    // Month-end balances for the last `months` months, plus today.
    public List<BalancePoint> getHistory(UUID ownerId, UUID id, int months) {
        requireOwned(ownerId, id);
        List<BalancePoint> points = new ArrayList<>();
        for (Instant asOf : TimeRanges.monthEnds(months)) {
            points.add(new BalancePoint(asOf, ledgerEntryRepository.calculateBalance(id, asOf).setScale(2, RoundingMode.HALF_UP)));
        }
        return points;
    }

    // --- Used by other services ---

    public Account requireOwned(UUID ownerId, UUID id) {
        return accountRepository.findByIdAndOwnerId(id, ownerId)
                .filter(a -> !a.isSystem())
                .orElseThrow(() -> new AccountNotFoundException(id));
    }

    public List<Account> visibleAccounts(UUID ownerId, boolean includeArchived) {
        return accountRepository.findByOwnerIdAndSourceNotOrderByCreatedAtAsc(ownerId, AccountSource.SYSTEM).stream()
                .filter(a -> includeArchived || !a.isArchived())
                .toList();
    }

    public Map<UUID, BigDecimal> balancesAsOf(List<Account> accounts, Instant asOf) {
        Map<UUID, BigDecimal> result = new HashMap<>();
        if (accounts.isEmpty()) {
            return result;
        }
        List<UUID> ids = accounts.stream().map(Account::getId).toList();
        ledgerEntryRepository.calculateBalances(ids, asOf)
                .forEach(b -> result.put(b.getAccountId(), b.getBalance()));
        return result;
    }

    public java.util.Optional<Instant> earliestEntry(UUID accountId) {
        return ledgerEntryRepository.findEarliestEffectiveAt(accountId);
    }

    public BigDecimal balanceOf(UUID accountId) {
        return ledgerEntryRepository.calculateBalance(accountId, Instant.now());
    }

    // Double-entry needs a counterpart for money entering or leaving the
    // user's world (salary in, groceries out). Each user gets one hidden
    // "External" account per currency to play that role; it never appears in
    // account lists or net worth.
    @Transactional
    public Account getOrCreateExternalAccount(UUID ownerId, String currency) {
        return accountRepository.findFirstByOwnerIdAndSourceAndCurrency(ownerId, AccountSource.SYSTEM, currency)
                .orElseGet(() -> accountRepository.save(new Account(ownerId, AccountType.EQUITY,
                        AccountSubtype.OTHER, currency, "External (" + currency + ")", AccountSource.SYSTEM)));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public enum DeleteOutcome {
        DELETED,
        ARCHIVED
    }
}
