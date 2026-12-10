package com.errorocc8.smartstudentbudgettracker.budgetplanner.exception;

/** Thrown on invalid input: non-monetary values, percentage sums exceeding 100%, empty names. */
public class ValidationException extends BudgetPlannerException {

    public ValidationException(String message) {
        super(message);
    }
}
