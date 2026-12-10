package com.errorocc8.smartstudentbudgettracker.advisor.insight;

import java.util.Arrays;

/**
 * Manages insight records: lifecycle transitions with validation, duplicate
 * suppression for the same active context (spec §4.7), and terminal-record
 * recurrence creation (spec §13.2). Records are immutable; the manager
 * replaces records rather than mutating them.
 *
 * <p>Duplicate rule (spec §4.7/§4.6): the same active context (identical
 * fingerprint with a non-terminal record) does not create a new record;
 * a material severity change updates the same active record and appends
 * severity history.</p>
 *
 * <p>Storage: plain arrays with separate counters (no Java Collections).
 * Persistence to the approved TXT conventions is handled by
 * {@code InsightPersistenceService}.</p>
 */
public final class InsightLifecycleManager {

    private InsightRecord[] records;
    private int recordCount;

    public InsightLifecycleManager() {
        this.records = new InsightRecord[16];
        this.recordCount = 0;
    }

    /**
     * Registers a detected insight for an explicit fingerprint, suppressing
     * duplicates for the same active fingerprint (spec §4.7 duplicate rule).
     *
     * @param fingerprint the composite trigger identity
     * @param insightId the new record's unique identifier (F3-local UUID —
     *        C-4 clean, no shared counter)
     * @param detectedAt detection timestamp
     * @param evidenceReference evidence reference
     * @param severity initial severity
     * @return the stored record, or the existing active record when the
     *         same fingerprint already has a non-terminal record (duplicate
     *         suppressed — no new record created)
     */
    public InsightRecord detect(TriggerFingerprint fingerprint, String insightId,
            java.time.Instant detectedAt, String evidenceReference,
            InsightSeverity severity) {
        // CR01-04: §13.2 recurrence behaviour applied by lifecycle state —
        // (a) an ACTIVE record with the same trigger remains the same record
        // (severity changes append history; unchanged risk → no new record);
        // (b) after RESOLVED, a qualifying recurrence creates a new InsightID
        // linked to the same family — the old record is never reopened;
        // (c) DISMISSED is not RESOLVED: an unchanged dismissed condition
        // creates no duplicate; a materially changed risk updates evidence/
        // severity on the SAME dismissed record so the material risk remains
        // visible.
        InsightRecord existing = findActiveByFingerprint(fingerprint);
        if (existing != null) {
            if (existing.hasMaterialSeverityChange(severity)) {
                InsightRecord updated = existing.transitionTo(
                        existing.getLifecycle(), detectedAt, severity);
                replace(existing, updated);
                return updated;
            }
            return existing;
        }
        InsightRecord dismissed = findDismissedByFingerprint(fingerprint);
        if (dismissed != null) {
            if (!dismissed.hasMaterialSeverityChange(severity)) {
                // Unchanged dismissed condition → no duplicate record
                // (spec §13.2). The dismissal stands; the risk is not hidden
                // because the dismissed record remains retained and visible.
                return dismissed;
            }
            // Materially changed risk after DISMISSED → update evidence and
            // severity on the SAME record (§13.2), keeping the dismissed
            // lifecycle but with the new severity/evidence visible.
            InsightRecord updated = dismissed.transitionTo(
                    dismissed.getLifecycle(), detectedAt, severity);
            replace(dismissed, updated);
            return updated;
        }
        InsightRecord resolved = findResolvedByFingerprint(fingerprint);
        if (resolved != null) {
            // After RESOLVED: a qualifying recurrence creates a new InsightID
            // linked to the same InsightFamilyID (spec §13.2) — never reopen
            // the old record.
            InsightRecord recurrence = InsightRecord.recurrence(insightId,
                    resolved, detectedAt, evidenceReference, severity,
                    "Qualifying recurrence after RESOLVED (spec §13.2).");
            append(recurrence);
            return recurrence;
        }
        InsightRecord record = InsightRecord.firstOccurrence(insightId,
                fingerprint.familyId(), fingerprint, detectedAt,
                evidenceReference, severity);
        append(record);
        return record;
    }

