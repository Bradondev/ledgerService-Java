package com.Brandon.ledger_service.plaid;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PlaidConnectionRepository extends JpaRepository<PlaidConnection, UUID> {

    List<PlaidConnection> findByOwnerIdOrderByCreatedAtAsc(UUID ownerId);

    Optional<PlaidConnection> findByIdAndOwnerId(UUID id, UUID ownerId);

    Optional<PlaidConnection> findByItemId(String itemId);

    long countByStatus(PlaidConnection.Status status);
}
