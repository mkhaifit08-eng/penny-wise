package com.errorocc8.smartstudentbudgettracker.advisor.storage.codec;

/**
 * Signals that a persisted TXT representation is malformed: an invalid or
 * incomplete escape sequence, an invalid record or header structure, or an
 * unsupported schema version.
 *
 * <p>Checked exception, following the project's established convention
 * ({@code AIServiceException}): a plain {@code Exception} subclass with
 * message and message-plus-cause constructors. Malformed input is never
 * silently discarded or substituted.</p>
 */
public class PersistenceFormatException extends Exception {

    public PersistenceFormatException(String message) {
        super(message);
    }

    public PersistenceFormatException(String message, Throwable cause) {
        super(message, cause);
    }
}
