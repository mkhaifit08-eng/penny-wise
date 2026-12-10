
package com.errorocc8.smartstudentbudgettracker.budgetplanner.exception;

/**
 * Base exception for all Feature 2 — Budget Planner business errors.
 * Application-specific custom exceptions are recommended when justified by
 * meaningful error conditions (WIX1002_PROJECT_GUIDELINES).
 */
public class BudgetPlannerException extends RuntimeException {

    public BudgetPlannerException(String message) {
        super(message);
    }

    public BudgetPlannerException(String message, Throwable cause) {
        super(message, cause);
    }
}
