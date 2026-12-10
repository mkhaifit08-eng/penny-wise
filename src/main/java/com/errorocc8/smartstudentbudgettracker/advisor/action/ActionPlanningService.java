package com.errorocc8.smartstudentbudgettracker.advisor.action;

import java.util.function.Supplier;

/**
 * The F3-side action dispatch coordination service (spec §6.4/§6.5): gates
 * unconfirmed requests, verifies source state before dispatch (stale-state
 * rejection), reserves the ActionID atomically (CR01-01 — the dispatcher is
 * invoked at most once per ActionID), delegates execution to the owning
 * module through the {@link OwnerActionDispatcher} boundary, and records the
 * full original response for verbatim replay (CR01-02).
 *
 * <p>Failure/rejection discipline (spec §6.5): execution failure is
 * disclosed with the known reason; the system never claims success when the
 * outcome is unknown; rejection is respected without repeated pressure; a
 * failed reservation is released so a retry is possible only when safe.</p>
 */
public final class ActionPlanningService {

    private final ActionIdempotencyRegistry registry;
    private final OwnerActionDispatcher dispatcher;
    private final Supplier<String> currentSourceState;

    /**
     * @param registry the idempotency registry (atomic ActionID reservation)
     * @param dispatcher the owner-module dispatch boundary (test doubles in
     *        tests; production implementations arrive with C-2)
     * @param currentSourceState supplies the current source value for
     *        stale-state verification against the request's ExpectedState
     */
    public ActionPlanningService(ActionIdempotencyRegistry registry,
            OwnerActionDispatcher dispatcher, Supplier<String> currentSourceState) {
        if (registry == null || dispatcher == null || currentSourceState == null) {
            throw new IllegalArgumentException("registry, dispatcher and"
                    + " currentSourceState are required.");
        }
        this.registry = registry;
        this.dispatcher = dispatcher;
        this.currentSourceState = currentSourceState;
    }

    /**
     * Coordinates one action request (spec §6.4/§6.5):
     *
     * <ol>
     *   <li>confirmation gate — an unconfirmed request is rejected with
     *       PERMISSION_OR_CONSENT_REQUIRED without invoking the owning
     *       module (CA-21 Option C);</li>
     *   <li>stale-state verification — a mismatch between ExpectedState and
     *       the current source value is rejected with STALE_STATE_CONFLICT;</li>
     *   <li>atomic ActionID reservation (CR01-01) — concurrent duplicates
     *       never dispatch twice;</li>
     *   <li>dispatch — the owning module validates and applies the change;</li>
     *   <li>outcome recording — the full response is retained for verbatim
     *       replay (CR01-02); a pre-outcome dispatch failure releases the
     *       reservation so a safe retry remains possible.</li>
     * </ol>
     *
     * @param request the action request
     * @return the response; never fabricated as SUCCESS when the outcome is
     *         unknown
     */
    public ActionResponse dispatch(ActionRequest request) {
        if (!request.userConfirmation()) {
            return new ActionResponse(
                    ResponseCode.PERMISSION_OR_CONSENT_REQUIRED,
                    ExecutionStatus.CANCELLED, null,
                    "User confirmation in the owning module is required before"
                    + " this data-changing action (CA-21 Option C, spec"
                    + " §6.4).");
        }
        String current = currentSourceState.get();
        if (!request.expectedState().equals(current)) {
            return new ActionResponse(
                    ResponseCode.STALE_STATE_CONFLICT,
                    ExecutionStatus.CANCELLED, null,
                    "Expected state " + request.expectedState()
                    + " does not match the current source state " + current
                    + "; refresh the proposal and reconfirm (spec §6.4).");
        }

        // CR01-01: atomic reservation before any dispatch — the reservation,
        // the in-flight check and the completed-replay lookup happen in one
        // synchronized registry critical section.
        ActionIdempotencyRegistry.Reservation reservation =
                registry.reserve(request.actionId(), fingerprintOf(request));
        if (reservation.getOutcome()
                == ActionIdempotencyRegistry.ReservationOutcome.COMPLETED) {
            // Completed execution: replay the original response verbatim
            // (CR01-02).
            return reservation.getCompletedResponse();
        }
        if (reservation.getOutcome()
                == ActionIdempotencyRegistry.ReservationOutcome.IN_FLIGHT) {
            // An identical ActionID dispatch is already in progress: this
            // concurrent duplicate must not dispatch again.
            return new ActionResponse(ResponseCode.STATUS_UNAVAILABLE,
                    ExecutionStatus.UNKNOWN, reservation.getActionId(),
                    "An identical ActionID execution is in progress; query the"
                    + " original ActionID instead of dispatching again"
                    + " (spec §6.4).");
        }

        try {
            ActionResponse response = dispatcher.dispatch(request);
            registry.complete(request.actionId(), response);
            return response;
        } catch (RuntimeException dispatchFailure) {
            // Dispatch failed before the owning module recorded an outcome:
            // release the reservation so a safe retry remains possible
            // (spec §6.5), and disclose the failure.
            registry.release(request.actionId());
            throw dispatchFailure;
        }
    }

    private static String fingerprintOf(ActionRequest request) {
        return request.ownerModule() + "|" + request.actionType() + "|"
                + request.sourceReference() + "|" + request.expectedState() + "|"
                + request.proposedChange() + "|"
                + (request.userConfirmation() ? "confirmed" : "unconfirmed");
    }
}
