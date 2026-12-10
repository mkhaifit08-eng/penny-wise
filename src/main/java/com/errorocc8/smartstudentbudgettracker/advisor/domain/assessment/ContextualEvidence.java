package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import java.math.BigDecimal;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;

/**
 * The result of one context-only indicator (Spending Trend, ESA, NCF, ABC).
 *
 * <p>Invariants (F3-TD-01 §2.2): context-only indicators never carry a
 * calibrated score. When availability is {@code AVAILABLE}, {@code value}
 * holds the computed numeric result <em>where one applies</em> — a
 * qualitative AVAILABLE indicator such as Spending Trend legitimately
 * carries a null value with its description — and {@code description}
 * carries the human-readable interpretation. When availability is not
 * {@code AVAILABLE}, the value must be absent (no computed numeric result
 * exists for unavailable evidence) and the description carries the
 * availability explanation. Source provenance is retained in every
 * state.</p>
 */
public final class ContextualEvidence {

    private final IndicatorCode indicator;
    private final BigDecimal value;
    private final String description;
    private final AvailabilityStatus availability;
    private final SourceReference[] sources;
    private final int sourceCount;

    /**
     * Creates a contextual evidence record.
     *
     * @param indicator the context-only indicator this evidence belongs to
     * @param value the computed numeric result; must be null exactly when
     *        availability is not AVAILABLE
     * @param description human-readable interpretation or, when not
     *        AVAILABLE, the availability explanation; required
     * @param availability the availability of the underlying evidence
     * @param sources provenance references; may be null when none
     * @throws IllegalArgumentException if indicator or availability is null,
     *         the indicator is calibrated, the description is null or blank,
     *         a value/availability inconsistency exists, or a source is null
     */
    public ContextualEvidence(IndicatorCode indicator, BigDecimal value, String description,
            AvailabilityStatus availability, SourceReference[] sources) {
        if (indicator == null || availability == null) {
            throw new IllegalArgumentException("indicator and availability are required.");
        }
        if (indicator.isCalibrated()) {
            throw new IllegalArgumentException(
                    indicator + " is calibrated and must not produce ContextualEvidence.");
        }
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("description is required.");
        }
        if (availability == AvailabilityStatus.AVAILABLE) {
            // Negative values are permitted: Net Cash Flow may legitimately be negative.
        } else if (value != null) {
            throw new IllegalArgumentException(
                    "A " + availability + " contextual evidence record must not carry a value.");
        }
        this.indicator = indicator;
        this.value = value;
        this.description = description;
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

    /** @return the context-only indicator this evidence belongs to */
    public IndicatorCode getIndicator() {
        return indicator;
    }

    /**
     * @return the computed numeric result or null when not AVAILABLE or
     *         purely qualitative
     */
    public BigDecimal getValue() {
        return value;
    }

    /** @return the human-readable interpretation or availability explanation */
    public String getDescription() {
        return description;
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
