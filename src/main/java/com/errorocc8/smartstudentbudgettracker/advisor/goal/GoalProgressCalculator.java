package com.errorocc8.smartstudentbudgettracker.advisor.goal;

import java.math.BigDecimal;
import java.math.MathContext;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;

/**
 * Goal progress, feasibility and capacity calculations per spec §8.2 and
 * §27.6. All calculations are pure and deterministic; missing evidence never
 * becomes zero; goal types have distinct measurement principles (spec §8.1).
 *
 * <p>Feasibility states (spec §8.2): POTENTIALLY_ACHIEVABLE,
 * POTENTIALLY_UNREALISTIC, INSUFFICIENT_DATA — they are assessments, not
 * guarantees.</p>
 */
public final class GoalProgressCalculator {

    /** Approved feasibility states (spec §8.2). */
    public enum FeasibilityState {
        POTENTIALLY_ACHIEVABLE, POTENTIALLY_UNREALISTIC, INSUFFICIENT_DATA
    }

    private static final MathContext MC = MathContext.DECIMAL128;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private GoalProgressCalculator() {
    }

    /**
     * SAVINGS goal progress (spec §27.6): Actual Linked Savings / Target ×
     * 100%; achievement may exceed 100%; Remaining = max(0, Target −
     * Actual). The linked balance is read from Feature 1 (§8.3) — the goal
     * never owns or duplicates the balance.
     */
    public static SavingsProgress savingsProgress(BigDecimal actualLinkedSavings,
            BigDecimal targetAmount) {
        if (actualLinkedSavings == null || targetAmount == null
                || targetAmount.signum() <= 0) {
            return SavingsProgress.insufficient("Savings progress requires an"
                    + " AVAILABLE linked balance and a positive target (spec"
                    + " §8.3).");
        }
        BigDecimal percent = actualLinkedSavings
                .divide(targetAmount, MC)
                .multiply(HUNDRED, MC);
        BigDecimal remaining = targetAmount.subtract(actualLinkedSavings, MC);
        if (remaining.signum() < 0) {
            remaining = BigDecimal.ZERO;
        }
        return SavingsProgress.of(percent, remaining);
    }

    /**
     * DEBT_REPAYMENT goal reduction (spec §27.6): Baseline Outstanding Debt
     * − Current Outstanding Debt. Payments are not assumed to equal
     * principal reduction — the reduction is computed from the outstanding
     * balances only.
     */
    public static BigDecimal debtReduction(BigDecimal baselineOutstanding,
            BigDecimal currentOutstanding) {
        if (baselineOutstanding == null || currentOutstanding == null) {
            throw new IllegalArgumentException(
                    "Baseline and current outstanding debt are required.");
        }
        return baselineOutstanding.subtract(currentOutstanding, MC);
    }

    /**
     * SPENDING_REDUCTION goal progress (spec §27.6): Baseline Average Net
     * Expenses − Current Comparable Net Expenses, over comparable
     * periods/categories.
     */
    public static BigDecimal spendingReduction(BigDecimal baselineAverageNetExpenses,
            BigDecimal currentComparableNetExpenses) {
        if (baselineAverageNetExpenses == null || currentComparableNetExpenses == null) {
            throw new IllegalArgumentException(
                    "Baseline and current net expenses are required.");
        }
        return baselineAverageNetExpenses.subtract(currentComparableNetExpenses, MC);
    }

    /**
     * Monthly Capacity (spec §8.2): MC = Reliable Income − Essential
     * Expenses − Debt Commitments − Periodic Expense provisions (where PE is
     * not already included in EE or DC).
     *
     * @return the monthly capacity, or null with the availability status
     *         INSUFFICIENT when reliable income is unavailable (an observed
     *         zero RI is a valid input — capacity may legitimately be zero
     *         or negative)
     */
    public static CapacityResult monthlyCapacity(BigDecimal reliableIncome,
            AvailabilityStatus reliableIncomeStatus, BigDecimal essentialExpenses,
            BigDecimal debtCommitments, BigDecimal periodicExpenseProvisions) {
        // CR01-03: each deduction input must be AVAILABLE — a missing or
        // insufficient expense/commitment/provision is never silently
        // treated as zero (BR-06). Reliable income must also be AVAILABLE
        // (an observed zero RI is valid data; capacity may be <= 0).
        if (reliableIncomeStatus != AvailabilityStatus.AVAILABLE
                || reliableIncome == null) {
            return CapacityResult.insufficient(
                    "Reliable Income is not AVAILABLE; Monthly Capacity is"
                    + " INSUFFICIENT_DATA (spec §8.2).");
        }
        if (essentialExpenses == null) {
            return CapacityResult.insufficient(
                    "Essential Expenses evidence is missing; Monthly Capacity"
                    + " is INSUFFICIENT_DATA — missing evidence is never treated"
                    + " as zero (BR-06).");
        }
        if (debtCommitments == null) {
            return CapacityResult.insufficient(
                    "Debt Commitments evidence is missing; Monthly Capacity is"
                    + " INSUFFICIENT_DATA — missing evidence is never treated as"
                    + " zero (BR-06).");
        }
        if (periodicExpenseProvisions == null) {
            return CapacityResult.insufficient(
                    "Periodic Expense provisions evidence is missing; Monthly"
                    + " Capacity is INSUFFICIENT_DATA — missing evidence is never"
                    + " treated as zero (BR-06).");
        }
        BigDecimal capacity = reliableIncome
                .subtract(essentialExpenses, MC)
                .subtract(debtCommitments, MC)
                .subtract(periodicExpenseProvisions, MC);
        return CapacityResult.of(capacity);
    }

