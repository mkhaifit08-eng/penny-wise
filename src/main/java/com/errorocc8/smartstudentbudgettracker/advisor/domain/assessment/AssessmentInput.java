package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import java.math.BigDecimal;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;

/**
 * The validated Feature 1 / Feature 2 evidence aggregate consumed by the
 * assessment pipeline.
 *
 * <p>This is the seam that keeps the domain layer pure: it is built once by
 * the caller (orchestrator or test) and carries no Feature 1 / Feature 2
 * calls (F3-TD-01 §2.2). Every evidence item enters with its own
 * {@link AvailabilityStatus}; unavailable evidence is represented by a null
 * amount plus the status — never by zero. Provenance is a plain array with
 * a separate counter, defensively copied in and out.</p>
 */
public final class AssessmentInput {

    private final BigDecimal totalIncome;
    private final AvailabilityStatus totalIncomeStatus;
    private final BigDecimal netExpenses;
    private final AvailabilityStatus netExpensesStatus;
    private final BigDecimal grossExpenses;
    private final AvailabilityStatus grossExpensesStatus;
    private final BigDecimal refundsReceived;
    private final AvailabilityStatus refundsReceivedStatus;
    private final BigDecimal liquidEmergencySavings;
    private final AvailabilityStatus liquidEmergencySavingsStatus;
    private final BigDecimal averageMonthlyExpenses;
    private final AvailabilityStatus averageMonthlyExpensesStatus;
    private final BigDecimal availableBalance;
    private final AvailabilityStatus availableBalanceStatus;
    private final BigDecimal aggregateEligibleNetExpenses;
    private final AvailabilityStatus aggregateEligibleNetExpensesStatus;
    private final BigDecimal aggregateEligibleMonthlyBudgets;
    private final AvailabilityStatus aggregateEligibleMonthlyBudgetsStatus;
    private final BigDecimal overrunCategoryMonths;
    private final AvailabilityStatus overrunCategoryMonthsStatus;
    private final BigDecimal eligibleBudgetedCategoryMonths;
    private final AvailabilityStatus eligibleBudgetedCategoryMonthsStatus;
    private final BigDecimal actualEmergencySavings;
    private final AvailabilityStatus actualEmergencySavingsStatus;
    private final BigDecimal emergencySavingsTarget;
    private final AvailabilityStatus emergencySavingsTargetStatus;
    private final BigDecimal currentMonthEtir;
    private final AvailabilityStatus currentMonthEtirStatus;
    private final BigDecimal previousMonthEtir;
    private final AvailabilityStatus previousMonthEtirStatus;
    private final MnriResult mnri;
    private final BigDecimal monthlyDebtCommitments;
    private final AvailabilityStatus monthlyDebtCommitmentsStatus;
    private final BigDecimal totalOutstandingDebt;
    private final AvailabilityStatus totalOutstandingDebtStatus;
    private final SourceReference[] sources;
    private final int sourceCount;

