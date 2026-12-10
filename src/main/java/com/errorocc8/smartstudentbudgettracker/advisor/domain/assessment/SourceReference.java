package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

/**
 * Provenance reference to one authoritative source record owned by
 * Feature 1 or Feature 2.
 *
 * <p>Identity is separate from status: the owner-issued {@code sourceId} is
 * stable and never reused, while {@code sourceStatus} is the owner-owned
 * status of the record at capture time (contracts §10; specification §19.3
 * snapshot field semantics). Feature 3 never mutates an owner's source
 * status, so this object is immutable.</p>
 */
public final class SourceReference {

    /** Owner-owned source status vocabulary per specification §19.3. */
    public static final String STATUS_CURRENT = "CURRENT";
    public static final String STATUS_SOURCE_MODIFIED = "SOURCE_MODIFIED";
    public static final String STATUS_SOURCE_DELETED = "SOURCE_DELETED";

    private static final String[] VALID_STATUSES = {
        STATUS_CURRENT, STATUS_SOURCE_MODIFIED, STATUS_SOURCE_DELETED
    };

    private final String sourceId;
    private final String ownerFeature;
    private final String sourceStatus;

    /**
     * Creates a source reference.
     *
     * @param sourceId stable owner-issued identifier, never reused
     * @param ownerFeature owning feature ("F1" or "F2")
     * @param sourceStatus owner status: CURRENT, SOURCE_MODIFIED or SOURCE_DELETED
     * @throws IllegalArgumentException if any argument is null or blank, or
     *         the owner feature or source status is not in the approved vocabulary
     */
    public SourceReference(String sourceId, String ownerFeature, String sourceStatus) {
        if (sourceId == null || sourceId.isBlank()) {
            throw new IllegalArgumentException("sourceId is required.");
        }
        if (ownerFeature == null || !(ownerFeature.equals("F1") || ownerFeature.equals("F2"))) {
            throw new IllegalArgumentException("ownerFeature must be \"F1\" or \"F2\".");
        }
        if (!isValidStatus(sourceStatus)) {
            throw new IllegalArgumentException(
                    "sourceStatus must be CURRENT, SOURCE_MODIFIED or SOURCE_DELETED.");
        }
        this.sourceId = sourceId;
        this.ownerFeature = ownerFeature;
        this.sourceStatus = sourceStatus;
    }

    private static boolean isValidStatus(String status) {
        for (String valid : VALID_STATUSES) {
            if (valid.equals(status)) {
                return true;
            }
        }
        return false;
    }

    /** @return the stable owner-issued identifier */
    public String getSourceId() {
        return sourceId;
    }

    /** @return the owning feature, "F1" or "F2" */
    public String getOwnerFeature() {
        return ownerFeature;
    }

    /** @return the owner-owned status: CURRENT, SOURCE_MODIFIED or SOURCE_DELETED */
    public String getSourceStatus() {
        return sourceStatus;
    }

    @Override
    public String toString() {
        return ownerFeature + ":" + sourceId + "(" + sourceStatus + ")";
    }
}
