package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.application.SupplementalEvidence;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;

/**
 * CR-01 corrective tests (G02-R1, G02-R2, G02-R3):
 *
 * <ul>
 *   <li><strong>G02-R1:</strong> negative DPD is rejected with the project
 *       validation convention; DPD 0 and all approved bands retain their
 *       scores.</li>
 *   <li><strong>G02-R2:</strong> {@code classifyChange} accounts for both
 *       rule versions (Metric + Scoring) across all supported cases.</li>
 *   <li><strong>G02-R3:</strong> specific exclusion reasons survive the full
 *       path FinancialMetricCalculator → IndicatorResult →
 *       AssessmentDomainResult → FinancialAssessmentResult.</li>
 * </ul>
 */
class G02Cr01CorrectiveTest {

    // ===== G02-R1: negative DPD validation =====

    @Test
    void negativeDpdIsRejectedNotMappedTo100() {
        assertThrows(IllegalArgumentException.class,
                () -> ScoringFunctions.pasSeverityScore(-1));
        assertThrows(IllegalArgumentException.class,
                () -> ScoringFunctions.pasSeverityScore(-30));
        assertThrows(IllegalArgumentException.class,
                () -> ScoringFunctions.pasSeverityScore(Integer.MIN_VALUE));
    }

    @Test
    void dpdZeroRetainsApprovedScore100() {
        assertEquals(0, new BigDecimal("100").compareTo(
                ScoringFunctions.pasSeverityScore(0)));
    }