    /**
     * Creates an assessment input aggregate.
     *
     * @param builder the prepared builder carrying all evidence items
     * @throws IllegalArgumentException if any individual item violates the
     *         value/status consistency invariant: an AVAILABLE item requires
     *         a non-null, non-negative amount; a non-AVAILABLE item requires
     *         a null amount; MNRI is carried as an {@link MnriResult}
     */
    private AssessmentInput(Builder builder) {
        this.totalIncome = checked(builder.totalIncome, builder.totalIncomeStatus, "totalIncome");
        this.totalIncomeStatus = builder.totalIncomeStatus;
        this.netExpenses = checked(builder.netExpenses, builder.netExpensesStatus, "netExpenses");
        this.netExpensesStatus = builder.netExpensesStatus;
        this.grossExpenses = checked(builder.grossExpenses, builder.grossExpensesStatus,
                "grossExpenses");
        this.grossExpensesStatus = builder.grossExpensesStatus;
        this.refundsReceived = checked(builder.refundsReceived, builder.refundsReceivedStatus,
                "refundsReceived");
        this.refundsReceivedStatus = builder.refundsReceivedStatus;
        this.liquidEmergencySavings = checked(builder.liquidEmergencySavings,
                builder.liquidEmergencySavingsStatus, "liquidEmergencySavings");
        this.liquidEmergencySavingsStatus = builder.liquidEmergencySavingsStatus;
        this.averageMonthlyExpenses = checked(builder.averageMonthlyExpenses,
                builder.averageMonthlyExpensesStatus, "averageMonthlyExpenses");
        this.averageMonthlyExpensesStatus = builder.averageMonthlyExpensesStatus;
        this.availableBalance = checked(builder.availableBalance, builder.availableBalanceStatus,
                "availableBalance");
        this.availableBalanceStatus = builder.availableBalanceStatus;
        this.aggregateEligibleNetExpenses = checked(builder.aggregateEligibleNetExpenses,
                builder.aggregateEligibleNetExpensesStatus, "aggregateEligibleNetExpenses");
        this.aggregateEligibleNetExpensesStatus = builder.aggregateEligibleNetExpensesStatus;
        this.aggregateEligibleMonthlyBudgets = checked(builder.aggregateEligibleMonthlyBudgets,
                builder.aggregateEligibleMonthlyBudgetsStatus, "aggregateEligibleMonthlyBudgets");
        this.aggregateEligibleMonthlyBudgetsStatus = builder.aggregateEligibleMonthlyBudgetsStatus;
        this.overrunCategoryMonths = checked(builder.overrunCategoryMonths,
                builder.overrunCategoryMonthsStatus, "overrunCategoryMonths");
        this.overrunCategoryMonthsStatus = builder.overrunCategoryMonthsStatus;
        this.eligibleBudgetedCategoryMonths = checked(builder.eligibleBudgetedCategoryMonths,
                builder.eligibleBudgetedCategoryMonthsStatus, "eligibleBudgetedCategoryMonths");
        this.eligibleBudgetedCategoryMonthsStatus = builder.eligibleBudgetedCategoryMonthsStatus;
        this.actualEmergencySavings = checked(builder.actualEmergencySavings,
                builder.actualEmergencySavingsStatus, "actualEmergencySavings");
        this.actualEmergencySavingsStatus = builder.actualEmergencySavingsStatus;
        this.emergencySavingsTarget = checked(builder.emergencySavingsTarget,
                builder.emergencySavingsTargetStatus, "emergencySavingsTarget");
        this.emergencySavingsTargetStatus = builder.emergencySavingsTargetStatus;
        this.currentMonthEtir = checked(builder.currentMonthEtir, builder.currentMonthEtirStatus,
                "currentMonthEtir");
        this.currentMonthEtirStatus = builder.currentMonthEtirStatus;
        this.previousMonthEtir = checked(builder.previousMonthEtir,
                builder.previousMonthEtirStatus, "previousMonthEtir");
        this.previousMonthEtirStatus = builder.previousMonthEtirStatus;
        this.mnri = builder.mnri;
        if (this.mnri == null) {
            throw new IllegalArgumentException(
                    "AssessmentInput must carry an MnriResult; when income evidence is"
                            + " unavailable, supply an MnriResult with an explicit non-AVAILABLE"
                            + " eligibility (e.g. MISSING or INSUFFICIENT) so the state is"
                            + " explicit rather than null.");
        }
        this.monthlyDebtCommitments = checked(builder.monthlyDebtCommitments,
                builder.monthlyDebtCommitmentsStatus, "monthlyDebtCommitments");
        this.monthlyDebtCommitmentsStatus = builder.monthlyDebtCommitmentsStatus;
        this.totalOutstandingDebt = checked(builder.totalOutstandingDebt,
                builder.totalOutstandingDebtStatus, "totalOutstandingDebt");
        this.totalOutstandingDebtStatus = builder.totalOutstandingDebtStatus;

        if (builder.sources == null || builder.sources.length == 0) {
            throw new IllegalArgumentException(
                    "AssessmentInput must carry at least one source reference.");
        }
        for (SourceReference source : builder.sources) {
            if (source == null) {
                throw new IllegalArgumentException("Source references must not be null.");
            }
        }
        this.sources = new SourceReference[builder.sources.length];
        System.arraycopy(builder.sources, 0, this.sources, 0, builder.sources.length);
        this.sourceCount = builder.sources.length;
    }

