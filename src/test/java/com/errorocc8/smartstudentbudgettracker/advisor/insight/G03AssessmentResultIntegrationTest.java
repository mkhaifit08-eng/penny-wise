package com.errorocc8.smartstudentbudgettracker.advisor.insight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.application.InsightEvaluationService;
import com.errorocc8.smartstudentbudgettracker.advisor.application.SupplementalEvidence;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentInput;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentEngine;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;

/**
 * G03-A1 corrective tests: an actual {@link FinancialAssessmentResult} from
 * the G-02 scoring engine reaches {@link InsightEvaluationService} through
 * {@code evaluateFromAssessmentResult}, and its domain metrics drive the
 * BPI/SPI insight triggers.
 */
class G03AssessmentResultIntegrationTest {

    private static final YearMonth MONTH = YearMonth.of(2026, 12);
    private static final DataPeriod PERIOD = new DataPeriod(MONTH, MONTH);
    private static final java.time.Instant NOW =
            java.time.Instant.parse("2026-12-08T00:00:00Z");

    /** Builds a validated AssessmentInput with BUR above 100% and low ESC. */
    private static AssessmentInput inputWithHighBurAndLowEsc() {
        return new AssessmentInput.Builder()
                .totalIncome(new BigDecimal("2000"), AvailabilityStatus.AVAILABLE)
                .netExpenses(new BigDecimal("800"), AvailabilityStatus.AVAILABLE)
                .grossExpenses(new BigDecimal("800"), AvailabilityStatus.AVAILABLE)
                .refundsReceived(BigDecimal.ZERO, AvailabilityStatus.AVAILABLE)
                .liquidEmergencySavings(new BigDecimal("300"),
                        AvailabilityStatus.AVAILABLE)
                .averageMonthlyExpenses(new BigDecimal("500"),
                        AvailabilityStatus.AVAILABLE)
                .availableBalance(new BigDecimal("300"), AvailabilityStatus.AVAILABLE)
                .aggregateEligibleNetExpenses(new BigDecimal("800"),
                        AvailabilityStatus.AVAILABLE)
                .aggregateEligibleMonthlyBudgets(new BigDecimal("500"),
                        AvailabilityStatus.AVAILABLE)
                .overrunCategoryMonths(BigDecimal.ZERO, AvailabilityStatus.AVAILABLE)
                .eligibleBudgetedCategoryMonths(new BigDecimal("6"),
                        AvailabilityStatus.AVAILABLE)
                .actualEmergencySavings(new BigDecimal("300"),
                        AvailabilityStatus.AVAILABLE)
                .emergencySavingsTarget(new BigDecimal("3000"),
                        AvailabilityStatus.AVAILABLE)
                .currentMonthEtir(null, AvailabilityStatus.MISSING)
                .previousMonthEtir(null, AvailabilityStatus.MISSING)
                .mnri(new com.errorocc8.smartstudentbudgettracker.advisor.domain
                        .assessment.MnriResult(new BigDecimal("2000"),
                        AvailabilityStatus.AVAILABLE, 3, "exclusions", null))
                .monthlyDebtCommitments(new BigDecimal("200"),
                        AvailabilityStatus.AVAILABLE)
                .totalOutstandingDebt(new BigDecimal("8000"),
                        AvailabilityStatus.AVAILABLE)
                .sources(new com.errorocc8.smartstudentbudgettracker.advisor.domain
                        .assessment.SourceReference[] {
                        new com.errorocc8.smartstudentbudgettracker.advisor.domain
                                .assessment.SourceReference("TXN-0001", "F1",
                                "CURRENT") })
                .build();
    }

    private static SupplementalEvidence burOverSupplemental() {
        return new SupplementalEvidence(new BigDecimal("160"), null, new String[0],
                3, 0);
    }

    @TempDir
    static java.nio.file.Path tempDir;

    private static InsightEvaluationService evaluationInTemp() {
        return new InsightEvaluationService(
                new com.errorocc8.smartstudentbudgettracker.advisor.insight
                        .InsightDetectionOrchestrator(
                        new com.errorocc8.smartstudentbudgettracker.advisor.insight
                                .InsightLifecycleManager(),
                        new com.errorocc8.smartstudentbudgettracker.advisor.insight
                                .InsightPersistenceService(
                                tempDir.resolve("f3_insights.txt"))));
    }

    /** Runs the G-02 engine to produce a real assessment result. */
    private static FinancialAssessmentResult realResult() {
        return FinancialAssessmentEngine.assess(inputWithHighBurAndLowEsc(),
                burOverSupplemental(), false, "2026-12-08T00:00:00");
    }

