package com.errorocc8.smartstudentbudgettracker.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** User-defined savings goal; its current balance is derived from opening allocation and movements. */
public record SavingsTarget(String id, String name, BigDecimal targetAmount, boolean active) {
    public SavingsTarget(String id, String name, BigDecimal targetAmount) {
        this(id, name, targetAmount, true);
    }

    public SavingsTarget {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Target ID is required.");
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Target name is required.");
        name = name.trim();
        targetAmount = Objects.requireNonNull(targetAmount, "Target amount is required.")
                .setScale(2, RoundingMode.HALF_UP);
        if (targetAmount.signum() <= 0) throw new IllegalArgumentException("Target amount must be positive.");
    }
}
