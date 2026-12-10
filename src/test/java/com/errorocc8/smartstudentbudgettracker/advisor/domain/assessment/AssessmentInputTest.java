package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;

/**
 * Verifies AssessmentInput invariants: per-item value/status consistency
 * (unavailable evidence is null, never zero) and provenance requirements.
 */
class AssessmentInputTest {

    private static final SourceReference[] ONE_SOURCE =
            {new SourceReference("SUM-001", "F1", "CURRENT")};

    @Test
    void validInputIsBuiltAndRetained() {
        AssessmentInput input = new AssessmentInput.Builder()
                .totalIncome(new BigDecimal("2000.00"), AvailabilityStatus.AVAILABLE)
                .netExpenses(new BigDecimal("1200.00"), AvailabilityStatus.AVAILABLE)
                .mnri(new MnriResult(new BigDecimal("1500.00"), AvailabilityStatus.AVAILABLE,
                        4, "none", null))
                .sources(ONE_SOURCE)
                .build();
        assertEquals(new BigDecimal("2000.00"), input.getTotalIncome());
        assertEquals(AvailabilityStatus.AVAILABLE, input.getTotalIncomeStatus());
        assertEquals(new BigDecimal("1200.00"), input.getNetExpenses());
        assertEquals(1, input.getSourceCount());
    }

    @Test
    void unspecifiedItemsDefaultToMissingWithoutValue() {
        AssessmentInput input = new AssessmentInput.Builder()
                .mnri(unavailableMnri())
                .sources(ONE_SOURCE)
                .build();
        assertNull(input.getTotalIncome());
        assertEquals(AvailabilityStatus.MISSING, input.getTotalIncomeStatus());
        assertNull(input.getTotalOutstandingDebt());
        assertEquals(AvailabilityStatus.MISSING, input.getTotalOutstandingDebtStatus());
    }

    private static MnriResult unavailableMnri() {
        // Explicit non-AVAILABLE MNRI: the state where DCRI and ODTI must be
        // INSUFFICIENT_DATA downstream (R-04 — null is not an alternative).
        return new MnriResult(null, AvailabilityStatus.INSUFFICIENT, 0,
                "fewer than three recurring observations", null);
    }

    @Test
    void mnriResultIsRequiredNotNull() {
        // The approved Blueprint specifies an MNRI object; a missing MNRI
        // must be explicit (non-AVAILABLE), never a silent null (R-04).
        assertThrows(IllegalArgumentException.class,
                () -> new AssessmentInput.Builder().sources(ONE_SOURCE).build());
    }

    @Test
    void unavailableMnriIsAcceptedAndRetained() {
        AssessmentInput input = new AssessmentInput.Builder().mnri(unavailableMnri())
                .sources(ONE_SOURCE).build();
        assertEquals(AvailabilityStatus.INSUFFICIENT, input.getMnri().getEligibility());
        assertNull(input.getMnri().getMonthlyAmount());
    }

    @Test
    void missingItemsNeverCarryValues() {
        // "Missing ≠ zero": an item with a non-AVAILABLE status must not
        // carry a numeric value, so zero can never masquerade as data.
        for (AvailabilityStatus status : AvailabilityStatus.values()) {
            if (status == AvailabilityStatus.AVAILABLE) {
                continue;
            }
            assertThrows(IllegalArgumentException.class, () -> new AssessmentInput.Builder()
                    .totalIncome(BigDecimal.ZERO, status).mnri(unavailableMnri()).sources(ONE_SOURCE).build(),
                    "Value must be rejected for status " + status);
        }
    }

    @Test
    void availableItemRequiresValue() {
        assertThrows(IllegalArgumentException.class, () -> new AssessmentInput.Builder()
                .netExpenses(null, AvailabilityStatus.AVAILABLE).mnri(unavailableMnri()).sources(ONE_SOURCE).build());
    }

    @Test
    void negativeAmountIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AssessmentInput.Builder()
                .liquidEmergencySavings(new BigDecimal("-1"), AvailabilityStatus.AVAILABLE)
                .mnri(unavailableMnri()).sources(ONE_SOURCE).build());
    }

    @Test
    void atLeastOneSourceReferenceIsRequired() {
        assertThrows(IllegalArgumentException.class,
                () -> new AssessmentInput.Builder().mnri(unavailableMnri()).build());
        assertThrows(IllegalArgumentException.class, () -> new AssessmentInput.Builder()
                .mnri(unavailableMnri()).sources(new SourceReference[0]).build());
    }

    @Test
    void nullSourceElementIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AssessmentInput.Builder()
                .mnri(unavailableMnri()).sources(new SourceReference[] {null}).build());
    }

    @Test
    void mnriIsCarriedAsResultObject() {
        MnriResult mnri = new MnriResult(new BigDecimal("800.00"),
                AvailabilityStatus.AVAILABLE, 4, "none", null);
        AssessmentInput input = new AssessmentInput.Builder().mnri(mnri)
                .sources(ONE_SOURCE).build();
        assertEquals(new BigDecimal("800.00"), input.getMnri().getMonthlyAmount());
    }

    @Test
    void provenanceIsDefensivelyCopied() {
        SourceReference[] input = {new SourceReference("A", "F1", "CURRENT")};
        AssessmentInput assessment = new AssessmentInput.Builder().mnri(unavailableMnri())
                .sources(input).build();
        input[0] = new SourceReference("B", "F1", "CURRENT");
        assertEquals("A", assessment.getSources()[0].getSourceId());

        SourceReference[] output = assessment.getSources();
        output[0] = new SourceReference("C", "F2", "CURRENT");
        assertEquals("A", assessment.getSources()[0].getSourceId());
    }
}
