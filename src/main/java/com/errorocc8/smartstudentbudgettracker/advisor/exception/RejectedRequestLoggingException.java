package com.errorocc8.smartstudentbudgettracker.advisor.exception;

/**
 * Fail-closed exception thrown when writing an audit entry to
 * {@code data/f3_rejected_requests.txt} fails (SG-13, PROP-PROHIB #6/#7).
 *
 * <p>Strictly separate from {@code AIServiceException} and
 * {@code AILoggingException} (D-B: {@code AILoggingException} applies solely to
 * {@code ai_log.txt} response logging failures).</p>
 */
public class RejectedRequestLoggingException extends RuntimeException {

    public RejectedRequestLoggingException(String message) {
        super(message);
    }

    public RejectedRequestLoggingException(String message, Throwable cause) {
        super(message, cause);
    }
}
