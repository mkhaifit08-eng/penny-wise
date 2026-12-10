package com.errorocc8.smartstudentbudgettracker.advisor.storage.array;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentDomainResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.ContextualEvidence;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.IndicatorResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MetricResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;

/**
 * Verifies AssessmentHistoryStore against the approved WP-03 design: typed
 * array with separate counter, System.arraycopy growth with a minimum +1
 * increment, pre-mutation capacity guard, append-only semantics, defensive
 * getAll() copying, and no duplicate detection.
 */
class AssessmentHistoryStoreTest {

    private static final SourceReference[] ONE_SOURCE =
            {new SourceReference("SUM-001", "F1", "CURRENT")};

    private static final String TIMESTAMP = "2026-12-05T10:00:00Z";

    /** Builds a valid immutable result in the WP-02 fixture style. */
    private static FinancialAssessmentResult makeResult() {
        return new FinancialAssessmentResult(
                new AssessmentDomainResult[] {domain(DomainCode.SPENDING, "37.04"),
                        domain(DomainCode.BUDGET, "90.00"), domain(DomainCode.SAVINGS, "100"),
                        domain(DomainCode.DEBT, "90.00")},
                new ContextualEvidence[] {new ContextualEvidence(IndicatorCode.NCF,
                        new BigDecimal("150.00"), "Positive net cash flow.",
                        AvailabilityStatus.AVAILABLE, ONE_SOURCE)},
                new BigDecimal("79.26"), FhsStatus.ASSESSED, "M-1.0", "S-1.0", TIMESTAMP,
                ONE_SOURCE);
    }

    /** Builds one eligible (ASSESSED) domain with full indicator membership. */
    private static AssessmentDomainResult domain(DomainCode code, String score) {
        IndicatorResult[] indicators;
        switch (code) {
            case SPENDING -> indicators = new IndicatorResult[] {
                    scored(IndicatorCode.ETIR, "63.50", "37.04"),
                    context(IndicatorCode.SPENDING_TREND)};
            case BUDGET -> indicators = new IndicatorResult[] {
                    scored(IndicatorCode.BUR, "95.00", "100"),
                    scored(IndicatorCode.BOF, "20.00", "80")};
            case SAVINGS -> indicators = new IndicatorResult[] {
                    scored(IndicatorCode.ESC, "6.0", "100"),
                    context(IndicatorCode.ESA)};
            case DEBT -> indicators = new IndicatorResult[] {
                    scored(IndicatorCode.DCRI, "15", "100"),
                    scored(IndicatorCode.PAS, "80", "80"),
                    scored(IndicatorCode.ODTI, "10.00", "90.00")};
            default -> throw new IllegalArgumentException("Unexpected domain.");
        }
        return new AssessmentDomainResult(code, indicators, new BigDecimal(score),
                DomainStatus.ASSESSED, "coverage", null);
    }

    private static IndicatorResult scored(IndicatorCode indicator, String metric, String score) {
        return IndicatorResult.ofCalibrated(
                new MetricResult(indicator, new BigDecimal(metric), AvailabilityStatus.AVAILABLE,
                        ONE_SOURCE),
                new BigDecimal(score), null);
    }

    private static IndicatorResult context(IndicatorCode indicator) {
        return IndicatorResult.ofContext(new ContextualEvidence(indicator, null,
                "Context description.", AvailabilityStatus.AVAILABLE, ONE_SOURCE));
    }

    // ---------- Constructor and initial state (cases 1–6) ----------

