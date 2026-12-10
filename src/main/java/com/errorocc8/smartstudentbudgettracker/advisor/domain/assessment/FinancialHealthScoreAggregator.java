package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import java.math.BigDecimal;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;

/**
 * Aggregates the eligible FHS domain scores into the overall Financial
 * Health Score (spec §3.5/§3.6): eligibility is domain status ASSESSED or
 * PROVISIONAL; fewer than two eligible domains → no FHS
 * ({@code FhsStatus.NOT_PRODUCED}, no value); two or three eligible domains
 * → {@code FhsStatus.PROVISIONAL}; four → {@code FhsStatus.ASSESSED}; the
 * FHS value is the arithmetic mean of the eligible domain scores with equal
 * weight per domain regardless of indicator count.
 */
public final class FinancialHealthScoreAggregator {

    private FinancialHealthScoreAggregator() {
    }

    /**
     * Aggregates the four domain results into the overall FHS outcome.
     *
     * @param domains exactly the four domain results in SPENDING, BUDGET,
     *        SAVINGS, DEBT order (the {@link FinancialAssessmentResult}
     *        constructor re-validates the status relationship independently)
     * @return the FHS value (null when no FHS is produced) and status
     */
    public static FhsOutcome aggregate(AssessmentDomainResult[] domains) {
        BigDecimal sum = BigDecimal.ZERO;
        int eligible = 0;
        for (AssessmentDomainResult domain : domains) {
            if (domain.getStatus() == DomainStatus.ASSESSED
                    || domain.getStatus() == DomainStatus.PROVISIONAL) {
                sum = sum.add(domain.getDomainScore());
                eligible++;
            }
        }
        if (eligible < 2) {
            return new FhsOutcome(null, FhsStatusOf(domains), eligible,
                    "Overall FHS not produced: fewer than two of the four FHS"
                            + " domains are eligible (spec §3.5).");
        }
        BigDecimal fhs = sum.divide(BigDecimal.valueOf(eligible),
                FinancialAssessmentEngine.DIVISION_CONTEXT);
        return new FhsOutcome(fhs, FhsStatusOf(domains), eligible,
                "Overall FHS " + (eligible == 4 ? "ASSESSED" : "PROVISIONAL")
                        + ": equal-weight mean of " + eligible
                        + " eligible domain scores (spec §3.6).");
    }

    private static com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus
            FhsStatusOf(AssessmentDomainResult[] domains) {
        int eligible = 0;
        for (AssessmentDomainResult domain : domains) {
            if (domain.getStatus() == DomainStatus.ASSESSED
                    || domain.getStatus() == DomainStatus.PROVISIONAL) {
                eligible++;
            }
        }
        if (eligible >= 4) {
            return com.errorocc8.smartstudentbudgettracker.advisor.domain.common
                    .FhsStatus.ASSESSED;
        }
        if (eligible >= 2) {
            return com.errorocc8.smartstudentbudgettracker.advisor.domain.common
                    .FhsStatus.PROVISIONAL;
        }
        return com.errorocc8.smartstudentbudgettracker.advisor.domain.common
                .FhsStatus.NOT_PRODUCED;
    }

    /** The overall FHS aggregation outcome. */
    public static final class FhsOutcome {
        private final BigDecimal fhsValue;
        private final com.errorocc8.smartstudentbudgettracker.advisor.domain.common
                .FhsStatus fhsStatus;
        private final int eligibleDomainCount;
        private final String coverageDisplay;

        FhsOutcome(BigDecimal fhsValue,
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus
                        fhsStatus,
                int eligibleDomainCount, String coverageDisplay) {
            this.fhsValue = fhsValue;
            this.fhsStatus = fhsStatus;
            this.eligibleDomainCount = eligibleDomainCount;
            this.coverageDisplay = coverageDisplay;
        }

        public BigDecimal getFhsValue() {
            return fhsValue;
        }

        public com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus
                getFhsStatus() {
            return fhsStatus;
        }

        public int getEligibleDomainCount() {
            return eligibleDomainCount;
        }

        public String getCoverageDisplay() {
            return coverageDisplay;
        }
    }
}
