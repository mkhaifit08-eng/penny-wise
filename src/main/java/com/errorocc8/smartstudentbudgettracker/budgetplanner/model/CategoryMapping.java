package com.errorocc8.smartstudentbudgettracker.budgetplanner.model;

import java.time.LocalDateTime;

/**
 * Connects one Financial Tracker Transaction Category to one Budget Category
 * (Spec §13). One transaction category maps to at most one ACTIVE budget
 * category at a time (BR-18). Historical mapping is preserved through
 * activeFrom/activeTo validity windows (§13.9).
 */
public class CategoryMapping {

    private final String id;
    private final String transactionCategoryId;
    private String budgetCategoryId;
    private final java.time.LocalDate activeFrom;
    private java.time.LocalDate activeTo; // null = currently active
    private final LocalDateTime createdAt;

    public CategoryMapping(String id, String transactionCategoryId, String budgetCategoryId,
                           java.time.LocalDate activeFrom, LocalDateTime createdAt) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Mapping id cannot be blank.");
        }
        if (transactionCategoryId == null || transactionCategoryId.isBlank()) {
            throw new IllegalArgumentException("Transaction category id cannot be blank.");
        }
        if (budgetCategoryId == null || budgetCategoryId.isBlank()) {
            throw new IllegalArgumentException("Budget category id cannot be blank.");
        }
        this.id = id;
        this.transactionCategoryId = transactionCategoryId;
        this.budgetCategoryId = budgetCategoryId;
        this.activeFrom = activeFrom == null ? java.time.LocalDate.now() : activeFrom;
        this.createdAt = createdAt == null ? LocalDateTime.now(java.time.ZoneId.of("Asia/Kuala_Lumpur")) : createdAt;
    }

    public String getId() {
        return id;
    }

    public String getTransactionCategoryId() {
        return transactionCategoryId;
    }

    public String getBudgetCategoryId() {
        return budgetCategoryId;
    }

    public void setBudgetCategoryId(String budgetCategoryId) {
        if (budgetCategoryId == null || budgetCategoryId.isBlank()) {
            throw new IllegalArgumentException("Budget category id cannot be blank.");
        }
        this.budgetCategoryId = budgetCategoryId;
    }

    public java.time.LocalDate getActiveFrom() {
        return activeFrom;
    }

    public java.time.LocalDate getActiveTo() {
        return activeTo;
    }

    /** Closes this mapping row (historical mapping is preserved, §13.6). */
    public void close(java.time.LocalDate activeTo) {
        if (this.activeTo != null) {
            throw new IllegalStateException("Mapping row is already closed.");
        }
        this.activeTo = activeTo == null ? java.time.LocalDate.now() : activeTo;
    }

    public boolean isActive() {
        return activeTo == null;
    }

    /** True when this mapping governs the given transaction date. */
    public boolean covers(java.time.LocalDate transactionDate) {
        if (transactionDate == null) {
            return false;
        }
        return !transactionDate.isBefore(activeFrom) && (activeTo == null || !transactionDate.isAfter(activeTo));
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
