package com.errorocc8.smartstudentbudgettracker.advisor.goal;

/**
 * Goal lifecycle states (spec §8.2): DRAFT, ACTIVE, PAUSED, COMPLETED,
 * CANCELLED. The user controls transitions; the system may detect
 * completion but the user confirms it; COMPLETED and CANCELLED are terminal.
 */
public enum GoalLifecycleState {
    DRAFT,
    ACTIVE,
    PAUSED,
    COMPLETED,
    CANCELLED;

    /**
     * Validates a user-controlled lifecycle transition (spec §8.2).
     *
     * @param from current state
     * @param to proposed state
     * @throws IllegalArgumentException on an invalid transition
     */
    public static void validateTransition(GoalLifecycleState from, GoalLifecycleState to) {
        if (from == null || to == null) {
            throw new IllegalArgumentException("Lifecycle states are required.");
        }
        boolean valid = switch (from) {
            case DRAFT -> to == ACTIVE || to == CANCELLED;
            case ACTIVE -> to == PAUSED || to == COMPLETED || to == CANCELLED;
            case PAUSED -> to == ACTIVE || to == CANCELLED;
            case COMPLETED, CANCELLED -> false; // terminal
        };
        if (!valid) {
            throw new IllegalArgumentException(
                    "Invalid goal lifecycle transition " + from + " → " + to
                            + " (spec §8.2).");
        }
    }
}
