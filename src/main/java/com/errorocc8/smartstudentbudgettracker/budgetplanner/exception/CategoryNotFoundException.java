package com.errorocc8.smartstudentbudgettracker.budgetplanner.exception;

/** Thrown when a referenced Budget Category does not exist. */
public class CategoryNotFoundException extends BudgetPlannerException {

    public CategoryNotFoundException(String categoryId) {
        super("Budget category not found: " + categoryId);
    }
}
