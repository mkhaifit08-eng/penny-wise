package com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentResult;

/**
 * Immutable persisted wrapper (D-3, APPROVED): pairs the persistence
 * identifiers with the existing immutable domain result. AssessmentID and
 * SnapshotID deliberately remain outside
 * {@code FinancialAssessmentResult} — the domain API is unchanged.
 */
public final class PersistedAssessmentRecord {

    private final String assessmentId;
    private final String snapshotId;
    private final FinancialAssessmentResult result;

    /** @throws IllegalArgumentException if any argument is null or blank */
    public PersistedAssessmentRecord(String assessmentId, String snapshotId,
            FinancialAssessmentResult result) {
        if (assessmentId == null || assessmentId.isBlank()) {
            throw new IllegalArgumentException("assessmentId is required.");
        }
        if (snapshotId == null || snapshotId.isBlank()) {
            throw new IllegalArgumentException("snapshotId is required.");
        }
        if (result == null) {
            throw new IllegalArgumentException("result is required.");
        }
        this.assessmentId = assessmentId;
        this.snapshotId = snapshotId;
        this.result = result;
    }

    public String getAssessmentId() {
        return assessmentId;
    }

    public String getSnapshotId() {
        return snapshotId;
    }

    public FinancialAssessmentResult getResult() {
        return result;
    }
}
