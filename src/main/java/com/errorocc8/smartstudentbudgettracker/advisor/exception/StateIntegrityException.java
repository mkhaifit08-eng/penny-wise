package com.errorocc8.smartstudentbudgettracker.advisor.exception;

/**
 * Signals a fail-closed state-integrity failure in Feature 3 persistence or
 * transaction handling: a condition where continuing would risk publishing
 * invalid or unverified state. Examples include a journal append refused in
 * degraded mode, a destination write that could not be verified as durable
 * before the transaction was completed, an allocated identifier colliding
 * with an existing record, and cross-file consistency violations found
 * during recovery.
 *
 * <p>The affected operation must never be reported as successful and prior
 * valid state must be preserved (FEATURE_3_FINANCIAL_ADVISOR.md §6.5, §16.3;
 * INTEGRATION_ARCHITECTURE.md §11.4, invariant 15). The future application
 * boundary (WP-06) catches this type and discloses a truthful not-successful
 * outcome; it must not convert it into a domain status value.</p>
 *
 * <p>Extends {@link IllegalStateException} so existing handlers and tests
 * that catch the JDK type — including the WP-04 fail-closed paths that throw
 * it directly — continue to work unchanged.</p>
 */
public class StateIntegrityException extends IllegalStateException {

    public StateIntegrityException(String message) {
        super(message);
    }

    public StateIntegrityException(String message, Throwable cause) {
        super(message, cause);
    }
}