    @Test
    void realAssessmentResultDrivesBpiAndSpiInsightDetection() throws Exception {
        FinancialAssessmentResult result = realResult();
        assertNotNull(result);
        assertEquals(FhsStatus.ASSESSED, result.getFhsStatus(),
                "fixture: all four FHS domains eligible gives overall ASSESSED"
                + " (BUR over, ESC low, DCRI/ODTI scored)");

        InsightEvaluationService evaluation = evaluationInTemp();
        InsightEvaluationService.EvaluationOutcome outcome =
                evaluation.evaluateFromAssessmentResult(result,
                        inputWithHighBurAndLowEsc(), PERIOD, NOW, "INS-A1", null);

        // BUR 160% crosses the threshold → BPI insight generated.
        assertTrue(outcome.hasGeneratedInsights(),
                "the assessment result's BUR metric (160%) must drive a BPI"
                + " insight");
        boolean bpiFound = false;
        boolean spiFound = false;
        for (InsightRecord record : outcome.getGenerated()) {
            if (record.getFingerprint().getCategory()
                    == com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightCategory.BUDGET_PERFORMANCE_INSIGHT) {
                bpiFound = true;
            }
            if (record.getFingerprint().getCategory()
                    == com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightCategory.SAVINGS_PROGRESS_INSIGHT) {
                spiFound = true;
            }
        }
        assertTrue(bpiFound, "BPI insight generated from the result's BUR metric");
        assertTrue(spiFound, "SPI insight generated from the result's ESC metric"
                + " (300/500 = 0.6 months < 1)");
    }

    @Test
    void resultMetricsMatchSpecFormulas() {
        FinancialAssessmentResult result = realResult();
        // BUR 160% → binary score 0 (§3.3 BUR). ESC 300/500 = 0.6 months →
        // score (0.6/6)×100 = 10.
        var budget = result.getDomain(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.BUDGET);
        // BUR scored (0, over budget); BOF excluded — three eligible
        // complete category-month observations required (spec §3.2 C) —
        // so the BUDGET domain is PROVISIONAL.
        assertEquals(DomainStatus.PROVISIONAL, budget.getStatus());
        var savings = result.getDomain(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.SAVINGS);
        assertEquals(DomainStatus.ASSESSED, savings.getStatus());
        assertEquals(0, new BigDecimal("10").compareTo(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                        .ScoringFunctions.escScore(new BigDecimal("0.6"))),
                "ESC 0.6 months → (0.6/6)×100 = 10");
    }

    @Test
    void nullMonthlyNcfSkipsFsiWithReason() throws Exception {
        InsightEvaluationService evaluation = evaluationInTemp();
        InsightEvaluationService.EvaluationOutcome outcome =
                evaluation.evaluateFromAssessmentResult(realResult(),
                        inputWithHighBurAndLowEsc(), PERIOD, NOW, "INS-A1", null);
        boolean fsiSkipFound = false;
        for (String reason : outcome.getSkippedReasons()) {
            if (reason.contains("FSI TREND skipped")) {
                fsiSkipFound = true;
            }
        }
        assertTrue(fsiSkipFound, "FSI skip reason disclosed for null NCF input");
    }

    @Test
    void lifecycleChainPersistsDetectionAndManagerTransition() throws Exception {
        // Full chain: evaluateFromAssessmentResult → orchestrator.detectAndPersist
        // → InsightLifecycleManager.transition → InsightPersistenceService → reload.
        InsightDetectionOrchestrator orchestrator =
                new InsightDetectionOrchestrator(new InsightLifecycleManager(),
                        new InsightPersistenceService(
                                tempDir.resolve("chain_insights.txt")));
        InsightEvaluationService evaluation =
                new InsightEvaluationService(orchestrator);
        FinancialAssessmentResult result = realResult();
        InsightEvaluationService.EvaluationOutcome outcome =
                evaluation.evaluateFromAssessmentResult(result,
                        inputWithHighBurAndLowEsc(), PERIOD, NOW, "INS-A2", null);
        assertTrue(outcome.hasGeneratedInsights(),
                "detection through the chain generates insights");
        InsightRecord detected = outcome.getGenerated()[0];
        assertEquals(InsightLifecycle.NEW, detected.getLifecycle());

        // Transition executed through the manager (not record.transitionTo).
        InsightRecord advanced = orchestrator.transitionAndPersist(
                detected.getInsightId(), InsightLifecycle.VIEWED,
                NOW.plusSeconds(60), null);
        assertEquals(InsightLifecycle.VIEWED, advanced.getLifecycle());
        assertEquals(detected.getInsightId(), advanced.getInsightId());

        // Resulting state is persisted and reload preserves it.
        InsightRecord[] reloaded = orchestrator.getPersistenceService().loadAll();
        InsightRecord persisted = null;
        for (InsightRecord record : reloaded) {
            if (record.getInsightId().equals(detected.getInsightId())) {
                persisted = record;
            }
        }
        assertNotNull(persisted, "transitioned record is persisted");
        assertEquals(InsightLifecycle.VIEWED, persisted.getLifecycle(),
                "reloaded record preserves the manager-driven lifecycle state");
    }
}
