package com.errorocc8.smartstudentbudgettracker.advisor.goal;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;


/**
 * An immutable Financial Goal record (spec §8.1–§8.3): goal type, target
 * amounts, lifecycle state and progress history (plain arrays with separate
 * counters). The user controls lifecycle transitions; COMPLETED and
 * CANCELLED are terminal; goals with history are never physically deleted.
 */
public final class GoalRecord {

    private final String goalId;
    private final GoalType type;
    private final String title;
    private final BigDecimal targetAmount;
    private final GoalLifecycleState state;
    private final String linkedF1TargetId; // SAVINGS one-to-one integration
    private final Instant createdAt;
    private final Instant[] progressTimestamps;
    private final BigDecimal[] progressValues;
    private final String[] progressNotes;

    private GoalRecord(String goalId, GoalType type, String title,
            BigDecimal targetAmount, GoalLifecycleState state,
            String linkedF1TargetId, Instant createdAt,
            Instant[] progressTimestamps, BigDecimal[] progressValues,
            String[] progressNotes) {
        this.goalId = goalId;
        this.type = type;
        this.title = title;
        this.targetAmount = targetAmount;
        this.state = state;
        this.linkedF1TargetId = linkedF1TargetId;
        this.createdAt = createdAt;
        this.progressTimestamps = progressTimestamps;
        this.progressValues = progressValues;
        this.progressNotes = progressNotes;
    }

    /** Creates a DRAFT goal. */
    public static GoalRecord draft(String goalId, GoalType type, String title,
            BigDecimal targetAmount, String linkedF1TargetId, Instant createdAt) {
        if (goalId == null || goalId.isBlank()) {
            throw new IllegalArgumentException("goalId is required.");
        }
        if (type == null) {
            throw new IllegalArgumentException("type is required.");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("title is required.");
        }
        if (targetAmount == null || targetAmount.signum() <= 0) {
            throw new IllegalArgumentException(
                    "targetAmount must be positive.");
        }
        if (type == GoalType.SAVINGS
                && (linkedF1TargetId == null || linkedF1TargetId.isBlank())) {
            throw new IllegalArgumentException(
                    "A SAVINGS goal requires a one-to-one linked Feature 1"
                            + " Custom Saving Target (spec §8.3).");
        }
        if (createdAt == null) {
            throw new IllegalArgumentException("createdAt is required.");
        }
        return new GoalRecord(goalId, type, title, targetAmount,
                GoalLifecycleState.DRAFT, linkedF1TargetId, createdAt,
                new Instant[0], new BigDecimal[0], new String[0]);
    }

    /**
     * Applies a user-controlled lifecycle transition (immutably — history is
     * preserved; terminal states reject further transitions).
     */
    public GoalRecord transitionTo(GoalLifecycleState to) {
        GoalLifecycleState.validateTransition(state, to);
        return new GoalRecord(goalId, type, title, targetAmount, to,
                linkedF1TargetId, createdAt, progressTimestamps, progressValues,
                progressNotes);
    }

    /**
     * Records a progress observation (history preserved; historical edits
     * recalculate without erasing history — spec §8.3).
     */
    public GoalRecord withProgress(BigDecimal value, Instant at, String note) {
        if (value == null || at == null) {
            throw new IllegalArgumentException("value and timestamp are required.");
        }
        Instant[] stamps = Arrays.copyOf(progressTimestamps,
                progressTimestamps.length + 1);
        BigDecimal[] values = Arrays.copyOf(progressValues, progressValues.length + 1);
        String[] notes = Arrays.copyOf(progressNotes, progressNotes.length + 1);
        stamps[progressTimestamps.length] = at;
        values[progressValues.length] = value;
        notes[progressNotes.length] = note != null ? note : "";
        return new GoalRecord(goalId, type, title, targetAmount, state,
                linkedF1TargetId, createdAt, stamps, values, notes);
    }

    /** @return the SAVINGS goal's linked balance via the boundary, or null */
    public BigDecimal readLinkedBalance(SavingsTargetBoundary boundary) {
        if (type != GoalType.SAVINGS || boundary == null || linkedF1TargetId == null) {
            return null;
        }
        if (!boundary.isLinked(linkedF1TargetId)) {
            return null;
        }
        return boundary.readLinkedBalance(linkedF1TargetId);
    }

    public String getGoalId() {
        return goalId;
    }

    public GoalType getType() {
        return type;
    }

    public String getTitle() {
        return title;
    }

    public BigDecimal getTargetAmount() {
        return targetAmount;
    }

    public GoalLifecycleState getState() {
        return state;
    }

    public String getLinkedF1TargetId() {
        return linkedF1TargetId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    /** @return a defensive copy of the progress timestamps */
    public Instant[] getProgressTimestamps() {
        return Arrays.copyOf(progressTimestamps, progressTimestamps.length);
    }

    /** @return a defensive copy of the progress values */
    public BigDecimal[] getProgressValues() {
        return Arrays.copyOf(progressValues, progressValues.length);
    }

    /** @return a defensive copy of the progress notes */
    public String[] getProgressNotes() {
        return Arrays.copyOf(progressNotes, progressNotes.length);
    }

    /** The five approved goal types (spec §8.1). */
    public enum GoalType {
        SAVINGS, DEBT_REPAYMENT, SPENDING_REDUCTION, CASH_FLOW, FINANCIAL_HABIT
    }
}
