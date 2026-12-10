
package com.errorocc8.smartstudentbudgettracker.budgetplanner.exception;

/** Thrown when a referenced Budget Period does not exist. */
public class BudgetPeriodNotFoundException extends BudgetPlannerException {

    public BudgetPeriodNotFoundException(String periodId) {
        super("Budget period not found: " + periodId);
    }
}
