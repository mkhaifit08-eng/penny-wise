package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import java.math.BigDecimal;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;

/**
 * Builds the four FHS domain results (spec §3.1/§3.5/§3.6) and the four
 * context-only Financial Stability evidence records from the computed
 * indicator metrics.
 *
 * <p>Domain composition per spec §3.1: SPENDING {ETIR calibrated,
 * SPENDING_TREND context}; BUDGET {BUR, BOF calibrated}; SAVINGS {ESC
 * calibrated, ESA context}; DEBT {DCRI, PAS, ODTI calibrated — via
 * {@link DebtDomainAggregationPolicy}}. Context indicators never contribute
 * to FHS (§5.1 of the work order; spec §3.7).</p>
 */
public final class DomainAssessmentAggregator {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private DomainAssessmentAggregator() {
    }

    /**
     * Builds the SPENDING domain: ETIR calibrated + Spending Trend context.
     * Domain status per §3.5: ASSESSED when ETIR is scored; INSUFFICIENT_DATA
     * when ETIR is excluded (the only applicable calibrated indicator).
     */
    public static AssessmentDomainResult spending(IndicatorResult etir,
            ContextualEvidence spendingTrend) {
        IndicatorResult[] indicators = {etir, IndicatorResult.ofContext(spendingTrend)};
        if (etir.getScore() != null) {
            return new AssessmentDomainResult(DomainCode.SPENDING, indicators,
                    etir.getScore(), DomainStatus.ASSESSED,
                    "Spending Management ASSESSED: ETIR scored; Spending Trend"
                            + " is context only (spec §3.1).",
                    new String[0]);
        }
        return new AssessmentDomainResult(DomainCode.SPENDING, indicators, null,
                DomainStatus.INSUFFICIENT_DATA,
                "Spending Management INSUFFICIENT_DATA: ETIR evidence"
                        + " insufficient; Spending Trend is context only.",
                new String[] {etir.getExclusionReason()});
    }

    /**
     * Builds the BUDGET domain: BUR + BOF calibrated (spec §3.1). Status per
     * §3.5: ASSESSED when both scored; INSUFFICIENT_DATA when either is
     * excluded (a single applicable excluded indicator blocks assessment);
     * PROVISIONAL cannot arise here because BUR and BOF share the same
     * evidence basis decision per the work order (both-or-neither would be
     * a fabrication — each is assessed independently, so a mixed outcome is
     * PROVISIONAL with the scored indicator's mean).
     */
    public static AssessmentDomainResult budget(IndicatorResult bur, IndicatorResult bof) {
        IndicatorResult[] indicators = {bur, bof};
        boolean burScored = bur.getScore() != null;
        boolean bofScored = bof.getScore() != null;
        if (burScored && bofScored) {
            BigDecimal mean = bur.getScore().add(bof.getScore())
                    .divide(BigDecimal.valueOf(2),
                            FinancialAssessmentEngine.DIVISION_CONTEXT);
            return new AssessmentDomainResult(DomainCode.BUDGET, indicators, mean,
                    DomainStatus.ASSESSED,
                    "Budget Performance ASSESSED: BUR and BOF both scored;"
                            + " equal-weight mean (spec §3.6).",
                    new String[0]);
        }
        if (burScored || bofScored) {
            IndicatorResult scored = burScored ? bur : bof;
            String[] reasons = burScored
                    ? new String[] {bof.getExclusionReason()}
                    : new String[] {bur.getExclusionReason()};
            return new AssessmentDomainResult(DomainCode.BUDGET, indicators,
                    scored.getScore(), DomainStatus.PROVISIONAL,
                    "Budget Performance PROVISIONAL: one of two calibrated"
                            + " indicators scored (spec §3.5).",
                    reasons);
        }
        return new AssessmentDomainResult(DomainCode.BUDGET, indicators, null,
                DomainStatus.INSUFFICIENT_DATA,
                "Budget Performance INSUFFICIENT_DATA: neither BUR nor BOF"
                        + " scored.",
                new String[] {bur.getExclusionReason(), bof.getExclusionReason()});
    }

