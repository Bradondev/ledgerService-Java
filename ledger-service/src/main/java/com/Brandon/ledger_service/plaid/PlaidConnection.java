package com.Brandon.ledger_service.plaid;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

// One linked bank login (a Plaid "Item"). A single connection usually
// brings in several accounts, e.g. checking + savings + credit card.
@Entity
@Table(name = "plaid_connections")
public class PlaidConnection {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "item_id", nullable = false, unique = true)
    private String itemId;

    // AES-GCM ciphertext (see TokenCipher). The plain access token grants
    // read access to someone's bank data, so it never touches the DB as-is.
    @Column(name = "access_token", nullable = false)
    private String encryptedAccessToken;

    @Column(name = "institution_id")
    private String institutionId;

    @Column(name = "institution_name")
    private String institutionName;

    // Plaid /transactions/sync cursor: where the last sync left off.
    @Column(name = "sync_cursor")
    private String syncCursor;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "last_synced_at")
    private Instant lastSyncedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PlaidConnection() {
    }

    public PlaidConnection(UUID ownerId, String itemId, String encryptedAccessToken) {
        this.ownerId = ownerId;
        this.itemId = itemId;
        this.encryptedAccessToken = encryptedAccessToken;
        this.status = Status.ACTIVE;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public enum Status {
        ACTIVE,
        // Usually means the bank needs the user to log in again.
        ERROR
    }

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getItemId() {
        return itemId;
    }

    public String getEncryptedAccessToken() {
        return encryptedAccessToken;
    }

    public String getInstitutionId() {
        return institutionId;
    }

    public String getInstitutionName() {
        return institutionName;
    }

    public String getSyncCursor() {
        return syncCursor;
    }

    public Status getStatus() {
        return status;
    }

    public String getLastError() {
        return lastError;
    }

    public Instant getLastSyncedAt() {
        return lastSyncedAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setInstitutionId(String institutionId) {
        this.institutionId = institutionId;
    }

    public void setInstitutionName(String institutionName) {
        this.institutionName = institutionName;
    }

    public void setSyncCursor(String syncCursor) {
        this.syncCursor = syncCursor;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public void setLastError(String lastError) {
        this.lastError = lastError == null || lastError.length() <= 500 ? lastError : lastError.substring(0, 500);
    }

    public void setLastSyncedAt(Instant lastSyncedAt) {
        this.lastSyncedAt = lastSyncedAt;
    }
}
