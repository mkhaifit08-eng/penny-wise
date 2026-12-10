package com.errorocc8.smartstudentbudgettracker.advisor.insight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Instant;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.application.InsightEvaluationService;
import com.errorocc8.smartstudentbudgettracker.advisor.application.SupplementalEvidence;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentInput;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentEngine;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MnriResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;

/**
 * WP08-02-CORRECTION-02 Workstream A (owner decision O-1): focused regression
 * suite proving low-side Emergency Savings Coverage (ESC &lt; 1 month)
 * threshold detection behaves consistently across both the accepted input-based
 * {@link InsightEvaluationService#evaluateSavingsProgressThreshold} path and
 * the assessment-result metric path
 * ({@link InsightEvaluationService#evaluateFromAssessmentResult}), without
 * altering {@link InsightDetector#thresholdTrigger} high-side semantics or
 * unrelated BPI, DPPI, and FSI triggers.
 */
class O1SpiLowSideThresholdCorrectionTest {

    private static final YearMonth DECEMBER = YearMonth.of(2026, 12);
    private static final DataPeriod PERIOD = new DataPeriod(DECEMBER, DECEMBER);
    private static final Instant DETECTED_AT = Instant.parse("2026-12-08T04:00:00Z");

    @TempDir
    Path tempDir;

    private int serviceSeq;

    private InsightEvaluationService freshEvaluationService() {
        serviceSeq++;
        return new InsightEvaluationService(
                new InsightDetectionOrchestrator(
                        new InsightLifecycleManager(),
                        new InsightPersistenceService(
                                tempDir.resolve("f3_insights_" + serviceSeq + ".txt"))));
    }

    private static AssessmentInput inputWithEsc(
            BigDecimal savings,
            AvailabilityStatus savingsStatus,
            BigDecimal ame,
            AvailabilityStatus ameStatus) {
        return new AssessmentInput.Builder()
                .totalIncome(new BigDecimal("2000.00"), AvailabilityStatus.AVAILABLE)
                .netExpenses(new BigDecimal("800.00"), AvailabilityStatus.AVAILABLE)
                .grossExpenses(new BigDecimal("800.00"), AvailabilityStatus.AVAILABLE)
                .refundsReceived(BigDecimal.ZERO, AvailabilityStatus.AVAILABLE)
                .liquidEmergencySavings(savings, savingsStatus)
                .averageMonthlyExpenses(ame, ameStatus)
                .availableBalance(new BigDecimal("500.00"), AvailabilityStatus.AVAILABLE)
                .aggregateEligibleNetExpenses(new BigDecimal("400.00"),
                        AvailabilityStatus.AVAILABLE)
                .aggregateEligibleMonthlyBudgets(new BigDecimal("500.00"),
                        AvailabilityStatus.AVAILABLE)
                .overrunCategoryMonths(BigDecimal.ZERO, AvailabilityStatus.AVAILABLE)
                .eligibleBudgetedCategoryMonths(new BigDecimal("6"),
                        AvailabilityStatus.AVAILABLE)
                .actualEmergencySavings(
                        savingsStatus == AvailabilityStatus.AVAILABLE ? savings : null,
                        savingsStatus == AvailabilityStatus.AVAILABLE
                                ? AvailabilityStatus.AVAILABLE
                                : AvailabilityStatus.MISSING)
                .emergencySavingsTarget(new BigDecimal("3000.00"),
                        AvailabilityStatus.AVAILABLE)
                .currentMonthEtir(null, AvailabilityStatus.MISSING)
                .previousMonthEtir(null, AvailabilityStatus.MISSING)
                .mnri(new MnriResult(new BigDecimal("2000.00"),
                        AvailabilityStatus.AVAILABLE, 3, "exclusions", null))
                .monthlyDebtCommitments(new BigDecimal("150.00"),
                        AvailabilityStatus.AVAILABLE)
                .totalOutstandingDebt(new BigDecimal("5000.00"),
                        AvailabilityStatus.AVAILABLE)
                .sources(new SourceReference[] {
                        new SourceReference("TXN-0001", "F1", "CURRENT")
                })
                .build();
    }

    private static SupplementalEvidence burWithinBudgetSupplemental() {
        return new SupplementalEvidence(new BigDecimal("80.00"), null, new String[0], 3, 0);
    }

