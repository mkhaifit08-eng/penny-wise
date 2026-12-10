package com.errorocc8.smartstudentbudgettracker.advisor.insight;

import java.math.BigDecimal;
import java.math.MathContext;

/**
 * The pure Java Insight Detection Engine (spec §4.1–§4.4): evaluates the
 * four trigger types against supplied evidence values, enforces the approved
 * baseline minima (≥3 eligible months for a trend; ≥6 comparable
 * observations for the MAD anomaly baseline), determines severity
 * deterministically, and never fabricates an insight from insufficient
 * evidence.
 *
 * <p>Anomaly detection uses Median and Median Absolute Deviation (MAD) as
 * robust statistical methods (spec §4.3) — these are baseline comparisons,
 * not financial-risk verdicts; an anomaly means different-from-baseline and
 * never implies fraud, FOMO, impulse spending or harmful intent. Detection
 * is separate from notification (spec §4.6): this engine produces records;
 * notification decisions live elsewhere.</p>
 */
public final class InsightDetector {

    /** Minimum eligible months for a trend comparison (spec §4.3). */
    public static final int MIN_TREND_MONTHS = 3;

    /** Minimum comparable observations for the MAD anomaly baseline (spec §4.3). */
    public static final int MIN_MAD_OBSERVATIONS = 6;

    /** Approved anomaly sensitivity: deviation beyond 2×MAD from the median. */
    public static final BigDecimal MAD_SENSITIVITY_MULTIPLIER = BigDecimal.valueOf(2);

    private InsightDetector() {
    }

    /**
     * Evaluates a THRESHOLD trigger: a value crosses an established boundary.
     * Threshold selection order (spec §4.1): objective boundary; user-defined
     * threshold; suitable personal baseline; justified project-defined
     * threshold. The caller supplies the boundary in the fingerprint's
     * metric condition.
     *
     * @param value the observed value
     * @param boundary the established boundary (crossed when value &gt; boundary)
     * @param crossed true when the boundary was crossed by the observed value
     * @return true when the trigger fires
     */
    public static boolean thresholdTrigger(BigDecimal value, BigDecimal boundary,
            boolean crossed) {
        if (value == null || boundary == null) {
            return false; // insufficient evidence → no insight (spec §4.1)
        }
        return crossed && value.compareTo(boundary) > 0;
    }

    /**
     * Evaluates an EVENT trigger: a verifiable event occurs. The caller
     * supplies the verified event flag — the engine cannot invent an event
     * from missing evidence.
     */
    public static boolean eventTrigger(boolean verifiedEventOccurred) {
        return verifiedEventOccurred;
    }

    /**
     * Evaluates a TREND trigger: the condition persists across at least
     * {@value #MIN_TREND_MONTHS} eligible comparable periods.
     *
     * @param conditionPerPeriod per-period boolean condition results
     *        (ordered; each element is one eligible period)
     * @return true when at least three periods exist and the condition held
     *         in every one of them
     */
    public static boolean trendTrigger(boolean[] conditionPerPeriod) {
        if (conditionPerPeriod == null || conditionPerPeriod.length < MIN_TREND_MONTHS) {
            return false; // insufficient historical evidence — no fabricated trend
        }
        for (boolean held : conditionPerPeriod) {
            if (!held) {
                return false;
            }
        }
        return true;
    }

    /**
     * Evaluates a PATTERN trigger against the MAD baseline (spec §4.3): the
     * current value deviates from the median of the baseline observations by
     * more than 2×MAD. Requires at least six comparable observations;
     * insufficient baseline → no insight.
     *
     * @param baselineObservations comparable historical observations
     *        (unordered; at least six required)
     * @param currentValue the value compared against the baseline
     * @return true when the value deviates beyond the approved sensitivity
     */
    public static boolean patternTrigger(BigDecimal[] baselineObservations,
            BigDecimal currentValue) {
        if (baselineObservations == null
                || baselineObservations.length < MIN_MAD_OBSERVATIONS
                || currentValue == null) {
            return false; // insufficient baseline — no fabricated anomaly
        }
        BigDecimal median = median(copySorted(baselineObservations));
        BigDecimal[] deviations = new BigDecimal[baselineObservations.length];
        for (int i = 0; i < baselineObservations.length; i++) {
            deviations[i] = baselineObservations[i].subtract(median, MathContext.DECIMAL128).abs();
        }
        BigDecimal mad = median(copySorted(deviations));
        if (mad.signum() == 0) {
            // Degenerate baseline (all observations identical): any deviation
            // is material, but at least one differing observation must exist.
            for (BigDecimal observation : baselineObservations) {
                if (observation.compareTo(currentValue) != 0) {
                    return true;
                }
            }
            return false;
        }
        BigDecimal deviation = currentValue.subtract(median, MathContext.DECIMAL128).abs();
        return deviation.compareTo(
                mad.multiply(MAD_SENSITIVITY_MULTIPLIER, MathContext.DECIMAL128)) > 0;
    }

    /**
     * Determines severity deterministically (spec §4.4) from the four
     * approved factors. The mapping is evidence-based: persistence (how long
     * the condition held), urgency (proximity of a hard deadline) and
     * recoverability (whether the condition is recoverable) escalate;
     * financial impact scales within the escalation.
     *
     * @param materialImpact true when the financial impact is material
     * @param persistedPeriods number of comparable periods the condition held
     * @param urgent true when a hard deadline/deadline window applies
     * @param recoverable whether the condition is recoverable through user action
     * @return the deterministic severity
     */
    public static InsightSeverity severity(boolean materialImpact, int persistedPeriods,
            boolean urgent, boolean recoverable) {
        if (urgent && materialImpact && !recoverable) {
            return InsightSeverity.CRITICAL;
        }
        if (materialImpact && (urgent || persistedPeriods >= MIN_TREND_MONTHS)) {
            return InsightSeverity.HIGH;
        }
        if (materialImpact || persistedPeriods >= MIN_TREND_MONTHS) {
            return InsightSeverity.MEDIUM;
        }
        return InsightSeverity.LOW;
    }

    private static BigDecimal[] copySorted(BigDecimal[] values) {
        BigDecimal[] copy = new BigDecimal[values.length];
        System.arraycopy(values, 0, copy, 0, values.length);
        java.util.Arrays.sort(copy);
        return copy;
    }

    private static BigDecimal median(BigDecimal[] sorted) {
        int count = sorted.length;
        if (count % 2 == 1) {
            return sorted[count / 2];
        }
        return sorted[count / 2 - 1]
                .add(sorted[count / 2], MathContext.DECIMAL128)
                .divide(BigDecimal.valueOf(2), MathContext.DECIMAL128);
    }
}
