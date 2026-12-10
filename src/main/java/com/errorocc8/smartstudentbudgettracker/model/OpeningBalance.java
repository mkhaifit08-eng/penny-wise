package com.errorocc8.smartstudentbudgettracker.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Objects;

/** Immutable initial account position and its opening savings allocation. */
public final class OpeningBalance {
    private final LocalDate startDate;
    private final BigDecimal availableBalance;
    private final BigDecimal initialActualSavings;
    private final BigDecimal emergencySavings;
    private final BigDecimal unallocatedSavings;
    private final SavingsTargetOpeningAllocation[] targetAllocations;

    public OpeningBalance(LocalDate startDate, BigDecimal availableBalance, BigDecimal initialActualSavings,
            BigDecimal emergencySavings, BigDecimal unallocatedSavings,
            SavingsTargetOpeningAllocation[] targetAllocations) {
        this.startDate = Objects.requireNonNull(startDate, "Application start date is required.");
        this.availableBalance = money(availableBalance, "Available balance");
        this.initialActualSavings = money(initialActualSavings, "Initial actual savings");
        this.emergencySavings = money(emergencySavings, "Emergency savings allocation");
        this.unallocatedSavings = money(unallocatedSavings, "Unallocated savings");
        this.targetAllocations = Objects.requireNonNull(targetAllocations, "Target allocations are required.").clone();
        BigDecimal allocated = this.emergencySavings.add(this.unallocatedSavings);
        for (int i = 0; i < this.targetAllocations.length; i++) {
            SavingsTargetOpeningAllocation item = Objects.requireNonNull(this.targetAllocations[i]);
            for (int j = 0; j < i; j++) {
                if (this.targetAllocations[j].targetId().equals(item.targetId()))
                    throw new IllegalArgumentException("Duplicate savings target allocation.");
            }
            allocated = allocated.add(item.amount());
        }
        if (allocated.compareTo(this.initialActualSavings) != 0)
            throw new IllegalArgumentException("Savings allocations must equal Initial Actual Savings.");
    }

    private static BigDecimal money(BigDecimal value, String label) {
        BigDecimal rounded = Objects.requireNonNull(value, label + " is required.").setScale(2, RoundingMode.HALF_UP);
        if (rounded.signum() < 0) throw new IllegalArgumentException(label + " cannot be negative.");
        return rounded;
    }

    public LocalDate getStartDate() { return startDate; }
    public BigDecimal getAvailableBalance() { return availableBalance; }
    public BigDecimal getInitialActualSavings() { return initialActualSavings; }
    public BigDecimal getEmergencySavings() { return emergencySavings; }
    public BigDecimal getUnallocatedSavings() { return unallocatedSavings; }
    public SavingsTargetOpeningAllocation[] getTargetAllocations() { return targetAllocations.clone(); }
    public BigDecimal getInitialTotalActualBalance() { return availableBalance.add(initialActualSavings); }

    public OpeningBalance withAvailableBalance(BigDecimal amount) {
        return new OpeningBalance(startDate, amount, initialActualSavings, emergencySavings,
                unallocatedSavings, Arrays.copyOf(targetAllocations, targetAllocations.length));
    }
}