    @Test
    void initialStateHasZeroSizeAndRequestedCapacity() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(4);
        assertEquals(0, store.size());
        assertEquals(4, store.capacity());
    }

    @Test
    void emptyGetAllReturnsEmptyTypedArray() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(3);
        FinancialAssessmentResult[] all = store.getAll();
        assertEquals(0, all.length);
    }

    @Test
    void initialCapacityZeroIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AssessmentHistoryStore(0));
    }

    @Test
    void negativeInitialCapacityIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AssessmentHistoryStore(-1));
    }

    @Test
    void initialCapacityAboveCeilingIsRejectedBeforeAllocation() {
        // Rejected by argument validation; no array of this size is allocated.
        assertThrows(IllegalArgumentException.class,
                () -> new AssessmentHistoryStore(AssessmentHistoryStore.MAX_SUPPORTED_CAPACITY + 1));
        assertThrows(IllegalArgumentException.class,
                () -> new AssessmentHistoryStore(Integer.MAX_VALUE));
    }

    @Test
    void maxSupportedCapacityConstantHasApprovedValue() {
        assertEquals(Integer.MAX_VALUE - 8, AssessmentHistoryStore.MAX_SUPPORTED_CAPACITY);
    }

    // ---------- Append behaviour (cases 7–14) ----------

    @Test
    void appendWithinExistingCapacity() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(5);
        FinancialAssessmentResult first = makeResult();
        FinancialAssessmentResult second = makeResult();
        store.append(first);
        store.append(second);
        assertEquals(2, store.size());
        assertEquals(5, store.capacity());
    }

    @Test
    void appendedReferencesArePreserved() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(2);
        FinancialAssessmentResult result = makeResult();
        store.append(result);
        assertSame(result, store.get(0));
    }

    @Test
    void nullAppendThrowsIllegalArgument() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(2);
        assertThrows(IllegalArgumentException.class, () -> store.append(null));
    }

    @Test
    void nullAppendDoesNotChangeTheCounter() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(2);
        store.append(makeResult());
        int sizeBefore = store.size();
        assertThrows(IllegalArgumentException.class, () -> store.append(null));
        assertEquals(sizeBefore, store.size());
    }

    @Test
    void appendingBeyondCapacityTriggersGrowth() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(1);
        store.append(makeResult());
        int capacityBefore = store.capacity();
        store.append(makeResult());
        assertEquals(2, store.size());
        org.junit.jupiter.api.Assertions.assertTrue(store.capacity() > capacityBefore);
    }

    @Test
    void previousElementsRemainIntactAndInOrderAfterGrowth() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(2);
        FinancialAssessmentResult first = makeResult();
        FinancialAssessmentResult second = makeResult();
        FinancialAssessmentResult third = makeResult();
        store.append(first);
        store.append(second);
        store.append(third);
        assertEquals(3, store.size());
        assertSame(first, store.get(0));
        assertSame(second, store.get(1));
        assertSame(third, store.get(2));
    }

    @Test
    void initialCapacityOneGrowsCorrectlyOnSecondAppend() {
        // Growth formula guarantees a minimum increment of +1: capacity 1 → 2.
        AssessmentHistoryStore store = new AssessmentHistoryStore(1);
        store.append(makeResult());
        assertEquals(1, store.capacity());
        store.append(makeResult());
        assertEquals(2, store.size());
        assertEquals(2, store.capacity());
    }

    @Test
    void multipleGrowthCyclesPreserveAllElementsAndOrder() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(2);
        FinancialAssessmentResult[] appended = new FinancialAssessmentResult[40];
        for (int i = 0; i < appended.length; i++) {
            appended[i] = makeResult();
            store.append(appended[i]);
        }
        assertEquals(appended.length, store.size());
        for (int i = 0; i < appended.length; i++) {
            assertSame(appended[i], store.get(i));
        }
    }

    // ---------- Retrieval behaviour (cases 15–20) ----------

    @Test
    void getNegativeIndexThrows() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(2);
        store.append(makeResult());
        assertThrows(IndexOutOfBoundsException.class, () -> store.get(-1));
    }

    @Test
    void getIndexAtSizeThrows() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(2);
        store.append(makeResult());
        assertThrows(IndexOutOfBoundsException.class, () -> store.get(store.size()));
    }

    @Test
    void getIndexInsideUnusedCapacityGapThrows() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(5);
        store.append(makeResult());
        // Index 1 is inside the capacity (5) but outside the stored count (1).
        assertThrows(IndexOutOfBoundsException.class, () -> store.get(1));
        assertThrows(IndexOutOfBoundsException.class, () -> store.get(4));
    }

    @Test
    void getZeroReturnsOldestEntry() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(4);
        FinancialAssessmentResult oldest = makeResult();
        FinancialAssessmentResult newest = makeResult();
        store.append(oldest);
        store.append(newest);
        assertSame(oldest, store.get(0));
    }

    @Test
    void getLastIndexReturnsMostRecentEntry() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(4);
        FinancialAssessmentResult oldest = makeResult();
        FinancialAssessmentResult newest = makeResult();
        store.append(oldest);
        store.append(newest);
        assertSame(newest, store.get(store.size() - 1));
    }

    @Test
    void retrievalPreservesOriginalObjectReferences() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(3);
        FinancialAssessmentResult a = makeResult();
        FinancialAssessmentResult b = makeResult();
        FinancialAssessmentResult c = makeResult();
        store.append(a);
        store.append(b);
        store.append(c);
        assertSame(a, store.get(0));
        assertSame(b, store.get(1));
        assertSame(c, store.get(2));
    }

    // ---------- Defensive-copy behaviour (cases 21–24) ----------

    @Test
    void getAllReturnsDistinctArrayPerInvocation() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(2);
        store.append(makeResult());
        FinancialAssessmentResult[] first = store.getAll();
        FinancialAssessmentResult[] second = store.getAll();
        assertNotSame(first, second);
    }

    @Test
    void getAllLengthEqualsSize() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(8);
        store.append(makeResult());
        store.append(makeResult());
        store.append(makeResult());
        assertEquals(3, store.getAll().length);
        assertEquals(store.size(), store.getAll().length);
    }

    @Test
    void replacingElementInReturnedArrayDoesNotAffectStore() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(2);
        FinancialAssessmentResult stored = makeResult();
        store.append(stored);
        FinancialAssessmentResult[] copy = store.getAll();
        copy[0] = makeResult();
        assertSame(stored, store.get(0));
    }

    @Test
    void storedElementReferencesRemainIdenticalToOriginals() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(2);
        FinancialAssessmentResult original = makeResult();
        store.append(original);
        assertSame(original, store.getAll()[0]);
    }

    // ---------- Duplicate semantics (cases 25–26) ----------

    @Test
    void sameReferenceAppendedTwiceYieldsTwoEntriesWithSameReference() {
        // No duplicate detection: one new entry per successful append.
        AssessmentHistoryStore store = new AssessmentHistoryStore(4);
        FinancialAssessmentResult instance = makeResult();
        store.append(instance);
        store.append(instance);
        assertEquals(2, store.size());
        assertSame(instance, store.get(0));
        assertSame(instance, store.get(1));
    }

    @Test
    void distinctObjectsWithIdenticalArgumentsAreBothStored() {
        // Two separately constructed instances with identical constructor
        // arguments are distinct references. FinancialAssessmentResult does
        // not override equals()/hashCode() in the reviewed baseline, so no
        // value-based equality handling is claimed — the tested contract is
        // only: no duplicate detection, one entry per append.
        FinancialAssessmentResult first = makeResult();
        FinancialAssessmentResult second = makeResult();
        assertNotSame(first, second);

        AssessmentHistoryStore store = new AssessmentHistoryStore(4);
        store.append(first);
        store.append(second);
        assertEquals(2, store.size());
        assertSame(first, store.get(0));
        assertSame(second, store.get(1));
    }

    // ---------- Invariant (cases 27–28) ----------

    @Test
    void sizeNeverExceedsCapacityThroughoutOperations() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(1);
        for (int i = 0; i < 20; i++) {
            store.append(makeResult());
            org.junit.jupiter.api.Assertions.assertTrue(store.size() <= store.capacity());
            org.junit.jupiter.api.Assertions.assertTrue(store.size() >= 0);
        }
    }

    @Test
    void sizeEqualsNumberOfSuccessfullyAppendedEntries() {
        AssessmentHistoryStore store = new AssessmentHistoryStore(3);
        int successfulAppends = 0;
        for (int i = 0; i < 10; i++) {
            store.append(makeResult());
            successfulAppends++;
        }
        // A rejected append must not count.
        assertThrows(IllegalArgumentException.class, () -> store.append(null));
        assertEquals(successfulAppends, store.size());
        assertEquals(10, store.size());
    }
}
