package com.errorocc8.smartstudentbudgettracker.advisor.goal;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;

/**
 * The Feature 3 Goal Management service (WP08-05B GM-02, corrective round):
 * creation, retrieval, lifecycle transitions and progress-history management
 * over {@link GoalFileStore} persistence.
 *
 * <p>Rules enforced (spec §8): the model's own lifecycle validation
 * ({@code GoalLifecycleState.validateTransition}) and terminal-state
 * restrictions; the SAVINGS-goal one-to-one linked F1 Custom Saving Target
 * rule; progress history is append-only and never erased. F1 remains
 * authoritative for the linked target balance — this service reads through
 * {@link SavingsTargetBoundary} only and never writes F1 state. Goal and
 * Action identifiers are F3-local UUIDs (PROP-SESSION convention; no shared
 * counter). Plain arrays and integer counters only (WIX1002 §4.2).</p>
 *
 * <p>Corrective round (F-01/F-03): the service records the ACTUAL lifecycle
 * transition history at each accepted transition (never inferred from the
 * final state) and persists it with the goal set; every mutation applies to
 * the in-memory set only after a successful durable write — a persistence
 * failure rolls the in-memory state back so uncommitted mutations are never
 * visible as persisted state.</p>
 */
public final class GoalManagementService {

    private final GoalFileStore store;
    private final SavingsTargetBoundary savingsTargetBoundary;
    private GoalRecord[] goals;
    private int goalCount;
    // F-01: the ACTUAL lifecycle transition history per goal, recorded when
    // GoalManagementService accepts each transition — never inferred from
    // the final state. Parallel arrays, one slot per goal; each slot is an
    // append-only array of reached states (excluding the creation state
    // DRAFT, which is the goal's birth state, not a transition).
    private GoalLifecycleState[][] transitionHistory;

    public GoalManagementService(GoalFileStore store,
            SavingsTargetBoundary savingsTargetBoundary) throws IOException,
            PersistenceFormatException {
        if (store == null) {
            throw new IllegalArgumentException("store must not be null.");
        }
        if (savingsTargetBoundary == null) {
            throw new IllegalArgumentException(
                    "savingsTargetBoundary must not be null (unavailability is"
                    + " reported by the boundary, never by a null boundary).");
        }
        this.store = store;
        this.savingsTargetBoundary = savingsTargetBoundary;
        reload();
    }

    /**
     * Reloads all goals from the store (restart / recovery path). The store
     * replays the persisted transition history through the model's validated
     * API, and the reloaded in-memory history mirrors exactly what was
     * persisted — never a synthesised path.
     */
    public final void reload() throws IOException, PersistenceFormatException {
        GoalRecord[] loaded = store.loadAll();
        this.goals = new GoalRecord[Math.max(8, loaded.length)];
        this.transitionHistory = new GoalLifecycleState[this.goals.length][];
        this.goalCount = 0;
        for (GoalRecord goal : loaded) {
            this.goals[this.goalCount] = goal;
            this.transitionHistory[this.goalCount] =
                    store.loadTransitionHistory(goal.getGoalId());
            this.goalCount++;
        }
    }

    /**
     * Creates a new DRAFT goal. A SAVINGS goal requires a non-blank linked
     * F1 Custom Saving Target id (one-to-one, spec §8.3). F-03: on
     * persistence failure the in-memory creation is rolled back.
     *
     * @return the created goal
     */
    public GoalRecord createGoal(GoalRecord.GoalType type, String title,
            BigDecimal targetAmount, String linkedF1TargetId) throws IOException,
            PersistenceFormatException {
        String goalId = UUID.randomUUID().toString();
        GoalRecord goal = GoalRecord.draft(goalId, type, title, targetAmount,
                linkedF1TargetId, Instant.now());
        int slot = appendGoal(goal);
        try {
            store.persistAll(getAllGoals(), transitionHistories());
        } catch (IOException | PersistenceFormatException persistenceFailure) {
            removeGoal(slot);
            throw persistenceFailure;
        }
        return goal;
    }

    /** @return all goals, in creation order; never null */
    public GoalRecord[] getAllGoals() {
        GoalRecord[] copy = new GoalRecord[goalCount];
        System.arraycopy(goals, 0, copy, 0, goalCount);
        return copy;
    }

    /**
     * Finds one goal by id.
     *
     * @return the goal, or null when unknown (never a fabricated substitute)
     */
    public GoalRecord findGoal(String goalId) {
        for (int i = 0; i < goalCount; i++) {
            if (goals[i].getGoalId().equals(goalId)) {
                return goals[i];
            }
        }
        return null;
    }

