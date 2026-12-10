package com.errorocc8.smartstudentbudgettracker.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;

/** Debt account metadata; payment schedules and allocations are separate records. */
public record DebtAccount(String id, DebtCategory category, String accountName, String notes,
        DebtAccountStatus status, BigDecimal baselineOutstanding, BigDecimal currentOutstanding,
        String balanceContext, LocalDate createdDate, LocalDate lastUpdatedDate) {
    public DebtAccount {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Debt account ID is required.");
        Objects.requireNonNull(category); Objects.requireNonNull(status);
        if (accountName == null || accountName.isBlank()) throw new IllegalArgumentException("Account name is required.");
        accountName = accountName.trim();
        baselineOutstanding = amount(baselineOutstanding);
        currentOutstanding = amount(currentOutstanding);
        if ((baselineOutstanding == null) != (currentOutstanding == null))
            throw new IllegalArgumentException("Baseline and current outstanding amounts must both be set or both be empty.");
        if (currentOutstanding != null && (balanceContext == null || balanceContext.isBlank()))
            throw new IllegalArgumentException("A note is required when outstanding amounts are recorded.");
        if (balanceContext != null && balanceContext.isBlank()) balanceContext = null;
        Objects.requireNonNull(createdDate); Objects.requireNonNull(lastUpdatedDate);
        if (lastUpdatedDate.isBefore(createdDate)) throw new IllegalArgumentException("Last-updated date cannot precede creation.");
    }
    private static BigDecimal amount(BigDecimal value) {
        if (value == null) return null;
        BigDecimal normalized = value.setScale(2, RoundingMode.HALF_UP);
        if (normalized.signum() < 0) throw new IllegalArgumentException("Outstanding amount cannot be negative.");
        return normalized;
    }
}
