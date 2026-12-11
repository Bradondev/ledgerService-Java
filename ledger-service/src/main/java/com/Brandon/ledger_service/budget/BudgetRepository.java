package com.Brandon.ledger_service.budget;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface BudgetRepository extends JpaRepository<Budget, UUID> {

    List<Budget> findByOwnerIdOrderByCategoryAsc(UUID ownerId);

    Optional<Budget> findByIdAndOwnerId(UUID id, UUID ownerId);

    boolean existsByOwnerIdAndCategory(UUID ownerId, String category);
}
