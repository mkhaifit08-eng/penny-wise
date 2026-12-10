package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import java.math.BigDecimal;

/**
 * The approved project-defined scoring functions (spec §3.3), as pure
 * deterministic static mappings from raw metric values to calibrated 0–100
 * scores.
 *
 * <p>These are application-specific calibration models, not universally
 * validated financial-health scales. Every function:</p>
 * <ul>
 *   <li>keeps internal {@code BigDecimal} precision and performs no
 *       intermediate rounding;</li>
 *   <li>clamps the resulting score to 0–100 without altering the raw
 *       metric;</li>
 *   <li>is deterministic and side-effect free.</li>
 * </ul>
 */
public final class ScoringFunctions {

    /** Project calibration anchors and piecewise breakpoints (spec §3.3). */
    public static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    public static final BigDecimal ETIR_DISCONTINUITY = BigDecimal.valueOf(100);
    public static final BigDecimal ESC_ANCHOR_MONTHS = BigDecimal.valueOf(6);
    public static final BigDecimal DCRI_BREAK_1 = BigDecimal.valueOf(20);
    public static final BigDecimal DCRI_BREAK_2 = BigDecimal.valueOf(40);
    public static final BigDecimal DCRI_BREAK_3 = BigDecimal.valueOf(60);
    public static final BigDecimal ODTI_BREAK_1 = BigDecimal.valueOf(25);
    public static final BigDecimal ODTI_BREAK_2 = BigDecimal.valueOf(50);
    public static final BigDecimal ODTI_BREAK_3 = BigDecimal.valueOf(75);

    
    private ScoringFunctions() {
    }

    /** Clamps any score to the approved 0–100 range without altering the raw metric. */
    public static BigDecimal clamp(BigDecimal score) {
        if (score.signum() < 0) {
            return BigDecimal.ZERO;
        }
        if (score.compareTo(HUNDRED) > 0) {
            return HUNDRED;
        }
        return score;
    }

    /**
     * ETIR scoring (§3.3): for 0 ≤ ETIR ≤ 100, Score = 100 − 0.99 × ETIR;
     * for ETIR &gt; 100, Score = 0. The discontinuity at exactly 100%
     * (score 1.00) is intentional and preserved.
     */
    public static BigDecimal etirScore(BigDecimal etirPercent) {
        if (etirPercent.compareTo(ETIR_DISCONTINUITY) > 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal score = HUNDRED.subtract(
                new BigDecimal("0.99").multiply(etirPercent));
        return clamp(score);
    }

    /** BUR scoring (§3.3): binary — 100 when BUR ≤ 100%, 0 when BUR > 100%. */
    public static BigDecimal burScore(BigDecimal burPercent) {
        return burPercent.compareTo(HUNDRED) <= 0 ? HUNDRED : BigDecimal.ZERO;
    }

    /** BOF scoring (§3.3): Score = 100 − BOF for a percentage in 0–100. */
    public static BigDecimal bofScore(BigDecimal bofPercent) {
        return clamp(HUNDRED.subtract(bofPercent));
    }

    /** ESC scoring (§3.3): Score = min(100, (ESC / 6) × 100). The division
     * by the constant anchor 6 may be non-terminating; the approved division
     * context retains 34 significant digits (CR-02-A). */
    public static BigDecimal escScore(BigDecimal escMonths) {
        BigDecimal scaled = escMonths
                .divide(ESC_ANCHOR_MONTHS,
                        FinancialAssessmentEngine.DIVISION_CONTEXT)
                .multiply(HUNDRED);
        return clamp(scaled);
    }

    /**
     * DCRI scoring (§3.3): 0–20 → 100; 20–40 → 100 − 2(x−20);
     * 40–60 → 60 − 3(x−40); &gt;60 → 0.
     */
    public static BigDecimal dcriScore(BigDecimal dcriPercent) {
        if (dcriPercent.compareTo(DCRI_BREAK_3) > 0) {
            return BigDecimal.ZERO;
        }
        if (dcriPercent.compareTo(DCRI_BREAK_2) > 0) {
            return clamp(BigDecimal.valueOf(60).subtract(
                    dcriPercent.subtract(DCRI_BREAK_2)
                            .multiply(BigDecimal.valueOf(3))));
        }
        if (dcriPercent.compareTo(DCRI_BREAK_1) > 0) {
            return clamp(HUNDRED.subtract(
                    dcriPercent.subtract(DCRI_BREAK_1)
                            .multiply(BigDecimal.valueOf(2))));
        }
        return HUNDRED;
    }

    /**
     * ODTI scoring (§3.3): 0–25 → 100; 25–50 → 100 − 2(x−25);
     * 50–75 → 50 − 2(x−50); &gt;75 → 0.
     */
    public static BigDecimal odtiScore(BigDecimal odtiPercent) {
        if (odtiPercent.compareTo(ODTI_BREAK_3) > 0) {
            return BigDecimal.ZERO;
        }
        if (odtiPercent.compareTo(ODTI_BREAK_2) > 0) {
            return clamp(BigDecimal.valueOf(50).subtract(
                    odtiPercent.subtract(ODTI_BREAK_2)
                            .multiply(BigDecimal.valueOf(2))));
        }
        if (odtiPercent.compareTo(ODTI_BREAK_1) > 0) {
            return clamp(HUNDRED.subtract(
                    odtiPercent.subtract(ODTI_BREAK_1)
                            .multiply(BigDecimal.valueOf(2))));
        }
        return HUNDRED;
    }

    /**
     * PAS severity banding for one current overdue obligation (§3.3):
     * 0 days/no current arrears → 100; 1–30 → 80; 31–60 → 60; 61–90 → 30;
     * &gt;90 → 0.
     *
     * <p>Negative DPD is invalid input (days past due cannot be negative) and
     * is rejected with {@code IllegalArgumentException} per the project
     * validation convention (CR-01/G02-R1) — it is never silently mapped to
     * the 0-day score of 100.</p>
     *
     * @param daysPastDue the DPD of one current overdue obligation (≥ 0)
     * @throws IllegalArgumentException when daysPastDue is negative
     */
    public static BigDecimal pasSeverityScore(int daysPastDue) {
        if (daysPastDue < 0) {
            throw new IllegalArgumentException(
                    "daysPastDue must not be negative (days past due cannot be"
                            + " negative); got " + daysPastDue + ".");
        }
        if (daysPastDue == 0) {
            return HUNDRED;
        }
        if (daysPastDue <= 30) {
            return BigDecimal.valueOf(80);
        }
        if (daysPastDue <= 60) {
            return BigDecimal.valueOf(60);
        }
        if (daysPastDue <= 90) {
            return BigDecimal.valueOf(30);
        }
        return BigDecimal.ZERO;
    }
}
