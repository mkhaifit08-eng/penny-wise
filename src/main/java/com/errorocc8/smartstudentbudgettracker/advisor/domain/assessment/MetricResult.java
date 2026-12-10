package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import java.math.BigDecimal;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;

/**
 * The numeric result of one calibrated indicator calculation.
 *
 * <p>Invariants (F3-TD-01 §2.2): a value is present if and only if
 * availability is {@code AVAILABLE}. The stored value is the unrounded raw
 * metric for ordinary calibrated indicators; for PAS it is the final
 * aggregated severity score (0–100) produced by the aggregation step — no
 * second banding is applied. Source provenance is carried by plain array
 * with a separate counter and defensively copied on the way in and out.</p>
 */
public final class MetricResult {

    private final IndicatorCode indicator;
    private final BigDecimal value;
    private final AvailabilityStatus availability;
    private final SourceReference[] sources;
    private final int sourceCount;

    /**
     * Creates a metric result.
     *
     * @param indicator the calibrated indicator this result belongs to
     * @param value the raw metric value (PAS: the final aggregated score);
     *        must be non-null exactly when availability is AVAILABLE
     * @param availability the availability of the underlying evidence
     * @param sources provenance references; may be null when no provenance
     *        is retained, otherwise elements must be non-null
     * @throws IllegalArgumentException if indicator or availability is null,
     *         a value/availability inconsistency exists, a source element is
     *         null, or a context-only indicator is supplied
     */
    public MetricResult(IndicatorCode indicator, BigDecimal value,
            AvailabilityStatus availability, SourceReference[] sources) {
        if (indicator == null || availability == null) {
            throw new IllegalArgumentException("indicator and availability are required.");
        }
        if (!indicator.isCalibrated()) {
            throw new IllegalArgumentException(
                    indicator + " is context-only and must not produce a MetricResult.");
        }
        if (availability == AvailabilityStatus.AVAILABLE) {
            if (value == null) {
                throw new IllegalArgumentException(
                        "An AVAILABLE metric result requires a value.");
            }
        } else if (value != null) {
            throw new IllegalArgumentException(
                    "A " + availability + " metric result must not carry a value.");
        }
        if (value != null && value.signum() < 0) {
            throw new IllegalArgumentException("Metric values must not be negative.");
        }
        this.indicator = indicator;
        this.value = value;
        this.availability = availability;
        if (sources == null) {
            this.sources = new SourceReference[0];
            this.sourceCount = 0;
        } else {
            for (SourceReference source : sources) {
                if (source == null) {
                    throw new IllegalArgumentException("Source references must not be null.");
                }
            }
            this.sources = new SourceReference[sources.length];
            System.arraycopy(sources, 0, this.sources, 0, sources.length);
            this.sourceCount = sources.length;
        }
    }

    /** @return the calibrated indicator this result belongs to */
    public IndicatorCode getIndicator() {
        return indicator;
    }

    /**
     * @return the raw metric value, or null when not AVAILABLE; the same
     *         reference is safe to return because BigDecimal is immutable
     */
    public BigDecimal getValue() {
        return value;
    }

    /** @return the availability of the underlying evidence */
    public AvailabilityStatus getAvailability() {
        return availability;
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
}
