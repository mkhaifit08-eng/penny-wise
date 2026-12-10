package com.errorocc8.smartstudentbudgettracker.advisor.integration;

/**
 * Source availability as observed at the retrieval boundary, following the
 * vocabulary of CROSS_FEATURE_DATA_CONTRACTS §2.4.
 *
 * <p>This vocabulary is deliberately separate from the domain
 * {@link com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus
 * AvailabilityStatus}: {@code UNAVAILABLE} is a retrieval-level condition
 * (source unreachable, unknown period, incomplete underlying data) with no
 * domain equivalent. It is never converted to zero or to a success outcome;
 * where a domain status is required, the conversion happens exactly once,
 * at {@code AssessmentInput} construction, under the WP-05 propagation
 * contract, with the reason preserved.</p>
 */
public enum SourceAvailability {
    /** Validated source information was retrieved. */
    AVAILABLE,
    /** No source record exists for the requested scope; never a zero value. */
    MISSING,
    /** Source exists but does not meet the owner's completeness criteria. */
    INSUFFICIENT,
    /** Source exists but is not current enough; excluded until revalidated. */
    STALE,
    /** The source could not be reached or the requested scope is unknown. */
    UNAVAILABLE,
    /** No applicable source exists for the requested scope. */
    NOT_APPLICABLE
}