    /** CR01-03: Monthly Capacity outcome distinguishing computed vs
     * insufficient (missing evidence is never zero). */
    public static final class CapacityResult {
        private final BigDecimal capacity;
        private final String insufficiencyReason;

        private CapacityResult(BigDecimal capacity, String insufficiencyReason) {
            this.capacity = capacity;
            this.insufficiencyReason = insufficiencyReason;
        }

        static CapacityResult of(BigDecimal capacity) {
            return new CapacityResult(capacity, null);
        }

        static CapacityResult insufficient(String reason) {
            return new CapacityResult(null, reason);
        }

        /** @return the capacity, or null when INSUFFICIENT_DATA */
        public BigDecimal getCapacity() {
            return capacity;
        }

        public boolean isAvailable() {
            return insufficiencyReason == null;
        }

        public String getInsufficiencyReason() {
            return insufficiencyReason;
        }
    }

    /**
     * Portfolio Gap (spec §8.2): Monthly Capacity − sum of Goal Commitments
     * (applies most directly to goals with monthly financial commitments).
     *
     * @param goalCommitments the active goals' monthly commitments (plain
     *        array; null elements are skipped)
     */
    public static BigDecimal portfolioGap(BigDecimal monthlyCapacity,
            BigDecimal[] goalCommitments) {
        if (monthlyCapacity == null) {
            return null; // capacity insufficient — gap is INSUFFICIENT_DATA
        }
        if (goalCommitments == null) {
            throw new IllegalArgumentException(
                    "Goal commitments evidence is required; missing commitments"
                    + " are never treated as zero (BR-06, CR01-03).");
        }
        BigDecimal committedSum = BigDecimal.ZERO;
        for (BigDecimal commitment : goalCommitments) {
            if (commitment == null) {
                throw new IllegalArgumentException(
                        "A goal commitment is missing; missing evidence is"
                        + " never treated as zero (BR-06, CR01-03).");
            }
            committedSum = committedSum.add(commitment, MC);
        }
        return monthlyCapacity.subtract(committedSum, MC);
    }

    /**
     * Determines the feasibility state (spec §8.2): INSUFFICIENT_DATA when
     * the capacity inputs are unavailable; POTENTIALLY_UNREALISTIC when the
     * portfolio gap is negative (commitments exceed capacity);
     * POTENTIALLY_ACHIEVABLE when the gap is non-negative. These are
     * assessments, not guarantees.
     */
    public static FeasibilityState feasibility(BigDecimal monthlyCapacity,
            BigDecimal portfolioGap) {
        if (monthlyCapacity == null || portfolioGap == null) {
            return FeasibilityState.INSUFFICIENT_DATA;
        }
        return portfolioGap.signum() >= 0
                ? FeasibilityState.POTENTIALLY_ACHIEVABLE
                : FeasibilityState.POTENTIALLY_UNREALISTIC;
    }

    /** Savings-progress value record (spec §27.6). */
    public static final class SavingsProgress {
        private final BigDecimal percentAchieved;
        private final BigDecimal remaining;
        private final String insufficiencyReason;

        private SavingsProgress(BigDecimal percentAchieved, BigDecimal remaining,
                String insufficiencyReason) {
            this.percentAchieved = percentAchieved;
            this.remaining = remaining;
            this.insufficiencyReason = insufficiencyReason;
        }

        static SavingsProgress of(BigDecimal percentAchieved, BigDecimal remaining) {
            return new SavingsProgress(percentAchieved, remaining, null);
        }

        static SavingsProgress insufficient(String reason) {
            return new SavingsProgress(null, null, reason);
        }

        public BigDecimal getPercentAchieved() {
            return percentAchieved;
        }

        public BigDecimal getRemaining() {
            return remaining;
        }

        public boolean isAvailable() {
            return insufficiencyReason == null;
        }

        public String getInsufficiencyReason() {
            return insufficiencyReason;
        }
    }
}
