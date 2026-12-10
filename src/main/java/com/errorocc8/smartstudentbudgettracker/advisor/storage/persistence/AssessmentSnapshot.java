package com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence;


import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference;

/**
 * Immutable assessment snapshot per spec §19.3 and WP04-02A: the evidence
 * record captured when an assessment is generated. Captured values are
 * never rewritten; the only permitted mutation is a source-status update,
 * which produces a new immutable instance carrying the same
 * {@code RelevantValues} with recomputed statuses (WP04-02D).
 */
public final class AssessmentSnapshot {

    /** Approved record type for assessment evidence snapshots. */
    public static final String RECORD_TYPE_ASSESSMENT = "ASSESSMENT";

    private final String snapshotId;
    private final String recordType;
    private final String[] sourceRecordIds;
    private final int sourceRecordIdCount;
    private final String generatedTimestamp;
    private final RelevantValues relevantValues;
    private final DataPeriod dataPeriod;
    private final String metricRuleVersion;
    private final String aggregateSourceStatus;
    private final SourceReference[] sourceReferences;
    private final int sourceReferenceCount;
    private final String snapshotPurpose;
    private final String assessmentId;

    /**
     * Creates a snapshot.
     *
     * @throws IllegalArgumentException if any required field is null or
     *         blank, an ID array element is null, the record type is not
     *         the approved assessment type, the aggregate status is not in
     *         the approved vocabulary, or a source reference is null
     */
    public AssessmentSnapshot(String snapshotId, String recordType, String[] sourceRecordIds,
            String generatedTimestamp, RelevantValues relevantValues, DataPeriod dataPeriod,
            String metricRuleVersion, String aggregateSourceStatus,
            SourceReference[] sourceReferences, String snapshotPurpose, String assessmentId) {
        if (snapshotId == null || snapshotId.isBlank()) {
            throw new IllegalArgumentException("snapshotId is required.");
        }
        if (!RECORD_TYPE_ASSESSMENT.equals(recordType)) {
            throw new IllegalArgumentException(
                    "recordType must be " + RECORD_TYPE_ASSESSMENT + ".");
        }
        if (generatedTimestamp == null || generatedTimestamp.isBlank()) {
            throw new IllegalArgumentException("generatedTimestamp is required.");
        }
        if (relevantValues == null || dataPeriod == null) {
            throw new IllegalArgumentException("relevantValues and dataPeriod are required.");
        }
        if (metricRuleVersion == null || metricRuleVersion.isBlank()) {
            throw new IllegalArgumentException("metricRuleVersion is required.");
        }
        if (!isValidAggregateStatus(aggregateSourceStatus)) {
            throw new IllegalArgumentException("aggregateSourceStatus must be CURRENT,"
                    + " SOURCE_MODIFIED or SOURCE_DELETED.");
        }
        if (snapshotPurpose == null || snapshotPurpose.isBlank()) {
            throw new IllegalArgumentException("snapshotPurpose is required.");
        }
        if (sourceRecordIds == null || sourceRecordIds.length == 0) {
            throw new IllegalArgumentException(
                    "At least one source record ID is required (spec §19.3).");
        }
        for (String id : sourceRecordIds) {
            if (id == null || id.isBlank()) {
                throw new IllegalArgumentException("Source record IDs must not be blank.");
            }
        }
        if (sourceReferences == null || sourceReferences.length != sourceRecordIds.length) {
            throw new IllegalArgumentException(
                    "Per-source references must exist for every source record ID.");
        }
        for (SourceReference reference : sourceReferences) {
            if (reference == null) {
                throw new IllegalArgumentException("Source references must not be null.");
            }
        }
        if (assessmentId == null || assessmentId.isBlank()) {
            throw new IllegalArgumentException("assessmentId is required (bidirectional"
                    + " assessment/snapshot reference, Architecture §9.1.2).");
        }
        this.snapshotId = snapshotId;
        this.recordType = recordType;
        this.sourceRecordIds = new String[sourceRecordIds.length];
        System.arraycopy(sourceRecordIds, 0, this.sourceRecordIds, 0, sourceRecordIds.length);
        this.sourceRecordIdCount = sourceRecordIds.length;
        this.generatedTimestamp = generatedTimestamp;
        this.relevantValues = relevantValues;
        this.dataPeriod = dataPeriod;
        this.metricRuleVersion = metricRuleVersion;
        this.aggregateSourceStatus = aggregateSourceStatus;
        this.sourceReferences = new SourceReference[sourceReferences.length];
        System.arraycopy(sourceReferences, 0, this.sourceReferences, 0, sourceReferences.length);
        this.sourceReferenceCount = sourceReferences.length;
        this.snapshotPurpose = snapshotPurpose;
        this.assessmentId = assessmentId;
    }

    private static boolean isValidAggregateStatus(String status) {
        return com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference.STATUS_CURRENT.equals(status)
                || com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference.STATUS_SOURCE_MODIFIED.equals(status)
                || com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference.STATUS_SOURCE_DELETED.equals(status);
    }

    /** @return the unique snapshot identifier */
    public String getSnapshotId() {
        return snapshotId;
    }

    public String getRecordType() {
        return recordType;
    }

    /** @return a defensive copy of the source record IDs */
    public String[] getSourceRecordIds() {
        String[] copy = new String[sourceRecordIdCount];
        System.arraycopy(sourceRecordIds, 0, copy, 0, sourceRecordIdCount);
        return copy;
    }

    public int getSourceRecordIdCount() {
        return sourceRecordIdCount;
    }

    public String getGeneratedTimestamp() {
        return generatedTimestamp;
    }

    public RelevantValues getRelevantValues() {
        return relevantValues;
    }

    public DataPeriod getDataPeriod() {
        return dataPeriod;
    }

    public String getMetricRuleVersion() {
        return metricRuleVersion;
    }

    /** @return the aggregate status: CURRENT, SOURCE_MODIFIED or SOURCE_DELETED */
    public String getAggregateSourceStatus() {
        return aggregateSourceStatus;
    }

    /** @return a defensive copy of the per-source references (status retained) */
    public SourceReference[] getSourceReferences() {
        SourceReference[] copy = new SourceReference[sourceReferenceCount];
        System.arraycopy(sourceReferences, 0, copy, 0, sourceReferenceCount);
        return copy;
    }

    public int getSourceReferenceCount() {
        return sourceReferenceCount;
    }

    public String getSnapshotPurpose() {
        return snapshotPurpose;
    }

    /** @return the paired assessment record's ID (bidirectional reference) */
    public String getAssessmentId() {
        return assessmentId;
    }

    /**
     * Builds the immutable replacement snapshot for an approved status
     * update: identical captured values, only the statuses recomputed
     * (WP04-02D — RelevantValues are never rewritten).
     *
     * @param newAggregateStatus the recomputed aggregate status
     * @param newSourceReferences the recomputed per-source references
     * @return a new snapshot instance sharing all captured values
     */
    public AssessmentSnapshot withUpdatedSourceStatuses(String newAggregateStatus,
            SourceReference[] newSourceReferences) {
        return new AssessmentSnapshot(snapshotId, recordType, sourceRecordIds,
                generatedTimestamp, relevantValues, dataPeriod, metricRuleVersion,
                newAggregateStatus, newSourceReferences, snapshotPurpose, assessmentId);
    }
}
