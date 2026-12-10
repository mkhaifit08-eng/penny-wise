package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * §3.9 Extreme-value tests (G-02): saturation, clamping, very large and very
 * small values, high ratios, extreme DPD, precision behaviour and invalid
 * inputs (handled by the approved status contract, never invented rules).
 */
class ScoringFunctionsExtremeValueTest {

    private static final BigDecimal H = new BigDecimal("100");

    @Test
    void veryLargeDcriClampsToZero() {
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.dcriScore(new BigDecimal("1000000"))));
    }

    @Test
    void veryLargeOdtiClampsToZero() {
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.odtiScore(new BigDecimal("1000000"))));
    }

    @Test
    void veryLargeEscrClampsTo100() {
        assertEquals(0, H.compareTo(
                ScoringFunctions.escScore(new BigDecimal("600"))));
    }

    @Test
    void veryLargeEtitClampsToZero() {
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.etirScore(new BigDecimal("999999"))));
    }

    @Test
    void veryLargeBofClampsToZero() {
        // BOF above 100 is clamped (raw metric untouched by the clamp).
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.bofScore(new BigDecimal("150"))));
    }

    @Test
    void extremeDpdClampsToZeroSeverity() {
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.pasSeverityScore(10_000)));
    }

    @Test
    void tinyPositiveDcriStaysAt100() {
        assertEquals(0, H.compareTo(
                ScoringFunctions.dcriScore(new BigDecimal("0.0001"))));
    }

    @Test
    void tinyPositiveOdtiStaysAt100() {
        assertEquals(0, H.compareTo(
                ScoringFunctions.odtiScore(new BigDecimal("0.0001"))));
    }

    @Test
    void tinyPositiveEscRoundsOnlyAtFinalStage() {
        // 0.01 months → (0.01/6)×100 = 0.1666… — internal precision kept,
        // clamped within 0–100, not rounded to an integer prematurely.
        BigDecimal score = ScoringFunctions.escScore(new BigDecimal("0.01"));
        assertTrue(score.signum() > 0);
        assertTrue(score.compareTo(H) < 0);
        assertTrue(score.compareTo(new BigDecimal("0.17")) < 0
                        && score.compareTo(new BigDecimal("0.16")) >= 0,
                "internal precision preserved: " + score.toPlainString());
    }

    @Test
    void negativeMetricValuesAreRejectedByCarrierContract() {
        // The approved contract (MetricResult) rejects negative values with
        // IllegalArgumentException — no invented business rule handles them.
        assertThrows(IllegalArgumentException.class, () -> new MetricResult(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.ETIR,
                new BigDecimal("-1"),
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus.AVAILABLE,
                null));
    }

    @Test
    void highDebtRatiosRemainDeterministic() {
        BigDecimal a = ScoringFunctions.dcriScore(new BigDecimal("500"));
        BigDecimal b = ScoringFunctions.dcriScore(new BigDecimal("500"));
        assertEquals(0, a.compareTo(b), "deterministic scoring");
    }

    @Test
    void pasSeverityAtExtremeBoundariesIsDeterministic() {
        assertEquals(0, ScoringFunctions.pasSeverityScore(Integer.MAX_VALUE)
                .compareTo(BigDecimal.ZERO));
        assertEquals(0, H.compareTo(ScoringFunctions.pasSeverityScore(0)));
    }
}
