package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;

/**
 * Verifies MnriResult invariants: the value/eligibility coupling and the
 * 3–6 observation window; an absent or zero MNRI is the state that makes
 * DCRI and ODTI INSUFFICIENT_DATA downstream (spec §3.2/§3.3).
 */
class MnriResultTest {

    private static final SourceReference[] ONE_SOURCE =
            {new SourceReference("INC-001", "F1", "CURRENT")};

    @Test
    void availableMnriWithThreeObservationsIsAccepted() {
        MnriResult result = new MnriResult(new BigDecimal("1200.00"),
                AvailabilityStatus.AVAILABLE, 3,
                "one-off income, refunds, savings interest, internal transfers", ONE_SOURCE);
        assertEquals(new BigDecimal("1200.00"), result.getMonthlyAmount());
        assertEquals(AvailabilityStatus.AVAILABLE, result.getEligibility());
        assertEquals(3, result.getObservationCount());
    }

    @Test
    void sixObservationsRemainWithinTheWindow() {
        MnriResult result = new MnriResult(BigDecimal.TEN, AvailabilityStatus.AVAILABLE, 6,
                "none", ONE_SOURCE);
        assertEquals(6, result.getObservationCount());
    }

    @Test
    void availableMnriRequiresNonNegativeAmount() {
        assertThrows(IllegalArgumentException.class, () -> new MnriResult(null,
                AvailabilityStatus.AVAILABLE, 3, "none", ONE_SOURCE));
        assertThrows(IllegalArgumentException.class, () -> new MnriResult(
                new BigDecimal("-5"), AvailabilityStatus.AVAILABLE, 3, "none", ONE_SOURCE));
    }

    @Test
    void observedZeroMnriIsValidAvailableResult() {
        // R-08: an observed RM0.00 MNRI is valid AVAILABLE data, distinct from
        // missing/unavailable evidence (spec §19.1; F3-TD-01 §2.2 "absent or
        // zero ⇒ DCRI and ODTI become INSUFFICIENT_DATA" — the downstream
        // rule, not a prohibition of the observed value).
        MnriResult zero = new MnriResult(BigDecimal.ZERO, AvailabilityStatus.AVAILABLE, 3,
                "one-off income, refunds, savings interest, internal transfers", ONE_SOURCE);
        assertEquals(BigDecimal.ZERO, zero.getMonthlyAmount());
        assertEquals(AvailabilityStatus.AVAILABLE, zero.getEligibility());
        assertEquals(3, zero.getObservationCount());
    }

    @Test
    void observedZeroMnriIsDistinctFromUnavailable() {
        // The two states a consumer must distinguish: observed zero
        // (AVAILABLE, value present) versus unestablished (INSUFFICIENT,
        // value absent). Both make DCRI/ODTI INSUFFICIENT_DATA downstream.
        MnriResult zero = new MnriResult(BigDecimal.ZERO, AvailabilityStatus.AVAILABLE, 3,
                "none", ONE_SOURCE);
        MnriResult unavailable = new MnriResult(null, AvailabilityStatus.INSUFFICIENT, 0,
                "fewer than three recurring observations", null);
        assertEquals(AvailabilityStatus.AVAILABLE, zero.getEligibility());
        assertEquals(AvailabilityStatus.INSUFFICIENT, unavailable.getEligibility());
        assertNull(unavailable.getMonthlyAmount());
    }

    @Test
    void observationWindowIsThreeToSix() {
        assertThrows(IllegalArgumentException.class, () -> new MnriResult(BigDecimal.TEN,
                AvailabilityStatus.AVAILABLE, 2, "none", ONE_SOURCE));
        assertThrows(IllegalArgumentException.class, () -> new MnriResult(BigDecimal.TEN,
                AvailabilityStatus.AVAILABLE, 7, "none", ONE_SOURCE));
    }

    @Test
    void unavailableMnriCarriesNoAmountOrObservations() {
        for (AvailabilityStatus status : AvailabilityStatus.values()) {
            if (status == AvailabilityStatus.AVAILABLE) {
                continue;
            }
            assertThrows(IllegalArgumentException.class, () -> new MnriResult(BigDecimal.TEN,
                    status, 4, "none", ONE_SOURCE),
                    "Amount must be rejected for status " + status);
            assertThrows(IllegalArgumentException.class, () -> new MnriResult(null, status, 4,
                    "none", ONE_SOURCE),
                    "Observations must be rejected for status " + status);
        }
    }

    @Test
    void insufficientMnriIsRepresentableWithoutValue() {
        // The approved downstream effect: with no MNRI, DCRI and ODTI must be
        // INSUFFICIENT_DATA — never a zero ratio. This result represents that
        // upstream state.
        MnriResult result = new MnriResult(null, AvailabilityStatus.INSUFFICIENT, 0,
                "fewer than three recurring observations", null);
        assertNull(result.getMonthlyAmount());
        assertEquals(0, result.getObservationCount());
        assertEquals(AvailabilityStatus.INSUFFICIENT, result.getEligibility());
    }

    @Test
    void missingEligibilityOrExclusionsIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new MnriResult(BigDecimal.TEN,
                null, 3, "none", ONE_SOURCE));
        assertThrows(IllegalArgumentException.class, () -> new MnriResult(BigDecimal.TEN,
                AvailabilityStatus.AVAILABLE, 3, null, ONE_SOURCE));
        assertThrows(IllegalArgumentException.class, () -> new MnriResult(BigDecimal.TEN,
                AvailabilityStatus.AVAILABLE, 3, " ", ONE_SOURCE));
    }

    @Test
    void provenanceIsDefensivelyCopied() {
        SourceReference[] input = {new SourceReference("INC-1", "F1", "CURRENT")};
        MnriResult result = new MnriResult(new BigDecimal("900.00"),
                AvailabilityStatus.AVAILABLE, 4, "none", input);
        input[0] = new SourceReference("INC-2", "F1", "CURRENT");
        assertEquals("INC-1", result.getSources()[0].getSourceId());

        SourceReference[] output = result.getSources();
        output[0] = new SourceReference("INC-3", "F1", "CURRENT");
        assertEquals("INC-1", result.getSources()[0].getSourceId());
    }
}
