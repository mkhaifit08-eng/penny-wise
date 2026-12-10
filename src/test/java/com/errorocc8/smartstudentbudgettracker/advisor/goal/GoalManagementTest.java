package com.errorocc8.smartstudentbudgettracker.advisor.goal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;

/**
 * G-15/B4 acceptance tests (spec §8, §27.6): goal types, lifecycle,
 * formulas, capacity/feasibility, F1 savings-target boundary (test double —
 * owner API unavailable), and the distinction between goal, target, balance
 * and progress.
 */
class GoalManagementTest {

    private static final Instant NOW = Instant.parse("2026-12-08T00:00:00Z");

    // ===== GM-AC-01: SAVINGS goal linked to F1 target; reads balance =====

    @Test
    void savingsGoalReadsLinkedBalanceThroughBoundary() {
        GoalRecord goal = GoalRecord.draft("GOAL-0001",
                GoalRecord.GoalType.SAVINGS, "Emergency Fund",
                new BigDecimal("6000"), "F1-TGT-0001", NOW);
        SavingsTargetBoundary boundary = new SavingsTargetBoundary() {
            @Override
            public BigDecimal readLinkedBalance(String f1TargetId) {
                return new BigDecimal("3000");
            }

            @Override
            public boolean isLinked(String f1TargetId) {
                return "F1-TGT-0001".equals(f1TargetId);
            }
        };
        BigDecimal linked = goal.readLinkedBalance(boundary);
        assertNotNull(linked);
        GoalProgressCalculator.SavingsProgress progress =
                GoalProgressCalculator.savingsProgress(linked,
                        goal.getTargetAmount());
        assertTrue(progress.isAvailable());
        // 3000/6000 × 100 = 50%; Remaining = max(0, 6000−3000) = 3000
        assertEquals(0, new BigDecimal("50").compareTo(
                progress.getPercentAchieved()));
        assertEquals(0, new BigDecimal("3000").compareTo(
                progress.getRemaining()));
    }

    @Test
    void savingsGoalRequiresOneToOneF1TargetLink() {
        assertThrows(IllegalArgumentException.class,
                () -> GoalRecord.draft("GOAL-0002",
                        GoalRecord.GoalType.SAVINGS, "No Link",
                        new BigDecimal("6000"), null, NOW),
                "a SAVINGS goal requires a one-to-one F1 Custom Saving Target"
                        + " (spec §8.3)");
    }

    @Test
    void unlinkedTargetIsNeverZeroSubstituted() {
        GoalRecord goal = GoalRecord.draft("GOAL-0003",
                GoalRecord.GoalType.SAVINGS, "Unlinked", new BigDecimal("6000"),
                "F1-TGT-MISSING", NOW);
        SavingsTargetBoundary boundary = new SavingsTargetBoundary() {
            @Override
            public BigDecimal readLinkedBalance(String f1TargetId) {
                return null;
            }

            @Override
            public boolean isLinked(String f1TargetId) {
                return false;
            }
        };
        assertNull(goal.readLinkedBalance(boundary),
                "an unknown/unavailable linked balance is never zero");
        GoalProgressCalculator.SavingsProgress progress =
                GoalProgressCalculator.savingsProgress(null,
                        goal.getTargetAmount());
        assertTrue(!progress.isAvailable());
    }

    // ===== GM-AC-02: debt goal = baseline − current outstanding =====

    @Test
    void debtGoalReductionUsesOutstandingBalancesNotPayments() {
        // Baseline 10000, current outstanding 7000 → reduction 3000 (even if
        // 4000 was *paid*, payments are not assumed to be principal
        // reduction — spec §8.1/§27.6).
        BigDecimal reduction = GoalProgressCalculator.debtReduction(
                new BigDecimal("10000"), new BigDecimal("7000"));
        assertEquals(0, new BigDecimal("3000").compareTo(reduction));
    }

    // ===== GM-AC-03: feasibility change explained, no auto commitment =====

    @Test
    void feasibilityStatesFollowCapacityAndPortfolioGap() {
        var capacityResult = GoalProgressCalculator.monthlyCapacity(
                new BigDecimal("2000"), AvailabilityStatus.AVAILABLE,
                new BigDecimal("1200"), new BigDecimal("300"),
                BigDecimal.ZERO);
        assertTrue(capacityResult.isAvailable());
        BigDecimal capacity = capacityResult.getCapacity();
        assertEquals(0, new BigDecimal("500").compareTo(capacity),
                "MC = 2000 − 1200 − 300 = 500");
        BigDecimal gap = GoalProgressCalculator.portfolioGap(capacity,
                new BigDecimal[] {new BigDecimal("300"), new BigDecimal("100")});
        assertEquals(0, new BigDecimal("100").compareTo(gap),
                "Portfolio Gap = 500 − 400 = 100");
        assertEquals(GoalProgressCalculator.FeasibilityState.POTENTIALLY_ACHIEVABLE,
                GoalProgressCalculator.feasibility(capacity, gap));

        BigDecimal overCommitted = GoalProgressCalculator.portfolioGap(capacity,
                new BigDecimal[] {new BigDecimal("600")});
        assertEquals(GoalProgressCalculator.FeasibilityState.POTENTIALLY_UNREALISTIC,
                GoalProgressCalculator.feasibility(capacity, overCommitted));
    }

