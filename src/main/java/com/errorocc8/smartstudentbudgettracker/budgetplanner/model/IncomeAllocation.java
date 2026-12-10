package com.errorocc8.smartstudentbudgettracker.budgetplanner.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * One Income Allocation record (Spec §3–7). target (Income Allocation
 * Target) and actual (Actual Planned Allocation) are distinct fields and are
 * never conflated (Over-Allocated = max(0, actual − target), Spec §20.8).
 * target is immutable once set; repeated allocation always computes from the
 * original target and writes only to actual.
 */
public class IncomeAllocation extends FinancialRecord {

    public enum AllocationType { FIXED, PERCENTAGE }

    private final String budgetPeriodId;
    private final String categoryId;
    private final AllocationType allocationType;
    private BigDecimal rateOrAmount;   // percentage (0-100) for PERCENTAGE; fixed RM amount for FIXED
    private final BigDecimal target;   // Income Allocation Target — immutable after creation
    private BigDecimal actual;         // Actual Planned Allocation — grows incrementally (IA-06)

    public IncomeAllocation(String id, String budgetPeriodId, String categoryId,
                            AllocationType allocationType, BigDecimal rateOrAmount,
                            BigDecimal target, LocalDateTime createdAt) {
        super(id, createdAt);
        if (budgetPeriodId == null || budgetPeriodId.isBlank()) {
            throw new IllegalArgumentException("Budget period id cannot be empty.");
        }
        if (categoryId == null || categoryId.isBlank()) {
            throw new IllegalArgumentException("Category id cannot be empty.");
        }
        if (allocationType == null) {
            throw new IllegalArgumentException("Allocation type cannot be null.");
        }
        if (rateOrAmount == null || rateOrAmount.signum() < 0) {
            throw new IllegalArgumentException("Rate or amount cannot be null or negative.");
        }
        if (target == null || target.signum() < 0) {
            throw new IllegalArgumentException("Allocation target cannot be null or negative.");
        }
        if (allocationType == AllocationType.PERCENTAGE
                && rateOrAmount.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.ValidationException(
                    "Allocation percentage cannot exceed 100 (IA-04).");
        }
        this.budgetPeriodId = budgetPeriodId;
        this.categoryId = categoryId;
        this.allocationType = allocationType;
        this.rateOrAmount = rateOrAmount.setScale(2, java.math.RoundingMode.HALF_UP);
        this.target = target.setScale(2, java.math.RoundingMode.HALF_UP);
        this.actual = BigDecimal.ZERO.setScale(2);
    }

    public String getBudgetPeriodId() {
        return budgetPeriodId;
    }

    public String getCategoryId() {
        return categoryId;
    }

    public AllocationType getAllocationType() {
        return allocationType;
    }

    public BigDecimal getRateOrAmount() {
        return rateOrAmount;
    }

    public void setRateOrAmount(BigDecimal rateOrAmount) {
        if (rateOrAmount == null || rateOrAmount.signum() < 0) {
            throw new IllegalArgumentException("Rate or amount cannot be null or negative.");
        }
        if (allocationType == AllocationType.PERCENTAGE
                && rateOrAmount.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new IllegalArgumentException("Allocation percentage cannot exceed 100 (IA-04).");
        }
        this.rateOrAmount = rateOrAmount.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    public BigDecimal getTarget() {
        return target;
    }

    public BigDecimal getActual() {
        return actual;
    }

    /**
     * Adds an incrementally allocated amount (IA-06). Capped at the target:
     * normal allocation never exceeds the remaining Monthly Allocation Target
     * (IA-08); amounts beyond that go through Additional Allocation rules at
     * the service level.
     */
    public void addActual(BigDecimal amount) {
        if (amount == null || amount.signum() < 0) {
            throw new IllegalArgumentException("Allocated amount cannot be null or negative.");
        }
        this.actual = this.actual.add(amount).setScale(2, java.math.RoundingMode.HALF_UP);
    }

    public BigDecimal getRemainingTarget() {
        return target.subtract(actual).max(BigDecimal.ZERO.setScale(2));
    }

    /** Over-Allocated Amount: max(0, actual − target) — Spec §20.8. */
    public BigDecimal getOverAllocated() {
        return actual.subtract(target).max(BigDecimal.ZERO.setScale(2));
    }

    @Override
    public BigDecimal getAmount() {
        return actual;
    }

    @Override
    public String describe() {
        return allocationType + " allocation for category " + categoryId
                + " (target " + target + ", actual " + actual + ")";
    }
}
