package com.errorocc8.smartstudentbudgettracker.advisor.domain.common;

/**
 * Availability of a single piece of assessment evidence or an indicator result.
 *
 * <p>Values per the approved Feature 3 specification §19.2 and F3-TD-01 §2.1.
 * {@code SOURCE_MODIFIED} and {@code SOURCE_DELETED} are deliberately absent:
 * they are owner-owned source-record statuses carried on {@code SourceReference},
 * never availability states (status-group separation, contracts §8.2/§8.4).</p>
 */
public enum AvailabilityStatus {
    /** Evidence is present, current and valid for use. */
    AVAILABLE,
    /** No evidence exists for the item. */
    MISSING,
    /** Evidence exists but is incomplete or insufficient for the calculation. */
    INSUFFICIENT,
    /** The indicator does not apply to the user's circumstances. */
    NOT_APPLICABLE,
    /** Evidence exists but is not current enough for present assessment. */
    STALE
}
