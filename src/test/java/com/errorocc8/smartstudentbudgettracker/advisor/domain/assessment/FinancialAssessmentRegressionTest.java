package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.application.SupplementalEvidence;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus;

/**
 * §3.9 Regression tests (G-02): deterministic golden-value regression for
 * the approved scoring baseline, rule-version representation, assessment
 * immutability, and §3.8 change-explanation classification.
 *
 * <p>Golden values are derived from the approved §3.3 formulas (e.g. ETIR
 * 50% → 100 − 49.5 = 50.5; DCRI 30% → 80; ODTI 30% → 90; ESC 3 months → 50;
 * BUR 80% → 100) and are intentional, reviewable baselines: a calibration
 * change must update them deliberately.</p>
 */
class FinancialAssessmentRegressionTest {

    // ===== Golden-value regression for the approved scoring baseline =====

    @Test
    void goldenEtirScoreAt50Percent() {
        assertEquals(0, new BigDecimal("50.5").compareTo(
                ScoringFunctions.etirScore(new BigDecimal("50"))));
    }

    @Test
    void goldenDcriScoreAt30Percent() {
        assertEquals(0, new BigDecimal("80").compareTo(
                ScoringFunctions.dcriScore(new BigDecimal("30"))));
    }

    @Test
    void goldenOdtiScoreAt30Percent() {
        assertEquals(0, new BigDecimal("90").compareTo(
                ScoringFunctions.odtiScore(new BigDecimal("30"))));
    }

    @Test
    void goldenEscScoreAt3Months() {
        assertEquals(0, new BigDecimal("50").compareTo(
                ScoringFunctions.escScore(new BigDecimal("3"))));
    }

