package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import java.math.BigDecimal;
import java.math.MathContext;

import com.errorocc8.smartstudentbudgettracker.advisor.application.SupplementalEvidence;

/**
 * The Financial Assessment scoring engine (spec §3.2–§3.8): consumes the
 * assembled {@code AssessmentInput} and {@code SupplementalEvidence} and
 * produces a validated {@link FinancialAssessmentResult}.
 *
 * <p>Orchestration-free by design (F3-TD-01 §2.3/§4.2): this is a pure
 * domain component — stateless, deterministic, side-effect free, with no
 * persistence, no snapshots, no AI and no I/O (D-3 Option B discipline; G-19
 * wiring is a separate authorised package). Java is authoritative for every
 * calculation (CF-01); evidence-status semantics are preserved end-to-end
 * (missing ≠ zero, BR-06).</p>
 *
 * <p>Rule versions (spec §3.8): every result records
 * {@link #METRIC_RULE_VERSION} and {@link #SCORING_RULE_VERSION}. Results
 * are immutable; recalculation creates a new result rather than mutating an
 * earlier one.</p>
 *
 * <p>Change-explanation support (§3.8): {@link #classifyChange(BigDecimal,
 * BigDecimal, BigDecimal, BigDecimal)} distinguishes FINANCIAL_CHANGE and
 * METHODOLOGY_CHANGE when evidence permits and requires the caller to
 * disclose the limitation when causes cannot be separated reliably.</p>
 */
public final class FinancialAssessmentEngine {

    /**
     * Division context for the non-terminating ratio divisions (CR-02-A):
     * DECIMAL128 (34 significant digits) — well beyond the two-decimal
     * display requirement and the approved 0–100 scoring range, so no
     * premature intermediate rounding affects a boundary or golden value.
     * <p>Precision-strategy status (CR-02-A/A2): the exact-arithmetic
     * operations (add/subtract/multiply of finite values) need no context;
     * the non-terminating divisions require a finite representation and
     * TR-15 Option A does not itself fix the significant-digit limit —
     * the choice of DECIMAL128 here is recorded in the CR-02 report and is
     * subject to owner confirmation of the division-precision policy.</p>
     */
    public static final MathContext DIVISION_CONTEXT = MathContext.DECIMAL128;

    /** Metric Rule Version for the current approved metric set (spec §3.8). */
    public static final String METRIC_RULE_VERSION = "MRV-1.0";

    /** Scoring Rule Version for the current approved calibration baseline (spec §3.3/§3.8). */
    public static final String SCORING_RULE_VERSION = "SRV-1.0";

    private FinancialAssessmentEngine() {
    }

    /**
     * Runs one full Financial Assessment (spec §3.2–§3.6).
     *
     * @param input the assembled, validated assessment evidence
     * @param supplemental the F3-owned supplemental evidence (BUR ratio,
     *        D-1 frequencies, D-7 AME state)
     * @param noApplicableActiveDebt whether the evidence establishes no
     *        applicable active debt (spec §3.4 rule 1); F3 derives this from
     *        the debt-account evidence — no open debt accounts with AVAILABLE
     *        verification means NOT_APPLICABLE, never a zero-score domain
     * @param generatedAt the generation timestamp, parseable as ISO-8601
     * @return the immutable assessment result
     * @throws IllegalArgumentException when any carrier invariant is violated
     */
    public static FinancialAssessmentResult assess(AssessmentInput input,
            SupplementalEvidence supplemental, boolean noApplicableActiveDebt,
            String generatedAt) {
        // Metrics (spec §3.2) — each carries its specific exclusion reason
        // (CR-01/G02-R3) preserved through to the domain result.
        FinancialMetricCalculator.MetricWithReason etir =
                FinancialMetricCalculator.etirInternal(input);
        FinancialMetricCalculator.MetricWithReason bur =
                FinancialMetricCalculator.burInternal(supplemental);
        FinancialMetricCalculator.MetricWithReason bof =
                FinancialMetricCalculator.bofInternal(input);
        FinancialMetricCalculator.MetricWithReason esc =
                FinancialMetricCalculator.escInternal(input);
        FinancialMetricCalculator.MetricWithReason dcri =
                FinancialMetricCalculator.dcriInternal(input);
        FinancialMetricCalculator.MetricWithReason pas =
                FinancialMetricCalculator.pasInternal();
        FinancialMetricCalculator.MetricWithReason odti =
                FinancialMetricCalculator.odtiInternal(input);

        // Calibrated indicator results (score when AVAILABLE, else exclusion
        // with the specific calculator-supplied reason preserved).
        IndicatorResult etirIndicator = scoredOrExcluded(etir);
        IndicatorResult burIndicator = scoredOrExcluded(bur);
        IndicatorResult bofIndicator = scoredOrExcluded(bof);
        IndicatorResult escIndicator = scoredOrExcluded(esc);
        IndicatorResult dcriIndicator = scoredOrExcluded(dcri);
        IndicatorResult pasIndicator = scoredOrExcluded(pas);
        IndicatorResult odtiIndicator = scoredOrExcluded(odti);

        // Domain aggregation (spec §3.4–§3.6).
        AssessmentDomainResult[] domains = {
                DomainAssessmentAggregator.spending(etirIndicator,
                        contextFor(input, DomainAssessmentAggregator::spendingTrend)),
                DomainAssessmentAggregator.budget(burIndicator, bofIndicator),
                DomainAssessmentAggregator.savings(escIndicator,
                        contextFor(input, DomainAssessmentAggregator::emergencySavingsAchievement)),
                DomainAssessmentAggregator.debt(dcriIndicator, pasIndicator,
                        odtiIndicator, noApplicableActiveDebt),
        };

        // Contextual Financial Stability evidence (spec §3.7) — never scored.
        ContextualEvidence[] context =
                DomainAssessmentAggregator.financialStabilityContext(input);

        // Overall FHS (spec §3.5/§3.6).
        FinancialHealthScoreAggregator.FhsOutcome fhs =
                FinancialHealthScoreAggregator.aggregate(domains);

        return new FinancialAssessmentResult(domains, context, fhs.getFhsValue(),
                fhs.getFhsStatus(), METRIC_RULE_VERSION, SCORING_RULE_VERSION,
                generatedAt, input.getSources());
    }

