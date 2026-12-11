package com.Brandon.ledger_service.ledgerentry;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, UUID> {

    // Returns all ledger entries for a given account, ordered oldest to newest.
    // Useful for building a transaction history view.
    List<LedgerEntry> findByAccountIdOrderByEffectiveAtAsc(UUID accountId);

    // Returns all ledger entries belonging to a given transaction
    // (a transfer creates exactly two: one DEBIT, one CREDIT).
    List<LedgerEntry> findByTransactionId(UUID transactionId);

    boolean existsByAccountId(UUID accountId);

    @Query("SELECT MIN(e.effectiveAt) FROM LedgerEntry e WHERE e.accountId = :accountId")
    Optional<Instant> findEarliestEffectiveAt(@Param("accountId") UUID accountId);

    // Computes the account's balance as of a given point in time by summing
    // all ledger entries for that account up to (and including) `asOf`.
    // CREDIT entries add to the balance, DEBIT entries subtract from it.
    // COALESCE(..., 0) ensures an account with zero entries returns 0
    // instead of NULL (SUM over no rows is NULL in SQL).
    @Query("""
            SELECT COALESCE(SUM(
                CASE WHEN e.entryType = com.Brandon.ledger_service.ledgerentry.EntryType.CREDIT
                     THEN e.amount
                     ELSE -e.amount
                END
            ), 0)
            FROM LedgerEntry e
            WHERE e.accountId = :accountId
              AND e.effectiveAt <= :asOf
            """)
    BigDecimal calculateBalance(@Param("accountId") UUID accountId, @Param("asOf") Instant asOf);

    // Same rule as calculateBalance, for many accounts in one query.
    // Accounts with no entries are simply absent from the result.
    @Query("""
            SELECT e.accountId AS accountId, SUM(
                CASE WHEN e.entryType = com.Brandon.ledger_service.ledgerentry.EntryType.CREDIT
                     THEN e.amount
                     ELSE -e.amount
                END
            ) AS balance
            FROM LedgerEntry e
            WHERE e.accountId IN :accountIds
              AND e.effectiveAt <= :asOf
            GROUP BY e.accountId
            """)
    List<AccountBalance> calculateBalances(@Param("accountIds") Collection<UUID> accountIds, @Param("asOf") Instant asOf);

    interface AccountBalance {
        UUID getAccountId();

        BigDecimal getBalance();
    }
}
