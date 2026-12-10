

package com.errorocc8.smartstudentbudgettracker.budgetplanner.exception;

/**
 * Thrown when the shared id_counters.txt resource cannot be read or
 * incremented. Feature 2 must fail fast: it cannot safely allocate stable,
 * non-reused identifiers without the counter.
 */
public class IdCounterUnavailableException extends BudgetPlannerException {

    public IdCounterUnavailableException(String message) {
        super(message);
    }

    public IdCounterUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
