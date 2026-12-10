package com.errorocc8.smartstudentbudgettracker.advisor.insight;

/**
 * The approved insight lifecycle states (spec §4.5) with valid-transition
 * enforcement.
 *
 * <p>Lifecycle rules: time passing alone does not resolve an insight;
 * dismissal is not resolution; transaction correction/deletion/refund/
 * category change requires re-evaluation of affected insights.</p>
 */
public enum InsightLifecycle {

    /** Insight generated. */
    NEW,
    /** User viewed the insight. */
    VIEWED,
    /** User acknowledged awareness; not resolved. */
    ACKNOWLEDGED,
    /** Category-specific resolution criteria met and evidenced. */
    RESOLVED,
    /** User dismissed; the underlying condition is not thereby resolved. */
    DISMISSED;

    /**
     * Validates a lifecycle transition (spec §4.5, with the CR01-09 owner
     * decision recorded 8 December 2026: <strong>NEW → RESOLVED is
     * permitted</strong> when category-specific resolution criteria are
     * satisfied and supporting evidence is available — VIEWED is NOT a
     * mandatory prerequisite).
     *
     * <p>Approved transitions: NEW → VIEWED / ACKNOWLEDGED / RESOLVED (with
     * criteria + evidence) / DISMISSED; VIEWED → ACKNOWLEDGED / RESOLVED /
     * DISMISSED; ACKNOWLEDGED → RESOLVED / DISMISSED; RESOLVED and DISMISSED
     * are terminal (recurrence creates a new record rather than reopening).
     * Direct NEW → RESOLVED additionally requires resolution-criteria and
     * evidence confirmation via the evidence-aware overload below.</p>
     *
     * @param from current state
     * @param to proposed state
     * @throws IllegalArgumentException when the transition is invalid
     */
    public static void validateTransition(InsightLifecycle from, InsightLifecycle to) {
        if (from == null || to == null) {
            throw new IllegalArgumentException("Lifecycle states are required.");
        }
        if (from == to) {
            return; // idempotent re-assertion of the same state
        }
        boolean valid = switch (from) {
            case NEW -> to == VIEWED || to == ACKNOWLEDGED || to == RESOLVED
                    || to == DISMISSED;
            case VIEWED -> to == ACKNOWLEDGED || to == RESOLVED || to == DISMISSED;
            case ACKNOWLEDGED -> to == RESOLVED || to == DISMISSED;
            case RESOLVED, DISMISSED -> false; // terminal; recurrence = new record
        };
        if (!valid) {
            throw new IllegalArgumentException(
                    "Invalid lifecycle transition " + from + " → " + to
                            + " (spec §4.5).");
        }
    }

    /**
     * Evidence-aware validation for a direct NEW → RESOLVED transition
     * (CR01-09 owner decision): the structural transition must be valid and
     * the caller must confirm both approved conditions — (1) the
     * category-specific resolution criteria are satisfied and (2) supporting
     * evidence is available. When either is unmet, the transition is
     * rejected with the reason.
     *
     * @param from current state
     * @param to proposed state
     * @param resolutionCriteriaSatisfied whether the category-specific
     *        resolution criteria are met and supported by evidence
     * @param supportingEvidenceAvailable whether supporting evidence exists
     * @throws IllegalArgumentException when the transition is structurally
     *         invalid or the direct NEW → RESOLVED preconditions are unmet
     */
    public static void validateTransition(InsightLifecycle from, InsightLifecycle to,
            boolean resolutionCriteriaSatisfied, boolean supportingEvidenceAvailable) {
        validateTransition(from, to);
        if (from == NEW && to == RESOLVED) {
            if (!resolutionCriteriaSatisfied) {
                throw new IllegalArgumentException(
                        "Direct NEW → RESOLVED requires the category-specific"
                        + " resolution criteria to be satisfied (CR01-09 owner"
                        + " decision, spec §4.5).");
            }
            if (!supportingEvidenceAvailable) {
                throw new IllegalArgumentException(
                        "Direct NEW → RESOLVED requires supporting evidence"
                        + " (CR01-09 owner decision, spec §4.5).");
            }
        }
    }
}