    @Test
    void escBelowOneMonthTriggersSpiInsightWithApprovedSeverityAndLifecycle() throws Exception {
        InsightEvaluationService service = freshEvaluationService();
        // 300 / 500 = 0.6 months < 1 month -> SPI triggered.
        AssessmentInput belowOne = inputWithEsc(
                new BigDecimal("300.00"), AvailabilityStatus.AVAILABLE,
                new BigDecimal("500.00"), AvailabilityStatus.AVAILABLE);

        InsightEvaluationService.EvaluationOutcome outcome =
                service.evaluateSavingsProgressThreshold(
                        belowOne, PERIOD, DETECTED_AT, "INS-O1-BELOW");

        assertTrue(outcome.hasGeneratedInsights(),
                "ESC 0.6 months (< 1 month) must trigger SPI insight");
        assertEquals(1, outcome.getGenerated().length);
        assertEquals(0, outcome.getSkippedReasons().length);

        InsightRecord record = outcome.getGenerated()[0];
        assertEquals("INS-O1-BELOW", record.getInsightId());
        assertEquals(InsightCategory.SAVINGS_PROGRESS_INSIGHT,
                record.getFingerprint().getCategory());
        assertEquals(InsightTriggerType.THRESHOLD,
                record.getFingerprint().getTriggerType());
        assertEquals(InsightSeverity.MEDIUM, record.getSeverity());
        assertEquals(InsightLifecycle.NEW, record.getLifecycle());
        assertTrue(record.getEvidenceReference().contains("0.6"));

        // Zero savings with positive AME (ESC = 0 months < 1) also triggers SPI.
        InsightEvaluationService zeroSavingsService = freshEvaluationService();
        AssessmentInput zeroSavings = inputWithEsc(
                BigDecimal.ZERO, AvailabilityStatus.AVAILABLE,
                new BigDecimal("500.00"), AvailabilityStatus.AVAILABLE);
        InsightEvaluationService.EvaluationOutcome zeroOutcome =
                zeroSavingsService.evaluateSavingsProgressThreshold(
                        zeroSavings, PERIOD, DETECTED_AT, "INS-O1-ZERO");
        assertTrue(zeroOutcome.hasGeneratedInsights(),
                "ESC 0 months (< 1 month) must trigger SPI insight");
        assertEquals(1, zeroOutcome.getGenerated().length);
    }

    @Test
    void escExactlyOneMonthProducesNoSpiInsight() throws Exception {
        InsightEvaluationService service = freshEvaluationService();
        // 500 / 500 = 1 month -> at boundary, NOT below 1 month -> no insight.
        AssessmentInput exactOne = inputWithEsc(
                new BigDecimal("500.00"), AvailabilityStatus.AVAILABLE,
                new BigDecimal("500.00"), AvailabilityStatus.AVAILABLE);

        InsightEvaluationService.EvaluationOutcome outcome =
                service.evaluateSavingsProgressThreshold(
                        exactOne, PERIOD, DETECTED_AT, "INS-O1-EXACT");

        assertFalse(outcome.hasGeneratedInsights(),
                "ESC = 1 month must not trigger low-side SPI insight");
        assertEquals(0, outcome.getGenerated().length);
        assertEquals(1, outcome.getSkippedReasons().length);
        assertTrue(outcome.getSkippedReasons()[0].contains("at or above the 1-month"));
    }

    @Test
    void escAboveOneMonthProducesNoSpiInsight() throws Exception {
        InsightEvaluationService service = freshEvaluationService();
        // 600 / 500 = 1.2 months > 1 month -> no insight.
        AssessmentInput aboveOne = inputWithEsc(
                new BigDecimal("600.00"), AvailabilityStatus.AVAILABLE,
                new BigDecimal("500.00"), AvailabilityStatus.AVAILABLE);

        InsightEvaluationService.EvaluationOutcome outcome =
                service.evaluateSavingsProgressThreshold(
                        aboveOne, PERIOD, DETECTED_AT, "INS-O1-ABOVE");

        assertFalse(outcome.hasGeneratedInsights(),
                "ESC > 1 month must not trigger SPI insight");
        assertEquals(0, outcome.getGenerated().length);
        assertEquals(1, outcome.getSkippedReasons().length);
        assertTrue(outcome.getSkippedReasons()[0].contains("1.2"));
    }

