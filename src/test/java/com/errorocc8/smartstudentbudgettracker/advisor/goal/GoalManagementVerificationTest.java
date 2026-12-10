package com.errorocc8.smartstudentbudgettracker.advisor.goal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;

/**
 * WP08-05B focused verification: Goal persistence round-trip (all five
 * Goal types per F-04), lifecycle/terminal rules, progress-history
 * preservation, SAVINGS one-to-one linked-target rules, unavailable-F1
 * semantics (null, never zero), malformed-record fail-closed behaviour,
 * and restart reload.
 */
class GoalManagementVerificationTest {

    @TempDir
    Path tempDir;

    private Path goalsPath() {
        return tempDir.resolve("goals_" + System.nanoTime() + ".txt");
    }

    /** Unavailable F1 boundary (Level-1 production adapter semantics). */
    private static final class UnavailableBoundary implements SavingsTargetBoundary {
        @Override
        public BigDecimal readLinkedBalance(String f1TargetId) {
            return null;
        }

        @Override
        public boolean isLinked(String f1TargetId) {
            return false;
        }
    }

    private GoalManagementService service(Path path) throws Exception {
        return new GoalManagementService(new GoalFileStore(path),
                new UnavailableBoundary());
    }

    // ==================== persistence round-trip (F-04) ====================

    @Test
    void roundTripAllFiveGoalTypes() throws Exception {
        Path path = goalsPath();
        GoalManagementService writer = service(path);
        writer.createGoal(GoalRecord.GoalType.SAVINGS, "Emergency fund",
                new BigDecimal("6000.00"), "F1TGT-0001");
        writer.createGoal(GoalRecord.GoalType.DEBT_REPAYMENT, "Clear loan",
                new BigDecimal("8000.00"), null);
        writer.createGoal(GoalRecord.GoalType.SPENDING_REDUCTION, "Cut food spend",
                new BigDecimal("400.00"), null);
        writer.createGoal(GoalRecord.GoalType.CASH_FLOW, "Positive months",
                new BigDecimal("1500.00"), null);
        writer.createGoal(GoalRecord.GoalType.FINANCIAL_HABIT, "Log daily",
                new BigDecimal("100.00"), null);
        assertEquals(5, writer.getGoalCount());

        // Restart: a fresh service over the same file reconstructs all
        // five goals with every observable field intact.
        GoalManagementService reloaded = service(path);
        assertEquals(5, reloaded.getGoalCount());
        GoalRecord[] goals = reloaded.getAllGoals();
        assertEquals(GoalRecord.GoalType.SAVINGS, goals[0].getType());
        assertEquals("Emergency fund", goals[0].getTitle());
        assertEquals(0, new BigDecimal("6000.00")
                .compareTo(goals[0].getTargetAmount()));
        assertEquals("F1TGT-0001", goals[0].getLinkedF1TargetId());
        assertNotNull(goals[0].getCreatedAt());
        assertEquals(GoalRecord.GoalType.DEBT_REPAYMENT, goals[1].getType());
        assertNull(goals[1].getLinkedF1TargetId(), "null stays null, never \"\"");
        assertEquals(GoalRecord.GoalType.FINANCIAL_HABIT, goals[4].getType());
    }

    @Test
    void progressHistorySurvivesRestartInOrder() throws Exception {
        Path path = goalsPath();
        GoalManagementService writer = service(path);
        GoalRecord goal = writer.createGoal(GoalRecord.GoalType.SAVINGS,
                "Emergency fund", new BigDecimal("6000.00"), "F1TGT-0001");
        writer.recordProgress(goal.getGoalId(), new BigDecimal("1000.00"),
                Instant.parse("2027-01-31T00:00:00Z"), "first deposit");
        writer.recordProgress(goal.getGoalId(), new BigDecimal("2500.00"),
                Instant.parse("2027-02-28T00:00:00Z"), null);

        GoalManagementService reloaded = service(path);
        GoalRecord restored = reloaded.findGoal(goal.getGoalId());
        assertEquals(2, restored.getProgressTimestamps().length);
        assertEquals(0, new BigDecimal("1000.00")
                .compareTo(restored.getProgressValues()[0]));
        assertEquals("first deposit", restored.getProgressNotes()[0]);
        assertEquals("", restored.getProgressNotes()[1],
                "a null note round-trips as the model's canonical empty form"
                        + " (the model stores null notes as \"\")");
        assertEquals(Instant.parse("2027-02-28T00:00:00Z"),
                restored.getProgressTimestamps()[1]);
    }

