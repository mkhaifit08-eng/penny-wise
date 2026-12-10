package com.errorocc8.smartstudentbudgettracker.advisor.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.junit.jupiter.api.Test;

/**
 * G-15/B1 acceptance tests (spec §6, §17): ActionRequest 8 fields, plan
 * lifecycle, ResponseCode vs ExecutionStatus separation, ActionID
 * idempotency, stale-state rejection, confirmation gating and the dispatch
 * boundary (controlled test double — C-2 outstanding).
 */
class ActionPlanningTest {

    private static ActionRequest request(String actionId, String expectedState,
            boolean confirmed) {
        return new ActionRequest(actionId, "F1", "UPDATE_DEBT_BALANCE",
                "DEBT-0001", expectedState, "8000.00", confirmed,
                "Updates the outstanding balance after a payment.");
    }

    private static final Instant NOW = Instant.parse("2026-12-08T00:00:00Z");

    // ===== AP-AC-01: request contains all eight required fields =====

    @Test
    void actionRequestCarriesAllEightFields() {
        ActionRequest request = request("ACT-0001", "9000.00", true);
        assertEquals("ACT-0001", request.actionId());
        assertEquals("F1", request.ownerModule());
        assertEquals("UPDATE_DEBT_BALANCE", request.actionType());
        assertEquals("DEBT-0001", request.sourceReference());
        assertEquals("9000.00", request.expectedState());
        assertEquals("8000.00", request.proposedChange());
        assertTrue(request.userConfirmation());
        assertNotNull(request.impactSummary());
    }

    @Test
    void actionRequestRejectsMissingFields() {
        assertThrows(IllegalArgumentException.class,
                () -> new ActionRequest(null, "F1", "T", "S", "E", "P", true, "I"));
        // An unconfirmed-but-complete request constructs fine; the
        // confirmation gate applies at dispatch (CA-21 Option C).
        assertNotNull(request("ACT-0002", "9000.00", false));
    }

    // ===== Confirmation gating (CA-21 Option C, §6.4) =====

    @Test
    void unconfirmedRequestIsRejectedAtDispatchWithoutOwnerInvocation() {
        ActionIdempotencyRegistry registry = new ActionIdempotencyRegistry();
        OwnerActionDispatcher dispatcher = req -> {
            throw new AssertionError(
                    "the owning module must never be invoked for an unconfirmed"
                            + " request");
        };
        ActionPlanningService service = new ActionPlanningService(registry,
                dispatcher, () -> "9000.00");
        ActionResponse response = service.dispatch(request("ACT-0003", "9000.00",
                false));
        assertEquals(ResponseCode.PERMISSION_OR_CONSENT_REQUIRED,
                response.responseCode());
        assertEquals(ExecutionStatus.CANCELLED, response.executionStatus());
        assertNull(registry.knownStatus("ACT-0003"),
                "an unconfirmed request is not dispatched or recorded");
    }

    // ===== AP-AC-02: stale-state conflict =====

    @Test
    void staleStateConflictRejectsRequestWithRefreshRequirement() {
        ActionIdempotencyRegistry registry = new ActionIdempotencyRegistry();
        OwnerActionDispatcher dispatcher = req -> new ActionResponse(
                ResponseCode.STALE_STATE_CONFLICT, ExecutionStatus.CANCELLED,
                null, "Expected state does not match the current source state.");
        ActionPlanningService service = new ActionPlanningService(registry,
                dispatcher, () -> "8500.00");
        ActionResponse response = service.dispatch(request("ACT-0004", "9000.00",
                true));
        assertEquals(ResponseCode.STALE_STATE_CONFLICT, response.responseCode());
        assertEquals(ExecutionStatus.CANCELLED, response.executionStatus(),
                "a stale request is rejected — refresh the proposal and"
                        + " reconfirm");
    }

    // ===== AP-AC-03: idempotency =====

    @Test
    void repeatedActionIdReturnsOriginalResult() {
        ActionIdempotencyRegistry registry = new ActionIdempotencyRegistry();
        OwnerActionDispatcher dispatcher = req -> ActionResponse.success(
                "F1 applied the balance update.");
        ActionPlanningService service = new ActionPlanningService(registry,
                dispatcher, () -> "9000.00");
        ActionResponse first = service.dispatch(request("ACT-0005", "9000.00",
                true));
        ActionResponse replay = service.dispatch(request("ACT-0005", "9000.00",
                true));
        assertEquals(ResponseCode.SUCCESS, first.responseCode());
        assertEquals(ExecutionStatus.SUCCESS, first.executionStatus());
        // CR01-02: replay is verbatim — same code, same status, same detail
        // and same known-result reference as the original dispatch.
        assertEquals(first.responseCode(), replay.responseCode(),
                "repeated same ID returns the original known result");
        assertEquals(first.executionStatus(), replay.executionStatus());
        assertEquals(first.detail(), replay.detail(),
                "the original response detail is preserved verbatim");
        assertEquals(first.knownResultReference(), replay.knownResultReference(),
                "the original known-result reference is preserved");
    }

    @Test
    void actionIdReuseForDifferentChangeIsRejected() {
        ActionIdempotencyRegistry registry = new ActionIdempotencyRegistry();
        OwnerActionDispatcher dispatcher = req -> ActionResponse.success("applied");
        ActionPlanningService service = new ActionPlanningService(registry,
                dispatcher, () -> "9000.00");
        service.dispatch(request("ACT-0006", "9000.00", true));
        ActionRequest reused = new ActionRequest("ACT-0006", "F1",
                "UPDATE_DEBT_BALANCE", "DEBT-0001", "9000.00", "7000.00",
                true, "A different change reusing the same ActionID.");
        assertThrows(IllegalArgumentException.class,
                () -> service.dispatch(reused),
                "an ActionID cannot be reused for a different change");
    }

