package com.errorocc8.smartstudentbudgettracker.advisor.action;

/**
 * The action response (spec §17.2): separates request processing
 * ({@code ResponseCode}) from the execution outcome ({@code ExecutionStatus}).
 * A response can report that a request was understood (e.g. SUCCESS) while
 * execution remains PENDING or UNKNOWN — these are never collapsed.
 *
 * @param responseCode how the request was processed
 * @param executionStatus the known execution outcome (PENDING when not yet
 *        known; UNKNOWN when a reliable result cannot be determined)
 * @param knownResultReference the original ActionID to query when the status
 *        is UNKNOWN (spec §6.4: do not create a new action because a
 *        response was lost)
 * @param detail known failure/rejection reason, disclosed with the request
 */
public record ActionResponse(ResponseCode responseCode,
        ExecutionStatus executionStatus, String knownResultReference,
        String detail) {

    public ActionResponse {
        if (responseCode == null || executionStatus == null) {
            throw new IllegalArgumentException(
                    "responseCode and executionStatus are required.");
        }
        if (executionStatus == ExecutionStatus.UNKNOWN
                && (knownResultReference == null || knownResultReference.isBlank())) {
            throw new IllegalArgumentException(
                    "An UNKNOWN execution status requires the original ActionID"
                            + " reference for querying (spec §6.4).");
        }
    }

    /** Convenience factory: request understood, execution outcome pending. */
    public static ActionResponse pending(ResponseCode code, String detail) {
        return new ActionResponse(code, ExecutionStatus.PENDING, null, detail);
    }

    /** Convenience factory: terminal execution success. */
    public static ActionResponse success(String detail) {
        return new ActionResponse(ResponseCode.SUCCESS, ExecutionStatus.SUCCESS,
                null, detail);
    }
}
