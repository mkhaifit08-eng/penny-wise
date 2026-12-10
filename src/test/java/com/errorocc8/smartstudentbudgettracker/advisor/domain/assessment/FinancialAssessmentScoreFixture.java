package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import java.math.BigDecimal;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;

/**
 * Test fixture: the approved §3.3 scoring mapping as one dispatchable
 * function, mirroring the engine's {@code scoreOf} switch so tests can score
 * indicator results without reaching into the engine's private path.
 */
final class FinancialAssessmentScoreFixture {

    private FinancialAssessmentScoreFixture() {
    }

    static BigDecimal score(IndicatorCode indicator, BigDecimal rawValue) {
        return switch (indicator) {
            case ETIR -> ScoringFunctions.etirScore(rawValue);
            case BUR -> ScoringFunctions.burScore(rawValue);
            case BOF -> ScoringFunctions.bofScore(rawValue);
            case ESC -> ScoringFunctions.escScore(rawValue);
            case DCRI -> ScoringFunctions.dcriScore(rawValue);
            case ODTI -> ScoringFunctions.odtiScore(rawValue);
            case PAS -> rawValue;
            default -> throw new IllegalArgumentException(
                    indicator + " is not a calibrated indicator.");
        };
    }
}
