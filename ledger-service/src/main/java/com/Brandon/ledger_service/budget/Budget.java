package com.Brandon.ledger_service.budget;

import jakarta.persistence.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

// A monthly spending limit for one category (e.g. FOOD_AND_DRINK, 400 USD).
@Entity
@Table(name = "budgets")
public class Budget {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(nullable = false)
    private String category;

    @Column(name = "monthly_limit", nullable = false, precision = 19, scale = 4)
    private BigDecimal monthlyLimit;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "last_alerted_month", length = 7)
    private String lastAlertedMonth;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Budget() {
    }

    public Budget(UUID ownerId, String category, BigDecimal monthlyLimit, String currency) {
        this.ownerId = ownerId;
        this.category = category;
        this.monthlyLimit = monthlyLimit;
        this.currency = currency;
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

    public UUID getId() {
        return id;
    }

    public UUID getOwnerId() {
        return ownerId;
    }

    public String getCategory() {
        return category;
    }

    public BigDecimal getMonthlyLimit() {
        return monthlyLimit;
    }

    public String getCurrency() {
        return currency;
    }

    public String getLastAlertedMonth() {
        return lastAlertedMonth;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setMonthlyLimit(BigDecimal monthlyLimit) {
        this.monthlyLimit = monthlyLimit;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public void setLastAlertedMonth(String lastAlertedMonth) {
        this.lastAlertedMonth = lastAlertedMonth;
    }
}
