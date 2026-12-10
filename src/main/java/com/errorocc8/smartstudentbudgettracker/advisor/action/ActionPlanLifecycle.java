package com.errorocc8.smartstudentbudgettracker.advisor.action;

/**
 * Action-plan lifecycle states (spec §6.2). ACCEPTED does not mean
 * execution succeeded; SUPERSEDED requires an accepted replacement (a
 * merely proposed replacement does not supersede the active plan);
 * CANCELLED preserves completed steps in history.
 */
public enum ActionPlanLifecycle {
    DRAFT,
    PROPOSED,
    ACCEPTED,
    IN_PROGRESS,
    COMPLETED,
    REJECTED,
    CANCELLED,
    SUPERSEDED;

    /**
     * Validates a lifecycle transition per spec §6.2.
     *
     * @param from current state
     * @param to proposed state
     * @throws IllegalArgumentException on an invalid transition
     */
    public static void validateTransition(ActionPlanLifecycle from,
            ActionPlanLifecycle to) {
        if (from == null || to == null) {
            throw new IllegalArgumentException("Lifecycle states are required.");
        }
        boolean valid = switch (from) {
            case DRAFT -> to == PROPOSED || to == REJECTED;
            case PROPOSED -> to == ACCEPTED || to == REJECTED;
            case ACCEPTED -> to == IN_PROGRESS || to == CANCELLED;
            case IN_PROGRESS -> to == COMPLETED || to == CANCELLED;
            case COMPLETED, REJECTED, CANCELLED, SUPERSEDED -> to == SUPERSEDED;
        };
        if (!valid) {
            throw new IllegalArgumentException(
                    "Invalid action plan transition " + from + " → " + to
                            + " (spec §6.2).");
        }
    }
}
