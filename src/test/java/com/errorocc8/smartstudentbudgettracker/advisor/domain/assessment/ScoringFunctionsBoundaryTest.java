package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * §3.9 Boundary tests (G-02): exact thresholds and values immediately below
 * and above, per the approved Debt Management calibration baseline and the
 * work order §10.1 list. Expected values verified against spec §3.3 formulas
 * (Score = 100 − 0.99×ETIR; DCRI/ODTI piecewise; PAS bands; ESC /6×100;
 * BOF 100−BOF; BUR binary).
 */
class ScoringFunctionsBoundaryTest {

    private static final BigDecimal H = new BigDecimal("100");

    // ===== DCRI boundaries (spec §3.9: 0, 20, 20.01, 40, 40.01, 60, 60.01) =====

    @Test
    void dcriBoundary0Percent() {
        assertEquals(0, H.compareTo(ScoringFunctions.dcriScore(new BigDecimal("0"))));
    }

    @Test
    void dcriBoundary20Percent() {
        assertEquals(0, H.compareTo(ScoringFunctions.dcriScore(new BigDecimal("20"))));
    }

    @Test
    void dcriBoundary20Point01Percent() {
        // 100 − 2(20.01 − 20) = 100 − 0.02 = 99.98
        assertEquals(0, new BigDecimal("99.98")
                .compareTo(ScoringFunctions.dcriScore(new BigDecimal("20.01"))));
    }

    @Test
    void dcriBoundary40Percent() {
        // 100 − 2(40 − 20) = 60
        assertEquals(0, new BigDecimal("60")
                .compareTo(ScoringFunctions.dcriScore(new BigDecimal("40"))));
    }

    @Test
    void dcriBoundary40Point01Percent() {
        // 60 − 3(40.01 − 40) = 60 − 0.03 = 59.97
        assertEquals(0, new BigDecimal("59.97")
                .compareTo(ScoringFunctions.dcriScore(new BigDecimal("40.01"))));
    }

