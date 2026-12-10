package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import java.math.BigDecimal;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;

/**
 * Implements the Debt Management domain aggregation rules exactly per spec
 * §3.4: ODTI is mandatory; DCRI/PAS cannot substitute for it; at least two
 * of the three indicators must be eligible; NOT_APPLICABLE when no
 * applicable active debt exists; all three eligible → ASSESSED; ODTI plus
 * exactly one other → PROVISIONAL; ODTI alone → INSUFFICIENT_DATA with no
 * domain score; the domain score is the arithmetic mean of eligible
 * indicator scores with equal weight.
 */
public final class DebtDomainAggregationPolicy {

    private DebtDomainAggregationPolicy() {
    }

    /**
     * Aggregates the three Debt Management indicator results into the domain
     * outcome (spec §3.4).
     *
     * @param noApplicableActiveDebt whether the evidence establishes that no
     *        applicable active debt exists (spec §3.4 rule 1: NOT_APPLICABLE
     *        rather than a zero-score domain)
     * @param dcri the DCRI indicator result (spec §3.2 F)
     * @param pas the PAS indicator result (spec §3.2 G)
     * @param odti the ODTI indicator result (spec §3.2 H — mandatory)
     * @return the aggregation outcome: domain status, equal-weight mean of
     *         eligible indicator scores (null when no score is produced),
     *         coverage display and exclusion reasons
     * @throws IllegalArgumentException when ODTI is scored while DCRI or PAS
     *         is excluded in a way that contradicts the carrier invariants
     */
    public static Outcome aggregate(boolean noApplicableActiveDebt,
            IndicatorResult dcri, IndicatorResult pas, IndicatorResult odti) {
        IndicatorResult[] indicators = {dcri, pas, odti};
        validateNotNull(indicators);

        // Rule 1: no applicable active debt → NOT_APPLICABLE.
        if (noApplicableActiveDebt) {
            return new Outcome(DomainStatus.NOT_APPLICABLE, null,
                    "Debt Management NOT_APPLICABLE: no applicable active debt"
                            + " (spec §3.4 rule 1).",
                    collectExclusions(indicators));
        }

        // ODTI mandatory gate (rules 2–3 of the work order / spec §3.4).
        boolean odtiEligible = eligible(odti);
        if (!odtiEligible) {
            // ODTI not eligible → the domain inherits ODTI's exclusion status
            // (INSUFFICIENT_DATA or STALE); DCRI/PAS cannot substitute.
            DomainStatus inherited = odti.getMetric().getAvailability()
                    == AvailabilityStatus.STALE
                    ? DomainStatus.STALE
                    : DomainStatus.INSUFFICIENT_DATA;
            String[] reasons = collectExclusions(indicators);
            return new Outcome(inherited, null,
                    "Debt Management " + inherited + ": mandatory ODTI is not"
                            + " eligible; DCRI/PAS cannot substitute (spec §3.4).",
                    reasons);
        }

        int eligibleCount = 1 + (eligible(dcri) ? 1 : 0) + (eligible(pas) ? 1 : 0);

        // Rule 6 (spec §3.4 rule 6): ODTI alone → INSUFFICIENT_DATA, no score.
        if (eligibleCount < 2) {
            String[] reasons = collectExclusions(indicators);
            return new Outcome(DomainStatus.INSUFFICIENT_DATA, null,
                    "Debt Management INSUFFICIENT_DATA: ODTI eligible but fewer"
                            + " than two of three indicators eligible"
                            + " (spec §3.4 rule 6).",
                    reasons);
        }

        // Rules 4/5: all three → ASSESSED; ODTI + exactly one → PROVISIONAL.
        DomainStatus status = eligibleCount == 3
                ? DomainStatus.ASSESSED
                : DomainStatus.PROVISIONAL;

        // Rule 7: arithmetic mean of eligible indicator scores, equal weight.
        BigDecimal sum = odti.getScore();
        int scoredEligible = 1;
        if (eligible(dcri)) {
            sum = sum.add(dcri.getScore());
            scoredEligible++;
        }
        if (eligible(pas)) {
            sum = sum.add(pas.getScore());
            scoredEligible++;
        }
        BigDecimal mean = sum.divide(BigDecimal.valueOf(scoredEligible),
                FinancialAssessmentEngine.DIVISION_CONTEXT);

        String coverage = "Debt Management " + status + ": " + eligibleCount
                + " of 3 indicators eligible (ODTI mandatory and eligible;"
                + " equal-weight mean of " + scoredEligible + " eligible"
                + " indicator scores).";
        return new Outcome(status, mean, coverage, collectExclusions(indicators));
    }

    /** An indicator is eligible when its calibrated metric is AVAILABLE and scored. */
    private static boolean eligible(IndicatorResult indicator) {
        return indicator.getKind() == IndicatorResult.IndicatorKind.CALIBRATED
                && indicator.getMetric().getAvailability() == AvailabilityStatus.AVAILABLE
                && indicator.getScore() != null;
    }

    private static void validateNotNull(IndicatorResult[] indicators) {
        for (IndicatorResult indicator : indicators) {
            if (indicator == null) {
                throw new IllegalArgumentException(
                        "All three Debt Management indicator results are required.");
            }
            if (indicator.getKind() != IndicatorResult.IndicatorKind.CALIBRATED) {
                throw new IllegalArgumentException(
                        "Debt Management aggregation requires calibrated indicator"
                                + " results.");
            }
        }
        // Membership check: all three must be DEBT indicators.
        for (IndicatorResult indicator : indicators) {
            IndicatorCode code = indicator.getMetric().getIndicator();
            if (code != IndicatorCode.DCRI && code != IndicatorCode.PAS
                    && code != IndicatorCode.ODTI) {
                throw new IllegalArgumentException(
                        "Indicator " + code + " is not a Debt Management indicator.");
            }
        }
    }

    private static String[] collectExclusions(IndicatorResult[] indicators) {
        String[] reasons = new String[indicators.length];
        int count = 0;
        for (IndicatorResult indicator : indicators) {
            if (indicator.getScore() == null
                    && indicator.getExclusionReason() != null) {
                reasons[count++] = indicator.getExclusionReason();
            }
        }
        String[] exact = new String[count];
        System.arraycopy(reasons, 0, exact, 0, count);
        return exact;
    }

    /** The aggregation outcome for the Debt Management domain. */
    public static final class Outcome {
        private final DomainStatus status;
        private final BigDecimal domainScore;
        private final String coverageDisplay;
        private final String[] exclusionReasons;

        Outcome(DomainStatus status, BigDecimal domainScore, String coverageDisplay,
                String[] exclusionReasons) {
            this.status = status;
            this.domainScore = domainScore;
            this.coverageDisplay = coverageDisplay;
            this.exclusionReasons = exclusionReasons;
        }

        public DomainStatus getStatus() {
            return status;
        }

        public BigDecimal getDomainScore() {
            return domainScore;
        }

        public String getCoverageDisplay() {
            return coverageDisplay;
        }

        public String[] getExclusionReasons() {
            String[] copy = new String[exclusionReasons.length];
            System.arraycopy(exclusionReasons, 0, copy, 0, exclusionReasons.length);
            return copy;
        }
    }
}