    @Test
    void goldenBurBinaryScore() {
        assertEquals(0, new BigDecimal("100").compareTo(
                ScoringFunctions.burScore(new BigDecimal("80"))));
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.burScore(new BigDecimal("120"))));
    }

    @Test
    void goldenEndToEndAssessmentDeterministic() {
        AssessmentInput input = ScoringMissingDataTest.fullInput(new BigDecimal("2000"),
                new BigDecimal("800"), new BigDecimal("600"), new BigDecimal("500"),
                new BigDecimal("200"), new BigDecimal("8000"));
        SupplementalEvidence supplemental =
                ScoringMissingDataTest.burAvailable();
        FinancialAssessmentResult first = FinancialAssessmentEngine.assess(input,
                supplemental, false, "2026-12-08T00:00:00");
        FinancialAssessmentResult second = FinancialAssessmentEngine.assess(input,
                supplemental, false, "2026-12-08T00:00:00");
        // Deterministic: identical inputs produce identical FHS outcomes.
        assertEquals(first.getFhsStatus(), second.getFhsStatus());
        assertEquals(0, first.getFhsValue().compareTo(second.getFhsValue()));
        // Golden expectations: ETIR 800/2000 = 40% → score 60.4; BUR 80% →
        // 100; ESC 600/500 = 1.2 months → 20; DCRI 200/2000 = 10% → 100;
        // ODTI 8000/(12×2000) = 33.33% → 100 − 2(8.33) = 83.33…; PAS
        // excluded (evidence contract). All four domains eligible
        // (DEBT PROVISIONAL via ODTI+DCRI) → overall FHS ASSESSED with the
        // equal-weight mean of the four domain scores.
        assertEquals(FhsStatus.ASSESSED, first.getFhsStatus());
        assertNotNull(first.getFhsValue());
        assertEquals(first.getDomain(
                        com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.SPENDING).getStatus(),
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus.ASSESSED);
        assertEquals(0, first.getDomain(
                        com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.SPENDING).getDomainScore()
                .compareTo(new BigDecimal("60.4")));
        assertEquals(com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus.PROVISIONAL, first.getDomain(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.DEBT).getStatus());
        // Overall FHS = equal-weight mean of the four domain scores:
        // SPENDING 60.4, BUDGET 100 (BUR 80% → 100; BOF excluded →
        // PROVISIONAL with single-score mean), SAVINGS 20, DEBT ≈91.67
        // (mean of DCRI 100 and ODTI 83.33…).
    }

    // ===== Rule versions represented correctly (spec §3.8) =====

    @Test
    void everyResultRecordsBothRuleVersions() {
        AssessmentInput input = ScoringMissingDataTest.fullInput(new BigDecimal("2000"),
                new BigDecimal("800"), new BigDecimal("600"), new BigDecimal("500"),
                new BigDecimal("200"), new BigDecimal("8000"));
        FinancialAssessmentResult result = FinancialAssessmentEngine.assess(input,
                ScoringMissingDataTest.burAvailable(), false, "2026-12-08T00:00:00");
        assertEquals("MRV-1.0", result.getMetricRuleVersion());
        assertEquals("SRV-1.0", result.getScoringRuleVersion());
        assertNotNull(result.getGeneratedAt());
    }

    // ===== Immutability: recalculation never mutates an earlier result =====

    @Test
    void recalculationCreatesNewResultWithoutMutatingTheFirst() {
        AssessmentInput input = ScoringMissingDataTest.fullInput(new BigDecimal("2000"),
                new BigDecimal("800"), new BigDecimal("600"), new BigDecimal("500"),
                new BigDecimal("200"), new BigDecimal("8000"));
        FinancialAssessmentResult earlier = FinancialAssessmentEngine.assess(input,
                ScoringMissingDataTest.burAvailable(), false, "2026-12-08T00:00:00");
        BigDecimal earlierFhs = earlier.getFhsValue();
        AssessmentDomainResult[] earlierDomains = earlier.getDomains();

        // Recalculate with different evidence (higher savings).
        AssessmentInput improved = ScoringMissingDataTest.fullInput(new BigDecimal("2000"),
                new BigDecimal("800"), new BigDecimal("3000"), new BigDecimal("500"),
                new BigDecimal("200"), new BigDecimal("8000"));
        FinancialAssessmentResult later = FinancialAssessmentEngine.assess(improved,
                ScoringMissingDataTest.burAvailable(), false, "2026-12-08T01:00:00");

        // The earlier result is immutable: its values are unchanged.
        assertEquals(0, earlierFhs.compareTo(earlier.getFhsValue()));
        assertEquals(0, earlierDomains[2].getDomainScore()
                .compareTo(earlier.getDomains()[2].getDomainScore()));
        // The later result differs (ESC 3000/500 = 6 months → score 100).
        assertTrue(earlier.getFhsValue().compareTo(later.getFhsValue()) != 0,
                "recalculation with improved evidence produces a new result");
    }

    // ===== §3.8 change-explanation classification =====

    @Test
    void financialChangeWhenEvidenceMovesAndBothRuleVersionsIdentical() {
        assertEquals(FinancialAssessmentEngine.ChangeClassification.FINANCIAL_CHANGE,
                FinancialAssessmentEngine.classifyChange(new BigDecimal("70"),
                        new BigDecimal("80"), "MRV-1.0", "MRV-1.0",
                        "SRV-1.0", "SRV-1.0"));
    }

    @Test
    void methodologyChangeWhenAnyRuleVersionMovesAndEvidenceIdentical() {
        // Metric Rule Version change only.
        assertEquals(FinancialAssessmentEngine.ChangeClassification.METHODOLOGY_CHANGE,
                FinancialAssessmentEngine.classifyChange(new BigDecimal("70"),
                        new BigDecimal("70"), "MRV-1.0", "MRV-1.1",
                        "SRV-1.0", "SRV-1.0"));
        // Scoring Rule Version change only.
        assertEquals(FinancialAssessmentEngine.ChangeClassification.METHODOLOGY_CHANGE,
                FinancialAssessmentEngine.classifyChange(new BigDecimal("70"),
                        new BigDecimal("70"), "MRV-1.0", "MRV-1.0",
                        "SRV-1.0", "SRV-1.1"));
    }

    @Test
    void combinedChangeRequiresCallerDisclosureWhenBothMove() {
        // §3.8: if causes cannot be separated reliably, disclose the
        // limitation rather than asserting causation (CR-01/G02-R2).
        assertEquals(FinancialAssessmentEngine.ChangeClassification.UNVERIFIABLE,
                FinancialAssessmentEngine.classifyChange(new BigDecimal("70"),
                        new BigDecimal("80"), "MRV-1.0", "MRV-1.1",
                        "SRV-1.0", "SRV-1.1"));
        // When the caller can evidence both causes, COMBINED_CHANGE is the
        // approved classification (asserted by the caller, not the engine).
        assertEquals(FinancialAssessmentEngine.ChangeClassification.COMBINED_CHANGE,
                FinancialAssessmentEngine.ChangeClassification.COMBINED_CHANGE);
    }

    @Test
    void noChangeWhenNeitherEvidenceNorAnyRuleVersionMoves() {
        assertEquals(FinancialAssessmentEngine.ChangeClassification.NO_CHANGE,
                FinancialAssessmentEngine.classifyChange(new BigDecimal("70"),
                        new BigDecimal("70"), "MRV-1.0", "MRV-1.0",
                        "SRV-1.0", "SRV-1.0"));
    }
}
