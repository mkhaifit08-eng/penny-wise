package com.errorocc8.smartstudentbudgettracker.advisor.storage.array;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.AssessmentSnapshot;

/**
 * The in-memory snapshot register (Architecture v1.0 §4.4/§9.1.2, WP04-03B):
 * a typed plain array with a separate integer counter, separate from file
 * I/O. Mirrors the WP-03 {@code AssessmentHistoryStore} pattern. The only
 * mutation is append and the permitted immutable replacement for approved
 * status updates; no ID allocation, no WAL logic, no persistence here.
 */
public final class AssessmentSnapshotStore {

    private AssessmentSnapshot[] snapshots;
    private int count;

    /** @throws IllegalArgumentException if {@code initialCapacity <= 0} */
    public AssessmentSnapshotStore(int initialCapacity) {
        if (initialCapacity <= 0) {
            throw new IllegalArgumentException("initialCapacity must be positive.");
        }
        this.snapshots = new AssessmentSnapshot[initialCapacity];
        this.count = 0;
    }

    /**
     * Appends a snapshot; grows storage with {@code System.arraycopy}.
     *
     * @throws IllegalArgumentException on null snapshot
     */
    public void append(AssessmentSnapshot snapshot) {
        if (snapshot == null) {
            throw new IllegalArgumentException("snapshot must not be null.");
        }
        if (count == snapshots.length) {
            grow();
        }
        snapshots[count] = snapshot;
        count++;
    }

    /**
     * Replaces the snapshot at the given index with the approved immutable
     * replacement (WP04-02D status update). This is the store's only
     * permitted mutation of existing entries; captured values are carried
     * by the replacement, never rewritten.
     *
     * @param index the position of the snapshot being replaced
     * @param replacement the new immutable snapshot instance
     * @throws IndexOutOfBoundsException if the index is outside 0..size()-1
     * @throws IllegalArgumentException if the replacement is null or its
     *         SnapshotID differs from the replaced snapshot's
     */
    public void replace(int index, AssessmentSnapshot replacement) {
        if (index < 0 || index >= count) {
            throw new IndexOutOfBoundsException(
                    "Index " + index + " is outside 0.." + (count - 1) + ".");
        }
        if (replacement == null) {
            throw new IllegalArgumentException("replacement must not be null.");
        }
        if (!snapshots[index].getSnapshotId().equals(replacement.getSnapshotId())) {
            throw new IllegalArgumentException(
                    "Replacement must carry the same SnapshotID.");
        }
        snapshots[index] = replacement;
    }

    /**
     * Finds the snapshot with the given SnapshotID by linear search.
     *
     * @return the stored reference or null when absent
     */
    public AssessmentSnapshot findBySnapshotId(String snapshotId) {
        if (snapshotId == null) {
            return null;
        }
        for (int i = 0; i < count; i++) {
            if (snapshots[i].getSnapshotId().equals(snapshotId)) {
                return snapshots[i];
            }
        }
        return null;
    }

    /** @return the position of the snapshot with the given ID, or -1 */
    public int indexOfSnapshotId(String snapshotId) {
        if (snapshotId == null) {
            return -1;
        }
        for (int i = 0; i < count; i++) {
            if (snapshots[i].getSnapshotId().equals(snapshotId)) {
                return i;
            }
        }
        return -1;
    }

    private void grow() {
        long candidate = (long) snapshots.length + ((long) snapshots.length >> 1) + 1L;
        if (candidate > (long) AssessmentHistoryStore.MAX_SUPPORTED_CAPACITY) {
            candidate = AssessmentHistoryStore.MAX_SUPPORTED_CAPACITY;
        }
        AssessmentSnapshot[] grown = new AssessmentSnapshot[(int) candidate];
        System.arraycopy(snapshots, 0, grown, 0, count);
        snapshots = grown;
    }

    /** @return the snapshot at the position, or null when out of range */
    public AssessmentSnapshot get(int index) {
        if (index < 0 || index >= count) {
            throw new IndexOutOfBoundsException(
                    "Index " + index + " is outside 0.." + (count - 1) + ".");
        }
        return snapshots[index];
    }

    /** @return a defensive copy of all snapshots in append order */
    public AssessmentSnapshot[] getAll() {
        AssessmentSnapshot[] copy = new AssessmentSnapshot[count];
        System.arraycopy(snapshots, 0, copy, 0, count);
        return copy;
    }

    public int size() {
        return count;
    }

    public int capacity() {
        return snapshots.length;
    }
}