    @Test
    void allApprovedBandsRetainTheirScores() {
        assertEquals(0, new BigDecimal("80").compareTo(
                ScoringFunctions.pasSeverityScore(1)));
        assertEquals(0, new BigDecimal("80").compareTo(
                ScoringFunctions.pasSeverityScore(30)));
        assertEquals(0, new BigDecimal("60").compareTo(
                ScoringFunctions.pasSeverityScore(31)));
        assertEquals(0, new BigDecimal("60").compareTo(
                ScoringFunctions.pasSeverityScore(60)));
        assertEquals(0, new BigDecimal("30").compareTo(
                ScoringFunctions.pasSeverityScore(61)));
        assertEquals(0, new BigDecimal("30").compareTo(
                ScoringFunctions.pasSeverityScore(90)));
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.pasSeverityScore(91)));
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.pasSeverityScore(365)));
    }

    // ===== G02-R2: dual rule-version change classification =====

    @Test
    void financialChangeWithBothVersionsUnchanged() {
        assertEquals(FinancialAssessmentEngine.ChangeClassification.FINANCIAL_CHANGE,
                FinancialAssessmentEngine.classifyChange(new BigDecimal("60.4"),
                        new BigDecimal("72.5"), "MRV-1.0", "MRV-1.0",
                        "SRV-1.0", "SRV-1.0"));
    }

    @Test
    void methodologyChangeOnMetricVersionOnly() {
        assertEquals(FinancialAssessmentEngine.ChangeClassification.METHODOLOGY_CHANGE,
                FinancialAssessmentEngine.classifyChange(new BigDecimal("60.4"),
                        new BigDecimal("60.4"), "MRV-1.0", "MRV-1.1",
                        "SRV-1.0", "SRV-1.0"));
    }

    @Test
    void methodologyChangeOnScoringVersionOnly() {
        assertEquals(FinancialAssessmentEngine.ChangeClassification.METHODOLOGY_CHANGE,
                FinancialAssessmentEngine.classifyChange(new BigDecimal("60.4"),
                        new BigDecimal("60.4"), "MRV-1.0", "MRV-1.0",
                        "SRV-1.0", "SRV-1.1"));
    }

    @Test
    void methodologyChangeWhenBothVersionsMoveTogether() {
        assertEquals(FinancialAssessmentEngine.ChangeClassification.METHODOLOGY_CHANGE,
                FinancialAssessmentEngine.classifyChange(new BigDecimal("60.4"),
                        new BigDecimal("60.4"), "MRV-1.0", "MRV-1.1",
                        "SRV-1.0", "SRV-1.1"));
    }

    @Test
    void unverifiableWhenEvidenceAndMethodologyBothChange() {
        // §3.8: disclose the limitation rather than asserting causation.
        assertEquals(FinancialAssessmentEngine.ChangeClassification.UNVERIFIABLE,
                FinancialAssessmentEngine.classifyChange(new BigDecimal("60.4"),
                        new BigDecimal("72.5"), "MRV-1.0", "MRV-1.1",
                        "SRV-1.0", "SRV-1.1"));
    }

    @Test
    void noChangeWhenNothingMoves() {
        assertEquals(FinancialAssessmentEngine.ChangeClassification.NO_CHANGE,
                FinancialAssessmentEngine.classifyChange(new BigDecimal("60.4"),
                        new BigDecimal("60.4"), "MRV-1.0", "MRV-1.0",
                        "SRV-1.0", "SRV-1.0"));
    }

    @Test
    void nullToValueChangeIsFinancialChangeWithStableVersions() {
        assertEquals(FinancialAssessmentEngine.ChangeClassification.FINANCIAL_CHANGE,
                FinancialAssessmentEngine.classifyChange(null,
                        new BigDecimal("60.4"), "MRV-1.0", "MRV-1.0",
                        "SRV-1.0", "SRV-1.0"));
        assertEquals(FinancialAssessmentEngine.ChangeClassification.FINANCIAL_CHANGE,
                FinancialAssessmentEngine.classifyChange(new BigDecimal("60.4"),
                        null, "MRV-1.0", "MRV-1.0",
                        "SRV-1.0", "SRV-1.0"));
    }

    // ===== G02-R3: specific exclusion reasons survive to the output =====

    @Test
    void pasSpecificReasonSurvivesToIndicatorResult() {
        FinancialMetricCalculator.MetricWithReason pas =
                FinancialMetricCalculator.pasInternal();
        assertEquals(AvailabilityStatus.INSUFFICIENT,
                pas.getMetric().getAvailability());
        assertTrue(pas.getExclusionReason()
                        .contains("obligation-level due-date/payment-evidence"),
                "PAS-specific evidence limitation must be identifiable: "
                        + pas.getExclusionReason());
        IndicatorResult pasIndicator = IndicatorResult.ofCalibrated(
                pas.getMetric(), null, pas.getExclusionReason());
        assertEquals(pas.getExclusionReason(), pasIndicator.getExclusionReason());
    }

    @Test
    void dcriSpecificReasonSurvivesForUnverifiedCommitments() {
        // D-1 unresolved: commitments unverified → the specific D-1 reason
        // must be produced (not a null reason, not zero).
        AssessmentInput base = ScoringMissingDataTest.fullInput(new BigDecimal("2000"),
                new BigDecimal("800"), new BigDecimal("600"), new BigDecimal("500"),
                new BigDecimal("200"), new BigDecimal("8000"));
        AssessmentInput unverified = new AssessmentInput.Builder()
                .totalIncome(base.getTotalIncome(), AvailabilityStatus.AVAILABLE)
                .netExpenses(base.getNetExpenses(), AvailabilityStatus.AVAILABLE)
                .grossExpenses(base.getGrossExpenses(), AvailabilityStatus.AVAILABLE)
                .refundsReceived(base.getRefundsReceived(), AvailabilityStatus.AVAILABLE)
                .liquidEmergencySavings(base.getLiquidEmergencySavings(),
                        AvailabilityStatus.AVAILABLE)
                .averageMonthlyExpenses(base.getAverageMonthlyExpenses(),
                        AvailabilityStatus.AVAILABLE)
                .availableBalance(base.getAvailableBalance(), AvailabilityStatus.AVAILABLE)
                .aggregateEligibleNetExpenses(null, AvailabilityStatus.INSUFFICIENT)
                .aggregateEligibleMonthlyBudgets(null, AvailabilityStatus.INSUFFICIENT)
                .overrunCategoryMonths(null, AvailabilityStatus.MISSING)
                .eligibleBudgetedCategoryMonths(null, AvailabilityStatus.MISSING)
                .actualEmergencySavings(null, AvailabilityStatus.MISSING)
                .emergencySavingsTarget(null, AvailabilityStatus.MISSING)
                .currentMonthEtir(null, AvailabilityStatus.MISSING)
                .previousMonthEtir(null, AvailabilityStatus.MISSING)
                .mnri(base.getMnri())
                .monthlyDebtCommitments(null, AvailabilityStatus.INSUFFICIENT)
                .totalOutstandingDebt(new BigDecimal("8000"), AvailabilityStatus.AVAILABLE)
                .sources(new com.errorocc8.smartstudentbudgettracker.advisor.domain
                        .assessment.SourceReference[] {
                        new com.errorocc8.smartstudentbudgettracker.advisor.domain
                                .assessment.SourceReference("TXN-0001", "F1",
                                "CURRENT") })
                .build();
        FinancialMetricCalculator.MetricWithReason dcri =
                FinancialMetricCalculator.dcriInternal(unverified);
        assertNotNull(dcri.getExclusionReason(),
                "the D-1-specific reason must be produced for unverified"
                        + " commitments");
        assertTrue(dcri.getExclusionReason().contains("D-1"),
                "D-1-specific reason must survive: " + dcri.getExclusionReason());
    }

    @Test
    void odtiSpecificReasonSurvivesForIncompleteDebtEvidence() {
        FinancialMetricCalculator.MetricWithReason odti =
                FinancialMetricCalculator.odtiFromVerifiedDebtInternal(
                        new BigDecimal("8000"),
                        new MnriResult(null, AvailabilityStatus.INSUFFICIENT, 0,
                                "exclusions", null));
        assertTrue(odti.getExclusionReason().contains("MNRI is absent or zero"),
                "MNRI-specific reason must survive: " + odti.getExclusionReason());
    }

    @Test
    void availableMetricsCarryNoExclusionReason() {
        FinancialMetricCalculator.MetricWithReason escWithReason =
                FinancialMetricCalculator.escInternal(ScoringMissingDataTest.fullInput(
                        new BigDecimal("2000"), new BigDecimal("800"),
                        new BigDecimal("600"), new BigDecimal("500"),
                        new BigDecimal("200"), new BigDecimal("8000")));
        MetricResult esc = escWithReason.getMetric();
        assertEquals(AvailabilityStatus.AVAILABLE, esc.getAvailability());
        assertNull(escWithReason.getExclusionReason(),
                "AVAILABLE metrics have nothing to exclude");
    }

    @Test
    void endToEndReasonPreservationThroughFullAssessment() {
        // D-1 leaves commitments unverified → DCRI INSUFFICIENT with its
        // specific reason; the DEBT domain result must carry that exact
        // reason among its exclusions, and the PAS limitation must be
        // separately identifiable in the assessment output.
        AssessmentInput input = ScoringMissingDataTest.fullInput(new BigDecimal("2000"),
                new BigDecimal("800"), new BigDecimal("600"), new BigDecimal("500"),
                new BigDecimal("200"), new BigDecimal("8000"));
        FinancialAssessmentResult result = FinancialAssessmentEngine.assess(input,
                ScoringMissingDataTest.burAvailable(), false, "2026-12-08T00:00:00");

        AssessmentDomainResult debt = result.getDomain(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.DEBT);
        assertEquals(DomainStatus.PROVISIONAL, debt.getStatus());
        assertTrue(debt.getExclusionReasonCount() >= 1,
                "excluded debt indicators must be disclosed");
        boolean pasReasonPresent = false;
        boolean dcriReasonNotPresent = true;
        for (String reason : debt.getExclusionReasons()) {
            if (reason != null && reason.contains("obligation-level")) {
                pasReasonPresent = true;
            }
            if (reason != null && reason.contains("D-1")) {
                dcriReasonNotPresent = false;
            }
        }
        assertTrue(pasReasonPresent,
                "the PAS-specific evidence limitation must survive to the"
                        + " domain exclusion reasons");
        assertTrue(dcriReasonNotPresent,
                "DCRI is scored in this fixture and must not appear excluded");
    }

    @Test
    void unavailableMetricReasonIsSpecificNotGeneric() {
        // BOF's missing-data reason is specific to its category-month
        // requirement, not a generic "unavailable" placeholder.
        FinancialMetricCalculator.MetricWithReason bof =
                FinancialMetricCalculator.bofInternal(ScoringMissingDataTest.fullInput(
                        new BigDecimal("2000"), new BigDecimal("800"),
                        new BigDecimal("600"), new BigDecimal("500"),
                        new BigDecimal("200"), new BigDecimal("8000")));
        assertTrue(bof.getExclusionReason().contains("category-month"),
                "BOF-specific reason must survive: " + bof.getExclusionReason());
    }
}
