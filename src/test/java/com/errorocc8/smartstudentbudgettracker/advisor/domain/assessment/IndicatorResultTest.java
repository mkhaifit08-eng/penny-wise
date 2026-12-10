package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;

/**
 * Verifies IndicatorResult invariants: calibrated indicators carry exactly
 * one of score or exclusion reason; context-only indicators never carry a
 * score; a score is impossible on a non-AVAILABLE metric ("missing ≠ zero"
 * enforced structurally, spec CF-03).
 */
class IndicatorResultTest {

    private static MetricResult availableMetric(IndicatorCode indicator, String value) {
        return new MetricResult(indicator, new BigDecimal(value), AvailabilityStatus.AVAILABLE,
                new SourceReference[] {new SourceReference("S-1", "F1", "CURRENT")});
    }

    private static MetricResult unavailableMetric(IndicatorCode indicator,
            AvailabilityStatus status) {
        return new MetricResult(indicator, null, status,
                new SourceReference[] {new SourceReference("S-1", "F1", "CURRENT")});
    }

    @Test
    void calibratedScoredResultIsAccepted() {
        IndicatorResult result = IndicatorResult.ofCalibrated(
                availableMetric(IndicatorCode.ETIR, "63.50"), new BigDecimal("37.04"), null);
        assertEquals(IndicatorResult.IndicatorKind.CALIBRATED, result.getKind());
        assertEquals(new BigDecimal("37.04"), result.getScore());
        assertNull(result.getExclusionReason());
        assertEquals(IndicatorCode.ETIR, result.getMetric().getIndicator());
    }

    @Test
    void excludedCalibratedResultRequiresReason() {
        IndicatorResult result = IndicatorResult.ofCalibrated(
                unavailableMetric(IndicatorCode.ODTI, AvailabilityStatus.INSUFFICIENT),
                null, "Required outstanding-debt evidence could not be verified.");
        assertNull(result.getScore());
        assertEquals("Required outstanding-debt evidence could not be verified.",
                result.getExclusionReason());
    }

    @Test
    void missingReasonOnExcludedIndicatorIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> IndicatorResult.ofCalibrated(
                unavailableMetric(IndicatorCode.DCRI, AvailabilityStatus.INSUFFICIENT),
                null, null));
        assertThrows(IllegalArgumentException.class, () -> IndicatorResult.ofCalibrated(
                unavailableMetric(IndicatorCode.DCRI, AvailabilityStatus.MISSING),
                null, "  "));
    }

    @Test
    void scoreAndReasonTogetherAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> IndicatorResult.ofCalibrated(
                availableMetric(IndicatorCode.BUR, "95.00"), new BigDecimal("100"),
                "Should not be here."));
    }

    @Test
    void scoreOnNonAvailableMetricIsRejected() {
        // "Missing ≠ zero" is structurally enforced: an unavailable metric
        // can never receive a score, not even zero.
        for (AvailabilityStatus status : AvailabilityStatus.values()) {
            if (status == AvailabilityStatus.AVAILABLE) {
                continue;
            }
            assertThrows(IllegalArgumentException.class, () -> IndicatorResult.ofCalibrated(
                    unavailableMetric(IndicatorCode.PAS, status), BigDecimal.ZERO, null),
                    "Score must be rejected for status " + status);
        }
    }

    @Test
    void outOfRangeScoreIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> IndicatorResult.ofCalibrated(
                availableMetric(IndicatorCode.ETIR, "10.00"), new BigDecimal("100.01"), null));
        assertThrows(IllegalArgumentException.class, () -> IndicatorResult.ofCalibrated(
                availableMetric(IndicatorCode.ETIR, "10.00"), new BigDecimal("-1"), null));
    }

    @Test
    void contextOnlyResultNeverCarriesScore() {
        ContextualEvidence evidence = new ContextualEvidence(IndicatorCode.NCF,
                new BigDecimal("150.00"), "Positive net cash flow.",
                AvailabilityStatus.AVAILABLE,
                new SourceReference[] {new SourceReference("S-1", "F1", "CURRENT")});
        IndicatorResult result = IndicatorResult.ofContext(evidence);
        assertEquals(IndicatorResult.IndicatorKind.CONTEXT_ONLY, result.getKind());
        assertNull(result.getScore());
        assertNull(result.getExclusionReason());
        assertEquals(IndicatorCode.NCF, result.getContext().getIndicator());
    }

    @Test
    void nullMetricOrNullContextIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> IndicatorResult.ofCalibrated(null, BigDecimal.TEN, null));
        assertThrows(IllegalArgumentException.class, () -> IndicatorResult.ofContext(null));
    }
}
