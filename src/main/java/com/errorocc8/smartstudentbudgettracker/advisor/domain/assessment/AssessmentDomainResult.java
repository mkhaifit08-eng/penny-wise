package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import java.math.BigDecimal;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;

/**
 * The assessment outcome of one Financial Health Score domain.
 *
 * <p><strong>Domain-score responsibility boundary (spec §3.6; F3-TD-01
 * §2.2/§2.3/§4.2):</strong> this class is an immutable <em>carrier</em> for
 * an already-calculated domain score. Spec §3.6 defines a domain score as
 * "the arithmetic mean of its eligible calibrated indicator scores, subject
 * to the domain-specific eligibility rules"; per F3-TD-01 §2.3 and §4.2
 * step 4 (and §4.3 step 4 for FHS), that calculation — including the
 * determination of which indicators are <em>eligible</em> under the
 * domain-specific rules such as the spec §3.4 ODTI gate — is owned by the
 * aggregation service classes ({@code DebtDomainAggregationPolicy},
 * {@code FinancialHealthScoreAggregator}), not by this value object. This
 * constructor therefore validates the carrier invariants (membership,
 * applicability, status/score presence, range) but does not recompute or
 * verify the mean. Per spec §3.3/§19.1 the supplied score is stored at
 * internal precision: this class applies no rounding or clamping beyond
 * the approved 0–100 range check.</p>
 *
 * <p>Indicator storage is a fixed-capacity plain array sized for the largest
 * domain (Debt Management: 3) with a separate counter — no growth and no
 * Java Collections (F3-TD-01 §2.2). Per-domain defined counts are enforced
 * at construction: SPENDING 2, BUDGET 2, SAVINGS 2, DEBT 3. The
 * {@code coverageDisplay} string distinguishes three counts that are never
 * conflated: defined, evidence-sufficient and eligible-to-contribute.</p>
 */
public final class AssessmentDomainResult {

    /** Fixed capacity: the largest domain, Debt Management, has 3 indicators. */
    public static final int INDICATOR_CAPACITY = 3;

    private final DomainCode domain;
    private final IndicatorResult[] indicators;
    private final int indicatorCount;
    private final BigDecimal domainScore;
    private final DomainStatus status;
    private final String coverageDisplay;
    private final String[] exclusionReasons;
    private final int exclusionReasonCount;

