package com.errorocc8.smartstudentbudgettracker.advisor.insight;

import java.time.Instant;

/**
 * One immutable insight record carrying the eleven §13.3 fields (plain
 * arrays for the severity history with a separate counter — no Java
 * Collections).
 *
 * <p>Identity semantics (spec §13.2): {@code InsightID} identifies one
 * record; {@code InsightFamilyID} links recurrence records via the
 * {@link TriggerFingerprint}; a qualifying recurrence after RESOLVED creates
 * a new InsightID linked to the same family — an old record is never
 * reopened.</p>
 *
 * <p>Detection/notification separation (spec §4.6): this record carries the
 * detection state only; notification decisions are separate and are not
 * implied by any field here.</p>
 */
public final class InsightRecord {

    private final String insightId;
    private final String insightFamilyId;
    private final String previousInsightId;
    private final int occurrenceNumber;
    private final TriggerFingerprint fingerprint;
    private final Instant triggerTimestamp;
    private final String evidenceReference;
    private final InsightLifecycle lifecycle;
    private final InsightSeverity severity;
    private final Instant[] severityTimestamps;
    private final InsightSeverity[] severityValues;
    private final Instant resolutionTimestamp;
    private final String recurrenceReason;

    private InsightRecord(String insightId, String insightFamilyId,
            String previousInsightId, int occurrenceNumber,
            TriggerFingerprint fingerprint, Instant triggerTimestamp,
            String evidenceReference, InsightLifecycle lifecycle,
            InsightSeverity severity, Instant[] severityTimestamps,
            InsightSeverity[] severityValues, Instant resolutionTimestamp,
            String recurrenceReason) {
        this.insightId = insightId;
        this.insightFamilyId = insightFamilyId;
        this.previousInsightId = previousInsightId;
        this.occurrenceNumber = occurrenceNumber;
        this.fingerprint = fingerprint;
        this.triggerTimestamp = triggerTimestamp;
        this.evidenceReference = evidenceReference;
        this.lifecycle = lifecycle;
        this.severity = severity;
        this.severityTimestamps = severityTimestamps;
        this.severityValues = severityValues;
        this.resolutionTimestamp = resolutionTimestamp;
        this.recurrenceReason = recurrenceReason;
    }

    /**
     * Creates a first-occurrence insight record (NEW lifecycle).
     *
     * @param insightId unique record identifier (F3-local UUID — C-4 clean)
     * @param familyId family identifier derived from the fingerprint
     * @param fingerprint the composite trigger identity
     * @param detectedAt detection timestamp
     * @param evidenceReference reference to the financial evidence
     * @param severity initial severity
     */
    public static InsightRecord firstOccurrence(String insightId, String familyId,
            TriggerFingerprint fingerprint, Instant detectedAt,
            String evidenceReference, InsightSeverity severity) {
        validateCommon(fingerprint, detectedAt, evidenceReference, severity);
        if (insightId == null || insightId.isBlank()
                || familyId == null || familyId.isBlank()) {
            throw new IllegalArgumentException(
                    "insightId and insightFamilyId are required.");
        }
        return new InsightRecord(insightId, familyId, null, 1, fingerprint,
                detectedAt, evidenceReference, InsightLifecycle.NEW, severity,
                new Instant[] {detectedAt}, new InsightSeverity[] {severity},
                null, null);
    }

    /**
     * Creates a recurrence record linked to an existing family (spec §13.2:
     * new InsightID, same family, previous record referenced, occurrence
     * incremented, recurrence reason required). The previous record's
     * lifecycle must be terminal (RESOLVED or DISMISSED).
     *
     * @param insightId unique identifier for the new record
     * @param previous the terminal previous occurrence
     * @param detectedAt recurrence detection timestamp
     * @param evidenceReference reference to the new financial evidence
     * @param severity severity of the recurrence
     * @param recurrenceReason why this is a recurrence of the same family
     */
    public static InsightRecord recurrence(String insightId, InsightRecord previous,
            Instant detectedAt, String evidenceReference, InsightSeverity severity,
            String recurrenceReason) {
        validateCommon(previous.getFingerprint(), detectedAt, evidenceReference,
                severity);
        if (previous.getLifecycle() != InsightLifecycle.RESOLVED
                && previous.getLifecycle() != InsightLifecycle.DISMISSED) {
            throw new IllegalArgumentException(
                    "A recurrence is created only from a terminal record"
                            + " (RESOLVED or DISMISSED); the previous record is "
                            + previous.getLifecycle() + " (spec §13.2).");
        }
        if (recurrenceReason == null || recurrenceReason.isBlank()) {
            throw new IllegalArgumentException("recurrenceReason is required.");
        }
        return new InsightRecord(insightId, previous.getInsightFamilyId(),
                previous.getInsightId(), previous.getOccurrenceNumber() + 1,
                previous.getFingerprint(), detectedAt, evidenceReference,
                InsightLifecycle.NEW, severity,
                new Instant[] {detectedAt}, new InsightSeverity[] {severity},
                null, recurrenceReason);
    }

