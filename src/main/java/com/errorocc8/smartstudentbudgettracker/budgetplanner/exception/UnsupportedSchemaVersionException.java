
package com.errorocc8.smartstudentbudgettracker.budgetplanner.exception;

/** Thrown when a TXT data file carries a schema version outside the supported set. */
public class UnsupportedSchemaVersionException extends BudgetPlannerException {

    public UnsupportedSchemaVersionException(String file, int found) {
        super("Unsupported schema version " + found + " in " + file + " (supported: 1)");
    }
}