    @Test
    void lifecycleTransitionsAndTerminalRestrictionsPersisted() throws Exception {
        Path path = goalsPath();
        GoalManagementService writer = service(path);
        GoalRecord goal = writer.createGoal(GoalRecord.GoalType.CASH_FLOW,
                "Positive months", new BigDecimal("1500.00"), null);
        writer.transitionGoal(goal.getGoalId(), GoalLifecycleState.ACTIVE);
        writer.transitionGoal(goal.getGoalId(), GoalLifecycleState.COMPLETED);

        GoalManagementService reloaded = service(path);
        GoalRecord restored = reloaded.findGoal(goal.getGoalId());
        assertEquals(GoalLifecycleState.COMPLETED, restored.getState());
        // Terminal states are irreversible through the service too.
        assertThrows(IllegalArgumentException.class,
                () -> reloaded.transitionGoal(goal.getGoalId(),
                        GoalLifecycleState.ACTIVE));
    }

    @Test
    void malformedGoalRecordFailsClosedWithoutFabrication() throws Exception {
        Path path = goalsPath();
        service(path).createGoal(GoalRecord.GoalType.SAVINGS, "Emergency fund",
                new BigDecimal("6000.00"), "F1TGT-0001");
        // Corrupt the type column with an unknown enum name.
        String content = Files.readString(path);
        String corrupted = content.replace(GoalRecord.GoalType.SAVINGS.name(),
                "NOT_A_TYPE");
        Files.writeString(path, corrupted);

        GoalFileStore store = new GoalFileStore(path);
        assertThrows(PersistenceFormatException.class, () -> store.loadAll(),
                "a malformed record fails closed — no fabricated goal");
    }

    @Test
    void savingsLinkedTargetIsRequiredOneToOne() {
        assertThrows(IllegalArgumentException.class,
                () -> GoalRecord.draft("G1", GoalRecord.GoalType.SAVINGS,
                        "No target", new BigDecimal("100.00"), null,
                        Instant.now()),
                "a SAVINGS goal without a linked F1 target is invalid (§8.3)");
    }

    @Test
    void unavailableF1BoundaryReportsNullNeverZero() throws Exception {
        Path path = goalsPath();
        GoalManagementService writer = service(path);
        GoalRecord goal = writer.createGoal(GoalRecord.GoalType.SAVINGS,
                "Emergency fund", new BigDecimal("6000.00"), "F1TGT-0001");
        BigDecimal balance = writer.readLinkedBalance(goal.getGoalId());
        assertNull(balance,
                "an unavailable F1 API is reported as null — never zero (GM-03)");
    }

    @Test
    void emptyStoreLoadsAsEmptyAndHeaderIsValidated() throws Exception {
        Path absent = goalsPath();
        GoalManagementService fresh = service(absent);
        assertEquals(0, fresh.getGoalCount(), "absent file loads as empty");
        // Wrong-schema header fails closed.
        Path wrongSchema = goalsPath();
        Files.writeString(wrongSchema, "#F3_GOALS|schemaVersion=2\n");
        assertThrows(PersistenceFormatException.class,
                () -> new GoalFileStore(wrongSchema).loadAll());
    }

    // ==================== WP08-05 corrective round (F-01/F-03) ====================

