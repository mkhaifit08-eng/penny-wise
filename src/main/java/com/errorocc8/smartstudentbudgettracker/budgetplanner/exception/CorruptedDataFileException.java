

package com.errorocc8.smartstudentbudgettracker.budgetplanner.exception;

/**
 * Thrown when a TXT data file is corrupted (bad header, malformed record,
 * invalid escape). The original file must never be silently overwritten.
 */
public class CorruptedDataFileException extends BudgetPlannerException {

    public CorruptedDataFileException(String message) {
        super(message);
    }

    public CorruptedDataFileException(String message, Throwable cause) {
        super(message, cause);
    }
}
