package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

/**
 * §3.9 Monotonicity tests (G-02): scores move in the approved direction as
 * metrics worsen or improve, across intervals and discontinuities.
 */
class ScoringFunctionsMonotonicityTest {

    private static final BigDecimal H = new BigDecimal("100");

    private static boolean nonIncreasing(BigDecimal a, BigDecimal b) {
        return a.compareTo(b) >= 0;
    }

    private static boolean nonDecreasing(BigDecimal a, BigDecimal b) {
        return a.compareTo(b) <= 0;
    }

    @Test
    void etirWorseningNeverImprovesScore() {
        BigDecimal previous = ScoringFunctions.etirScore(BigDecimal.ZERO);
        for (int i = 1; i <= 200; i++) {
            BigDecimal current = ScoringFunctions.etirScore(BigDecimal.valueOf(i));
            assertTrue(nonIncreasing(previous, current),
                    "ETIR score must be non-increasing as ETIR rises at " + i + "%");
            previous = current;
        }
    }

    @Test
    void etirDiscontinuityAt100IsApproved() {
        // Just below 100: > 1.00; exactly 100: 1.00; above 100: 0 — the
        // approved discontinuity, so the score is non-increasing overall.
        BigDecimal below = ScoringFunctions.etirScore(new BigDecimal("99.99"));
        BigDecimal at = ScoringFunctions.etirScore(new BigDecimal("100"));
        BigDecimal above = ScoringFunctions.etirScore(new BigDecimal("100.01"));
        assertTrue(nonIncreasing(below, at));
        assertTrue(nonIncreasing(at, above));
    }

    @Test
    void burCrossingAbove100FollowsBinaryMapping() {
        assertEquals(0, H.compareTo(ScoringFunctions.burScore(new BigDecimal("99.99"))));
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.burScore(new BigDecimal("100.01"))));
    }

    @Test
    void bofIncreasingNeverImprovesScore() {
        BigDecimal previous = ScoringFunctions.bofScore(BigDecimal.ZERO);
        for (int i = 1; i <= 100; i++) {
            BigDecimal current = ScoringFunctions.bofScore(BigDecimal.valueOf(i));
            assertTrue(nonIncreasing(previous, current),
                    "BOF score must be non-increasing as BOF rises at " + i + "%");
            previous = current;
        }
    }

    @Test
    void escIncreasingImprovesOrMaintainsScoreUntilCap() {
        BigDecimal previous = ScoringFunctions.escScore(BigDecimal.ZERO);
        for (int i = 1; i <= 12; i++) {
            BigDecimal current = ScoringFunctions.escScore(BigDecimal.valueOf(i));
            assertTrue(nonDecreasing(previous, current),
                    "ESC score must be non-decreasing as coverage rises at " + i
                            + " months");
            previous = current;
        }
        assertTrue(H.compareTo(ScoringFunctions.escScore(new BigDecimal("12"))) == 0,
                "ESC saturates at its 6-month approved cap");
    }

    @Test
    void dcriIncreasingNeverImprovesScore() {
        BigDecimal previous = ScoringFunctions.dcriScore(BigDecimal.ZERO);
        for (int i = 1; i <= 100; i++) {
            BigDecimal current = ScoringFunctions.dcriScore(BigDecimal.valueOf(i));
            assertTrue(nonIncreasing(previous, current),
                    "DCRI score must be non-increasing as DCRI rises at " + i + "%");
            previous = current;
        }
    }

    @Test
    void dcriPiecewiseSlopesFollowSpec() {
        // 20→30: 100 − 2(10) = 80 (slope −2); 30→40: another −2 → 60.
        assertEquals(0, new BigDecimal("80").compareTo(
                ScoringFunctions.dcriScore(new BigDecimal("30"))));
        assertEquals(0, new BigDecimal("60").compareTo(
                ScoringFunctions.dcriScore(new BigDecimal("40"))));
        // 40→50: 60 − 3(10) = 30 (slope −3 in the 40–60 band).
        assertEquals(0, new BigDecimal("30").compareTo(
                ScoringFunctions.dcriScore(new BigDecimal("50"))));
        // Monotone through the breakpoint: d(40) >= d(40.01).
        assertTrue(ScoringFunctions.dcriScore(new BigDecimal("40"))
                .compareTo(ScoringFunctions.dcriScore(new BigDecimal("40.01"))) >= 0);
    }

    @Test
    void odtiIncreasingNeverImprovesScore() {
        BigDecimal previous = ScoringFunctions.odtiScore(BigDecimal.ZERO);
        for (int i = 1; i <= 100; i++) {
            BigDecimal current = ScoringFunctions.odtiScore(BigDecimal.valueOf(i));
            assertTrue(nonIncreasing(previous, current),
                    "ODTI score must be non-increasing as ODTI rises at " + i + "%");
            previous = current;
        }
    }

    @Test
    void pasSeverityNonIncreasingAsDpdRises() {
        int[] boundaries = {0, 1, 15, 30, 31, 45, 60, 61, 75, 90, 91, 120, 365};
        BigDecimal previous = ScoringFunctions.pasSeverityScore(boundaries[0]);
        for (int i = 1; i < boundaries.length; i++) {
            BigDecimal current = ScoringFunctions.pasSeverityScore(boundaries[i]);
            assertTrue(nonIncreasing(previous, current),
                    "PAS severity must be non-increasing as DPD rises at "
                            + boundaries[i] + " days");
            previous = current;
        }
    }
}
