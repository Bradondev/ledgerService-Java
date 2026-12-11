package com.Brandon.ledger_service.transaction;

import com.Brandon.ledger_service.account.Account;
import com.Brandon.ledger_service.account.AccountService;
import com.Brandon.ledger_service.account.AccountType;
import com.Brandon.ledger_service.common.PageResponse;
import com.Brandon.ledger_service.events.LedgerEvent;
import com.Brandon.ledger_service.exception.BadRequestException;
import com.Brandon.ledger_service.exception.ConflictException;
import com.Brandon.ledger_service.exception.DuplicateTransactionException;
import com.Brandon.ledger_service.exception.InsufficientBalanceException;
import com.Brandon.ledger_service.exception.ResourceNotFoundException;
import com.Brandon.ledger_service.exception.UnbalancedTransactionException;
import com.Brandon.ledger_service.ledgerentry.EntryType;
import com.Brandon.ledger_service.ledgerentry.LedgerEntry;
import com.Brandon.ledger_service.ledgerentry.LedgerEntryRepository;
import com.Brandon.ledger_service.transaction.dto.RecordTransactionRequest;
import com.Brandon.ledger_service.transaction.dto.TransactionResponse;
import com.Brandon.ledger_service.transaction.dto.TransferRequest;
import com.Brandon.ledger_service.transaction.dto.UpdateTransactionRequest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.Brandon.ledger_service.transaction.TransactionSpecifications.*;

// All money movement goes through post(), which writes the transaction row
// plus exactly one DEBIT and one CREDIT ledger entry of the same amount.
// Sign rule (see LedgerEntryRepository.calculateBalance): CREDIT adds to an
// account's balance, DEBIT subtracts.
@Service
public class TransactionService {

    private static final Sort NEWEST_FIRST = Sort.by(Sort.Order.desc("occurredAt"), Sort.Order.desc("createdAt"));

    private final TransactionRepository transactionRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final AccountService accountService;
    private final ApplicationEventPublisher events;

    public TransactionService(TransactionRepository transactionRepository,
                              LedgerEntryRepository ledgerEntryRepository,
                              AccountService accountService,
                              ApplicationEventPublisher events) {
        this.transactionRepository = transactionRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.accountService = accountService;
        this.events = events;
    }

    // --- API operations ---

    @Transactional
    public TransactionResponse transfer(UUID ownerId, TransferRequest request, String idempotencyHeader) {
        if (request.fromAccountId().equals(request.toAccountId())) {
            throw new BadRequestException("Cannot transfer an account to itself");
        }
        Account from = requireActive(ownerId, request.fromAccountId());
        Account to = requireActive(ownerId, request.toAccountId());
        if (!from.getCurrency().equals(to.getCurrency())) {
            throw new BadRequestException("Transfers between different currencies aren't supported ("
                    + from.getCurrency() + " -> " + to.getCurrency() + ")");
        }

        // Cash accounts can't go below zero; credit cards and loans can.
        if (from.getAccountType() == AccountType.ASSET && from.getSubtype().isSpendableCash()) {
            BigDecimal available = accountService.balanceOf(from.getId());
            if (available.compareTo(request.amount()) < 0) {
                throw new InsufficientBalanceException(from.getId(), available, request.amount());
            }
        }

        Transaction tx = new Transaction(ownerId, resolveIdempotencyKey(request.idempotencyKey(), idempotencyHeader),
                TransactionType.TRANSFER, TransactionSource.MANUAL, request.amount(), from.getCurrency(),
                from.getId(), to.getId(), occurredOrNow(request.occurredAt()));
        tx.setDescription(request.description() != null ? request.description()
                : "Transfer " + from.getName() + " → " + to.getName());
        tx.setCategory(Categories.TRANSFER);

        return TransactionResponse.fromEntity(post(tx, from.getId(), to.getId()));
    }

    @Transactional
    public TransactionResponse record(UUID ownerId, RecordTransactionRequest request, String idempotencyHeader) {
        if (request.type() != TransactionType.INCOME && request.type() != TransactionType.EXPENSE) {
            throw new BadRequestException("type must be INCOME or EXPENSE (use /transfer to move money between accounts)");
        }
        Account account = requireActive(ownerId, request.accountId());
        String category = request.type() == TransactionType.INCOME && request.category() == null
                ? Categories.INCOME
                : Categories.normalize(request.category());

        Transaction tx = recordExternal(ownerId, account, request.type(), request.amount(),
                occurredOrNow(request.occurredAt()), request.description(), request.merchantName(), category,
                TransactionSource.MANUAL, null, resolveIdempotencyKey(request.idempotencyKey(), idempotencyHeader));
        return TransactionResponse.fromEntity(tx);
    }

