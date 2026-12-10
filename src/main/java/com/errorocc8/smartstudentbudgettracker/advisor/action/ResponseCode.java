package com.errorocc8.smartstudentbudgettracker.advisor.action;

/**
 * The ResponseCode contract (spec §17.2, BR-15): how a request was
 * *processed*. Deliberately separate from {@link ExecutionStatus}, which
 * tracks the *execution outcome* — a response can report that a request was
 * understood while execution remains PENDING or UNKNOWN.
 */
public enum ResponseCode {
    SUCCESS,
    VALIDATION_ERROR,
    NOT_FOUND,
    INSUFFICIENT_DATA,
    PERMISSION_OR_CONSENT_REQUIRED,
    STALE_STATE_CONFLICT,
    EXECUTION_FAILED,
    STATUS_UNAVAILABLE
}
