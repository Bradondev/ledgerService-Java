package com.Brandon.ledger_service.transaction;

import org.springframework.data.jpa.domain.Specification;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

// Composable filters for GET /api/transactions. Each method returns null
// when its filter wasn't supplied; TransactionService drops those.
final class TransactionSpecifications {

    private TransactionSpecifications() {
    }

    static Specification<Transaction> ownedBy(UUID ownerId) {
        return (root, q, cb) -> cb.equal(root.get("ownerId"), ownerId);
    }

    // Reversal rows are bookkeeping; the original shows status REVERSED instead.
    static Specification<Transaction> excludeReversals() {
        return (root, q, cb) -> cb.notEqual(root.get("type"), TransactionType.REVERSAL);
    }

    static Specification<Transaction> touchesAccount(UUID accountId) {
        if (accountId == null) {
            return null;
        }
        return (root, q, cb) -> cb.or(
                cb.equal(root.get("fromAccountId"), accountId),
                cb.equal(root.get("toAccountId"), accountId));
    }

    static Specification<Transaction> hasType(TransactionType type) {
        return type == null ? null : (root, q, cb) -> cb.equal(root.get("type"), type);
    }

    static Specification<Transaction> hasCategory(String category) {
        return category == null || category.isBlank() ? null
                : (root, q, cb) -> cb.equal(root.get("category"), category);
    }

    static Specification<Transaction> occurredFrom(Instant from) {
        return from == null ? null : (root, q, cb) -> cb.greaterThanOrEqualTo(root.get("occurredAt"), from);
    }

    static Specification<Transaction> occurredBefore(Instant to) {
        return to == null ? null : (root, q, cb) -> cb.lessThan(root.get("occurredAt"), to);
    }

    static Specification<Transaction> matchesText(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String pattern = "%" + text.trim().toLowerCase(Locale.ROOT) + "%";
        return (root, q, cb) -> cb.or(
                cb.like(cb.lower(cb.coalesce(root.get("description"), "")), pattern),
                cb.like(cb.lower(cb.coalesce(root.get("merchantName"), "")), pattern));
    }
}
