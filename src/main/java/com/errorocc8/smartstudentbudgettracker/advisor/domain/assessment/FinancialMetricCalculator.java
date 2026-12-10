package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import java.math.BigDecimal;

import com.errorocc8.smartstudentbudgettracker.advisor.application.SupplementalEvidence;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;

/**
 * Computes the raw {@link MetricResult}s for the seven calibrated indicators
 * (spec §3.2) from the assembled {@code AssessmentInput} and
 * {@code SupplementalEvidence}.
 *
 * <p>Evidence-status discipline (spec §3.5, BR-06): a metric result is
 * {@code AVAILABLE} with a raw value only when every required input slot is
 * AVAILABLE; any non-AVAILABLE required input yields a non-AVAILABLE result
 * — missing evidence is never converted to zero.</p>
 *
 * <p><strong>Public API (pre-CR-01 signatures preserved, CR-02-B):</strong>
 * the public calculation methods return plain {@link MetricResult} values
 * exactly as before CR-01. The specific exclusion reason travels through the
 * package-private {@link MetricWithReason} internal carrier, which is visible
 * only within {@code advisor.domain.assessment} (the engine and the policy
 * consume it there); it is not public API.</p>
 *
 * <p><strong>Precision (CR-02-A, TR-15 Option A):</strong> exact arithmetic
 * wherever the operation is exact (add, subtract, multiply of finite values);
 * {@link FinancialAssessmentEngine#DIVISION_CONTEXT} (DECIMAL128) only for
 * the non-terminating divisions, so intermediate precision is retained
 * without premature rounding. See the CR-02 report for the division analysis
 * and the outstanding owner decision on the division context.</p>
 */
