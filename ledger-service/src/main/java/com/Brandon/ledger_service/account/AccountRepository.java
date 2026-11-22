package com.Brandon.ledger_service.account;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository extends JpaRepository<Account, UUID> {

    // Every account lookup in the services goes through an owner-scoped query,
    // so a user asking for someone else's account id simply gets a 404.
    Optional<Account> findByIdAndOwnerId(UUID id, UUID ownerId);

    List<Account> findByOwnerIdAndSourceNotOrderByCreatedAtAsc(UUID ownerId, AccountSource excluded);

    Optional<Account> findFirstByOwnerIdAndSourceAndCurrency(UUID ownerId, AccountSource source, String currency);

    @org.springframework.data.jpa.repository.Query("SELECT COUNT(DISTINCT a.ownerId) FROM Account a")
    long countDistinctOwners();

    // Scoped by owner so a sync can never touch another user's rows, even if
    // an upstream id were ever reused.
    Optional<Account> findByExternalIdAndOwnerId(String externalId, UUID ownerId);

    List<Account> findByConnectionId(UUID connectionId);

    long countBySourceNot(AccountSource source);
}
