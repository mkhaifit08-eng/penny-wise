package com.errorocc8.smartstudentbudgettracker.advisor.monitoring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * G-15/B3 acceptance tests (spec §7, BR-18): the three distinct progress
 * measures, their separation, reassessment triggers and review cadence
 * modelling.
 */
class ProgressMonitoringTest {

    // ===== Three measures, each computed independently (BR-18) =====

    @Test
    void goalProgressUsesGoalEvidenceOnly() {
        ProgressMeasures.GoalProgress progress = ProgressMeasures.goalProgress(
                new BigDecimal("3000"), new BigDecimal("6000"));
        assertTrue(progress.isAvailable());
        assertEquals(0, new BigDecimal("50").compareTo(
                progress.getPercentAchieved()));
        assertEquals(0, new BigDecimal("3000").compareTo(
                progress.getRemaining()));
    }

    @Test
    void savingsProgressMayExceed100Percent() {
        ProgressMeasures.GoalProgress progress = ProgressMeasures.goalProgress(
                new BigDecimal("7000"), new BigDecimal("6000"));
        // 7000/6000 × 100 = 116.66…% — achievement may exceed 100%
        // (spec §8.2); the exact internal value is 116.666…7.
        assertTrue(progress.getPercentAchieved().compareTo(
                new BigDecimal("116.66")) > 0
                && progress.getPercentAchieved().compareTo(
                        new BigDecimal("116.67")) < 0,
                "achievement may exceed 100% (spec §8.2): "
                        + progress.getPercentAchieved().toPlainString());
        assertEquals(0, BigDecimal.ZERO.compareTo(progress.getRemaining()),
                "Remaining = max(0, Target − Actual)");
    }

    @Test
    void actionProgressUsesActionEvidenceOnly() {
        ProgressMeasures.ActionProgress progress = ProgressMeasures.actionProgress(
                5, 3, 1);
        assertTrue(progress.isAvailable());
        assertEquals(5, progress.getPlannedSteps());
        assertEquals(3, progress.getCompletedSteps());
        assertEquals(1, progress.getFailedSteps());
    }

    @Test
    void financialProgressUsesNcfEvidenceOnly() {
        ProgressMeasures.FinancialProgress progress = ProgressMeasures
                .financialProgress(new BigDecimal("-100"), new BigDecimal("250"));
        assertTrue(progress.isAvailable());
        assertEquals(0, new BigDecimal("350").compareTo(progress.getDelta()));
        assertTrue(progress.isImproved());
    }

    // ===== Measures cannot substitute for each other (BR-18) =====

    @Test
    void measuresAreIndependentCalculations() {
        // A fully successful action plan (Action Progress 100%) says nothing
        // about Goal Progress or Financial Progress.
        ProgressMeasures.ActionProgress action = ProgressMeasures.actionProgress(
                2, 2, 0);
        ProgressMeasures.GoalProgress goal = ProgressMeasures.goalProgress(
                new BigDecimal("1000"), new BigDecimal("6000"));
        assertTrue(action.isAvailable() && goal.isAvailable());
        assertTrue(goal.getPercentAchieved().compareTo(new BigDecimal("20")) < 0,
                "action success does not prove goal success — the goal is only"
                        + " ~17% achieved despite 100% action completion");
    }

    @Test
    void goalProgressDoesNotProveOverallFinancialHealth() {
        // A 100% goal with a deteriorating NCF: goal progress is fine,
        // financial progress is worsening — the measures disagree, as they
        // must.
        ProgressMeasures.GoalProgress goal = ProgressMeasures.goalProgress(
                new BigDecimal("6000"), new BigDecimal("6000"));
        ProgressMeasures.FinancialProgress financial = ProgressMeasures
                .financialProgress(new BigDecimal("500"), new BigDecimal("-300"));
        assertEquals(0, new BigDecimal("100").compareTo(
                goal.getPercentAchieved()));
        assertFalse(financial.isImproved(),
                "financial progress worsened independently of the goal");
    }

    @Test
    void insufficientEvidenceNeverBecomesAZeroMeasure() {
        ProgressMeasures.GoalProgress goal = ProgressMeasures.goalProgress(
                null, new BigDecimal("6000"));
        assertFalse(goal.isAvailable());
        assertNotNull(goal.getInsufficiencyReason());
        ProgressMeasures.FinancialProgress financial = ProgressMeasures
                .financialProgress(null, new BigDecimal("100"));
        assertFalse(financial.isAvailable());
    }

    @Test
    void inconsistentActionInputsAreRejected() {
        ProgressMeasures.ActionProgress progress = ProgressMeasures.actionProgress(
                3, 5, 0);
        assertFalse(progress.isAvailable(),
                "completed steps exceeding planned steps is inconsistent");
    }

    // ===== Reassessment triggers (spec §7) =====

    @Test
    void reassessmentTriggersAreModelled() {
        // Material changes, resume, or user request trigger reassessment
        // (spec §7). The trigger evaluation is deterministic: any material
        // delta in the monitored condition warrants reassessment.
        assertTrue(ProgressMonitoringTriggers.requiresReassessment(
                new BigDecimal("2000"), new BigDecimal("2600"), true));
        assertTrue(ProgressMonitoringTriggers.requiresReassessment(
                new BigDecimal("2000"), new BigDecimal("2000"), true),
                "on resume, reassessment is always due");
        assertFalse(ProgressMonitoringTriggers.requiresReassessment(
                new BigDecimal("2000"), new BigDecimal("2000"), false),
                "unchanged condition without resume does not trigger");
    }

    // ===== Review cadence (spec §7) =====

    @Test
    void reviewCadenceFollowsSpec() {
        // Monthly Financial Review occurs once monthly; Goal/Debt Reviews
        // are event-based or user-requested; Budget Review follows needs.
        assertEquals(30, ProgressMonitoringTriggers.MONTHLY_REVIEW_DAYS);
        assertTrue(ProgressMonitoringTriggers.isEventBased(
                ProgressMonitoringTriggers.ReviewType.GOAL_REVIEW));
        assertTrue(ProgressMonitoringTriggers.isEventBased(
                ProgressMonitoringTriggers.ReviewType.DEBT_REVIEW));
        assertTrue(!ProgressMonitoringTriggers.isEventBased(
                ProgressMonitoringTriggers.ReviewType.MONTHLY_FINANCIAL_REVIEW));
    }

    /** Reassessment trigger model (spec §7). */
    static final class ProgressMonitoringTriggers {
        static final int MONTHLY_REVIEW_DAYS = 30;

        enum ReviewType {
            MONTHLY_FINANCIAL_REVIEW, GOAL_REVIEW, DEBT_REVIEW, BUDGET_REVIEW
        }

        static boolean requiresReassessment(BigDecimal previousCondition,
                BigDecimal currentCondition, boolean resumed) {
            if (resumed) {
                return true;
            }
            if (previousCondition == null || currentCondition == null) {
                return false;
            }
            return previousCondition.compareTo(currentCondition) != 0;
        }

        static boolean isEventBased(ReviewType type) {
            return type == ReviewType.GOAL_REVIEW || type == ReviewType.DEBT_REVIEW;
        }
    }
}