    @Test
    void missingInsufficientOrZeroAmeEvidenceProducesNoSpiInsightAndDisclosesSkipReason()
            throws Exception {
        // 1. Missing liquid emergency savings
        InsightEvaluationService missingSavingsSvc = freshEvaluationService();
        AssessmentInput missingSavings = inputWithEsc(
                null, AvailabilityStatus.MISSING,
                new BigDecimal("500.00"), AvailabilityStatus.AVAILABLE);
        InsightEvaluationService.EvaluationOutcome missingSavingsOutcome =
                missingSavingsSvc.evaluateSavingsProgressThreshold(
                        missingSavings, PERIOD, DETECTED_AT, "INS-O1-MISS-SAV");
        assertFalse(missingSavingsOutcome.hasGeneratedInsights());
        assertEquals(1, missingSavingsOutcome.getSkippedReasons().length);
        assertTrue(missingSavingsOutcome.getSkippedReasons()[0].contains("AVAILABLE"));

        // 2. Insufficient AME
        InsightEvaluationService insufficientAmeSvc = freshEvaluationService();
        AssessmentInput insufficientAme = inputWithEsc(
                new BigDecimal("200.00"), AvailabilityStatus.AVAILABLE,
                null, AvailabilityStatus.INSUFFICIENT);
        InsightEvaluationService.EvaluationOutcome insufficientAmeOutcome =
                insufficientAmeSvc.evaluateSavingsProgressThreshold(
                        insufficientAme, PERIOD, DETECTED_AT, "INS-O1-INS-AME");
        assertFalse(insufficientAmeOutcome.hasGeneratedInsights());
        assertEquals(1, insufficientAmeOutcome.getSkippedReasons().length);
        assertTrue(insufficientAmeOutcome.getSkippedReasons()[0].contains("AVAILABLE"));

        // 3. Zero AME (division undefined -> INSUFFICIENT_DATA, no insight)
        InsightEvaluationService zeroAmeSvc = freshEvaluationService();
        AssessmentInput zeroAme = inputWithEsc(
                new BigDecimal("200.00"), AvailabilityStatus.AVAILABLE,
                BigDecimal.ZERO, AvailabilityStatus.AVAILABLE);
        InsightEvaluationService.EvaluationOutcome zeroAmeOutcome =
                zeroAmeSvc.evaluateSavingsProgressThreshold(
                        zeroAme, PERIOD, DETECTED_AT, "INS-O1-ZERO-AME");
        assertFalse(zeroAmeOutcome.hasGeneratedInsights());
        assertEquals(1, zeroAmeOutcome.getSkippedReasons().length);
        assertTrue(zeroAmeOutcome.getSkippedReasons()[0].contains("INSUFFICIENT_DATA"));
    }

