package com.Brandon.ledger_service.transaction;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

// One financial event. The ledger entries (always balanced: total debits ==
// total credits) are the source of truth for balances; the amount and
// from/to accounts here are a denormalized copy that makes listing and
// filtering simple.
//
// fromAccountId / toAccountId are always the user's *visible* accounts:
//   TRANSFER  from = source account,  to = destination account
//   INCOME    from = null (outside),   to = receiving account
//   EXPENSE   from = paying account,   to = null (outside)
@Entity
@Table(name = "transactions")
public class Transaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "owner_id")
    private UUID ownerId;

    // Lets clients retry a POST safely: a second request with the same key
    // is rejected instead of moving the money twice.
    @Column(name = "idempotency_key", nullable = false, unique = true)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false)
    private TransactionType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TransactionSource source;

    @Column(length = 500)
    private String description;

    @Column
    private String category;

    @Column(name = "merchant_name")
    private String merchantName;

    @Column(precision = 19, scale = 4)
    private BigDecimal amount;

    @Column(length = 3)
    private String currency;

    @Column(name = "from_account_id")
    private UUID fromAccountId;

    @Column(name = "to_account_id")
    private UUID toAccountId;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    // Plaid's transaction_id for imported transactions.
    @Column(name = "external_id", unique = true)
    private String externalId;

    @Column(name = "reverses_transaction_id")
    private UUID reversesTransactionId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Transaction() {
    }

    public Transaction(UUID ownerId, String idempotencyKey, TransactionType type, TransactionSource source,
                       BigDecimal amount, String currency, UUID fromAccountId, UUID toAccountId,
                       Instant occurredAt) {
        this.ownerId = ownerId;
        this.idempotencyKey = idempotencyKey;
        this.type = type;
        this.source = source;
        this.status = TransactionStatus.POSTED;
        this.amount = amount;
        this.currency = currency;
        this.fromAccountId = fromAccountId;
        this.toAccountId = toAccountId;
        this.occurredAt = occurredAt;
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        if (occurredAt == null) {
            occurredAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getIdempotencyKey() {
        return idempotencyKey;
    }

    public TransactionType getType() {
        return type;
    }

    public TransactionStatus getStatus() {
        return status;
    }

    public TransactionSource getSource() {
        return source;
    }

    public String getDescription() {
        return description;
    }

    public String getCategory() {
        return category;
    }

    public String getMerchantName() {
        return merchantName;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public String getCurrency() {
        return currency;
    }

    public UUID getFromAccountId() {
        return fromAccountId;
    }

    public UUID getToAccountId() {
        return toAccountId;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getExternalId() {
        return externalId;
    }

    public UUID getReversesTransactionId() {
        return reversesTransactionId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    // Amounts and accounts deliberately have no setters: posted money is
    // immutable. To "edit" an amount you reverse the transaction and record a
    // new one, which keeps a full audit trail.

    public void setStatus(TransactionStatus status) {
        this.status = status;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public void setMerchantName(String merchantName) {
        this.merchantName = merchantName;
    }

    public void setExternalId(String externalId) {
        this.externalId = externalId;
    }

    public void setReversesTransactionId(UUID reversesTransactionId) {
        this.reversesTransactionId = reversesTransactionId;
    }
}