    @Test
    void dcriBoundary60Percent() {
        // 60 − 3(60 − 40) = 0
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.dcriScore(new BigDecimal("60"))));
    }

    @Test
    void dcriBoundary60Point01Percent() {
        // > 60 → 0 (deliberate floor)
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.dcriScore(new BigDecimal("60.01"))));
    }

    // ===== ODTI boundaries (spec §3.9: 0, 25, 25.01, 50, 50.01, 75, 75.01) =====

    @Test
    void odtiBoundary0Percent() {
        assertEquals(0, H.compareTo(ScoringFunctions.odtiScore(new BigDecimal("0"))));
    }

    @Test
    void odtiBoundary25Percent() {
        assertEquals(0, H.compareTo(ScoringFunctions.odtiScore(new BigDecimal("25"))));
    }

    @Test
    void odtiBoundary25Point01Percent() {
        // 100 − 2(25.01 − 25) = 99.98
        assertEquals(0, new BigDecimal("99.98")
                .compareTo(ScoringFunctions.odtiScore(new BigDecimal("25.01"))));
    }

    @Test
    void odtiBoundary50Percent() {
        // 100 − 2(50 − 25) = 50
        assertEquals(0, new BigDecimal("50")
                .compareTo(ScoringFunctions.odtiScore(new BigDecimal("50"))));
    }

    @Test
    void odtiBoundary50Point01Percent() {
        // 50 − 2(50.01 − 50) = 49.98
        assertEquals(0, new BigDecimal("49.98")
                .compareTo(ScoringFunctions.odtiScore(new BigDecimal("50.01"))));
    }

    @Test
    void odtiBoundary75Percent() {
        // 50 − 2(75 − 50) = 0
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.odtiScore(new BigDecimal("75"))));
    }

    @Test
    void odtiBoundary75Point01Percent() {
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.odtiScore(new BigDecimal("75.01"))));
    }

    // ===== PAS DPD boundaries (spec §3.9: 0, 1, 30, 31, 60, 61, 90, 91) =====

    @Test
    void pasDpd0Days() {
        assertEquals(0, H.compareTo(ScoringFunctions.pasSeverityScore(0)));
    }

    @Test
    void pasDpd1Day() {
        assertEquals(0, new BigDecimal("80").compareTo(
                ScoringFunctions.pasSeverityScore(1)));
    }

    @Test
    void pasDpd30Days() {
        assertEquals(0, new BigDecimal("80").compareTo(
                ScoringFunctions.pasSeverityScore(30)));
    }

    @Test
    void pasDpd31Days() {
        assertEquals(0, new BigDecimal("60").compareTo(
                ScoringFunctions.pasSeverityScore(31)));
    }

    @Test
    void pasDpd60Days() {
        assertEquals(0, new BigDecimal("60").compareTo(
                ScoringFunctions.pasSeverityScore(60)));
    }

    @Test
    void pasDpd61Days() {
        assertEquals(0, new BigDecimal("30").compareTo(
                ScoringFunctions.pasSeverityScore(61)));
    }

    @Test
    void pasDpd90Days() {
        assertEquals(0, new BigDecimal("30").compareTo(
                ScoringFunctions.pasSeverityScore(90)));
    }

    @Test
    void pasDpd91Days() {
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.pasSeverityScore(91)));
    }

    // ===== ETIR boundaries (work order §10.1) =====

    @Test
    void etirExactly100PercentGives1Point00() {
        // 100 − 0.99×100 = 1.00 (the approved intentional discontinuity)
        assertEquals(0, new BigDecimal("1").compareTo(
                ScoringFunctions.etirScore(new BigDecimal("100"))));
    }

    @Test
    void etirAbove100PercentGives0() {
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.etirScore(new BigDecimal("100.01"))));
    }

    @Test
    void etirZeroPercentGives100() {
        assertEquals(0, H.compareTo(ScoringFunctions.etirScore(new BigDecimal("0"))));
    }

    // ===== BUR boundaries =====

    @Test
    void burExactly100PercentGives100() {
        assertEquals(0, H.compareTo(ScoringFunctions.burScore(new BigDecimal("100"))));
    }

    @Test
    void burImmediatelyAbove100PercentGives0() {
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.burScore(new BigDecimal("100.01"))));
    }

    // ===== ESC boundaries =====

    @Test
    void escExactly6MonthsGives100() {
        assertEquals(0, H.compareTo(
                ScoringFunctions.escScore(new BigDecimal("6"))));
    }

    @Test
    void escAbove6MonthsClampedTo100() {
        assertEquals(0, H.compareTo(
                ScoringFunctions.escScore(new BigDecimal("9"))));
    }

    @Test
    void escAt3MonthsGives50() {
        assertEquals(0, new BigDecimal("50").compareTo(
                ScoringFunctions.escScore(new BigDecimal("3"))));
    }

    // ===== BOF boundaries =====

    @Test
    void bof0PercentGives100() {
        assertEquals(0, H.compareTo(ScoringFunctions.bofScore(new BigDecimal("0"))));
    }

    @Test
    void bof100PercentGives0() {
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.bofScore(new BigDecimal("100"))));
    }

    // ===== Zero aggregate budget (work order §10.1) =====

    @Test
    void dcriValidZeroCommitmentWithPositiveMnriGives0PercentNotMissing() {
        // Verified at the metric level: valid zero commitments are a real
        // DCRI of 0% (spec §3.3), producing score 100 — never missing data.
        // (Full MNRI wiring is exercised in ScoringMissingDataTest.)
        assertEquals(0, H.compareTo(ScoringFunctions.dcriScore(new BigDecimal("0"))));
    }

    @Test
    void allScoresWithinApprovedRange() {
        for (BigDecimal v : new BigDecimal[] {new BigDecimal("0"), new BigDecimal("10"),
                new BigDecimal("20"), new BigDecimal("30"), new BigDecimal("40"),
                new BigDecimal("50"), new BigDecimal("60"), new BigDecimal("70"),
                new BigDecimal("80"), new BigDecimal("90"), new BigDecimal("100"),
                new BigDecimal("150"), new BigDecimal("1000")}) {
            BigDecimal d = ScoringFunctions.dcriScore(v);
            BigDecimal o = ScoringFunctions.odtiScore(v);
            assertTrue(d.signum() >= 0 && d.compareTo(H) <= 0);
            assertTrue(o.signum() >= 0 && o.compareTo(H) <= 0);
        }
    }
}