    @Test
    void inputBasedAndMetricBasedSpiPathsProduceConsistentOutcomesAcrossAllCases()
            throws Exception {
        AssessmentInput[] cases = new AssessmentInput[] {
                // Case 0: ESC < 1 (499.99 / 500.00 < 1) -> SPI triggered
                inputWithEsc(new BigDecimal("499.99"), AvailabilityStatus.AVAILABLE,
                        new BigDecimal("500.00"), AvailabilityStatus.AVAILABLE),
                // Case 1: ESC = 1 (500.00 / 500.00 == 1) -> no SPI
                inputWithEsc(new BigDecimal("500.00"), AvailabilityStatus.AVAILABLE,
                        new BigDecimal("500.00"), AvailabilityStatus.AVAILABLE),
                // Case 2: ESC > 1 (750.00 / 500.00 == 1.5) -> no SPI
                inputWithEsc(new BigDecimal("750.00"), AvailabilityStatus.AVAILABLE,
                        new BigDecimal("500.00"), AvailabilityStatus.AVAILABLE),
                // Case 3: Missing savings -> no SPI
                inputWithEsc(null, AvailabilityStatus.MISSING,
                        new BigDecimal("500.00"), AvailabilityStatus.AVAILABLE),
                // Case 4: Zero AME -> no SPI
                inputWithEsc(new BigDecimal("200.00"), AvailabilityStatus.AVAILABLE,
                        BigDecimal.ZERO, AvailabilityStatus.AVAILABLE)
        };
        boolean[] expectedTriggered = new boolean[] { true, false, false, false, false };

        for (int i = 0; i < cases.length; i++) {
            AssessmentInput input = cases[i];
            SupplementalEvidence supplemental = burWithinBudgetSupplemental();
            FinancialAssessmentResult result = FinancialAssessmentEngine.assess(
                    input, supplemental, false, "2026-12-08T04:00:00");

            InsightEvaluationService inputPathService = freshEvaluationService();
            InsightEvaluationService allInputPathService = freshEvaluationService();
            InsightEvaluationService metricPathService = freshEvaluationService();

            InsightEvaluationService.EvaluationOutcome directInputOutcome =
                    inputPathService.evaluateSavingsProgressThreshold(
                            input, PERIOD, DETECTED_AT, "INS-INP-" + i);
            InsightEvaluationService.EvaluationOutcome evaluateAllOutcome =
                    allInputPathService.evaluateAll(
                            input, supplemental, PERIOD, null, DETECTED_AT, "INS-ALL-" + i);
            InsightEvaluationService.EvaluationOutcome metricOutcome =
                    metricPathService.evaluateFromAssessmentResult(
                            result, input, PERIOD, DETECTED_AT, "INS-MET-" + i, null);

            boolean directTriggered = hasSpiInsight(directInputOutcome.getGenerated());
            boolean allTriggered = hasSpiInsight(evaluateAllOutcome.getGenerated());
            boolean metricTriggered = hasSpiInsight(metricOutcome.getGenerated());

            assertEquals(expectedTriggered[i], directTriggered,
                    "Direct input SPI mismatch at case " + i);
            assertEquals(expectedTriggered[i], allTriggered,
                    "evaluateAll SPI mismatch at case " + i);
            assertEquals(expectedTriggered[i], metricTriggered,
                    "Assessment-result metric SPI mismatch at case " + i);

            if (expectedTriggered[i]) {
                InsightRecord fromInput = findSpiInsight(directInputOutcome.getGenerated());
                InsightRecord fromMetric = findSpiInsight(metricOutcome.getGenerated());
                assertEquals(fromInput.getSeverity(), fromMetric.getSeverity());
                assertEquals(fromInput.getLifecycle(), fromMetric.getLifecycle());
            } else {
                assertTrue(directInputOutcome.getSkippedReasons().length > 0);
                assertTrue(metricOutcome.getSkippedReasons().length > 0);
            }
        }
    }

    @Test
    void highSideInsightDetectorContractAndOtherTriggersRemainUnchanged() throws Exception {
        // High-side InsightDetector.thresholdTrigger contract preserved untouched.
        assertFalse(InsightDetector.thresholdTrigger(
                new BigDecimal("0.6"), BigDecimal.ONE, true));
        assertFalse(InsightDetector.thresholdTrigger(
                BigDecimal.ONE, BigDecimal.ONE, true));
        assertTrue(InsightDetector.thresholdTrigger(
                new BigDecimal("105"), new BigDecimal("100"), true));

        // BPI (BUR = 80% <= 100%), DPPI (commitments AVAILABLE), and FSI (null NCF)
        // produce no spurious insights when only SPI is below 1 month.
        InsightEvaluationService service = freshEvaluationService();
        AssessmentInput lowEscOnly = inputWithEsc(
                new BigDecimal("250.00"), AvailabilityStatus.AVAILABLE,
                new BigDecimal("500.00"), AvailabilityStatus.AVAILABLE);
        InsightEvaluationService.EvaluationOutcome outcome = service.evaluateAll(
                lowEscOnly, burWithinBudgetSupplemental(), PERIOD, null,
                DETECTED_AT, "INS-ONLY-SPI");

        assertEquals(1, outcome.getGenerated().length,
                "Only SPI must fire when BUR <= 100%, debt slots are AVAILABLE, and NCF is absent");
        assertEquals(InsightCategory.SAVINGS_PROGRESS_INSIGHT,
                outcome.getGenerated()[0].getFingerprint().getCategory());
        assertEquals(3, outcome.getSkippedReasons().length,
                "BPI, DPPI, and FSI skip reasons must remain disclosed");
    }

    private static boolean hasSpiInsight(InsightRecord[] records) {
        return findSpiInsight(records) != null;
    }

    private static InsightRecord findSpiInsight(InsightRecord[] records) {
        for (InsightRecord record : records) {
            if (record.getFingerprint().getCategory()
                    == InsightCategory.SAVINGS_PROGRESS_INSIGHT) {
                return record;
            }
        }
        return null;
    }
}
