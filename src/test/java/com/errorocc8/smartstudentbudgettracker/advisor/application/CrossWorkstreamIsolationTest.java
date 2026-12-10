package com.errorocc8.smartstudentbudgettracker.advisor.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Instant;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentInput;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentEngine;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightDetectionOrchestrator;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightLifecycleManager;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightPersistenceService;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;

/**
 * Cross-workstream isolation (WP08-02-COMBINED-01 §4): insight evaluation
 * (G-03) and assessment persistence publication (G-19(b)) remain
 * independent — an insight-side failure neither corrupts a valid
 * assessment result nor hides an assessment-persistence failure.
 */
class CrossWorkstreamIsolationTest {

    private static final YearMonth MONTH = YearMonth.of(2026, 12);
    private static final DataPeriod PERIOD = new DataPeriod(MONTH, MONTH);
    private static final Instant NOW = Instant.parse("2026-12-08T00:00:00Z");

    @TempDir
    Path tempDir;

    private static AssessmentInput highBurInput() {
        return new AssessmentInput.Builder()
                .totalIncome(new BigDecimal("2000"), AvailabilityStatus.AVAILABLE)
                .netExpenses(new BigDecimal("800"), AvailabilityStatus.AVAILABLE)
                .grossExpenses(new BigDecimal("800"), AvailabilityStatus.AVAILABLE)
                .refundsReceived(BigDecimal.ZERO, AvailabilityStatus.AVAILABLE)
                .liquidEmergencySavings(new BigDecimal("300"), AvailabilityStatus.AVAILABLE)
                .averageMonthlyExpenses(new BigDecimal("500"), AvailabilityStatus.AVAILABLE)
                .availableBalance(new BigDecimal("300"), AvailabilityStatus.AVAILABLE)
                .aggregateEligibleNetExpenses(new BigDecimal("800"), AvailabilityStatus.AVAILABLE)
                .aggregateEligibleMonthlyBudgets(new BigDecimal("500"), AvailabilityStatus.AVAILABLE)
                .overrunCategoryMonths(BigDecimal.ZERO, AvailabilityStatus.AVAILABLE)
                .eligibleBudgetedCategoryMonths(new BigDecimal("6"), AvailabilityStatus.AVAILABLE)
                .actualEmergencySavings(new BigDecimal("300"), AvailabilityStatus.AVAILABLE)
                .emergencySavingsTarget(new BigDecimal("3000"), AvailabilityStatus.AVAILABLE)
                .currentMonthEtir(null, AvailabilityStatus.MISSING)
                .previousMonthEtir(null, AvailabilityStatus.MISSING)
                .mnri(new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                        .MnriResult(new BigDecimal("2000"), AvailabilityStatus.AVAILABLE,
                        3, "exclusions", null))
                .monthlyDebtCommitments(new BigDecimal("200"), AvailabilityStatus.AVAILABLE)
                .totalOutstandingDebt(new BigDecimal("8000"), AvailabilityStatus.AVAILABLE)
                .sources(new com.errorocc8.smartstudentbudgettracker.advisor.domain
                        .assessment.SourceReference[] {
                        new com.errorocc8.smartstudentbudgettracker.advisor.domain
                                .assessment.SourceReference("TXN-0001", "F1", "CURRENT") })
                .build();
    }

    private static SupplementalEvidence burOver() {
        return new SupplementalEvidence(new BigDecimal("160"), null, new String[0], 3, 0);
    }

    @Test
    void insightFailureDoesNotCorruptValidAssessment() throws Exception {
        FinancialAssessmentResult result = FinancialAssessmentEngine.assess(
                highBurInput(), burOver(), false, "2026-12-08T00:00:00");
        assertNotNull(result);
        FhsStatus before = result.getFhsStatus();

        // Insight persistence pointed through a parent path that is a
        // regular FILE → directory creation and the atomic rewrite fail.
        Path blockedParent = tempDir.resolve("not-a-dir");
        java.nio.file.Files.writeString(blockedParent, "x");
        InsightEvaluationService evaluation = new InsightEvaluationService(
                new InsightDetectionOrchestrator(new InsightLifecycleManager(),
                        new InsightPersistenceService(
                                blockedParent.resolve("f3_insights.txt"))));
        try {
            evaluation.evaluateFromAssessmentResult(result, highBurInput(), PERIOD,
                    NOW, "INS-ISO", null);
            org.junit.jupiter.api.Assertions.fail(
                    "expected the insight persistence failure to surface");
        } catch (Exception expected) {
            // The failure must be disclosed, not swallowed.
            assertNotNull(expected.getMessage());
        }

        // The assessment result is immutable and unaffected: same FHS, same
        // domains, no state was written into it by the failed insight path.
        assertEquals(before, result.getFhsStatus());
        assertEquals(before, FinancialAssessmentEngine.assess(highBurInput(),
                burOver(), false, "2026-12-08T00:00:00").getFhsStatus());
        // No assessment-persistence files were created by the insight path.
        assertTrue(!java.nio.file.Files.exists(tempDir.resolve("f3_assessments.txt")),
                "insight failure created no assessment persistence files");
    }

