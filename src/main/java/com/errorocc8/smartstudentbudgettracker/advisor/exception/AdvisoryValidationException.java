package com.errorocc8.smartstudentbudgettracker.advisor.exception;

/**
 * Signals that input arriving from outside the Feature 3 boundary — a GUI
 * request or an action request — failed validation before it could be
 * converted into a domain object.
 *
 * <p>Scope: external input only. Internal domain invariant violations raised
 * by the WP-02 value objects remain plain {@link IllegalArgumentException}
 * and are not wrapped at the source; the future application/presentation
 * boundary (WP-06) converts external-input failures into this type so the
 * facade can return a validation-error result object instead of leaking JDK
 * exception types (FEATURE_3_FINANCIAL_ADVISOR.md §16.3, §17.2
 * VALIDATION_ERROR; FEATURE_3_ARCHITECTURE.md §10.1).</p>
 *
 * <p>Extends {@link IllegalArgumentException} so existing handlers and tests
 * that catch the JDK type continue to work unchanged.</p>
 *
 * <p>This exception never represents missing, insufficient, not-applicable or
 * stale evidence: those are domain status values (AvailabilityStatus,
 * DomainStatus, FhsStatus) and must never become exceptions (approved
 * specification §19.2, BR-06).</p>
 */
public class AdvisoryValidationException extends IllegalArgumentException {

    public AdvisoryValidationException(String message) {
        super(message);
    }

    public AdvisoryValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
