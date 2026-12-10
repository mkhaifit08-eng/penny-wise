package com.errorocc8.smartstudentbudgettracker.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Initial actual savings assigned to one custom savings target. */
public record SavingsTargetOpeningAllocation(String targetId, BigDecimal amount) {
    public SavingsTargetOpeningAllocation {
        if (targetId == null || targetId.isBlank()) throw new IllegalArgumentException("Target ID is required.");
        amount = Objects.requireNonNull(amount, "Allocation amount is required.").setScale(2, RoundingMode.HALF_UP);
        if (amount.signum() < 0) throw new IllegalArgumentException("Allocation cannot be negative.");
    }
}
