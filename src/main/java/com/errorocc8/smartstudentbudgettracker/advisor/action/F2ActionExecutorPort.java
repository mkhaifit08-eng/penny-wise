package com.errorocc8.smartstudentbudgettracker.advisor.action;

/**
 * F2 owner-side financial execution seam (WP08-05C AP-03). Feature 3
 * coordinates requests; Feature 2 validates and executes its own financial
 * mutation and returns the authoritative response.
 *
 * <p>Level-1 status: the real F2 action execution contract is
 * PENDING DEPENDENCY (owner: Fawwaz). Production implementations of this
 * port must only be connected when the owner contract is confirmed and
 * verified — test doubles never establish production integration and never
 * simulate successful owner execution as evidence.</p>
 */
public interface F2ActionExecutorPort {

    /**
     * Dispatches one owner-validated financial action to Feature 2.
     *
     * @param request the confirmed, stale-validated action request
     * @return the owner's authoritative response
     */
    ActionResponse dispatch(ActionRequest request);
}
