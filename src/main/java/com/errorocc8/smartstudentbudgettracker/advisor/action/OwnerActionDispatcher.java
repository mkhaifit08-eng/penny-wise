package com.errorocc8.smartstudentbudgettracker.advisor.action;

/**
 * The F3-side dispatch boundary for cross-module actions (spec §6.4, CA-21
 * Option C): the owning module performs final validation and applies the
 * change to its own data; Feature 3 coordinates and dispatches.
 *
 * <p>Feature 3 must not fabricate execution results: the dispatcher returns
 * whatever the owning module reports, including PENDING/UNKNOWN. Production
 * implementations arrive when the owner-feature APIs are available (C-2 /
 * owner dispatch contracts); tests supply controlled test doubles through
 * this interface. INT-AC-01..04 production integration evidence remains
 * outstanding until then.</p>
 */
public interface OwnerActionDispatcher {

    /**
     * Dispatches one confirmed action request to the owning module.
     *
     * @param request the confirmed request (user confirmation must already
     *        be present — CA-21 Option C: the owning module requires its own
     *        separate confirmation)
     * @return the response with the ResponseCode and the known
     *         ExecutionStatus; never null; never fabricated as SUCCESS when
     *         the outcome is unknown
     */
    ActionResponse dispatch(ActionRequest request);
}
