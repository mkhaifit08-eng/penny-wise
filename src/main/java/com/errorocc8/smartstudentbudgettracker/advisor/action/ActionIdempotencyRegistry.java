package com.errorocc8.smartstudentbudgettracker.advisor.action;

/**
 * Tracks cross-module action results with ActionID idempotency (spec §6.4,
 * BR-14): one ActionID represents one execution.
 *
 * <p>CR01-01 concurrency model: the registry is synchronized end-to-end.
 * {@link #reserve(String, String)} atomically claims an ActionID — the first
 * caller receives the right to execute; concurrent duplicate callers receive
 * {@code null} (meaning: the same-ID execution is already in flight and must
 * not dispatch again) or the recorded original result when execution has
 * completed. The dispatcher is therefore invoked at most once per ActionID.
 * The service combines reservation with dispatch, so dispatch can never
 * precede the reservation.</p>
 *
 * <p>CR01-02 replay fidelity: the FULL original {@link ActionResponse} is
 * retained (code, status, known-result reference and detail) and replayed
 * verbatim — not reconstructed from status fields.</p>
 *
 * <p>Storage: parallel plain arrays with separate counters (no Java
 * Collections). All registry methods are synchronized on a single monitor;
 * the array bookkeeping is confined to that monitor.</p>
 */
public final class ActionIdempotencyRegistry {

    private final Object monitor = new Object();
    private String[] actionIds;
    private String[] requestFingerprints;
    private ActionResponse[] responses;
    private boolean[] inFlight;
    private int count;

    public ActionIdempotencyRegistry() {
        this.actionIds = new String[16];
        this.requestFingerprints = new String[16];
        this.responses = new ActionResponse[16];
        this.inFlight = new boolean[16];
        this.count = 0;
    }

    /** The reservation outcome (CR01-01). */
    public enum ReservationOutcome {
        /** Fresh reservation granted — the caller must dispatch. */
        RESERVED,
        /** Identical-ID execution is in flight — the caller must not dispatch. */
        IN_FLIGHT,
        /** Completed — replay the recorded response verbatim (CR01-02). */
        COMPLETED
    }

    /**
     * Atomically reserves an ActionID (CR01-01). The reservation, the
     * in-flight check and the completed-replay lookup happen inside one
     * synchronized critical section, so a concurrent duplicate can never
     * dispatch while the first execution is in flight.
     *
     * @param actionId the ActionID
     * @param fingerprint the request-content fingerprint
     * @return the reservation outcome; when {@code COMPLETED}, the recorded
     *         original response is returned for verbatim replay
     * @throws IllegalArgumentException when the same ActionID is reused for a
     *         different request content
     */
    public Reservation reserve(String actionId, String fingerprint) {
        synchronized (monitor) {
            for (int i = 0; i < count; i++) {
                if (actionIds[i].equals(actionId)) {
                    if (!requestFingerprints[i].equals(fingerprint)) {
                        throw new IllegalArgumentException(
                                "ActionID " + actionId
                                + " cannot be reused for a different change"
                                + " (spec §6.4: one ActionID represents one"
                                + " execution).");
                    }
                    if (inFlight[i]) {
                        return new Reservation(ReservationOutcome.IN_FLIGHT,
                                null, actionId);
                    }
                    if (responses[i] == null) {
                        // CR01-01 failure-release tombstone: the previous
                        // attempt failed before any outcome was recorded.
                        // Re-grant the reservation so a safe retry can
                        // proceed (spec §6.5); the ID/fingerprint tombstone
                        // still rejects reuse for a different change.
                        inFlight[i] = true;
                        return new Reservation(ReservationOutcome.RESERVED,
                                null, actionId);
                    }
                    return new Reservation(ReservationOutcome.COMPLETED,
                            responses[i], actionId);
                }
            }
            if (count == actionIds.length) {
                actionIds = java.util.Arrays.copyOf(actionIds, count * 2);
                requestFingerprints =
                        java.util.Arrays.copyOf(requestFingerprints, count * 2);
                responses = java.util.Arrays.copyOf(responses, count * 2);
                inFlight = java.util.Arrays.copyOf(inFlight, count * 2);
            }
            actionIds[count] = actionId;
            requestFingerprints[count] = fingerprint;
            responses[count] = null;
            inFlight[count] = true;
            count++;
            return new Reservation(ReservationOutcome.RESERVED, null, actionId);
        }
    }

    /** The reservation result (CR01-01). */
    public static final class Reservation {
        private final ReservationOutcome outcome;
        private final ActionResponse completedResponse;
        private final String actionId;

        Reservation(ReservationOutcome outcome, ActionResponse completedResponse,
                String actionId) {
            this.outcome = outcome;
            this.completedResponse = completedResponse;
            this.actionId = actionId;
        }

        public ReservationOutcome getOutcome() {
            return outcome;
        }

        /** @return the recorded response; non-null only when COMPLETED */
        public ActionResponse getCompletedResponse() {
            return completedResponse;
        }

        public String getActionId() {
            return actionId;
        }
    }

    /**
     * @param actionId the ActionID to query
     * @return true when an identical-ID execution is currently in flight
     *         (reserved but not completed)
     */
    public boolean isInFlight(String actionId) {
        synchronized (monitor) {
            for (int i = 0; i < count; i++) {
                if (actionIds[i].equals(actionId) && inFlight[i]) {
                    return true;
                }
            }
            return false;
        }
    }

    /**
     * Records the outcome of a completed dispatch (CR01-02: the full
     * response is retained for verbatim replay).
     *
     * @param actionId the ActionID (must have been reserved and still in flight)
     * @param response the outcome reported by the owning module
     */
    public void complete(String actionId, ActionResponse response) {
        synchronized (monitor) {
            for (int i = 0; i < count; i++) {
                if (actionIds[i].equals(actionId)) {
                    responses[i] = response;
                    inFlight[i] = false;
                    return;
                }
            }
            throw new IllegalArgumentException(
                    "complete() called for an ActionID that was not reserved: "
                    + actionId + ".");
        }
    }

    /**
     * Releases an in-flight reservation when the dispatch failed before the
     * owning module recorded any outcome (spec §6.5: retry permitted only
     * when recoverable and safe, with idempotency protection). The failed
     * attempt leaves no recorded result.
     *
     * @param actionId the ActionID to release
     */
    public void release(String actionId) {
        synchronized (monitor) {
            for (int i = 0; i < count; i++) {
                if (actionIds[i].equals(actionId) && inFlight[i]) {
                    inFlight[i] = false;
                    responses[i] = null;
                    // Keep the ID/fingerprint tombstone so a later attempt
                    // with different content is still rejected.
                    return;
                }
            }
        }
    }

    /**
     * @param actionId the ActionID to query
     * @return the recorded execution status, or null when the ActionID is
     *         unknown or still in flight (the caller treats the result as
     *         not yet known — never as success)
     */
    public ExecutionStatus knownStatus(String actionId) {
        synchronized (monitor) {
            for (int i = 0; i < count; i++) {
                if (actionIds[i].equals(actionId) && !inFlight[i]
                        && responses[i] != null) {
                    return responses[i].executionStatus();
                }
            }
            return null;
        }
    }

    /** @return the number of tracked ActionIDs */
    public int trackedCount() {
        synchronized (monitor) {
            return count;
        }
    }
}
