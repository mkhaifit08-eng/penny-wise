package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import java.math.BigDecimal;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;

/**
 * The outcome of one indicator within one assessment: either a calibrated
 * metric with a score or an exclusion reason, or a context-only evidence
 * record.
 *
 * <p>Invariants (F3-TD-01 §2.2, enforcing the approved "missing ≠ zero" rule
 * structurally): a <em>calibrated</em> indicator carries a {@code MetricResult}
 * and exactly one of {@code score} or {@code exclusionReason}. A
 * <em>context-only</em> indicator carries a {@code ContextualEvidence} and
 * never a score; an exclusion reason appears only when the context evidence
 * itself could not be produced. A non-AVAILABLE calibrated indicator can
 * never receive a score.</p>
 */
public final class IndicatorResult {

    private final IndicatorKind kind;
    private final MetricResult metric;
    private final ContextualEvidence context;
    private final BigDecimal score;
    private final String exclusionReason;

    /** Distinguishes the two approved indicator classes. */
    public enum IndicatorKind {
        /** Calibrated indicator: score or exclusion reason, exactly one. */
        CALIBRATED,
        /** Context-only indicator: evidence, never a score. */
        CONTEXT_ONLY
    }

    /**
     * Creates the result of a calibrated indicator.
     *
     * @param metric the metric result; required
     * @param score the calibrated score in 0–100 with availability AVAILABLE,
     *        or null when the metric is excluded
     * @param exclusionReason the reason the indicator carries no score;
     *        required exactly when score is null
     * @throws IllegalArgumentException on any invariant violation, including
     *         a score on a non-AVAILABLE metric or an out-of-range score
     */
    public static IndicatorResult ofCalibrated(MetricResult metric, BigDecimal score,
            String exclusionReason) {
        if (metric == null) {
            throw new IllegalArgumentException("A calibrated result requires a MetricResult.");
        }
        if (score == null && (exclusionReason == null || exclusionReason.isBlank())) {
            throw new IllegalArgumentException(
                    "An excluded calibrated indicator requires an exclusion reason.");
        }
        if (score != null && exclusionReason != null) {
            throw new IllegalArgumentException(
                    "A scored indicator must not also carry an exclusion reason.");
        }
        if (score != null) {
            if (metric.getAvailability() != AvailabilityStatus.AVAILABLE) {
                throw new IllegalArgumentException(
                        "A score is only permitted on an AVAILABLE metric result.");
            }
            if (score.signum() < 0 || score.compareTo(BigDecimal.valueOf(100)) > 0) {
                throw new IllegalArgumentException("Scores must be within 0–100.");
            }
        }
        return new IndicatorResult(IndicatorKind.CALIBRATED, metric, null, score, exclusionReason);
    }

    /**
     * Creates the result of a context-only indicator.
     *
     * @param context the contextual evidence; required
     * @throws IllegalArgumentException if the context is null or carries a score
     */
    public static IndicatorResult ofContext(ContextualEvidence context) {
        if (context == null) {
            throw new IllegalArgumentException(
                    "A context-only result requires ContextualEvidence.");
        }
        return new IndicatorResult(IndicatorKind.CONTEXT_ONLY, null, context, null, null);
    }

    private IndicatorResult(IndicatorKind kind, MetricResult metric, ContextualEvidence context,
            BigDecimal score, String exclusionReason) {
        this.kind = kind;
        this.metric = metric;
        this.context = context;
        this.score = score;
        this.exclusionReason = exclusionReason;
    }

    /** @return {@code CALIBRATED} or {@code CONTEXT_ONLY} */
    public IndicatorKind getKind() {
        return kind;
    }

    /** @return the metric result, or null for a context-only indicator */
    public MetricResult getMetric() {
        return metric;
    }

    /** @return the contextual evidence, or null for a calibrated indicator */
    public ContextualEvidence getContext() {
        return context;
    }

    /**
     * @return the calibrated score (0–100) or null; a context-only indicator
     *         and an excluded calibrated indicator both return null
     */
    public BigDecimal getScore() {
        return score;
    }

    /**
     * @return the exclusion reason or null; context-only indicators return
     *         null — being context-only is not an exclusion
     */
    public String getExclusionReason() {
        return exclusionReason;
    }
}