    private static ContextualEvidence contextFor(AssessmentInput input,
            java.util.function.Function<AssessmentInput, ContextualEvidence> builder) {
        return builder.apply(input);
    }

    /** Scores an AVAILABLE metric per §3.3, or excludes it with its specific
     * calculator-supplied reason preserved (CR-01/G02-R3). */
    private static IndicatorResult scoredOrExcluded(
            FinancialMetricCalculator.MetricWithReason metricWithReason) {
        MetricResult metric = metricWithReason.getMetric();
        if (metric.getAvailability() == com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus.AVAILABLE) {
            return IndicatorResult.ofCalibrated(metric,
                    scoreOf(metric.getIndicator(), metric.getValue()), null);
        }
        return IndicatorResult.ofCalibrated(metric, null,
                metricWithReason.getExclusionReason() != null
                        ? metricWithReason.getExclusionReason()
                        : exclusionReasonOf(metric));
    }

    private static BigDecimal scoreOf(
            com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode
                    indicator,
            BigDecimal rawValue) {
        return switch (indicator) {
            case ETIR -> ScoringFunctions.etirScore(rawValue);
            case BUR -> ScoringFunctions.burScore(rawValue);
            case BOF -> ScoringFunctions.bofScore(rawValue);
            case ESC -> ScoringFunctions.escScore(rawValue);
            case DCRI -> ScoringFunctions.dcriScore(rawValue);
            case ODTI -> ScoringFunctions.odtiScore(rawValue);
            case PAS -> rawValue; // PAS value is already the aggregated severity mean.
            default -> throw new IllegalArgumentException(
                    indicator + " is not a calibrated indicator.");
        };
    }

    /**
     * Fallback exclusion reason when the metric calculator supplied no
     * specific reason text (the reason travels on the IndicatorResult).
     */
    private static String exclusionReasonOf(MetricResult metric) {
        return metric.getIndicator() + " is " + metric.getAvailability()
                + "; the indicator is excluded and is never treated as zero"
                + " (spec §3.5, BR-06).";
    }

    /**
     * Score-change explanation (spec §3.8): classifies an FHS change across
     * **both** approved rule versions (Metric Rule Version and Scoring Rule
     * Version, CR-01/G02-R2) and the financial evidence.
     *
     * <ul>
     *   <li>Financial evidence/FHS changed while both rule versions are
     *       unchanged → {@code FINANCIAL_CHANGE}.</li>
     *   <li>Any rule version changed while financial evidence is unchanged →
     *       {@code METHODOLOGY_CHANGE}.</li>
     *   <li>Both evidence and rule versions changed → {@code COMBINED_CHANGE}
     *       only when the caller's evidence supports that classification; when
     *       causes cannot be separated reliably the method returns
     *       {@code UNVERIFIABLE} and the caller discloses the limitation
     *       rather than asserting causation.</li>
     * </ul>
     *
     * @param previousValue the earlier FHS value (may be null when no FHS
     *        was produced)
     * @param currentValue the current FHS value (may be null)
     * @param previousMetricVersion the earlier Metric Rule Version
     * @param currentMetricVersion the current Metric Rule Version
     * @param previousScoringVersion the earlier Scoring Rule Version
     * @param currentScoringVersion the current Scoring Rule Version
     * @return the change classification, or {@code UNVERIFIABLE} when causes
     *         cannot be separated reliably (spec §3.8 disclosure rule)
     */
    public static ChangeClassification classifyChange(BigDecimal previousValue,
            BigDecimal currentValue, String previousMetricVersion,
            String currentMetricVersion, String previousScoringVersion,
            String currentScoringVersion) {
        boolean valueChanged = previousValue == null ^ currentValue == null
                || (previousValue != null && currentValue != null
                        && previousValue.compareTo(currentValue) != 0);
        boolean metricChanged =
                !java.util.Objects.equals(previousMetricVersion, currentMetricVersion);
        boolean scoringChanged =
                !java.util.Objects.equals(previousScoringVersion, currentScoringVersion);
        boolean methodologyChanged = metricChanged || scoringChanged;
        if (valueChanged && !methodologyChanged) {
            return ChangeClassification.FINANCIAL_CHANGE;
        }
        if (methodologyChanged && !valueChanged) {
            return ChangeClassification.METHODOLOGY_CHANGE;
        }
        if (valueChanged && methodologyChanged) {
            // Both moved: COMBINED_CHANGE is asserted only where the caller
            // can evidence both causes; otherwise disclose the limitation.
            return ChangeClassification.UNVERIFIABLE;
        }
        return ChangeClassification.NO_CHANGE;
    }

    /** §3.8 change-explanation classifications (CR-01/G02-R2). */
    public enum ChangeClassification {
        /** Evidence values changed; both rule versions identical. */
        FINANCIAL_CHANGE,
        /** A rule version changed; financial evidence identical. */
        METHODOLOGY_CHANGE,
        /** Both causes present; permitted only when the caller can evidence both. */
        COMBINED_CHANGE,
        /** Causes cannot be separated reliably — disclosure required (spec §3.8). */
        UNVERIFIABLE,
        /** Neither evidence nor rule versions changed. */
        NO_CHANGE
    }
}
