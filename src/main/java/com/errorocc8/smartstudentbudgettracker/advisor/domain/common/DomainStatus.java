package com.errorocc8.smartstudentbudgettracker.advisor.domain.common;

/**
 * Assessment status of one Financial Health Score domain.
 *
 * <p>Values per the approved Feature 3 specification §3.5 and F3-TD-01 §2.1.
 * Distinct from the overall FHS status carried by {@code FhsStatus}; the two
 * sets are not interchangeable (specification §19.2).</p>
 */
public enum DomainStatus {
    /** All applicable indicators of the domain were assessed. */
    ASSESSED,
    /** Domain-specific minimum requirements were met with partial coverage. */
    PROVISIONAL,
    /** Required evidence is missing or incomplete beyond domain minimums. */
    INSUFFICIENT_DATA,
    /** No relevant indicator applies to the user's circumstances. */
    NOT_APPLICABLE,
    /** Source evidence exists but is not current enough for assessment. */
    STALE
}