    /**
     * Builds the SAVINGS domain: ESC calibrated + ESA context (spec §3.1).
     * Same status logic as SPENDING: ESC is the only applicable calibrated
     * indicator.
     */
    public static AssessmentDomainResult savings(IndicatorResult esc,
            ContextualEvidence esa) {
        IndicatorResult[] indicators = {esc, IndicatorResult.ofContext(esa)};
        if (esc.getScore() != null) {
            return new AssessmentDomainResult(DomainCode.SAVINGS, indicators,
                    esc.getScore(), DomainStatus.ASSESSED,
                    "Savings Health ASSESSED: ESC scored; Emergency Savings"
                            + " Achievement is goal-progress context only"
                            + " (spec §3.1).",
                    new String[0]);
        }
        return new AssessmentDomainResult(DomainCode.SAVINGS, indicators, null,
                DomainStatus.INSUFFICIENT_DATA,
                "Savings Health INSUFFICIENT_DATA: ESC evidence insufficient;"
                        + " ESA is goal-progress context only.",
                new String[] {esc.getExclusionReason()});
    }

    /**
     * Builds the DEBT domain from the {@link DebtDomainAggregationPolicy}
     * outcome (spec §3.4) with the three calibrated indicators.
     */
    public static AssessmentDomainResult debt(IndicatorResult dcri, IndicatorResult pas,
            IndicatorResult odti, boolean noApplicableActiveDebt) {
        IndicatorResult[] indicators = {dcri, pas, odti};
        DebtDomainAggregationPolicy.Outcome outcome =
                DebtDomainAggregationPolicy.aggregate(
                        noApplicableActiveDebt, dcri, pas, odti);
        return new AssessmentDomainResult(DomainCode.DEBT, indicators,
                outcome.getDomainScore(), outcome.getStatus(),
                outcome.getCoverageDisplay(), outcome.getExclusionReasons());
    }

    /**
     * Builds the four Financial Stability context records (Spending Trend,
     * ESA, NCF, ABC). Context indicators never contribute to FHS (spec
     * §3.7); the {@link FinancialAssessmentResult} carrier rejects
     * calibrated indicators in its contextual array.
     *
     * <p>Slots that are not AVAILABLE yield records without values — their
     * descriptions carry the availability explanation. Net Cash Flow may
     * legitimately be negative (the carrier permits it).</p>
     */
    public static ContextualEvidence[] financialStabilityContext(AssessmentInput input) {
        ContextualEvidence[] records = new ContextualEvidence[4];
        records[0] = spendingTrend(input);
        records[1] = emergencySavingsAchievement(input);
        records[2] = netCashFlow(input);
        records[3] = availableBalanceCoverage(input);
        return records;
    }

    /** Builds the Spending Trend context record for the contextual array. */
    public static ContextualEvidence spendingTrend(AssessmentInput input) {
        if (input.getCurrentMonthEtirStatus() == AvailabilityStatus.AVAILABLE
                && input.getPreviousMonthEtirStatus() == AvailabilityStatus.AVAILABLE) {
            BigDecimal current = input.getCurrentMonthEtir();
            BigDecimal previous = input.getPreviousMonthEtir();
            int direction = current.compareTo(previous);
            String description = direction == 0
                    ? "Spending Trend: current complete-month ETIR unchanged from"
                            + " the previous month (context only, spec §3.2)."
                    : direction < 0
                            ? "Spending Trend: current complete-month ETIR improved"
                                    + " versus the previous month (context only,"
                                    + " spec §3.2)."
                            : "Spending Trend: current complete-month ETIR worsened"
                                    + " versus the previous month (context only,"
                                    + " spec §3.2).";
            return new ContextualEvidence(IndicatorCode.SPENDING_TREND, current,
                    description, AvailabilityStatus.AVAILABLE, null);
        }
        return new ContextualEvidence(IndicatorCode.SPENDING_TREND, null,
                "Spending Trend is not AVAILABLE: current and previous"
                        + " complete-month ETIR evidence is required.",
                AvailabilityStatus.MISSING, null);
    }