    @Test
    void assessmentPersistenceFailureIsNotHiddenByInsightSuccess() throws Exception {
        // Insight evaluation succeeds (writes to a valid temp file)...
        InsightEvaluationService evaluation = new InsightEvaluationService(
                new InsightDetectionOrchestrator(new InsightLifecycleManager(),
                        new InsightPersistenceService(
                                tempDir.resolve("insights_ok.txt"))));
        FinancialAssessmentResult result = FinancialAssessmentEngine.assess(
                highBurInput(), burOver(), false, "2026-12-08T00:00:00");
        InsightEvaluationService.EvaluationOutcome outcome =
                evaluation.evaluateFromAssessmentResult(result, highBurInput(),
                        PERIOD, NOW, "INS-ISO2", null);
        assertTrue(outcome.hasGeneratedInsights(), "insight evaluation succeeded");

        // ...while assessment publication at the G-19(b) boundary fails
        // closed (C-4 gate) and the failure is surfaced independently —
        // the successful insight evaluation does not mask it.
        AssessmentPersistenceStartupService svc = new AssessmentPersistenceStartupService(
                tempDir);
        svc.recoverAndPublishOnStartup();
        IllegalStateException blocked = assertThrows(IllegalStateException.class,
                () -> svc.publishAssessment(result, candidateSnapshot(), "C-4 blocked"));
        assertTrue(blocked.getMessage().contains("C-4"),
                "assessment persistence failure surfaced verbatim");
        assertEquals(0, svc.getPublishedAssessmentCount(),
                "no assessment published despite successful insight evaluation");
    }

    /** Builds a minimal valid candidate snapshot for the publication boundary. */
    private static com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence
            .AssessmentSnapshot candidateSnapshot() {
        com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference[]
                sources = {new com.errorocc8.smartstudentbudgettracker.advisor.domain
                .assessment.SourceReference("TXN-0001", "F1", "CURRENT")};
        com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MetricResult
                metricOf = metric(com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.ETIR, "40", sources);
        com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.ContextualEvidence
                trend = context(com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.SPENDING_TREND, sources);
        com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.RelevantValues
                .SpendingEvidence spending = new com.errorocc8.smartstudentbudgettracker
                .advisor.storage.persistence.RelevantValues.SpendingEvidence(metricOf, trend);
        com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.RelevantValues
                .BudgetEvidence budget = new com.errorocc8.smartstudentbudgettracker
                .advisor.storage.persistence.RelevantValues.BudgetEvidence(
                metric(com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.BUR, "160", sources),
                metric(com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.BOF, "0", sources));
        com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.RelevantValues
                .SavingsEvidence savings = new com.errorocc8.smartstudentbudgettracker
                .advisor.storage.persistence.RelevantValues.SavingsEvidence(
                metric(com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.ESC, "0.6", sources),
                context(com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.ESA, sources),
                new BigDecimal("300"), AvailabilityStatus.AVAILABLE);
        com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MnriResult mnri =
                new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                        .MnriResult(new BigDecimal("2000"), AvailabilityStatus.AVAILABLE,
                        3, "none", sources);
        com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.RelevantValues
                .DebtEvidence debt = new com.errorocc8.smartstudentbudgettracker.advisor
                .storage.persistence.RelevantValues.DebtEvidence(
                metric(com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.DCRI, "10", sources),
                metric(com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.PAS, "0", sources),
                metric(com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.ODTI, "400", sources), mnri);
        com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.RelevantValues
                .StabilityEvidence stability = new com.errorocc8.smartstudentbudgettracker
                .advisor.storage.persistence.RelevantValues.StabilityEvidence(
                context(com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.NCF, sources),
                context(com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.ABC, sources));
        com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.RelevantValues
                values = new com.errorocc8.smartstudentbudgettracker.advisor.storage
                .persistence.RelevantValues(spending, budget, savings, debt, stability);
        return new com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence
                .AssessmentSnapshot("CANDIDATE-PENDING",
                com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.AssessmentSnapshot.RECORD_TYPE_ASSESSMENT,
                new String[] {"TXN-0001"}, "2026-12-08T00:00:00", values, PERIOD,
                "M-1.0", "CURRENT", sources, "Cross-workstream isolation test",
                "PLACEHOLDER");
    }

    private static com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
            .MetricResult metric(
            com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode
                    indicator, String value,
            com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                    .SourceReference[] sources) {
        return new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                .MetricResult(indicator, new BigDecimal(value),
                AvailabilityStatus.AVAILABLE, sources);
    }

    private static com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
            .ContextualEvidence context(
            com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode
                    indicator,
            com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                    .SourceReference[] sources) {
        return new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                .ContextualEvidence(indicator, null, "Context.",
                AvailabilityStatus.AVAILABLE, sources);
    }
}