    /**
     * Creates a domain result.
     *
     * <p>Indicator membership is validated against the approved spec §3.1
     * mapping: every indicator result must belong to this domain, each of
     * the domain's defined indicators must appear exactly once, and the
     * indicator count must equal the defined count (the approved model
     * requires the presence of every domain indicator — an unavailable
     * indicator is represented as an excluded result, not as an absent
     * entry).</p>
     *
     * @param domain the FHS domain
     * @param indicators the domain's indicator results; length must equal the
     *        domain's defined indicator count (2 or 3), elements non-null,
     *        each indicator belonging to the domain, no duplicates
     * @param domainScore the domain score as calculated by the aggregation
     *        policy (F3-TD-01 §4.2 step 4 — arithmetic mean of eligible
     *        indicator scores), at internal precision, or null when the
     *        domain produced no score (INSUFFICIENT_DATA, NOT_APPLICABLE,
     *        STALE); must be within 0–100 when present. This constructor
     *        carries the supplied value; it does not recompute or verify
     *        the mean (responsibility boundary in the class Javadoc).
     * @param status the domain assessment status; required
     * @param coverageDisplay explicit coverage statement distinguishing
     *        defined, evidence-sufficient and eligible counts; required
     * @param exclusionReasons reasons for excluded indicators; may be null;
     *        the count must be at least the number of excluded calibrated
     *        indicator results so every exclusion is disclosed
     * @throws IllegalArgumentException on any invariant violation, including
     *         a wrong-domain indicator, a duplicate indicator, a missing
     *         required indicator, a score paired with a no-score status, a
     *         null score with ASSESSED/PROVISIONAL, or fewer exclusion
     *         reasons than excluded indicators
     */
    public AssessmentDomainResult(DomainCode domain, IndicatorResult[] indicators,
            BigDecimal domainScore, DomainStatus status, String coverageDisplay,
            String[] exclusionReasons) {
        if (domain == null || status == null) {
            throw new IllegalArgumentException("domain and status are required.");
        }
        if (indicators == null) {
            throw new IllegalArgumentException("indicators is required.");
        }
        int defined = definedIndicatorCount(domain);
        if (indicators.length != defined) {
            throw new IllegalArgumentException(domain + " requires exactly " + defined
                    + " indicator results, got " + indicators.length + ".");
        }
        for (IndicatorResult indicator : indicators) {
            if (indicator == null) {
                throw new IllegalArgumentException("Indicator results must not be null.");
            }
        }
        validateMembership(domain, indicators);

        if (coverageDisplay == null || coverageDisplay.isBlank()) {
            throw new IllegalArgumentException("coverageDisplay is required.");
        }
        if (domainScore != null
                && (domainScore.signum() < 0 || domainScore.compareTo(BigDecimal.valueOf(100)) > 0)) {
            throw new IllegalArgumentException("Domain scores must be within 0–100.");
        }
        if (status == DomainStatus.ASSESSED || status == DomainStatus.PROVISIONAL) {
            if (domainScore == null) {
                throw new IllegalArgumentException(
                        status + " domains require a domain score.");
            }
        } else if (domainScore != null) {
            throw new IllegalArgumentException(
                    "A " + status + " domain must not carry a score.");
        }
        int excludedCount = 0;
        for (IndicatorResult indicator : indicators) {
            if (indicator.getKind() == IndicatorResult.IndicatorKind.CALIBRATED
                    && indicator.getScore() == null) {
                excludedCount++;
            }
        }
        int reasonCount = exclusionReasons == null ? 0 : exclusionReasons.length;
        if (reasonCount < excludedCount) {
            throw new IllegalArgumentException("Every excluded calibrated indicator requires an"
                    + " exclusion reason: " + excludedCount + " excluded, " + reasonCount
                    + " reasons supplied.");
        }
        validateScoreConsistency(indicators, status);

        this.domain = domain;
        this.indicators = new IndicatorResult[INDICATOR_CAPACITY];
        System.arraycopy(indicators, 0, this.indicators, 0, defined);
        this.indicatorCount = defined;
        this.domainScore = domainScore;
        this.status = status;
        this.coverageDisplay = coverageDisplay;
        if (exclusionReasons == null) {
            this.exclusionReasons = new String[0];
            this.exclusionReasonCount = 0;
        } else {
            for (String reason : exclusionReasons) {
                if (reason == null || reason.isBlank()) {
                    throw new IllegalArgumentException("Exclusion reasons must not be blank.");
                }
            }
            this.exclusionReasons = new String[exclusionReasons.length];
            System.arraycopy(exclusionReasons, 0, this.exclusionReasons, 0, exclusionReasons.length);
            this.exclusionReasonCount = exclusionReasons.length;
        }
    }

    /**
     * Validates indicator membership, uniqueness and completeness against
     * the approved spec §3.1 domain-to-indicator mapping.
     */
    private static void validateMembership(DomainCode domain, IndicatorResult[] indicators) {
        for (IndicatorResult indicator : indicators) {
            IndicatorCode code = indicatorCodeOf(indicator);
            if (code.getDomain() != domain) {
                throw new IllegalArgumentException(
                        "Indicator " + code + " belongs to " + code.getDomain()
                                + ", not " + domain + ".");
            }
        }
        boolean[] seen = new boolean[IndicatorCode.values().length];
        for (IndicatorResult indicator : indicators) {
            IndicatorCode code = indicatorCodeOf(indicator);
            if (seen[code.ordinal()]) {
                throw new IllegalArgumentException(
                        "Duplicate indicator " + code + " in " + domain + ".");
            }
            seen[code.ordinal()] = true;
        }
        for (IndicatorCode code : IndicatorCode.values()) {
            if (code.getDomain() == domain && !seen[code.ordinal()]) {
                throw new IllegalArgumentException(
                        "Missing required indicator " + code + " for " + domain + ".");
            }
        }
    }

    private static IndicatorCode indicatorCodeOf(IndicatorResult indicator) {
        if (indicator.getKind() == IndicatorResult.IndicatorKind.CALIBRATED
                && indicator.getMetric() != null) {
            return indicator.getMetric().getIndicator();
        }
        if (indicator.getKind() == IndicatorResult.IndicatorKind.CONTEXT_ONLY
                && indicator.getContext() != null) {
            return indicator.getContext().getIndicator();
        }
        throw new IllegalArgumentException(
                "Indicator result carries neither a metric nor contextual evidence.");
    }