    public PageResponse<TransactionResponse> list(UUID ownerId, TransactionQuery query, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200), NEWEST_FIRST);
        return PageResponse.from(transactionRepository.findAll(toSpecification(ownerId, query), pageable),
                TransactionResponse::fromEntity);
    }

    // Unpaged, capped list for CSV export.
    public List<Transaction> listForExport(UUID ownerId, TransactionQuery query) {
        return transactionRepository.findAll(toSpecification(ownerId, query), PageRequest.of(0, 10_000, NEWEST_FIRST))
                .getContent();
    }

    public TransactionResponse get(UUID ownerId, UUID id) {
        return TransactionResponse.fromEntity(requireOwned(ownerId, id));
    }

    @Transactional
    public TransactionResponse update(UUID ownerId, UUID id, UpdateTransactionRequest request) {
        Transaction tx = requireOwned(ownerId, id);
        if (request.description() != null) {
            tx.setDescription(request.description());
        }
        if (request.category() != null) {
            tx.setCategory(Categories.normalize(request.category()));
        }
        if (request.merchantName() != null) {
            tx.setMerchantName(request.merchantName());
        }
        events.publishEvent(new LedgerEvent(ownerId, "transaction.updated", Map.of("transactionId", id)));
        return TransactionResponse.fromEntity(tx);
    }

    // "Deleting" a posted transaction reverses it: the original is marked
    // REVERSED and a mirror-image transaction cancels its effect on balances.
    // Nothing is ever removed from the ledger.
    @Transactional
    public TransactionResponse delete(UUID ownerId, UUID id) {
        Transaction tx = requireOwned(ownerId, id);
        if (tx.getSource() == TransactionSource.PLAID) {
            throw new BadRequestException("Imported bank transactions are managed by your bank; "
                    + "you can recategorize them but not delete them");
        }
        return TransactionResponse.fromEntity(reverse(tx));
    }

    // --- Building blocks, also used by account creation and Plaid sync ---

    @Transactional
    public Transaction recordExternal(UUID ownerId, Account account, TransactionType type, BigDecimal amount,
                                      Instant occurredAt, String description, String merchantName, String category,
                                      TransactionSource source, String externalId, String idempotencyKey) {
        Account external = accountService.getOrCreateExternalAccount(ownerId, account.getCurrency());
        boolean income = type == TransactionType.INCOME;

        Transaction tx = new Transaction(ownerId, idempotencyKey != null ? idempotencyKey : UUID.randomUUID().toString(),
                type, source, amount, account.getCurrency(),
                income ? null : account.getId(), income ? account.getId() : null, occurredAt);
        tx.setDescription(description);
        tx.setMerchantName(merchantName);
        tx.setCategory(category);
        tx.setExternalId(externalId);

        return income ? post(tx, external.getId(), account.getId()) : post(tx, account.getId(), external.getId());
    }

    // Moves an account's balance by `delta` (positive or negative) against the
    // hidden External account. Used for opening balances and bank reconciliation.
    @Transactional
    public Transaction adjustBalance(UUID ownerId, Account account, BigDecimal delta, Instant occurredAt,
                                     String description, TransactionSource source) {
        Account external = accountService.getOrCreateExternalAccount(ownerId, account.getCurrency());
        boolean increase = delta.signum() > 0;
        Transaction tx = new Transaction(ownerId, UUID.randomUUID().toString(), TransactionType.ADJUSTMENT, source,
                delta.abs(), account.getCurrency(),
                increase ? null : account.getId(), increase ? account.getId() : null, occurredAt);
        tx.setDescription(description);
        tx.setCategory(Categories.OTHER);
        return increase ? post(tx, external.getId(), account.getId()) : post(tx, account.getId(), external.getId());
    }

    @Transactional
    public Transaction reverse(Transaction original) {
        if (original.getType() == TransactionType.REVERSAL) {
            throw new BadRequestException("A reversal can't itself be reversed");
        }
        if (original.getStatus() == TransactionStatus.REVERSED) {
            throw new ConflictException("Transaction " + original.getId() + " is already reversed");
        }

        Transaction reversal = new Transaction(original.getOwnerId(), "reversal:" + original.getId(),
                TransactionType.REVERSAL, original.getSource(), original.getAmount(), original.getCurrency(),
                original.getToAccountId(), original.getFromAccountId(), original.getOccurredAt());
        reversal.setDescription("Reversal of: " + (original.getDescription() != null ? original.getDescription() : original.getId()));
        reversal.setCategory(original.getCategory());
        reversal.setReversesTransactionId(original.getId());
        Transaction saved = transactionRepository.save(reversal);

        // Mirror every original entry. Using the original effective time
        // corrects historical balances as if the mistake never happened.
        List<LedgerEntry> mirrored = ledgerEntryRepository.findByTransactionId(original.getId()).stream()
                .map(e -> new LedgerEntry(saved.getId(), e.getAccountId(), e.getAmount(),
                        e.getEntryType() == EntryType.DEBIT ? EntryType.CREDIT : EntryType.DEBIT, e.getEffectiveAt()))
                .toList();
        saveBalanced(mirrored);

        original.setStatus(TransactionStatus.REVERSED);
        if (original.getSource() != TransactionSource.PLAID) {
            events.publishEvent(new LedgerEvent(original.getOwnerId(), "transaction.reversed", eventData(original)));
        }
        return original;
    }

    // --- Internals ---

    private Transaction post(Transaction tx, UUID debitAccountId, UUID creditAccountId) {
        if (tx.getIdempotencyKey() != null && transactionRepository.existsByIdempotencyKey(tx.getIdempotencyKey())) {
            throw new DuplicateTransactionException(tx.getIdempotencyKey());
        }
        Transaction saved = transactionRepository.save(tx);
        saveBalanced(List.of(
                new LedgerEntry(saved.getId(), debitAccountId, tx.getAmount(), EntryType.DEBIT, tx.getOccurredAt()),
                new LedgerEntry(saved.getId(), creditAccountId, tx.getAmount(), EntryType.CREDIT, tx.getOccurredAt())
        ));
        if (tx.getSource() != TransactionSource.PLAID) {
            // Plaid imports send one sync.completed event instead of one per row.
            events.publishEvent(new LedgerEvent(tx.getOwnerId(), "transaction.created", eventData(saved)));
        }
        return saved;
    }

    // Defensive double-entry check before anything is written.
    private void saveBalanced(List<LedgerEntry> entries) {
        BigDecimal debits = BigDecimal.ZERO;
        BigDecimal credits = BigDecimal.ZERO;
        for (LedgerEntry e : entries) {
            if (e.getEntryType() == EntryType.DEBIT) {
                debits = debits.add(e.getAmount());
            } else {
                credits = credits.add(e.getAmount());
            }
        }
        if (debits.compareTo(credits) != 0) {
            throw new UnbalancedTransactionException(debits, credits);
        }
        ledgerEntryRepository.saveAll(entries);
    }

    private Map<String, Object> eventData(Transaction tx) {
        Map<String, Object> data = new HashMap<>();
        data.put("transactionId", tx.getId());
        data.put("type", tx.getType().name());
        data.put("amount", tx.getAmount());
        data.put("currency", tx.getCurrency());
        if (tx.getCategory() != null) {
            data.put("category", tx.getCategory());
        }
        if (tx.getDescription() != null) {
            data.put("description", tx.getDescription());
        }
        return data;
    }

    private Specification<Transaction> toSpecification(UUID ownerId, TransactionQuery query) {
        // Filters that weren't supplied come back null and are dropped.
        return Specification.allOf(java.util.stream.Stream.of(
                ownedBy(ownerId),
                excludeReversals(),
                touchesAccount(query.accountId()),
                hasType(query.type()),
                hasCategory(query.category()),
                occurredFrom(query.from()),
                occurredBefore(query.to()),
                matchesText(query.text())).filter(java.util.Objects::nonNull).toList());
    }

    private Account requireActive(UUID ownerId, UUID accountId) {
        Account account = accountService.requireOwned(ownerId, accountId);
        if (account.isArchived()) {
            throw new BadRequestException("Account " + account.getName() + " is archived");
        }
        return account;
    }

    private Transaction requireOwned(UUID ownerId, UUID id) {
        return transactionRepository.findByIdAndOwnerId(id, ownerId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction", id));
    }

    private static String resolveIdempotencyKey(String bodyKey, String headerKey) {
        if (headerKey != null && !headerKey.isBlank()) {
            return headerKey.trim();
        }
        if (bodyKey != null && !bodyKey.isBlank()) {
            return bodyKey.trim();
        }
        return UUID.randomUUID().toString();
    }

    private static Instant occurredOrNow(Instant occurredAt) {
        if (occurredAt == null) {
            return Instant.now();
        }
        if (occurredAt.isAfter(Instant.now().plusSeconds(60))) {
            throw new BadRequestException("occurredAt can't be in the future");
        }
        return occurredAt;
    }

    public record TransactionQuery(UUID accountId, TransactionType type, String category,
                                   Instant from, Instant to, String text) {
    }
}