    /** @return the dismissed record with this fingerprint, or null */
    InsightRecord findDismissedByFingerprint(TriggerFingerprint fingerprint) {
        for (int i = 0; i < recordCount; i++) {
            InsightRecord record = records[i];
            if (record.getFingerprint().equals(fingerprint)
                    && record.getLifecycle() == InsightLifecycle.DISMISSED) {
                return record;
            }
        }
        return null;
    }

    /** @return the resolved record with this fingerprint, or null */
    InsightRecord findResolvedByFingerprint(TriggerFingerprint fingerprint) {
        for (int i = 0; i < recordCount; i++) {
            InsightRecord record = records[i];
            if (record.getFingerprint().equals(fingerprint)
                    && record.getLifecycle() == InsightLifecycle.RESOLVED) {
                return record;
            }
        }
        return null;
    }

    /**
     * Applies a lifecycle transition to the identified record.
     *
     * @param insightId the record identifier
     * @param to the target state
     * @param at transition timestamp
     * @param severityNow severity at transition (may be null to retain)
     * @return the advanced record
     * @throws IllegalArgumentException when the record is absent or the
     *         transition is invalid
     */
    public InsightRecord transition(String insightId, InsightLifecycle to,
            java.time.Instant at, InsightSeverity severityNow) {
        InsightRecord current = findById(insightId);
        if (current == null) {
            throw new IllegalArgumentException("No insight record " + insightId + ".");
        }
        InsightRecord advanced = current.transitionTo(to, at, severityNow);
        replace(current, advanced);
        return advanced;
    }

    /**
     * Records a recurrence of a terminal family record (spec §13.2): new
     * InsightID, same family, occurrence incremented, recurrence reason
     * required.
     */
    public InsightRecord recordRecurrence(String insightId, String previousInsightId,
            java.time.Instant detectedAt, String evidenceReference,
            InsightSeverity severity, String recurrenceReason) {
        InsightRecord previous = findById(previousInsightId);
        if (previous == null) {
            throw new IllegalArgumentException(
                    "No previous insight record " + previousInsightId + ".");
        }
        InsightRecord recurrence = InsightRecord.recurrence(insightId, previous,
                detectedAt, evidenceReference, severity, recurrenceReason);
        append(recurrence);
        return recurrence;
    }

    /** @return the active (non-terminal) record with this fingerprint, or null */
    public InsightRecord findActiveByFingerprint(TriggerFingerprint fingerprint) {
        for (int i = 0; i < recordCount; i++) {
            InsightRecord record = records[i];
            if (record.getFingerprint().equals(fingerprint)
                    && record.getLifecycle() != InsightLifecycle.RESOLVED
                    && record.getLifecycle() != InsightLifecycle.DISMISSED) {
                return record;
            }
        }
        return null;
    }

    /** @return the record with this identifier, or null */
    public InsightRecord findById(String insightId) {
        for (int i = 0; i < recordCount; i++) {
            if (records[i].getInsightId().equals(insightId)) {
                return records[i];
            }
        }
        return null;
    }

    /** @return a defensive copy of all retained records */
    public InsightRecord[] getAllRecords() {
        return Arrays.copyOf(records, recordCount);
    }

    /** @return the number of retained records */
    public int getRecordCount() {
        return recordCount;
    }

    private void append(InsightRecord record) {
        if (recordCount == records.length) {
            InsightRecord[] grown = new InsightRecord[records.length * 2];
            System.arraycopy(records, 0, grown, 0, recordCount);
            records = grown;
        }
        records[recordCount++] = record;
    }

    private void replace(InsightRecord previous, InsightRecord updated) {
        for (int i = 0; i < recordCount; i++) {
            if (records[i] == previous) {
                records[i] = updated;
                return;
            }
        }
    }
}
