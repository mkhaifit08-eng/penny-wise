
package com.errorocc8.smartstudentbudgettracker.budgetplanner.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Abstract base for Feature 2 monetary records (technical design §3.1).
 *
 * Inheritance justification: identity (stable id from the shared counter) and
 * the audit trail are genuinely common to all subclasses; getAmount() is
 * genuinely polymorphic — CategoryBudget returns the planned amount while
 * IncomeAllocation returns the actual allocated amount — and describe()
 * supports human-readable revision entries. Entities without a monetary
 * value or audit needs (e.g. alert threshold state) deliberately do not
 * extend this class.
 */
public abstract class FinancialRecord {

    private final String id;
    private final LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    protected FinancialRecord(String id, LocalDateTime createdAt) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Record id cannot be null or blank.");
        }
        this.id = id;
        this.createdAt = createdAt == null ? LocalDateTime.now(java.time.ZoneId.of("Asia/Kuala_Lumpur")) : createdAt;
        this.updatedAt = this.createdAt;
    }

    public String getId() {
        return id;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void touch(LocalDateTime when) {
        this.updatedAt = when == null ? LocalDateTime.now(java.time.ZoneId.of("Asia/Kuala_Lumpur")) : when;
    }

    /** The authoritative monetary value of this record. */
    public abstract BigDecimal getAmount();

    /** Human-readable description used in revision history entries. */
    public abstract String describe();
}