    private static BigDecimal checked(BigDecimal value, AvailabilityStatus status, String field) {
        if (status == null) {
            throw new IllegalArgumentException(field + " requires an availability status.");
        }
        if (status == AvailabilityStatus.AVAILABLE) {
            if (value == null) {
                throw new IllegalArgumentException(field + " is AVAILABLE and requires a value.");
            }
            if (value.signum() < 0) {
                throw new IllegalArgumentException(field + " must not be negative.");
            }
            return value;
        }
        if (value != null) {
            throw new IllegalArgumentException(
                    field + " is " + status + " and must not carry a value.");
        }
        return null;
    }

    /** @return the total income for the period, or null when unavailable */
    public BigDecimal getTotalIncome() {
        return totalIncome;
    }

    /** @return the availability of the total income evidence */
    public AvailabilityStatus getTotalIncomeStatus() {
        return totalIncomeStatus;
    }

    /** @return the net expenses for the period, or null when unavailable */
    public BigDecimal getNetExpenses() {
        return netExpenses;
    }

    /** @return the availability of the net expenses evidence */
    public AvailabilityStatus getNetExpensesStatus() {
        return netExpensesStatus;
    }

    /** @return the gross expenses for the period, or null when unavailable */
    public BigDecimal getGrossExpenses() {
        return grossExpenses;
    }

    /** @return the availability of the gross expenses evidence */
    public AvailabilityStatus getGrossExpensesStatus() {
        return grossExpensesStatus;
    }

    /** @return the refunds received for the period, or null when unavailable */
    public BigDecimal getRefundsReceived() {
        return refundsReceived;
    }

    /** @return the availability of the refunds evidence */
    public AvailabilityStatus getRefundsReceivedStatus() {
        return refundsReceivedStatus;
    }

    /** @return the liquid emergency savings, or null when unavailable */
    public BigDecimal getLiquidEmergencySavings() {
        return liquidEmergencySavings;
    }

    /** @return the availability of the liquid emergency savings evidence */
    public AvailabilityStatus getLiquidEmergencySavingsStatus() {
        return liquidEmergencySavingsStatus;
    }

    /** @return the average monthly expenses, or null when unavailable */
    public BigDecimal getAverageMonthlyExpenses() {
        return averageMonthlyExpenses;
    }

    /** @return the availability of the AME evidence */
    public AvailabilityStatus getAverageMonthlyExpensesStatus() {
        return averageMonthlyExpensesStatus;
    }

    /** @return the available balance, or null when unavailable */
    public BigDecimal getAvailableBalance() {
        return availableBalance;
    }

    /** @return the availability of the available balance evidence */
    public AvailabilityStatus getAvailableBalanceStatus() {
        return availableBalanceStatus;
    }

    /** @return the aggregate eligible net expenses, or null when unavailable */
    public BigDecimal getAggregateEligibleNetExpenses() {
        return aggregateEligibleNetExpenses;
    }

    /** @return the availability of the aggregate net expenses evidence */
    public AvailabilityStatus getAggregateEligibleNetExpensesStatus() {
        return aggregateEligibleNetExpensesStatus;
    }

    /** @return the aggregate eligible monthly budgets, or null when unavailable */
    public BigDecimal getAggregateEligibleMonthlyBudgets() {
        return aggregateEligibleMonthlyBudgets;
    }

