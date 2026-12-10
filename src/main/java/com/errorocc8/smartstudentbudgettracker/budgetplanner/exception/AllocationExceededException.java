package com.errorocc8.smartstudentbudgettracker.budgetplanner.exception;

/**
 * Thrown when an allocation would exceed the eligible income available
 * (BR-04: allocation cannot exceed actual eligible income available).
 */
public class AllocationExceededException extends BudgetPlannerException {

    public AllocationExceededException(String message) {
        super(message);
    }
}
