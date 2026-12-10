package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;

/**
 * Verifies ContextualEvidence invariants: never scored, value present only
 * when AVAILABLE, description required in all states.
 */
class ContextualEvidenceTest {

    private static final SourceReference[] ONE_SOURCE =
            {new SourceReference("TX-001", "F1", "CURRENT")};

    @Test
    void availableNumericContextIsAccepted() {
        ContextualEvidence evidence = new ContextualEvidence(IndicatorCode.NCF,
                new BigDecimal("-120.00"), "Net cash flow is negative this month.",
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        assertEquals(IndicatorCode.NCF, evidence.getIndicator());
        assertEquals(new BigDecimal("-120.00"), evidence.getValue());
        assertEquals("Net cash flow is negative this month.", evidence.getDescription());
    }

    @Test
    void negativeNcfValueIsLegitimateContext() {
        // NCF = TI + Refunds − Gross Expenses may be negative; it is not a
        // score and must not be rejected for sign (spec §3.2).
        ContextualEvidence evidence = new ContextualEvidence(IndicatorCode.NCF,
                new BigDecimal("-45.25"), "Negative net cash flow.",
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        assertEquals(new BigDecimal("-45.25"), evidence.getValue());
    }

    @Test
    void qualitativeTrendWithoutValueIsAccepted() {
        // R-06: an AVAILABLE qualitative indicator (Spending Trend)
        // legitimately carries a null numeric value with its description.
        ContextualEvidence evidence = new ContextualEvidence(IndicatorCode.SPENDING_TREND,
                null, "Spending decreased versus the previous complete month.",
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        assertNull(evidence.getValue());
        assertEquals(AvailabilityStatus.AVAILABLE, evidence.getAvailability());
        assertEquals("Spending decreased versus the previous complete month.",
                evidence.getDescription());
    }

    @Test
    void availableNumericContextIsDistinctFromQualitative() {
        // Numeric AVAILABLE context (ABC months) and qualitative AVAILABLE
        // context (Spending Trend) are both valid; only non-AVAILABLE
        // evidence must not carry a computed numeric value.
        new ContextualEvidence(IndicatorCode.ABC, new BigDecimal("3.0"),
                "Three months of coverage.", AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        new ContextualEvidence(IndicatorCode.SPENDING_TREND, null, "No change.",
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
    }

    @Test
    void unavailableContextMustNotCarryValue() {
        for (AvailabilityStatus status : AvailabilityStatus.values()) {
            if (status == AvailabilityStatus.AVAILABLE) {
                continue;
            }
            assertThrows(IllegalArgumentException.class, () -> new ContextualEvidence(
                    IndicatorCode.ABC, BigDecimal.TEN, "Not available.", status, ONE_SOURCE),
                    "Value must be rejected for status " + status);
        }
    }

    @Test
    void calibratedIndicatorIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new ContextualEvidence(
                IndicatorCode.ETIR, BigDecimal.TEN, "Description",
                AvailabilityStatus.AVAILABLE, ONE_SOURCE));
    }

    @Test
    void blankOrMissingDescriptionIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new ContextualEvidence(
                IndicatorCode.ESA, BigDecimal.TEN, null, AvailabilityStatus.AVAILABLE,
                ONE_SOURCE));
        assertThrows(IllegalArgumentException.class, () -> new ContextualEvidence(
                IndicatorCode.ESA, BigDecimal.TEN, "  ", AvailabilityStatus.AVAILABLE,
                ONE_SOURCE));
    }

    @Test
    void provenanceIsDefensivelyCopied() {
        SourceReference[] input = {new SourceReference("A", "F1", "CURRENT")};
        ContextualEvidence evidence = new ContextualEvidence(IndicatorCode.ABC, BigDecimal.TEN,
                "Three months of coverage.", AvailabilityStatus.AVAILABLE, input);
        input[0] = new SourceReference("B", "F1", "CURRENT");
        assertEquals("A", evidence.getSources()[0].getSourceId());

        SourceReference[] output = evidence.getSources();
        output[0] = new SourceReference("C", "F2", "CURRENT");
        assertEquals("A", evidence.getSources()[0].getSourceId());
    }
}
