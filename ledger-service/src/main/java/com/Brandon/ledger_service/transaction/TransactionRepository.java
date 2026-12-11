package com.Brandon.ledger_service.transaction;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository extends JpaRepository<Transaction, UUID>, JpaSpecificationExecutor<Transaction> {

    Optional<Transaction> findByIdAndOwnerId(UUID id, UUID ownerId);

    boolean existsByIdempotencyKey(String idempotencyKey);

    Optional<Transaction> findByExternalIdAndOwnerId(String externalId, UUID ownerId);

    // Income/expense activity for the dashboard and budgets. Reversed
    // transactions are excluded: once cancelled they shouldn't count as spending.
    @Query("""
            SELECT t FROM Transaction t
            WHERE t.ownerId = :ownerId
              AND t.status = com.Brandon.ledger_service.transaction.TransactionStatus.POSTED
              AND t.type IN :types
              AND t.occurredAt >= :from
              AND t.occurredAt < :to
            """)
    List<Transaction> findActivity(@Param("ownerId") UUID ownerId,
                                   @Param("types") Collection<TransactionType> types,
                                   @Param("from") Instant from,
                                   @Param("to") Instant to);

    boolean existsByToAccountIdAndTypeAndSource(UUID toAccountId, TransactionType type, TransactionSource source);

    boolean existsByFromAccountIdAndTypeAndSource(UUID fromAccountId, TransactionType type, TransactionSource source);
}