    /**
     * Applies one lifecycle transition through the model's own validation
     * (terminal states are irreversible per {@code GoalLifecycleState}).
     * F-01: the ACTUAL accepted transition is recorded — a real
     * DRAFT → CANCELLED stays exactly that, and repeated transitions such
     * as ACTIVE → PAUSED → ACTIVE are all preserved.
     */
    public GoalRecord transitionGoal(String goalId, GoalLifecycleState to)
            throws IOException, PersistenceFormatException {
        GoalRecord current = requireGoal(goalId);
        GoalRecord updated = current.transitionTo(to);
        int index = indexOfGoal(goalId);
        GoalLifecycleState[] history = transitionHistory[index];
        GoalLifecycleState[] extended = new GoalLifecycleState[history.length + 1];
        System.arraycopy(history, 0, extended, 0, history.length);
        extended[history.length] = to;
        transitionHistory[index] = extended;
        try {
            persist(updated);
        } catch (IOException | PersistenceFormatException persistenceFailure) {
            // F-03: roll the in-memory history back — the transition never
            // became durable, so it must not appear accepted.
            transitionHistory[index] = history;
            throw persistenceFailure;
        }
        return updated;
    }

    /** @return a copy of the recorded ACTUAL transition history of one goal */
    public GoalLifecycleState[] getTransitionHistory(String goalId) {
        int index = indexOfGoal(goalId);
        GoalLifecycleState[] history = transitionHistory[index];
        GoalLifecycleState[] copy = new GoalLifecycleState[history.length];
        System.arraycopy(history, 0, copy, 0, history.length);
        return copy;
    }

    /**
     * Appends one progress entry to a goal's history (append-only; never
     * erased). The value semantics come from the caller's evaluation against
     * validated financial evidence — this service never substitutes zero for
     * unavailable evidence (GM-04).
     */
    public GoalRecord recordProgress(String goalId, BigDecimal value, Instant at,
            String note) throws IOException, PersistenceFormatException {
        GoalRecord current = requireGoal(goalId);
        GoalRecord updated = current.withProgress(value, at, note);
        persist(updated);
        return updated;
    }

    /**
     * Reads the linked F1 Custom Saving Target balance through the
     * boundary. Returns null when the target is unknown/unavailable — never
     * zero (GM-03). F3 never writes the balance.
     */
    public BigDecimal readLinkedBalance(String goalId) {
        GoalRecord goal = requireGoal(goalId);
        if (goal.getType() != GoalRecord.GoalType.SAVINGS
                || goal.getLinkedF1TargetId() == null) {
            return null;
        }
        return savingsTargetBoundary.readLinkedBalance(goal.getLinkedF1TargetId());
    }

    public int getGoalCount() {
        return goalCount;
    }

    // ==================== mutation + persistence (F-03) ====================

    /**
     * F-03: single mutation point — updates the in-memory set and persists
     * the full set. On persistence failure the in-memory state is rolled
     * back to the pre-mutation snapshot so the failed mutation is never
     * visible as committed state. No transactional guarantee beyond the
     * file mechanism is claimed.
     */
    private void persist(GoalRecord updated) throws IOException,
            PersistenceFormatException {
        int index = indexOfGoal(updated.getGoalId());
        GoalRecord previous = goals[index];
        goals[index] = updated;
        try {
            store.persistAll(getAllGoals(), transitionHistories());
        } catch (IOException | PersistenceFormatException persistenceFailure) {
            goals[index] = previous; // rollback to the durable state
            throw persistenceFailure;
        }
    }

    // ==================== helpers ====================

    private int indexOfGoal(String goalId) {
        for (int i = 0; i < goalCount; i++) {
            if (goals[i].getGoalId().equals(goalId)) {
                return i;
            }
        }
        throw new IllegalArgumentException("Unknown goal: " + goalId);
    }

    private int appendGoal(GoalRecord goal) {
        if (goalCount == goals.length) {
            GoalRecord[] grown = new GoalRecord[goals.length * 2];
            System.arraycopy(goals, 0, grown, 0, goalCount);
            goals = grown;
            GoalLifecycleState[][] grownHistory =
                    new GoalLifecycleState[goals.length][];
            System.arraycopy(transitionHistory, 0, grownHistory, 0, goalCount);
            transitionHistory = grownHistory;
        }
        goals[goalCount] = goal;
        transitionHistory[goalCount] = new GoalLifecycleState[0];
        goalCount++;
        return goalCount - 1;
    }

    private void removeGoal(int slot) {
        for (int i = slot; i < goalCount - 1; i++) {
            goals[i] = goals[i + 1];
            transitionHistory[i] = transitionHistory[i + 1];
        }
        goals[goalCount - 1] = null;
        transitionHistory[goalCount - 1] = null;
        goalCount--;
    }

    private GoalLifecycleState[][] transitionHistories() {
        GoalLifecycleState[][] copy = new GoalLifecycleState[goalCount][];
        System.arraycopy(transitionHistory, 0, copy, 0, goalCount);
        return copy;
    }

    private GoalRecord requireGoal(String goalId) {
        GoalRecord goal = findGoal(goalId);
        if (goal == null) {
            throw new IllegalArgumentException("Unknown goal: " + goalId);
        }
        return goal;
    }
}