public final class FinancialMetricCalculator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final BigDecimal TWELVE = BigDecimal.valueOf(12);

    FinancialMetricCalculator() {
    }

    /**
     * ETIR = Net Expenses / Total Income × 100% (spec §3.2 A). Total Income
     * zero or non-AVAILABLE yields INSUFFICIENT_DATA — never a division by
     * zero. Public API returns the plain {@link MetricResult}.
     */
    public static MetricResult etir(AssessmentInput input) {
        return etirInternal(input).getMetric();
    }

    /** Internal: ETIR metric with its specific exclusion reason. */
    static MetricWithReason etirInternal(AssessmentInput input) {
        if (input.getTotalIncomeStatus() != AvailabilityStatus.AVAILABLE
                || input.getNetExpensesStatus() != AvailabilityStatus.AVAILABLE) {
            return unavailable(IndicatorCode.ETIR, "ETIR requires AVAILABLE Total"
                    + " Income and Net Expenses evidence.");
        }
        BigDecimal income = input.getTotalIncome();
        if (income.signum() == 0) {
            return unavailable(IndicatorCode.ETIR,
                    "Total Income is zero; ETIR is INSUFFICIENT_DATA (spec §3.2 A).");
        }
        BigDecimal etir = input.getNetExpenses()
                .divide(income, FinancialAssessmentEngine.DIVISION_CONTEXT)
                .multiply(HUNDRED);
        return available(IndicatorCode.ETIR, etir);
    }

    /**
     * BUR — consumed verbatim from {@link SupplementalEvidence} (decision
     * D-5: Feature 3 must not recompute F2's eligibility contract). Public
     * API returns the plain {@link MetricResult}.
     */
    public static MetricResult bur(SupplementalEvidence supplemental) {
        return burInternal(supplemental).getMetric();
    }

    /** Internal: BUR metric with its specific exclusion reason. */
    static MetricWithReason burInternal(SupplementalEvidence supplemental) {
        if (!supplemental.burAvailableToScoring() || supplemental.burRatio() == null) {
            return unavailable(IndicatorCode.BUR,
                    supplemental.burNote() != null
                            ? "BUR not available to scoring: " + supplemental.burNote()
                            : "BUR is not available to scoring (F2 eligibility).");
        }
        return available(IndicatorCode.BUR, supplemental.burRatio());
    }

    /**
     * BOF = Overrun Category-Months / Eligible Budgeted Category-Months ×
     * 100% (spec §3.2 C) with the minimum three eligible category-month
     * observations rule. Public API returns the plain {@link MetricResult}.
     */
    public static MetricResult bof(AssessmentInput input) {
        return bofInternal(input).getMetric();
    }

    /** Internal: BOF metric with its specific exclusion reason. */
    static MetricWithReason bofInternal(AssessmentInput input) {
        if (input.getOverrunCategoryMonthsStatus() != AvailabilityStatus.AVAILABLE
                || input.getEligibleBudgetedCategoryMonthsStatus()
                        != AvailabilityStatus.AVAILABLE) {
            return unavailable(IndicatorCode.BOF,
                    "BOF requires AVAILABLE overrun and eligible budgeted"
                            + " category-month evidence.");
        }
        BigDecimal eligibleMonths = input.getEligibleBudgetedCategoryMonths();
        if (eligibleMonths.signum() < 3) {
            return unavailable(IndicatorCode.BOF,
                    "Minimum three eligible complete category-month observations"
                            + " required for BOF (spec §3.2 C); have "
                            + eligibleMonths.toPlainString() + ".");
        }
        BigDecimal bof = input.getOverrunCategoryMonths()
                .divide(eligibleMonths, FinancialAssessmentEngine.DIVISION_CONTEXT)
                .multiply(HUNDRED);
        return available(IndicatorCode.BOF, bof);
    }

    /**
     * ESC = Liquid Emergency Savings / AME, in months (spec §3.2 D). AME
     * must be AVAILABLE and positive; a zero AME gives INSUFFICIENT_DATA.
     * Public API returns the plain {@link MetricResult}.
     */
    public static MetricResult esc(AssessmentInput input) {
        return escInternal(input).getMetric();
    }

    /** Internal: ESC metric with its specific exclusion reason. */
    static MetricWithReason escInternal(AssessmentInput input) {
        if (input.getLiquidEmergencySavingsStatus() != AvailabilityStatus.AVAILABLE
                || input.getAverageMonthlyExpensesStatus() != AvailabilityStatus.AVAILABLE) {
            return unavailable(IndicatorCode.ESC,
                    "ESC requires AVAILABLE Liquid Emergency Savings and Average"
                            + " Monthly Expenses evidence.");
        }
        BigDecimal ame = input.getAverageMonthlyExpenses();
        if (ame.signum() == 0) {
            return unavailable(IndicatorCode.ESC,
                    "Average Monthly Expenses is zero; ESC coverage in months is"
                            + " INSUFFICIENT_DATA.");
        }
        BigDecimal esc = input.getLiquidEmergencySavings()
                .divide(ame, FinancialAssessmentEngine.DIVISION_CONTEXT);
        return available(IndicatorCode.ESC, esc);
    }

    /**
     * DCRI = Monthly Debt Commitments / MNRI × 100% (spec §3.2 F). MNRI must
     * be AVAILABLE and strictly positive — an absent **or zero** MNRI makes
     * DCRI INSUFFICIENT_DATA (F3-TD-01 §2.2; a valid zero commitment with
     * positive MNRI gives DCRI = 0%, not missing data). Public API returns
     * the plain {@link MetricResult}.
     */
    public static MetricResult dcri(AssessmentInput input) {
        return dcriInternal(input).getMetric();
    }

    /** Internal: DCRI metric with its specific exclusion reason. */
    static MetricWithReason dcriInternal(AssessmentInput input) {
        if (input.getMonthlyDebtCommitmentsStatus() != AvailabilityStatus.AVAILABLE) {
            return unavailable(IndicatorCode.DCRI,
                    "DCRI is INSUFFICIENT_DATA: monthly debt commitments cannot be"
                            + " fully verified (D-1 vocabulary unresolved; spec §3.3).");
        }
        return dcriFromPositiveCommitmentsInternal(input.getMonthlyDebtCommitments(),
                input.getMnri());
    }

    /**
     * ODTI = Total Outstanding Debt / (12 × MNRI) × 100% (spec §3.2 H) —
     * mandatory for Debt Management. Same MNRI discipline as DCRI; no partial
     * outstanding-debt calculation is permitted. Public API returns the plain
     * {@link MetricResult}.
     */
    public static MetricResult odti(AssessmentInput input) {
        return odtiInternal(input).getMetric();
    }

    /** Internal: ODTI metric with its specific exclusion reason. */
    static MetricWithReason odtiInternal(AssessmentInput input) {
        if (input.getTotalOutstandingDebtStatus() != AvailabilityStatus.AVAILABLE) {
            return unavailable(IndicatorCode.ODTI,
                    "ODTI is INSUFFICIENT_DATA: required outstanding-debt evidence"
                            + " cannot be fully verified (spec §3.3; no partial"
                            + " calculation).");
        }
        return odtiFromVerifiedDebtInternal(input.getTotalOutstandingDebt(),
                input.getMnri());
    }

    /**
     * PAS is INSUFFICIENT_DATA in the current evidence contract: Feature 1
     * exposes no obligation-level due-date/payment-evidence structure through
     * the approved read boundary, so no obligation severity mean can be
     * produced truthfully (v0.3 evidence limitation — disclosed with this
     * specific reason, never fabricated as zero arrears). Public API returns
     * the plain {@link MetricResult}.
     */
    public static MetricResult pas() {
        return pasInternal().getMetric();
    }

    /** Internal: PAS metric with its specific exclusion reason. */
    static MetricWithReason pasInternal() {
        return unavailable(IndicatorCode.PAS,
                "PAS is INSUFFICIENT_DATA: the F1 evidence contract exposes no"
                        + " obligation-level due-date/payment-evidence structure for"
                        + " current overdue obligations (never treated as zero"
                        + " arrears).");
    }

    // ===== package-private internal arithmetic (engine + policy consumers) =====

    /** Internal: DCRI arithmetic with its specific exclusion reason. */
    static MetricWithReason dcriFromPositiveCommitmentsInternal(
            BigDecimal monthlyCommitments, MnriResult mnri) {
        if (mnri.getEligibility() != AvailabilityStatus.AVAILABLE
                || mnri.getMonthlyAmount().signum() == 0) {
            return unavailable(IndicatorCode.DCRI,
                    "DCRI is INSUFFICIENT_DATA: MNRI is absent or zero (spec §3.3 —"
                            + " never a zero-ratio result).");
        }
        BigDecimal dcri = monthlyCommitments
                .divide(mnri.getMonthlyAmount(),
                        FinancialAssessmentEngine.DIVISION_CONTEXT)
                .multiply(HUNDRED);
        return available(IndicatorCode.DCRI, dcri);
    }

    /** Internal: ODTI arithmetic with its specific exclusion reason. */
    static MetricWithReason odtiFromVerifiedDebtInternal(
            BigDecimal totalOutstandingDebt, MnriResult mnri) {
        if (mnri.getEligibility() != AvailabilityStatus.AVAILABLE
                || mnri.getMonthlyAmount().signum() == 0) {
            return unavailable(IndicatorCode.ODTI,
                    "ODTI is INSUFFICIENT_DATA: MNRI is absent or zero (spec §3.3 —"
                            + " never a zero-ratio result).");
        }
        BigDecimal annualised = mnri.getMonthlyAmount().multiply(TWELVE);
        BigDecimal odti = totalOutstandingDebt
                .divide(annualised, FinancialAssessmentEngine.DIVISION_CONTEXT)
                .multiply(HUNDRED);
        return available(IndicatorCode.ODTI, odti);
    }

    // ===== internal carrier =====

    /**
     * Package-private carrier pairing a computed metric with its specific
     * exclusion reason (CR-01/G02-R3 behaviour, CR-02-B encapsulation).
     * Visible only within {@code advisor.domain.assessment}.
     */
    static final class MetricWithReason {
        private final MetricResult metric;
        private final String exclusionReason;

        MetricWithReason(MetricResult metric, String exclusionReason) {
            this.metric = metric;
            this.exclusionReason = exclusionReason;
        }

        MetricResult getMetric() {
            return metric;
        }

        String getExclusionReason() {
            return exclusionReason;
        }
    }

    private static MetricWithReason available(IndicatorCode indicator, BigDecimal value) {
        return new MetricWithReason(
                new MetricResult(indicator, value, AvailabilityStatus.AVAILABLE, null),
                null);
    }

    /** Non-AVAILABLE result carrying its specific exclusion reason (G02-R3). */
    private static MetricWithReason unavailable(IndicatorCode indicator, String reason) {
        return new MetricWithReason(
                new MetricResult(indicator, null, AvailabilityStatus.INSUFFICIENT, null),
                reason);
    }
}
