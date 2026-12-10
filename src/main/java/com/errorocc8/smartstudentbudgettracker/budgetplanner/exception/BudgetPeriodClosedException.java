package com.errorocc8.smartstudentbudgettracker.budgetplanner.exception;

/** Thrown when an edit is attempted on a CLOSED budget period. */
public class BudgetPeriodClosedException extends BudgetPlannerException {

    public BudgetPeriodClosedException(String periodId) {
        super("Budget period is closed and can no longer be edited: " + periodId);
    }
}