    /** @return the availability of the aggregate budgets evidence */
    public AvailabilityStatus getAggregateEligibleMonthlyBudgetsStatus() {
        return aggregateEligibleMonthlyBudgetsStatus;
    }

    /** @return the overrun category-months, or null when unavailable */
    public BigDecimal getOverrunCategoryMonths() {
        return overrunCategoryMonths;
    }

    /** @return the availability of the overrun category-months evidence */
    public AvailabilityStatus getOverrunCategoryMonthsStatus() {
        return overrunCategoryMonthsStatus;
    }

    /** @return the eligible budgeted category-months, or null when unavailable */
    public BigDecimal getEligibleBudgetedCategoryMonths() {
        return eligibleBudgetedCategoryMonths;
    }

    /** @return the availability of the eligible category-months evidence */
    public AvailabilityStatus getEligibleBudgetedCategoryMonthsStatus() {
        return eligibleBudgetedCategoryMonthsStatus;
    }

    /** @return the actual emergency savings, or null when unavailable */
    public BigDecimal getActualEmergencySavings() {
        return actualEmergencySavings;
    }

    /** @return the availability of the actual emergency savings evidence */
    public AvailabilityStatus getActualEmergencySavingsStatus() {
        return actualEmergencySavingsStatus;
    }

    /** @return the emergency savings target, or null when unavailable */
    public BigDecimal getEmergencySavingsTarget() {
        return emergencySavingsTarget;
    }

    /** @return the availability of the emergency savings target evidence */
    public AvailabilityStatus getEmergencySavingsTargetStatus() {
        return emergencySavingsTargetStatus;
    }

    /** @return the current complete-month ETIR, or null when unavailable */
    public BigDecimal getCurrentMonthEtir() {
        return currentMonthEtir;
    }

    /** @return the availability of the current-month ETIR evidence */
    public AvailabilityStatus getCurrentMonthEtirStatus() {
        return currentMonthEtirStatus;
    }

    /** @return the previous complete-month ETIR, or null when unavailable */
    public BigDecimal getPreviousMonthEtir() {
        return previousMonthEtir;
    }

    /** @return the availability of the previous-month ETIR evidence */
    public AvailabilityStatus getPreviousMonthEtirStatus() {
        return previousMonthEtirStatus;
    }

    /** @return the MNRI component result; never null — unavailable income
     *         evidence is represented by a non-AVAILABLE MnriResult */
    public MnriResult getMnri() {
        return mnri;
    }

    /** @return the monthly debt commitments, or null when unavailable */
    public BigDecimal getMonthlyDebtCommitments() {
        return monthlyDebtCommitments;
    }

    /** @return the availability of the monthly debt commitments evidence */
    public AvailabilityStatus getMonthlyDebtCommitmentsStatus() {
        return monthlyDebtCommitmentsStatus;
    }

    /** @return the total outstanding debt, or null when unavailable */
    public BigDecimal getTotalOutstandingDebt() {
        return totalOutstandingDebt;
    }

    /** @return the availability of the total outstanding debt evidence */
    public AvailabilityStatus getTotalOutstandingDebtStatus() {
        return totalOutstandingDebtStatus;
    }

    /**
     * @return a defensive copy of the provenance references; length equals
     *         the number of retained sources
     */
    public SourceReference[] getSources() {
        SourceReference[] copy = new SourceReference[sourceCount];
        System.arraycopy(sources, 0, copy, 0, sourceCount);
        return copy;
    }

    /** @return the number of retained provenance references */
    public int getSourceCount() {
        return sourceCount;
    }

    /**
     * Builder for the immutable {@code AssessmentInput}.
     *
     * <p>Every evidence item is supplied as a value paired with its
     * availability status. The default status for an unset item is
     * {@code MISSING} with a null value, satisfying the consistency check.</p>
     */
    public static final class Builder {