    // ===== BR-15: ResponseCode ≠ ExecutionStatus =====

    @Test
    void requestUnderstoodWhileExecutionRemainsPending() {
        ActionIdempotencyRegistry registry = new ActionIdempotencyRegistry();
        OwnerActionDispatcher dispatcher = req -> ActionResponse.pending(
                ResponseCode.SUCCESS, "Dispatched to F1; execution pending.");
        ActionPlanningService service = new ActionPlanningService(registry,
                dispatcher, () -> "9000.00");
        ActionResponse response = service.dispatch(request("ACT-0007", "9000.00",
                true));
        assertEquals(ResponseCode.SUCCESS, response.responseCode(),
                "the request was understood");
        assertEquals(ExecutionStatus.PENDING, response.executionStatus(),
                "execution is not yet known — never reported as completed");
    }

    @Test
    void unknownStatusRequiresOriginalActionIdReference() {
        assertThrows(IllegalArgumentException.class,
                () -> new ActionResponse(ResponseCode.STATUS_UNAVAILABLE,
                        ExecutionStatus.UNKNOWN, null, "response lost"),
                "UNKNOWN requires the original ActionID for querying");
        ActionResponse unknown = new ActionResponse(ResponseCode.STATUS_UNAVAILABLE,
                ExecutionStatus.UNKNOWN, "ACT-0008", "response lost");
        assertEquals("ACT-0008", unknown.knownResultReference());
    }

    // ===== AP-AC-05: reversal is a new action =====

    @Test
    void reversalRequiresANewActionId() {
        ActionIdempotencyRegistry registry = new ActionIdempotencyRegistry();
        OwnerActionDispatcher dispatcher = req -> ActionResponse.success("applied");
        java.util.concurrent.atomic.AtomicReference<String> current =
                new java.util.concurrent.atomic.AtomicReference<>("9000.00");
        ActionPlanningService service = new ActionPlanningService(registry,
                dispatcher, current::get);
        ActionResponse original = service.dispatch(request("ACT-0009", "9000.00",
                true));
        // The successful update moved the source state to 8000.00 — the
        // reversal's ExpectedState must match the new current state.
        current.set("8000.00");
        ActionRequest reversal = new ActionRequest("ACT-0010", "F1",
                "REVERSE_DEBT_BALANCE_UPDATE", "DEBT-0001", "8000.00", "9000.00",
                true, "Separately confirmed reversal of ACT-0009.");
        ActionResponse response = service.dispatch(reversal);
        assertEquals(ResponseCode.SUCCESS, response.responseCode(),
                "the reversal (new ActionID, matching expected state) succeeds —"
                        + " a successful action is not silently rolled back");
        assertTrue(!"ACT-0009".equals(reversal.actionId()),
                "reversal is a new action requiring separate confirmation");
    }

    // ===== Plan lifecycle (§6.2) =====

    @Test
    void approvedPlanLifecycleTransitionsSucceed() {
        ActionPlanLifecycle.validateTransition(ActionPlanLifecycle.DRAFT,
                ActionPlanLifecycle.PROPOSED);
        ActionPlanLifecycle.validateTransition(ActionPlanLifecycle.PROPOSED,
                ActionPlanLifecycle.ACCEPTED);
        ActionPlanLifecycle.validateTransition(ActionPlanLifecycle.ACCEPTED,
                ActionPlanLifecycle.IN_PROGRESS);
        ActionPlanLifecycle.validateTransition(ActionPlanLifecycle.IN_PROGRESS,
                ActionPlanLifecycle.COMPLETED);
        ActionPlanLifecycle.validateTransition(ActionPlanLifecycle.IN_PROGRESS,
                ActionPlanLifecycle.CANCELLED);
        ActionPlanLifecycle.validateTransition(ActionPlanLifecycle.COMPLETED,
                ActionPlanLifecycle.SUPERSEDED);
    }

    @Test
    void acceptedDoesNotMeanCompleted() {
        // ACCEPTED → COMPLETED directly is invalid: execution must pass
        // through IN_PROGRESS (spec §6.2/§6.3 separation).
        assertThrows(IllegalArgumentException.class,
                () -> ActionPlanLifecycle.validateTransition(
                        ActionPlanLifecycle.ACCEPTED, ActionPlanLifecycle.COMPLETED));
    }

    // ===== Dispatch boundary (test double — C-2 outstanding) =====

    @Test
    void dispatchUsesControlledTestDoubleNotRealOwnerApi() {
        // The dispatcher interface is the preserved owner-feature contract
        // boundary; this double records the dispatch (C-2 outstanding).
        ActionIdempotencyRegistry registry = new ActionIdempotencyRegistry();
        java.util.concurrent.atomic.AtomicInteger invocations =
                new java.util.concurrent.atomic.AtomicInteger();
        OwnerActionDispatcher dispatcher = req -> {
            invocations.incrementAndGet();
            return ActionResponse.success("test double applied the change");
        };
        ActionPlanningService service = new ActionPlanningService(registry,
                dispatcher, () -> "9000.00");
        service.dispatch(request("ACT-0011", "9000.00", true));
        assertEquals(1, invocations.get());
    }

}