    @Test
    void draftToCancelledPersistsOnlyTheActualTransition() throws Exception {
        Path path = goalsPath();
        GoalManagementService writer = service(path);
        GoalRecord goal = writer.createGoal(GoalRecord.GoalType.CASH_FLOW,
                "Positive months", new BigDecimal("1500.00"), null);
        writer.transitionGoal(goal.getGoalId(), GoalLifecycleState.CANCELLED);
        // F-01: the ACTUAL transition DRAFT -> CANCELLED is persisted as
        // exactly that (not synthesised through ACTIVE).
        assertEquals(1, writer.getTransitionHistory(goal.getGoalId()).length);
        assertEquals(GoalLifecycleState.CANCELLED,
                writer.getTransitionHistory(goal.getGoalId())[0]);
        GoalManagementService reloaded = service(path);
        assertEquals(GoalLifecycleState.CANCELLED,
                reloaded.findGoal(goal.getGoalId()).getState());
        assertEquals(1, reloaded.getTransitionHistory(goal.getGoalId()).length);
    }

    @Test
    void activePausedActivePreservesBothTransitions() throws Exception {
        Path path = goalsPath();
        GoalManagementService writer = service(path);
        GoalRecord goal = writer.createGoal(GoalRecord.GoalType.SAVINGS,
                "Emergency fund", new BigDecimal("6000.00"), "F1TGT-0001");
        writer.transitionGoal(goal.getGoalId(), GoalLifecycleState.ACTIVE);
        writer.transitionGoal(goal.getGoalId(), GoalLifecycleState.PAUSED);
        writer.transitionGoal(goal.getGoalId(), GoalLifecycleState.ACTIVE);
        // F-01: repeated transitions are all preserved, in order.
        GoalLifecycleState[] history = writer.getTransitionHistory(goal.getGoalId());
        assertEquals(3, history.length);
        assertEquals(GoalLifecycleState.ACTIVE, history[0]);
        assertEquals(GoalLifecycleState.PAUSED, history[1]);
        assertEquals(GoalLifecycleState.ACTIVE, history[2]);
        GoalManagementService reloaded = service(path);
        GoalLifecycleState[] reloadedHistory =
                reloaded.getTransitionHistory(goal.getGoalId());
        assertEquals(3, reloadedHistory.length);
        assertEquals(GoalLifecycleState.PAUSED, reloadedHistory[1]);
    }

    @Test
    void repeatedPersistenceDoesNotDuplicateTransitions() throws Exception {
        Path path = goalsPath();
        GoalManagementService writer = service(path);
        GoalRecord goal = writer.createGoal(GoalRecord.GoalType.SAVINGS,
                "Emergency fund", new BigDecimal("6000.00"), "F1TGT-0001");
        writer.transitionGoal(goal.getGoalId(), GoalLifecycleState.ACTIVE);
        // Progress persistence rewrites the whole file; the transition
        // history must not duplicate or mutate.
        writer.recordProgress(goal.getGoalId(), new BigDecimal("500.00"),
                Instant.parse("2027-01-31T00:00:00Z"), null);
        writer.recordProgress(goal.getGoalId(), new BigDecimal("900.00"),
                Instant.parse("2027-02-28T00:00:00Z"), null);
        assertEquals(1, writer.getTransitionHistory(goal.getGoalId()).length);
        GoalManagementService reloaded = service(path);
        assertEquals(1, reloaded.getTransitionHistory(goal.getGoalId()).length);
        assertEquals(2, reloaded.findGoal(goal.getGoalId())
                .getProgressTimestamps().length);
    }

    @Test
    void corruptTransitionHistoryFailsClosed() throws Exception {
        Path path = goalsPath();
        GoalManagementService writer = service(path);
        GoalRecord goal = writer.createGoal(GoalRecord.GoalType.SAVINGS,
                "Emergency fund", new BigDecimal("6000.00"), "F1TGT-0001");
        writer.transitionGoal(goal.getGoalId(), GoalLifecycleState.ACTIVE);
        // Corrupt the persisted transition with an impossible state name.
        String corrupted = Files.readString(path)
                .replace(GoalLifecycleState.ACTIVE.name(), "WARPED");
        Files.writeString(path, corrupted);
        assertThrows(PersistenceFormatException.class, () -> service(path),
                "a corrupt transition record fails closed");
    }
}
