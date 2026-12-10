package com.errorocc8.smartstudentbudgettracker.service;

/**
 * Signals that persisting an accepted AI response to {@code ai_log.txt} failed
 * (D-B: APPROVED WITH COMMENT by Amzar, 7 December 2026).
 *
 * <p>Strictly limited to {@code ai_log.txt} AI response logging failures inside
 * {@code AIHelper.logReply}. Must not be broadened to unrelated logging paths.
 * Extends {@link AIServiceException} so existing callers catching
 * {@code AIServiceException} remain fully backward compatible.</p>
 */
public class AILoggingException extends AIServiceException {

    public AILoggingException(String message) {
        super(message);
    }

    public AILoggingException(String message, Throwable cause) {
        super(message, cause);
    }
}