    @Test
    void unavailableReliableIncomeGivesInsufficientDataNeverZero() {
        var capacityResult = GoalProgressCalculator.monthlyCapacity(null,
                AvailabilityStatus.INSUFFICIENT, new BigDecimal("1200"),
                new BigDecimal("300"), null);
        assertTrue(!capacityResult.isAvailable(),
                "insufficient RI is never zero-substituted");
        assertNull(capacityResult.getCapacity());
        assertEquals(GoalProgressCalculator.FeasibilityState.INSUFFICIENT_DATA,
                GoalProgressCalculator.feasibility(
                        capacityResult.getCapacity(), null));
    }

    @Test
    void observedZeroReliableIncomeIsAValidZeroCapacity() {
        var capacityResult = GoalProgressCalculator.monthlyCapacity(
                BigDecimal.ZERO, AvailabilityStatus.AVAILABLE,
                new BigDecimal("1200"), new BigDecimal("300"),
                BigDecimal.ZERO);
        assertTrue(capacityResult.isAvailable(),
                "observed zero RI is real data, distinct from missing evidence");
        BigDecimal capacity = capacityResult.getCapacity();
        assertEquals(0, new BigDecimal("-1500").compareTo(capacity));
    }

    // ===== GM-AC-04: lifecycle transitions, terminal states =====

    @Test
    void goalLifecycleTransitionsFollowSpec82() {
        GoalRecord goal = GoalRecord.draft("GOAL-0004",
                GoalRecord.GoalType.SAVINGS, "Fund", new BigDecimal("6000"),
                "F1-TGT-0004", NOW);
        GoalRecord active = goal.transitionTo(GoalLifecycleState.ACTIVE);
        assertEquals(GoalLifecycleState.ACTIVE, active.getState());
        GoalRecord paused = active.transitionTo(GoalLifecycleState.PAUSED);
        assertEquals(GoalLifecycleState.PAUSED, paused.getState());
        GoalRecord resumed = paused.transitionTo(GoalLifecycleState.ACTIVE);
        assertEquals(GoalLifecycleState.ACTIVE, resumed.getState());
    }

    @Test
    void terminalGoalStatesRejectFurtherTransitions() {
        GoalRecord goal = GoalRecord.draft("GOAL-0005",
                GoalRecord.GoalType.SAVINGS, "Fund", new BigDecimal("6000"),
                "F1-TGT-0005", NOW)
                .transitionTo(GoalLifecycleState.ACTIVE)
                .transitionTo(GoalLifecycleState.COMPLETED);
        assertThrows(IllegalArgumentException.class,
                () -> goal.transitionTo(GoalLifecycleState.ACTIVE),
                "COMPLETED is terminal (spec §8.2)");
        GoalRecord cancelled = GoalRecord.draft("GOAL-0006",
                GoalRecord.GoalType.SAVINGS, "Fund", new BigDecimal("6000"),
                "F1-TGT-0006", NOW)
                .transitionTo(GoalLifecycleState.ACTIVE)
                .transitionTo(GoalLifecycleState.CANCELLED);
        assertThrows(IllegalArgumentException.class,
                () -> cancelled.transitionTo(GoalLifecycleState.PAUSED),
                "CANCELLED is terminal");
    }

    @Test
    void goalHistoryPreservedWithProgressObservations() {
        GoalRecord goal = GoalRecord.draft("GOAL-0007",
                GoalRecord.GoalType.SAVINGS, "Fund", new BigDecimal("6000"),
                "F1-TGT-0007", NOW)
                .transitionTo(GoalLifecycleState.ACTIVE)
                .withProgress(new BigDecimal("1500"), NOW, "first observation")
                .withProgress(new BigDecimal("3000"), NOW.plusSeconds(60),
                        "second observation");
        assertEquals(2, goal.getProgressValues().length);
        assertEquals(0, new BigDecimal("3000").compareTo(
                goal.getProgressValues()[1]),
                "history is preserved, not erased (spec §8.2)");
    }

    @Test
    void spendingReductionFormulaFollowsSpec276() {
        // Baseline average 800 − current comparable 700 = 100 reduction.
        assertEquals(0, new BigDecimal("100").compareTo(
                GoalProgressCalculator.spendingReduction(
                        new BigDecimal("800"), new BigDecimal("700"))));
    }

    @Test
    void goalTypesMatchSpec81() {
        assertEquals(5, GoalRecord.GoalType.values().length);
        assertNotNull(GoalRecord.GoalType.valueOf("SAVINGS"));
        assertNotNull(GoalRecord.GoalType.valueOf("DEBT_REPAYMENT"));
        assertNotNull(GoalRecord.GoalType.valueOf("SPENDING_REDUCTION"));
        assertNotNull(GoalRecord.GoalType.valueOf("CASH_FLOW"));
        assertNotNull(GoalRecord.GoalType.valueOf("FINANCIAL_HABIT"));
    }
}
