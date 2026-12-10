package com.errorocc8.smartstudentbudgettracker.advisor.monitoring;

import java.math.BigDecimal;
import java.math.MathContext;

/**
 * The three distinct progress measures (spec §7, BR-18): Goal Progress,
 * Action Progress and Financial Progress. Their separate meanings and
 * calculation responsibilities are preserved — one measure can never
 * silently substitute for another (action success does not prove goal
 * success; goal progress does not prove overall financial health).
 *
 * <p>All three measures are plain value records computed from caller-
 * supplied evidence; this class owns no storage and mutates nothing.</p>
 */
public final class ProgressMeasures {

    private ProgressMeasures() {
    }

    /**
     * Goal Progress: movement toward a Financial Goal (spec §27.6 — e.g.
     * Actual Linked Savings / Target × 100% for a SAVINGS goal; Baseline
     * Outstanding − Current Outstanding for DEBT_REPAYMENT). The goal-type
     * specific computation is supplied by the caller as the progress value.
     */
    public static GoalProgress goalProgress(BigDecimal achieved, BigDecimal total) {
        if (achieved == null || total == null || total.signum() <= 0) {
            return GoalProgress.insufficient("Goal progress requires a positive"
                    + " total and an achieved value (spec §27.6).");
        }
        // Percentages may legitimately exceed 100% (spec §8.2).
        BigDecimal percent = achieved
                .divide(total, MathContext.DECIMAL128)
                .multiply(BigDecimal.valueOf(100), MathContext.DECIMAL128);
        BigDecimal remaining = total.subtract(achieved, MathContext.DECIMAL128);
        if (remaining.signum() < 0) {
            remaining = BigDecimal.ZERO; // max(0, Target − Actual)
        }
        return GoalProgress.of(percent, remaining);
    }

    /**
     * Action Progress: execution of accepted actions/plans — the count of
     * executed/terminal steps against the planned steps. Successful steps
     * are preserved and never automatically rerun (spec §6.4).
     */
    public static ActionProgress actionProgress(int plannedSteps,
            int completedSteps, int failedSteps) {
        if (plannedSteps < 0 || completedSteps < 0 || failedSteps < 0
                || completedSteps + failedSteps > plannedSteps) {
            return ActionProgress.insufficient("Action progress inputs are"
                    + " inconsistent with the planned steps.");
        }
        return ActionProgress.of(plannedSteps, completedSteps, failedSteps);
    }

    /**
     * Financial Progress: changes in financial condition — NCF movement
     * between two comparable periods (spec §3.2 I: TI + Refunds − Gross
     * Expenses). Computed for context and monitoring; never substituted for
     * the other two measures.
     */
    public static FinancialProgress financialProgress(
            BigDecimal previousNetCashFlow, BigDecimal currentNetCashFlow) {
        if (previousNetCashFlow == null || currentNetCashFlow == null) {
            return FinancialProgress.insufficient("Financial progress requires"
                    + " comparable NCF evidence for both periods.");
        }
        BigDecimal delta = currentNetCashFlow.subtract(previousNetCashFlow,
                MathContext.DECIMAL128);
        boolean improved = delta.signum() > 0;
        return FinancialProgress.of(previousNetCashFlow, currentNetCashFlow, delta,
                improved);
    }

    /** Goal Progress value record. */
    public static final class GoalProgress {
        private final BigDecimal percentAchieved;
        private final BigDecimal remaining;
        private final String insufficiencyReason;

        private GoalProgress(BigDecimal percentAchieved, BigDecimal remaining,
                String insufficiencyReason) {
            this.percentAchieved = percentAchieved;
            this.remaining = remaining;
            this.insufficiencyReason = insufficiencyReason;
        }

        static GoalProgress of(BigDecimal percentAchieved, BigDecimal remaining) {
            return new GoalProgress(percentAchieved, remaining, null);
        }

        static GoalProgress insufficient(String reason) {
            return new GoalProgress(null, null, reason);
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

    /** Action Progress value record. */
    public static final class ActionProgress {
        private final int plannedSteps;
        private final int completedSteps;
        private final int failedSteps;

        private ActionProgress(int plannedSteps, int completedSteps, int failedSteps) {
            this.plannedSteps = plannedSteps;
            this.completedSteps = completedSteps;
            this.failedSteps = failedSteps;
        }

        static ActionProgress of(int plannedSteps, int completedSteps, int failedSteps) {
            return new ActionProgress(plannedSteps, completedSteps, failedSteps);
        }

        static ActionProgress insufficient(String reason) {
            // Represented as an unachievable negative planned count; callers
            // check isAvailable() rather than interpreting the counts.
            return new ActionProgress(-1, 0, 0);
        }

        public int getPlannedSteps() {
            return plannedSteps;
        }

        public int getCompletedSteps() {
            return completedSteps;
        }

        public int getFailedSteps() {
            return failedSteps;
        }

        public boolean isAvailable() {
            return plannedSteps >= 0;
        }
    }

    /** Financial Progress value record. */
    public static final class FinancialProgress {
        private final BigDecimal previousNetCashFlow;
        private final BigDecimal currentNetCashFlow;
        private final BigDecimal delta;
        private final boolean improved;
        private final String insufficiencyReason;

        private FinancialProgress(BigDecimal previousNetCashFlow,
                BigDecimal currentNetCashFlow, BigDecimal delta, boolean improved,
                String insufficiencyReason) {
            this.previousNetCashFlow = previousNetCashFlow;
            this.currentNetCashFlow = currentNetCashFlow;
            this.delta = delta;
            this.improved = improved;
            this.insufficiencyReason = insufficiencyReason;
        }

        static FinancialProgress of(BigDecimal previousNetCashFlow,
                BigDecimal currentNetCashFlow, BigDecimal delta, boolean improved) {
            return new FinancialProgress(previousNetCashFlow, currentNetCashFlow,
                    delta, improved, null);
        }

        static FinancialProgress insufficient(String reason) {
            return new FinancialProgress(null, null, null, false, reason);
        }

        public BigDecimal getPreviousNetCashFlow() {
            return previousNetCashFlow;
        }

        public BigDecimal getCurrentNetCashFlow() {
            return currentNetCashFlow;
        }

        public BigDecimal getDelta() {
            return delta;
        }

        public boolean isImproved() {
            return improved;
        }

        public boolean isAvailable() {
            return insufficiencyReason == null;
        }

        public String getInsufficiencyReason() {
            return insufficiencyReason;
        }
    }
}