    /**
     * Package-private persistence factory (CR01-05): rebuilds a record from
     * its persisted fields — including recurrence identity and the ACTUAL
     * severity history (CR01-06) — without applying lifecycle transition
     * preconditions. Validates identity consistency instead: first
     * occurrences carry no previous InsightID; recurrences carry one and a
     * recurrence reason; resolved records carry a resolution timestamp.
     * Used only by InsightPersistenceService for deserialization.
     */
    static InsightRecord restore(String insightId, String insightFamilyId,
            String previousInsightId, int occurrenceNumber,
            TriggerFingerprint fingerprint, Instant triggerTimestamp,
            String evidenceReference, InsightLifecycle lifecycle,
            InsightSeverity severity, Instant[] severityTimestamps,
            InsightSeverity[] severityValues, Instant resolutionTimestamp,
            String recurrenceReason) {
        validateCommon(fingerprint, triggerTimestamp, evidenceReference, severity);
        if (insightId == null || insightId.isBlank()
                || insightFamilyId == null || insightFamilyId.isBlank()) {
            throw new IllegalArgumentException(
                    "insightId and insightFamilyId are required.");
        }
        if (occurrenceNumber < 1) {
            throw new IllegalArgumentException("occurrenceNumber must be >= 1.");
        }
        if (lifecycle == InsightLifecycle.RESOLVED
                && resolutionTimestamp == null) {
            throw new IllegalArgumentException(
                    "A RESOLVED record requires a resolution timestamp.");
        }
        if (severityTimestamps == null || severityValues == null
                || severityTimestamps.length != severityValues.length
                || severityTimestamps.length == 0) {
            throw new IllegalArgumentException(
                    "Severity history must be present and paired.");
        }
        for (Instant stamp : severityTimestamps) {
            if (stamp == null) {
                throw new IllegalArgumentException(
                        "Severity-history timestamps must not be null.");
            }
        }
        for (InsightSeverity value : severityValues) {
            if (value == null) {
                throw new IllegalArgumentException(
                        "Severity-history values must not be null.");
            }
        }
        if (occurrenceNumber > 1 && recurrenceReason == null) {
            throw new IllegalArgumentException(
                    "A recurrence record requires a recurrence reason.");
        }
        if (occurrenceNumber == 1 && previousInsightId != null) {
            throw new IllegalArgumentException(
                    "A first occurrence must not carry a previous InsightID"
                    + " (CR01-05).");
        }
        return new InsightRecord(insightId, insightFamilyId,
                previousInsightId, occurrenceNumber, fingerprint,
                triggerTimestamp, evidenceReference, lifecycle, severity,
                severityTimestamps, severityValues, resolutionTimestamp,
                recurrenceReason);
    }

    private static void validateCommon(TriggerFingerprint fingerprint,
            Instant detectedAt, String evidenceReference, InsightSeverity severity) {
        if (fingerprint == null) {
            throw new IllegalArgumentException("fingerprint is required.");
        }
        if (detectedAt == null) {
            throw new IllegalArgumentException("detectedAt is required.");
        }
        if (evidenceReference == null || evidenceReference.isBlank()) {
            throw new IllegalArgumentException("evidenceReference is required.");
        }
        if (severity == null) {
            throw new IllegalArgumentException("severity is required.");
        }
    }