    /**
     * Validates that the indicator-level outcomes support the domain status,
     * using the approved applicability semantics of spec §3.5: "ASSESSED —
     * all <em>applicable</em> indicators assessed"; "NOT_APPLICABLE — no
     * relevant indicator applies to the user's circumstances". An indicator
     * whose metric availability is NOT_APPLICABLE is not an applicable
     * indicator: it may be excluded without blocking an ASSESSED domain.
     *
     * <ul>
     * <li>ASSESSED: at least one applicable calibrated indicator exists and
     *     every applicable calibrated indicator is scored (spec §3.5; the
     *     domain score is the mean of those scores per §3.6).</li>
     * <li>NOT_APPLICABLE: every calibrated indicator is NOT_APPLICABLE — no
     *     relevant indicator applies (spec §3.5; §3.3 "no active debt
     *     accounts" example).</li>
     * <li>INSUFFICIENT_DATA / STALE: at least one applicable calibrated
     *     indicator is excluded (an unassessed applicable indicator is the
     *     approved basis for these statuses, spec §3.5).</li>
     * <li>PROVISIONAL: not constrained beyond requiring a scored indicator —
     *     "some but not all applicable indicators assessed" (spec §3.5) can
     *     legitimately arise from unavailable evidence, including
     *     context-only evidence, while the domain-specific minimum rules are
     *     later aggregation-policy work.</li>
     * </ul>
     */
    private static void validateScoreConsistency(IndicatorResult[] indicators,
            DomainStatus status) {
        int calibratedTotal = 0;
        int applicableTotal = 0;
        int applicableScored = 0;
        for (IndicatorResult indicator : indicators) {
            if (indicator.getKind() != IndicatorResult.IndicatorKind.CALIBRATED) {
                continue;
            }
            calibratedTotal++;
            if (indicator.getMetric().getAvailability() == AvailabilityStatus.NOT_APPLICABLE) {
                continue;
            }
            applicableTotal++;
            if (indicator.getScore() != null) {
                applicableScored++;
            }
        }
        if (status == DomainStatus.ASSESSED) {
            if (applicableTotal == 0) {
                throw new IllegalArgumentException(
                        "An ASSESSED domain requires at least one applicable calibrated"
                                + " indicator (all are NOT_APPLICABLE — spec §3.5).");
            }
            if (applicableScored != applicableTotal) {
                throw new IllegalArgumentException(
                        "An ASSESSED domain requires every applicable calibrated indicator to"
                                + " be scored (" + applicableScored + "/" + applicableTotal
                                + ", spec §3.5).");
            }
        }
        if (status == DomainStatus.NOT_APPLICABLE && applicableTotal != 0) {
            throw new IllegalArgumentException(
                    "A NOT_APPLICABLE domain requires every calibrated indicator to be"
                            + " NOT_APPLICABLE — " + applicableTotal + " still apply"
                            + " (spec §3.5).");
        }
        if ((status == DomainStatus.INSUFFICIENT_DATA || status == DomainStatus.STALE)
                && applicableScored == applicableTotal) {
            throw new IllegalArgumentException(
                    "A " + status + " domain requires at least one applicable calibrated"
                            + " indicator to be excluded (all " + applicableTotal
                            + " applicable indicators are scored, spec §3.5).");
        }
        if (status == DomainStatus.PROVISIONAL && applicableScored == 0) {
            throw new IllegalArgumentException(
                    "A PROVISIONAL domain requires at least one scored calibrated indicator"
                            + " to form its domain score (spec §3.6).");
        }
    }

    /** @return the number of indicators defined for the domain per spec §3.1 */
    public static int definedIndicatorCount(DomainCode domain) {
        return switch (domain) {
            case SPENDING, BUDGET, SAVINGS -> 2;
            case DEBT -> 3;
        };
    }

    /** @return the FHS domain */
    public DomainCode getDomain() {
        return domain;
    }

    /**
     * @return a defensive copy of the domain's indicator results; length
     *         equals the domain's defined indicator count
     */
    public IndicatorResult[] getIndicators() {
        IndicatorResult[] copy = new IndicatorResult[indicatorCount];
        System.arraycopy(indicators, 0, copy, 0, indicatorCount);
        return copy;
    }

    /** @return the number of indicator results retained */
    public int getIndicatorCount() {
        return indicatorCount;
    }

    /** @return the domain score or null when the domain produced no score */
    public BigDecimal getDomainScore() {
        return domainScore;
    }

    /** @return the domain assessment status */
    public DomainStatus getStatus() {
        return status;
    }

    /** @return the explicit coverage statement for display */
    public String getCoverageDisplay() {
        return coverageDisplay;
    }

    /** @return a defensive copy of the exclusion reasons */
    public String[] getExclusionReasons() {
        String[] copy = new String[exclusionReasonCount];
        System.arraycopy(exclusionReasons, 0, copy, 0, exclusionReasonCount);
        return copy;
    }

    /** @return the number of exclusion reasons retained */
    public int getExclusionReasonCount() {
        return exclusionReasonCount;
    }
}
