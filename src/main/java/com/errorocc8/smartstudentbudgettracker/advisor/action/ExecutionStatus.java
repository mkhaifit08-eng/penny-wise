package com.errorocc8.smartstudentbudgettracker.advisor.action;

/**
 * The ExecutionStatus contract (spec §6.3/§17.2): the execution outcome of
 * one action. Deliberately separate from {@link ResponseCode} (BR-15).
 */
public enum ExecutionStatus {
    PENDING,
    SUCCESS,
    FAILED,
    CANCELLED,
    UNKNOWN
}