    /** Builds the Emergency Savings Achievement context record. */
    public static ContextualEvidence emergencySavingsAchievement(AssessmentInput input) {
        if (input.getActualEmergencySavingsStatus() == AvailabilityStatus.AVAILABLE
                && input.getEmergencySavingsTargetStatus() == AvailabilityStatus.AVAILABLE) {
            BigDecimal target = input.getEmergencySavingsTarget();
            if (target.signum() == 0) {
                return new ContextualEvidence(IndicatorCode.ESA, null,
                        "Emergency Savings Achievement is INSUFFICIENT_DATA: the"
                                + " emergency savings target is zero.",
                        AvailabilityStatus.INSUFFICIENT, null);
            }
            BigDecimal percent = input.getActualEmergencySavings()
                    .divide(target, FinancialAssessmentEngine.DIVISION_CONTEXT)
                    .multiply(HUNDRED);
            return new ContextualEvidence(IndicatorCode.ESA, percent,
                    "Emergency Savings Achievement: actual / target × 100%"
                            + " (goal-progress context only; excluded from FHS to"
                            + " avoid double counting ESC, spec §3.2).",
                    AvailabilityStatus.AVAILABLE, null);
        }
        return new ContextualEvidence(IndicatorCode.ESA, null,
                "Emergency Savings Achievement is not AVAILABLE: actual savings"
                        + " and target evidence are required (goal-progress context"
                        + " only).",
                AvailabilityStatus.MISSING, null);
    }

    private static ContextualEvidence netCashFlow(AssessmentInput input) {
        if (input.getTotalIncomeStatus() == AvailabilityStatus.AVAILABLE
                && input.getGrossExpensesStatus() == AvailabilityStatus.AVAILABLE
                && input.getRefundsReceivedStatus() == AvailabilityStatus.AVAILABLE) {
            BigDecimal ncf = input.getTotalIncome()
                    .add(input.getRefundsReceived())
                    .subtract(input.getGrossExpenses());
            String description = "Net Cash Flow: Total Income + Refunds − Gross"
                    + " Expenses (context only; not scored into FHS, spec §3.2).";
            return new ContextualEvidence(IndicatorCode.NCF, ncf, description,
                    AvailabilityStatus.AVAILABLE, null);
        }
        return new ContextualEvidence(IndicatorCode.NCF, null,
                "Net Cash Flow is not AVAILABLE: income, refunds and gross expense"
                        + " evidence are required (context only).",
                AvailabilityStatus.MISSING, null);
    }

    private static ContextualEvidence availableBalanceCoverage(AssessmentInput input) {
        if (input.getAvailableBalanceStatus() == AvailabilityStatus.AVAILABLE
                && input.getAverageMonthlyExpensesStatus() == AvailabilityStatus.AVAILABLE) {
            BigDecimal ame = input.getAverageMonthlyExpenses();
            if (ame.signum() == 0) {
                return new ContextualEvidence(IndicatorCode.ABC, null,
                        "Available Balance Coverage is INSUFFICIENT_DATA: Average"
                                + " Monthly Expenses is zero (context only).",
                        AvailabilityStatus.INSUFFICIENT, null);
            }
            BigDecimal months = input.getAvailableBalance().divide(ame,
                    FinancialAssessmentEngine.DIVISION_CONTEXT);
            return new ContextualEvidence(IndicatorCode.ABC, months,
                    "Available Balance Coverage: Available Balance / AME in months"
                            + " (context only; no calibrated FHS score, spec §3.2).",
                    AvailabilityStatus.AVAILABLE, null);
        }
        return new ContextualEvidence(IndicatorCode.ABC, null,
                "Available Balance Coverage is not AVAILABLE: balance and AME"
                        + " evidence are required (context only).",
                AvailabilityStatus.MISSING, null);
    }
}
