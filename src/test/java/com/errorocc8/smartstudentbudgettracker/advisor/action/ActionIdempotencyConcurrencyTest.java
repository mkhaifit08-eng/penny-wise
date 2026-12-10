package com.errorocc8.smartstudentbudgettracker.advisor.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

/**
 * CR01-01/CR01-02 corrective tests: ActionID idempotency concurrency safety
 * and original-response replay fidelity.
 */
class ActionIdempotencyConcurrencyTest {

    private static ActionRequest request(String actionId) {
        return new ActionRequest(actionId, "F1", "UPDATE_DEBT_BALANCE",
                "DEBT-0001", "9000.00", "8000.00", true,
                "Updates the outstanding balance after a payment.");
    }

    // ===== CR01-01: dispatcher invoked exactly once per ActionID =====

    @Test
    void concurrentDuplicateDispatchInvokesDispatcherExactlyOnce()
            throws Exception {
        ActionIdempotencyRegistry registry = new ActionIdempotencyRegistry();
        AtomicInteger dispatchCount = new AtomicInteger();
        CountDownLatch release = new CountDownLatch(1);
        OwnerActionDispatcher slowDispatcher = req -> {
            dispatchCount.incrementAndGet();
            try {
                release.await(5, TimeUnit.SECONDS); // hold first dispatch in flight
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return ActionResponse.success("applied once");
        };
        ActionPlanningService service = new ActionPlanningService(registry,
                slowDispatcher, () -> "9000.00");

        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch start = new CountDownLatch(1);
        AtomicReference<ActionResponse>[] results =
                new AtomicReference[4];
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            results[idx] = new AtomicReference<>();
            pool.submit(() -> {
                try {
                    start.await();
                    results[idx].set(service.dispatch(request("ACT-RACE")));
                } catch (Exception e) {
                    results[idx].set(new ActionResponse(
                            ResponseCode.EXECUTION_FAILED,
                            ExecutionStatus.FAILED, null, e.getMessage()));
                }
            });
        }
        start.countDown();
        Thread.sleep(100); // let the first dispatch claim the reservation
        release.countDown();
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));

        assertEquals(1, dispatchCount.get(),
                "CR01-01: the dispatcher must be invoked exactly once per"
                + " ActionID regardless of concurrent duplicates");
        int successCount = 0;
        int inFlightCount = 0;
        for (AtomicReference<ActionResponse> ref : results) {
            ActionResponse response = ref.get();
            assertNotNull(response);
            if (response.executionStatus() == ExecutionStatus.SUCCESS) {
                successCount++;
            }
            if (response.executionStatus() == ExecutionStatus.UNKNOWN) {
                inFlightCount++;
            }
        }
        assertEquals(1, successCount,
                "exactly one request receives the execution result");
        assertEquals(3, inFlightCount,
                "concurrent duplicates are told the execution is in progress"
                + " and to query the original ActionID");
    }

    @Test
    void sequentialDuplicateReplaysOriginalResponseVerbatim() {
        ActionIdempotencyRegistry registry = new ActionIdempotencyRegistry();
        ActionPlanningService service = new ActionPlanningService(registry,
                req -> new ActionResponse(ResponseCode.SUCCESS,
                        ExecutionStatus.SUCCESS, "ACT-77",
                        "F1 applied the balance update."),
                () -> "9000.00");
        ActionResponse original = service.dispatch(request("ACT-77"));
        ActionResponse replay = service.dispatch(request("ACT-77"));
        // CR01-02: verbatim replay of the full original response.
        assertEquals(original.responseCode(), replay.responseCode());
        assertEquals(original.executionStatus(), replay.executionStatus());
        assertEquals(original.detail(), replay.detail());
        assertEquals(original.knownResultReference(), replay.knownResultReference());
    }

    @Test
    void repeatedReplayInvokesDispatcherOnlyOnce() {
        ActionIdempotencyRegistry registry = new ActionIdempotencyRegistry();
        AtomicInteger dispatchCount = new AtomicInteger();
        OwnerActionDispatcher dispatcher = req -> {
            dispatchCount.incrementAndGet();
            return ActionResponse.success("applied");
        };
        ActionPlanningService service = new ActionPlanningService(registry,
                dispatcher, () -> "9000.00");
        service.dispatch(request("ACT-78"));
        service.dispatch(request("ACT-78"));
        service.dispatch(request("ACT-78"));
        assertEquals(1, dispatchCount.get(),
                "repeated replay must not invoke the dispatcher again");
    }

    // ===== Different ActionIDs execute independently =====

    @Test
    void differentActionIdsExecuteIndependently() {
        ActionIdempotencyRegistry registry = new ActionIdempotencyRegistry();
        AtomicInteger dispatchCount = new AtomicInteger();
        OwnerActionDispatcher dispatcher = req -> {
            dispatchCount.incrementAndGet();
            return ActionResponse.success("applied " + req.actionId());
        };
        ActionPlanningService service = new ActionPlanningService(registry,
                dispatcher, () -> "9000.00");
        service.dispatch(request("ACT-A"));
        service.dispatch(request("ACT-B"));
        service.dispatch(request("ACT-C"));
        assertEquals(3, dispatchCount.get(),
                "different ActionIDs are independent executions");
    }

    // ===== Failure behaviour =====

    @Test
    void dispatchFailureReleasesReservationForSafeRetry() {
        ActionIdempotencyRegistry registry = new ActionIdempotencyRegistry();
        OwnerActionDispatcher failingDispatcher = req -> {
            throw new IllegalStateException("owning module unavailable");
        };
        ActionPlanningService service = new ActionPlanningService(registry,
                failingDispatcher, () -> "9000.00");
        assertThrows(IllegalStateException.class,
                () -> service.dispatch(request("ACT-FAIL")));
        assertNull(registry.knownStatus("ACT-FAIL"),
                "a failed pre-outcome dispatch leaves no recorded result");
        // Retry with a now-working dispatcher is possible (spec §6.5: retry
        // permitted when recoverable and safe).
        ActionPlanningService retryService = new ActionPlanningService(registry,
                req -> ActionResponse.success("retried successfully"),
                () -> "9000.00");
        ActionResponse retry = retryService.dispatch(request("ACT-FAIL"));
        assertEquals(ExecutionStatus.SUCCESS, retry.executionStatus());
    }

    @Test
    void idReuseForDifferentChangeStillRejected() {
        ActionIdempotencyRegistry registry = new ActionIdempotencyRegistry();
        OwnerActionDispatcher dispatcher = req -> ActionResponse.success("applied");
        ActionPlanningService service = new ActionPlanningService(registry,
                dispatcher, () -> "9000.00");
        service.dispatch(request("ACT-DUP"));
        ActionRequest different = new ActionRequest("ACT-DUP", "F1",
                "UPDATE_DEBT_BALANCE", "DEBT-0001", "9000.00", "7000.00", true,
                "A different change reusing the same ActionID.");
        assertThrows(IllegalArgumentException.class,
                () -> service.dispatch(different),
                "an ActionID cannot be reused for a different change");
    }

    @Test
    void concurrentDifferentActionIdsAllExecute() throws Exception {
        ActionIdempotencyRegistry registry = new ActionIdempotencyRegistry();
        AtomicInteger dispatchCount = new AtomicInteger();
        OwnerActionDispatcher dispatcher = req -> {
            dispatchCount.incrementAndGet();
            return ActionResponse.success("applied " + req.actionId());
        };
        ActionPlanningService service = new ActionPlanningService(registry,
                dispatcher, () -> "9000.00");
        ExecutorService pool = Executors.newFixedThreadPool(3);
        for (int i = 0; i < 3; i++) {
            final String id = "ACT-PAR-" + i;
            pool.submit(() -> service.dispatch(request(id)));
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        assertEquals(3, dispatchCount.get(),
                "different ActionIDs execute independently under concurrency");
    }
}
