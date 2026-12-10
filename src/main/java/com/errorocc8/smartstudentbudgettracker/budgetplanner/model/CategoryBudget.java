package com.errorocc8.smartstudentbudgettracker.budgetplanner.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * The monthly spending budget of one category within one BudgetPeriod
 * (Spec §8). A row with plannedAmount = 0.00 is a Zero Spending Budget
 * (§12.1); the ABSENCE of a row for an active category in the period means
 * Unbudgeted (§12.2). These states are never conflated.
 */
public class CategoryBudget extends FinancialRecord {

    private final String budgetPeriodId;
    private final String categoryId;
    private BigDecimal plannedAmount;     // RM0.00 explicitly = Zero Spending Budget
    private BigDecimal carriedForwardAmount; // unfulfilled Income Allocation Target, planning value only (§10.8)
    private String notes;

    public CategoryBudget(String id, String budgetPeriodId, String categoryId,
                          BigDecimal plannedAmount, BigDecimal carriedForwardAmount,
                          String notes, LocalDateTime createdAt) {
        super(id, createdAt);
        if (budgetPeriodId == null || budgetPeriodId.isBlank()) {
            throw new IllegalArgumentException("Budget period id cannot be empty.");
        }
        if (categoryId == null || categoryId.isBlank()) {
            throw new IllegalArgumentException("Category id cannot be empty.");
        }
        this.budgetPeriodId = budgetPeriodId;
        this.categoryId = categoryId;
        setPlannedAmount(plannedAmount);
        this.carriedForwardAmount = carriedForwardAmount == null
                ? BigDecimal.ZERO.setScale(2) : carriedForwardAmount.setScale(2);
        this.notes = notes;
    }

    public String getBudgetPeriodId() {
        return budgetPeriodId;
    }

    public String getCategoryId() {
        return categoryId;
    }

    public BigDecimal getPlannedAmount() {
        return plannedAmount;
    }

    public void setPlannedAmount(BigDecimal plannedAmount) {
        if (plannedAmount == null || plannedAmount.signum() < 0) {
            throw new IllegalArgumentException("Planned budget amount cannot be null or negative.");
        }
        this.plannedAmount = plannedAmount.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    public BigDecimal getCarriedForwardAmount() {
        return carriedForwardAmount;
    }

    public void setCarriedForwardAmount(BigDecimal carriedForwardAmount) {
        if (carriedForwardAmount == null || carriedForwardAmount.signum() < 0) {
            throw new IllegalArgumentException("Carried forward amount cannot be null or negative.");
        }
        this.carriedForwardAmount = carriedForwardAmount.setScale(2, java.math.RoundingMode.HALF_UP);
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    @Override
    public BigDecimal getAmount() {
        return plannedAmount;
    }

    @Override
    public String describe() {
        return "Budget " + plannedAmount + " for category " + categoryId
                + " in period " + budgetPeriodId;
    }
}
