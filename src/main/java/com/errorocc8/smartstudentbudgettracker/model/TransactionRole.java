package com.errorocc8.smartstudentbudgettracker.model;

/**
 * Identifies the purpose of an Income transaction. The initial transaction
 * slice creates STANDARD transactions; special roles are implemented with
 * their own validation and reference data in later slices.
 */
public enum TransactionRole {
    STANDARD,
    REFUND,
    SAVINGS_INTEREST
}
