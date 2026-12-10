package com.errorocc8.smartstudentbudgettracker.advisor.storage.array;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentResult;

/**
 * The in-memory append-only register of completed assessment results
 * (Architecture v1.0 §4.4: {@code FinancialAssessmentResult[] + int count},
 * {@code System.arraycopy} growth, append and retrieval).
 *
 * <p>Storage discipline (WIX1002 §4.2): a plain typed Java array with a
 * separate integer counter; no Java Collections Framework storage; direct
 * counter-position append and positional retrieval under the Owner-approved
 * Reading 1. Growth and defensive copying use {@link System#arraycopy};
 * {@code Arrays.copyOf} is not used (TR-03, approved project decision).</p>
 *
 * <p>The register is append-only: old assessments remain immutable and
 * recalculation creates a new record (specification §3.7), so this class
 * offers no remove or replace operations. No duplicate detection, ID
 * allocation or search is performed — one new entry is added per successful
 * {@code append} invocation. Persistence is out of scope (WP-04).</p>
 */
public final class AssessmentHistoryStore {

    /**
     * Implementation-chosen maximum supported capacity. This is an
     * implementation choice, NOT a Java specification guarantee: the Java
     * specification promises no particular maximum array length, and the
     * JVM may reject any large allocation.
     */
    public static final int MAX_SUPPORTED_CAPACITY = Integer.MAX_VALUE - 8;

    private FinancialAssessmentResult[] results;
    private int count;

    /**
     * Creates an empty history register.
     *
     * @param initialCapacity the initial array capacity
     * @throws IllegalArgumentException if {@code initialCapacity <= 0} or
     *         {@code initialCapacity > MAX_SUPPORTED_CAPACITY}
     */
    public AssessmentHistoryStore(int initialCapacity) {
        if (initialCapacity <= 0) {
            throw new IllegalArgumentException(
                    "initialCapacity must be positive, got " + initialCapacity + ".");
        }
        if (initialCapacity > MAX_SUPPORTED_CAPACITY) {
            throw new IllegalArgumentException("initialCapacity must not exceed the maximum"
                    + " supported capacity " + MAX_SUPPORTED_CAPACITY + ", got "
                    + initialCapacity + ".");
        }
        this.results = new FinancialAssessmentResult[initialCapacity];
        this.count = 0;
    }

    /**
     * Appends one completed assessment result: one new entry per successful
     * invocation. Grows the storage with {@code System.arraycopy} when full.
     *
     * @param result the assessment result to append
     * @throws IllegalArgumentException if {@code result} is null
     * @throws IllegalStateException if growth is required but the store is
     *         already at the maximum supported capacity; thrown before any
     *         state change, so the append is not applied
     */
    public void append(FinancialAssessmentResult result) {
        if (result == null) {
            throw new IllegalArgumentException("result must not be null.");
        }
        ensureCapacity();
        results[count] = result;
        count++;
    }

    /**
     * Grows the internal array when full. All capacity arithmetic is
     * performed in {@code long} before conversion, with an explicit
     * minimum increment of one, so integer overflow cannot produce an
     * invalid capacity. The candidate is clamped to
     * {@link #MAX_SUPPORTED_CAPACITY}; if the store is already at that
     * ceiling this method throws before modifying any state. If allocation
     * fails, the failure propagates naturally and the original array and
     * counter remain unchanged, because the internal array is replaced only
     * after allocation and copying succeed.
     */
    private void ensureCapacity() {
        if (count < results.length) {
            return;
        }
        long candidate = (long) results.length + ((long) results.length >> 1) + 1L;
        if (candidate > (long) MAX_SUPPORTED_CAPACITY) {
            candidate = MAX_SUPPORTED_CAPACITY;
        }
        if ((int) candidate <= results.length) {
            throw new IllegalStateException("Assessment history storage has reached the"
                    + " maximum supported capacity " + MAX_SUPPORTED_CAPACITY + ".");
        }
        FinancialAssessmentResult[] grown = new FinancialAssessmentResult[(int) candidate];
        System.arraycopy(results, 0, grown, 0, count);
        results = grown;
    }

    /**
     * Returns the stored reference at the given position using direct
     * positional access.
     *
     * @param index the position; 0 is the oldest result, {@code size()-1}
     *        the most recent
     * @return the stored reference
     * @throws IndexOutOfBoundsException if {@code index < 0} or
     *         {@code index >= size()}
     */
    public FinancialAssessmentResult get(int index) {
        if (index < 0 || index >= count) {
            throw new IndexOutOfBoundsException(
                    "Index " + index + " is outside 0.." + (count - 1) + ".");
        }
        return results[index];
    }

    /**
     * Returns a fresh typed array holding the current contents in append
     * order. The returned array is a defensive copy: its length equals
     * {@code size()}, and replacing an element in it cannot affect this
     * store. The immutable result objects themselves are not deep-copied.
     *
     * @return a new array of length {@code size()}
     */
    public FinancialAssessmentResult[] getAll() {
        FinancialAssessmentResult[] copy = new FinancialAssessmentResult[count];
        System.arraycopy(results, 0, copy, 0, count);
        return copy;
    }

    /** @return the number of stored results */
    public int size() {
        return count;
    }

    /** @return the current array capacity (always at least {@code size()}) */
    public int capacity() {
        return results.length;
    }
}
