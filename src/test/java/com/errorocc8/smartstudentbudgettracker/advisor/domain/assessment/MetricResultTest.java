package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;

/**
 * Verifies MetricResult invariants: value/availability consistency, the
 * calibrated-only restriction and defensive copying of provenance.
 */
class MetricResultTest {

    private static final SourceReference[] ONE_SOURCE =
            {new SourceReference("TX-001", "F1", "CURRENT")};

    @Test
    void availableResultRequiresAndRetainsValue() {
        MetricResult result = new MetricResult(IndicatorCode.ETIR, new BigDecimal("63.50"),
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        assertEquals(IndicatorCode.ETIR, result.getIndicator());
        assertEquals(new BigDecimal("63.50"), result.getValue());
        assertEquals(AvailabilityStatus.AVAILABLE, result.getAvailability());
        assertEquals(1, result.getSourceCount());
    }

    @Test
    void unavailableResultMustNotCarryValue() {
        for (AvailabilityStatus status : AvailabilityStatus.values()) {
            if (status == AvailabilityStatus.AVAILABLE) {
                continue;
            }
            assertThrows(IllegalArgumentException.class, () -> new MetricResult(
                    IndicatorCode.ODTI, BigDecimal.ONE, status, ONE_SOURCE),
                    "Value must be rejected for status " + status);
        }
    }

    @Test
    void availableResultWithoutValueIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new MetricResult(
                IndicatorCode.BUR, null, AvailabilityStatus.AVAILABLE, ONE_SOURCE));
    }

    @Test
    void negativeMetricValueIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new MetricResult(
                IndicatorCode.ESC, new BigDecimal("-1"), AvailabilityStatus.AVAILABLE, ONE_SOURCE));
    }

    @Test
    void contextOnlyIndicatorIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new MetricResult(
                IndicatorCode.NCF, BigDecimal.TEN, AvailabilityStatus.AVAILABLE, ONE_SOURCE));
        assertThrows(IllegalArgumentException.class, () -> new MetricResult(
                IndicatorCode.SPENDING_TREND, null, AvailabilityStatus.MISSING, ONE_SOURCE));
    }

    @Test
    void nullIndicatorOrAvailabilityIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new MetricResult(
                null, BigDecimal.TEN, AvailabilityStatus.AVAILABLE, ONE_SOURCE));
        assertThrows(IllegalArgumentException.class, () -> new MetricResult(
                IndicatorCode.ETIR, BigDecimal.TEN, null, ONE_SOURCE));
    }

    @Test
    void nullSourceArrayYieldsEmptyProvenance() {
        MetricResult result = new MetricResult(IndicatorCode.PAS, new BigDecimal("80"),
                AvailabilityStatus.AVAILABLE, null);
        assertEquals(0, result.getSourceCount());
        assertEquals(0, result.getSources().length);
    }

    @Test
    void nullSourceElementIsRejected() {
        SourceReference[] withNull = {new SourceReference("A", "F1", "CURRENT"), null};
        assertThrows(IllegalArgumentException.class, () -> new MetricResult(
                IndicatorCode.DCRI, BigDecimal.TEN, AvailabilityStatus.AVAILABLE, withNull));
    }

    @Test
    void provenanceIsDefensivelyCopiedInAndOut() {
        SourceReference[] input = {new SourceReference("A", "F1", "CURRENT")};
        MetricResult result = new MetricResult(IndicatorCode.ETIR, new BigDecimal("50"),
                AvailabilityStatus.AVAILABLE, input);
        input[0] = new SourceReference("B", "F1", "SOURCE_MODIFIED");
        assertEquals("A", result.getSources()[0].getSourceId());

        SourceReference[] output = result.getSources();
        output[0] = new SourceReference("C", "F2", "CURRENT");
        assertEquals("A", result.getSources()[0].getSourceId());
    }

    @Test
    void unavailableResultCarriesNoValue() {
        MetricResult result = new MetricResult(IndicatorCode.ODTI, null,
                AvailabilityStatus.INSUFFICIENT, ONE_SOURCE);
        assertNull(result.getValue());
        assertEquals(AvailabilityStatus.INSUFFICIENT, result.getAvailability());
    }
}