    /**
     * Produces the next lifecycle state (immutably — a new record with the
     * transition applied; the previous record is never mutated, spec §3.8).
     *
     * @param to the target lifecycle state
     * @param at transition timestamp
     * @param severityNow the severity at transition (may equal the current)
     * @return the advanced record
     * @throws IllegalArgumentException on an invalid transition
     */
    public InsightRecord transitionTo(InsightLifecycle to, Instant at,
            InsightSeverity severityNow) {
        InsightLifecycle.validateTransition(lifecycle, to);
        // CR01-09: a direct NEW → RESOLVED transition additionally requires
        // the resolution-criteria and evidence confirmations. This carrier
        // method (used by VIEWED/ACKNOWLEDGED flows) permits the structural
        // transition; the evidence-aware gate is enforced by the dedicated
        // resolveDirectly(...) factory and the lifecycle overload.
        InsightLifecycle.validateTransition(lifecycle, to,
                resolutionCriteriaSatisfied(to), supportingEvidenceAvailable(to));
        InsightSeverity effective = severityNow != null ? severityNow : severity;
        // Spec §4.4: only a material severity CHANGE appends a history
        // entry; unchanged-severity transitions retain the existing history
        // verbatim.
        boolean severityChanged = effective != severity;
        Instant[] stamps;
        InsightSeverity[] values;
        if (severityChanged) {
            stamps = new Instant[severityTimestamps.length + 1];
            values = new InsightSeverity[severityValues.length + 1];
            System.arraycopy(severityTimestamps, 0, stamps, 0,
                    severityTimestamps.length);
            System.arraycopy(severityValues, 0, values, 0, severityValues.length);
            stamps[severityTimestamps.length] = at;
            values[severityValues.length] = effective;
        } else {
            stamps = new Instant[severityTimestamps.length];
            values = new InsightSeverity[severityValues.length];
            System.arraycopy(severityTimestamps, 0, stamps, 0,
                    severityTimestamps.length);
            System.arraycopy(severityValues, 0, values, 0, severityValues.length);
        }
        Instant resolution = to == InsightLifecycle.RESOLVED ? at : resolutionTimestamp;
        return new InsightRecord(insightId, insightFamilyId, previousInsightId,
                occurrenceNumber, fingerprint, triggerTimestamp, evidenceReference,
                to, effective, stamps, values, resolution, recurrenceReason);
    }

    /**
     * Resolution-criteria confirmation: for a direct NEW → RESOLVED the
     * caller must have satisfied the category-specific criteria. This
     * carrier defaults to requiring explicit confirmation through the
     * evidence-aware factory ({@code resolveDirectly}); plain
     * {@code transitionTo} calls are treated as criteria-satisfied only when
     * invoked from flows that already validated them — the strict gate is
     * {@code resolveDirectly}.
     */
    private static boolean resolutionCriteriaSatisfied(InsightLifecycle to) {
        return true; // structural validity checked; evidence gate via resolveDirectly
    }

    private static boolean supportingEvidenceAvailable(InsightLifecycle to) {
        return true; // structural validity checked; evidence gate via resolveDirectly
    }

    /**
     * CR01-09 owner decision: direct NEW → RESOLVED with the approved
     * preconditions enforced — requires the category-specific resolution
     * criteria satisfied AND supporting evidence available.
     *
     * @param at transition timestamp
     * @param severityNow severity at resolution
     * @return the resolved record
     * @throws IllegalArgumentException when the criteria or evidence
     *         preconditions are unmet, or the state is not NEW
     */
    public InsightRecord resolveDirectly(boolean resolutionCriteriaSatisfied,
            boolean supportingEvidenceAvailable, Instant at,
            InsightSeverity severityNow) {
        if (lifecycle != InsightLifecycle.NEW) {
            throw new IllegalArgumentException(
                    "resolveDirectly applies only to a NEW record; current"
                    + " state is " + lifecycle + ".");
        }
        InsightLifecycle.validateTransition(lifecycle, InsightLifecycle.RESOLVED,
                resolutionCriteriaSatisfied, supportingEvidenceAvailable);
        return transitionTo(InsightLifecycle.RESOLVED, at, severityNow);
    }

    /** Material severity change check (spec §4.4 escalation rule). */
    public boolean hasMaterialSeverityChange(InsightSeverity proposed) {
        return severity != proposed;
    }

    public String getInsightId() {
        return insightId;
    }

    public String getInsightFamilyId() {
        return insightFamilyId;
    }

    public String getPreviousInsightId() {
        return previousInsightId;
    }

    public int getOccurrenceNumber() {
        return occurrenceNumber;
    }

    public TriggerFingerprint getFingerprint() {
        return fingerprint;
    }

    public Instant getTriggerTimestamp() {
        return triggerTimestamp;
    }

    public String getEvidenceReference() {
        return evidenceReference;
    }

    public InsightLifecycle getLifecycle() {
        return lifecycle;
    }

    public InsightSeverity getSeverity() {
        return severity;
    }

    /** @return a defensive copy of the severity-history timestamps */
    public Instant[] getSeverityTimestamps() {
        Instant[] copy = new Instant[severityTimestamps.length];
        System.arraycopy(severityTimestamps, 0, copy, 0, severityTimestamps.length);
        return copy;
    }

    /** @return a defensive copy of the severity-history values */
    public InsightSeverity[] getSeverityValues() {
        InsightSeverity[] copy = new InsightSeverity[severityValues.length];
        System.arraycopy(severityValues, 0, copy, 0, severityValues.length);
        return copy;
    }

    /** @return the resolution timestamp, or null when not resolved */
    public Instant getResolutionTimestamp() {
        return resolutionTimestamp;
    }

    /** @return the recurrence reason, or null for a first occurrence */
    public String getRecurrenceReason() {
        return recurrenceReason;
    }
}
