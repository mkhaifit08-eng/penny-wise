package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import java.math.BigDecimal;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;

/**
 * The outcome of the shared Monthly Normalised Recurring Income component.
 *
 * <p>Invariants (F3-TD-01 §2.2, spec §3.2/§3.3/§19.1): a present monthly
 * amount requires eligibility {@code AVAILABLE}. An observed MNRI of
 * RM0.00 is a valid {@code AVAILABLE} result — zero is observed data,
 * distinct from a missing or unestablishable MNRI (spec §19.1 "do not
 * treat absent, zero and insufficient as the same state") — and F3-TD-01
 * §2.2 records that a monthly amount that is <em>absent or zero</em> makes
 * DCRI and ODTI INSUFFICIENT_DATA downstream, never a zero-ratio result.
 * Exclusions applied (one-off income, refunds, savings interest, internal
 * transfers) and provenance are retained. Provenance uses a plain array
 * with a separate counter.</p>
 */
public final class MnriResult {

    private final BigDecimal monthlyAmount;
    private final AvailabilityStatus eligibility;
    private final int observationCount;
    private final String exclusionsApplied;
    private final SourceReference[] sources;
    private final int sourceCount;

    /**
     * Creates an MNRI result.
     *
     * @param monthlyAmount the normalised monthly recurring income; must be
     *        non-null and non-negative exactly when eligibility is AVAILABLE
     *        — an observed zero is valid and distinct from unavailable
     *        evidence
     * @param eligibility the MNRI eligibility status; required
     * @param observationCount the number of recurring-income observations
     *        used; must be zero when not AVAILABLE
     * @param exclusionsApplied the exclusions applied to the income evidence
     *        (e.g. one-off income, refunds); required
     * @param sources provenance references; may be null when none
     * @throws IllegalArgumentException on any invariant violation, including
     *         a null or negative AVAILABLE amount, a value on a
     *         non-AVAILABLE result, or observations on a non-AVAILABLE result
     */
    public MnriResult(BigDecimal monthlyAmount, AvailabilityStatus eligibility,
            int observationCount, String exclusionsApplied, SourceReference[] sources) {
        if (eligibility == null) {
            throw new IllegalArgumentException("eligibility is required.");
        }
        if (exclusionsApplied == null || exclusionsApplied.isBlank()) {
            throw new IllegalArgumentException("exclusionsApplied is required.");
        }
        if (eligibility == AvailabilityStatus.AVAILABLE) {
            if (monthlyAmount == null || monthlyAmount.signum() < 0) {
                throw new IllegalArgumentException(
                        "An AVAILABLE MNRI result requires a non-negative monthly amount"
                                + " (zero is a valid observation, spec §19.1).");
            }
            if (observationCount < 3 || observationCount > 6) {
                throw new IllegalArgumentException(
                        "An AVAILABLE MNRI result requires 3–6 observations, got "
                                + observationCount + ".");
            }
        } else {
            if (monthlyAmount != null) {
                throw new IllegalArgumentException(
                        "A " + eligibility + " MNRI result must not carry a monthly amount.");
            }
            if (observationCount != 0) {
                throw new IllegalArgumentException(
                        "A " + eligibility + " MNRI result must not carry observations.");
            }
        }
        this.monthlyAmount = monthlyAmount;
        this.eligibility = eligibility;
        this.observationCount = observationCount;
        this.exclusionsApplied = exclusionsApplied;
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

    /**
     * @return the normalised monthly recurring income or null; an observed
     *         zero is valid AVAILABLE data (distinct from a null,
     *         non-AVAILABLE result) — either way, zero or absent, DCRI and
     *         ODTI must be INSUFFICIENT_DATA downstream (F3-TD-01 §2.2)
     */
    public BigDecimal getMonthlyAmount() {
        return monthlyAmount;
    }

    /** @return the MNRI eligibility status */
    public AvailabilityStatus getEligibility() {
        return eligibility;
    }

    /** @return the number of observations used, zero when not AVAILABLE */
    public int getObservationCount() {
        return observationCount;
    }

    /** @return the exclusions applied to the income evidence */
    public String getExclusionsApplied() {
        return exclusionsApplied;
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
