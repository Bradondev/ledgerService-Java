package com.Brandon.ledger_service.account;
import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "accounts")
public class Account {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "owner_id")
    private UUID ownerId;

    @Enumerated(EnumType.STRING)
    @Column(name = "account_type", nullable = false)
    private AccountType accountType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountSubtype subtype;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(nullable = false)
    private String name;

    // Bank / institution name, e.g. "Chase". Null for cash or custom accounts.
    @Column
    private String institution;

    // Last 2-4 digits of the account number, as shown by the bank.
    @Column
    private String mask;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountSource source;

    // Plaid's account_id for PLAID accounts; used to match accounts on re-sync.
    @Column(name = "external_id", unique = true)
    private String externalId;

    @Column(name = "connection_id")
    private UUID connectionId;

    // Archived accounts keep their history but are hidden and excluded from
    // net worth. Accounts with ledger entries are archived instead of deleted.
    @Column(nullable = false)
    private boolean archived;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    // JPA requires a no-arg constructor so Hibernate can instantiate
    // this class via reflection before populating its fields.
    protected Account() {
    }

    // Constructor for actually creating new accounts in your code.
    public Account(UUID ownerId, AccountType accountType, AccountSubtype subtype,
                   String currency, String name, AccountSource source) {
        this.ownerId = ownerId;
        this.accountType = accountType;
        this.subtype = subtype;
        this.currency = currency;
        this.name = name;
        this.source = source;
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        if (createdAt == null) {
            createdAt = now;
        }
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public boolean isSystem() {
        return source == AccountSource.SYSTEM;
    }

    // --- Getters ---

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public AccountType getAccountType() {
        return accountType;
    }

    public AccountSubtype getSubtype() {
        return subtype;
    }

    public String getCurrency() {
        return currency;
    }

    public String getName() {
        return name;
    }

    public String getInstitution() {
        return institution;
    }

    public String getMask() {
        return mask;
    }

    public AccountSource getSource() {
        return source;
    }

    public String getExternalId() {
        return externalId;
    }

    public UUID getConnectionId() {
        return connectionId;
    }

    public boolean isArchived() {
        return archived;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    // --- Setters ---
    // Note: no setter for `id` or `createdAt` — these should never be
    // mutated after creation. Letting JPA manage `id` and the
    // @PrePersist hook manage `createdAt` keeps them safe from
    // accidental changes elsewhere in the codebase.

    public void setOwnerId(UUID ownerId) {
        this.ownerId = ownerId;
    }

    public void setAccountType(AccountType accountType) {
        this.accountType = accountType;
    }

    public void setSubtype(AccountSubtype subtype) {
        this.subtype = subtype;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public void setName(String name) {
        this.name = name;
    }

    public void setInstitution(String institution) {
        this.institution = institution;
    }

    public void setMask(String mask) {
        this.mask = mask;
    }

    public void setExternalId(String externalId) {
        this.externalId = externalId;
    }

    public void setConnectionId(UUID connectionId) {
        this.connectionId = connectionId;
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
    }
}
