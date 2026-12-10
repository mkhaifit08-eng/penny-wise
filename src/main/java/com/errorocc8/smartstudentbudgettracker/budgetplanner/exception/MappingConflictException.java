

package com.errorocc8.smartstudentbudgettracker.budgetplanner.exception;

/**
 * Thrown when a Transaction Category would map to two active Budget
 * Categories at once (CM-02: one transaction category maps to at most one
 * active budget category, BR-18).
 */
public class MappingConflictException extends BudgetPlannerException {

    public MappingConflictException(String transactionCategoryId) {
        super("Transaction category already maps to an active budget category: " + transactionCategoryId);
    }
}
