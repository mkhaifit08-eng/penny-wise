package com.errorocc8.smartstudentbudgettracker.advisor.domain.common;

/**
 * Overall Financial Health Score status.
 *
 * <p>Per the approved Feature 3 specification §3.5: all four FHS domains
 * eligible gives {@code ASSESSED}; exactly two or three eligible domains gives
 * {@code PROVISIONAL}; fewer than two eligible domains produces no overall
 * FHS. {@code NOT_PRODUCED} is the internal Java representation of that last
 * approved outcome. It is retained as a {@code PROPOSED} technical
 * representation (Architecture v1.0 §10.2, F3-TD-01 §2.1): the observable
 * outcome "no FHS is produced" is approved; this enum value is the explicit,
 * non-null representation of it. It is not a {@code DomainStatus} value.</p>
 */
public enum FhsStatus {
    /** All four FHS domains are eligible. */
    ASSESSED,
    /** Exactly two or three FHS domains are eligible. */
    PROVISIONAL,
    /** Fewer than two FHS domains are eligible: no overall FHS is produced. */
    NOT_PRODUCED
}