        private BigDecimal totalIncome;
        private AvailabilityStatus totalIncomeStatus = AvailabilityStatus.MISSING;
        private BigDecimal netExpenses;
        private AvailabilityStatus netExpensesStatus = AvailabilityStatus.MISSING;
        private BigDecimal grossExpenses;
        private AvailabilityStatus grossExpensesStatus = AvailabilityStatus.MISSING;
        private BigDecimal refundsReceived;
        private AvailabilityStatus refundsReceivedStatus = AvailabilityStatus.MISSING;
        private BigDecimal liquidEmergencySavings;
        private AvailabilityStatus liquidEmergencySavingsStatus = AvailabilityStatus.MISSING;
        private BigDecimal averageMonthlyExpenses;
        private AvailabilityStatus averageMonthlyExpensesStatus = AvailabilityStatus.MISSING;
        private BigDecimal availableBalance;
        private AvailabilityStatus availableBalanceStatus = AvailabilityStatus.MISSING;
        private BigDecimal aggregateEligibleNetExpenses;
        private AvailabilityStatus aggregateEligibleNetExpensesStatus =
                AvailabilityStatus.MISSING;
        private BigDecimal aggregateEligibleMonthlyBudgets;
        private AvailabilityStatus aggregateEligibleMonthlyBudgetsStatus =
                AvailabilityStatus.MISSING;
        private BigDecimal overrunCategoryMonths;
        private AvailabilityStatus overrunCategoryMonthsStatus = AvailabilityStatus.MISSING;
        private BigDecimal eligibleBudgetedCategoryMonths;
        private AvailabilityStatus eligibleBudgetedCategoryMonthsStatus =
                AvailabilityStatus.MISSING;
        private BigDecimal actualEmergencySavings;
        private AvailabilityStatus actualEmergencySavingsStatus = AvailabilityStatus.MISSING;
        private BigDecimal emergencySavingsTarget;
        private AvailabilityStatus emergencySavingsTargetStatus = AvailabilityStatus.MISSING;
        private BigDecimal currentMonthEtir;
        private AvailabilityStatus currentMonthEtirStatus = AvailabilityStatus.MISSING;
        private BigDecimal previousMonthEtir;
        private AvailabilityStatus previousMonthEtirStatus = AvailabilityStatus.MISSING;
        private MnriResult mnri;
        private BigDecimal monthlyDebtCommitments;
        private AvailabilityStatus monthlyDebtCommitmentsStatus = AvailabilityStatus.MISSING;
        private BigDecimal totalOutstandingDebt;
        private AvailabilityStatus totalOutstandingDebtStatus = AvailabilityStatus.MISSING;
        private SourceReference[] sources;

        /** Sets the total income evidence. */
        public Builder totalIncome(BigDecimal value, AvailabilityStatus status) {
            this.totalIncome = value;
            this.totalIncomeStatus = status;
            return this;
        }

        /** Sets the net expenses evidence. */
        public Builder netExpenses(BigDecimal value, AvailabilityStatus status) {
            this.netExpenses = value;
            this.netExpensesStatus = status;
            return this;
        }

        /** Sets the gross expenses evidence. */
        public Builder grossExpenses(BigDecimal value, AvailabilityStatus status) {
            this.grossExpenses = value;
            this.grossExpensesStatus = status;
            return this;
        }

        /** Sets the refunds received evidence. */
        public Builder refundsReceived(BigDecimal value, AvailabilityStatus status) {
            this.refundsReceived = value;
            this.refundsReceivedStatus = status;
            return this;
        }

        /** Sets the liquid emergency savings evidence. */
        public Builder liquidEmergencySavings(BigDecimal value, AvailabilityStatus status) {
            this.liquidEmergencySavings = value;
            this.liquidEmergencySavingsStatus = status;
            return this;
        }

        /** Sets the average monthly expenses evidence. */
        public Builder averageMonthlyExpenses(BigDecimal value, AvailabilityStatus status) {
            this.averageMonthlyExpenses = value;
            this.averageMonthlyExpensesStatus = status;
            return this;
        }

        /** Sets the available balance evidence. */
        public Builder availableBalance(BigDecimal value, AvailabilityStatus status) {
            this.availableBalance = value;
            this.availableBalanceStatus = status;
            return this;
        }

        /** Sets the aggregate eligible net expenses evidence (BUR input). */
        public Builder aggregateEligibleNetExpenses(BigDecimal value, AvailabilityStatus status) {
            this.aggregateEligibleNetExpenses = value;
            this.aggregateEligibleNetExpensesStatus = status;
            return this;
        }

        /** Sets the aggregate eligible monthly budgets evidence (BUR input). */
        public Builder aggregateEligibleMonthlyBudgets(BigDecimal value, AvailabilityStatus status) {
            this.aggregateEligibleMonthlyBudgets = value;
            this.aggregateEligibleMonthlyBudgetsStatus = status;
            return this;
        }

        /** Sets the overrun category-months evidence (BOF input). */
        public Builder overrunCategoryMonths(BigDecimal value, AvailabilityStatus status) {
            this.overrunCategoryMonths = value;
            this.overrunCategoryMonthsStatus = status;
            return this;
        }

        /** Sets the eligible budgeted category-months evidence (BOF input). */
        public Builder eligibleBudgetedCategoryMonths(BigDecimal value, AvailabilityStatus status) {
            this.eligibleBudgetedCategoryMonths = value;
            this.eligibleBudgetedCategoryMonthsStatus = status;
            return this;
        }

        /** Sets the actual emergency savings evidence (ESA input). */
        public Builder actualEmergencySavings(BigDecimal value, AvailabilityStatus status) {
            this.actualEmergencySavings = value;
            this.actualEmergencySavingsStatus = status;
            return this;
        }

        /** Sets the emergency savings target evidence (ESA input). */
        public Builder emergencySavingsTarget(BigDecimal value, AvailabilityStatus status) {
            this.emergencySavingsTarget = value;
            this.emergencySavingsTargetStatus = status;
            return this;
        }

        /** Sets the current complete-month ETIR evidence (Spending Trend input). */
        public Builder currentMonthEtir(BigDecimal value, AvailabilityStatus status) {
            this.currentMonthEtir = value;
            this.currentMonthEtirStatus = status;
            return this;
        }

        /** Sets the previous complete-month ETIR evidence (Spending Trend input). */
        public Builder previousMonthEtir(BigDecimal value, AvailabilityStatus status) {
            this.previousMonthEtir = value;
            this.previousMonthEtirStatus = status;
            return this;
        }

        /** Sets the MNRI component result; required — use a non-AVAILABLE MnriResult when income evidence is unavailable. */
        public Builder mnri(MnriResult mnri) {
            this.mnri = mnri;
            return this;
        }

        /** Sets the monthly debt commitments evidence (DCRI input). */
        public Builder monthlyDebtCommitments(BigDecimal value, AvailabilityStatus status) {
            this.monthlyDebtCommitments = value;
            this.monthlyDebtCommitmentsStatus = status;
            return this;
        }

        /** Sets the total outstanding debt evidence (ODTI input). */
        public Builder totalOutstandingDebt(BigDecimal value, AvailabilityStatus status) {
            this.totalOutstandingDebt = value;
            this.totalOutstandingDebtStatus = status;
            return this;
        }

        /** Sets the provenance references; at least one is required. */
        public Builder sources(SourceReference[] sources) {
            this.sources = sources;
            return this;
        }

        /**
         * Builds the immutable input aggregate.
         *
         * @return a validated {@code AssessmentInput}
         * @throws IllegalArgumentException on any invariant violation
         */
        public AssessmentInput build() {
            return new AssessmentInput(this);
        }
    }
}
