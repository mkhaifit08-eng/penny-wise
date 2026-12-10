package com.errorocc8.smartstudentbudgettracker.advisor.storage.repository;

import java.io.IOException;
import java.util.zip.CRC32C;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.AssessmentSnapshot;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.PersistedAssessmentRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.wal.WriteAheadJournal;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.wal.WriteAheadJournal.JournalRecord;

/**
 * The sole application-level assessment/snapshot mutation coordinator
 * (WP04-02B/02E, WP04-03F): validates input, allocates IDs, builds
 * candidate state, and drives PREPARED → COMMITTED → COMPLETED WAL
 * transactions with destination persistence between COMMITTED and
 * COMPLETED. Repositories and application services never commit
 * assessment/snapshot pairs independently.
 *
 * <p>Transaction sequence (brief §5/§8): validate → allocate IDs → build
 * candidate → PREPARED → force COMMITTED → persist destinations → force and
 * verify → COMPLETED → publish in-memory state. A failure after COMMITTED
 * must be completed through recovery, never silently aborted. Status
 * updates run through the same lifecycle (WP04-02D) and publish their
 * in-memory replacement only after COMPLETED is durable — the destination
 * and in-memory states are built as candidate arrays first, so a failure
 * before COMPLETED never exposes the mutation as published.</p>
 *
 * <p>Recovery restores the coordinator's next journal sequence from the
 * validated journal scan, so sequences are never reused after a restart
 * (the next transaction continues after the highest sequence present,
 * including an incomplete trailing PREPARED).</p>
 */
public final class AssessmentTransactionCoordinator {

    private static final String SOURCE_STATUS_CURRENT = SourceReference.STATUS_CURRENT;
    private static final String SOURCE_STATUS_MODIFIED =
            SourceReference.STATUS_SOURCE_MODIFIED;
    private static final String SOURCE_STATUS_DELETED =
            SourceReference.STATUS_SOURCE_DELETED;

    private final AssessmentHistoryRepository historyRepository;
    private final AssessmentSnapshotRepository snapshotRepository;
    private final WriteAheadJournal journal;
    private final com.errorocc8.smartstudentbudgettracker.advisor.storage.id.IdCounterManager idManager;
    private long nextTransactionSequence = 1;
    /** Highest journal sequence present or appended; drives gapless recovery appends. */
    private long highestJournalSequence = 0;
    private boolean recovered;

    /**
     * Deterministic failure-injection hook for tests (F-04): when set to
     * {@code DESTINATION_VERIFY}, the destination verification boundary
     * throws instead of verifying, so COMPLETED is never appended.
     * Production code never sets a hook.
     */
    private String injectedFailurePoint;

    /** Sets (or clears with null) the deterministic failure-injection point. */
    void setInjectedFailurePoint(String failurePoint) {
        this.injectedFailurePoint = failurePoint;
    }

    private void injectFailure(String point) throws IOException {
        if (point.equals(injectedFailurePoint)) {
            throw new IOException("Injected failure at " + point
                    + " (test-controlled).");
        }
    }

    /** Creates the coordinator over the given repositories, journal and manager. */
    public AssessmentTransactionCoordinator(AssessmentHistoryRepository historyRepository,
            AssessmentSnapshotRepository snapshotRepository, WriteAheadJournal journal,
            com.errorocc8.smartstudentbudgettracker.advisor.storage.id.IdCounterManager idManager) {
        if (historyRepository == null || snapshotRepository == null || journal == null
                || idManager == null) {
            throw new IllegalArgumentException("All collaborators are required.");
        }
        this.historyRepository = historyRepository;
        this.snapshotRepository = snapshotRepository;
        this.journal = journal;
        this.idManager = idManager;
    }

    /**
     * Creates a recovery-and-read coordinator without an {@code IdCounterManager}
     * (G-19 non-snapshot startup recovery, respecting the C-4 shared ID counter
     * boundary).
     *
     * <p>Supports {@link #recoverAndLoad()} without accessing {@code id_counters.txt}
     * or allocating identifiers. Calling {@link #createAssessment} on this instance
     * fails closed until C-4 is resolved and an {@code IdCounterManager} is supplied.</p>
     */
    public AssessmentTransactionCoordinator(AssessmentHistoryRepository historyRepository,
            AssessmentSnapshotRepository snapshotRepository, WriteAheadJournal journal) {
        if (historyRepository == null || snapshotRepository == null || journal == null) {
            throw new IllegalArgumentException(
                    "historyRepository, snapshotRepository and journal are required.");
        }
        this.historyRepository = historyRepository;
        this.snapshotRepository = snapshotRepository;
        this.journal = journal;
        this.idManager = null;
    }

    /**
     * Validates that the journal is not degraded by scanning it fresh; a
     * degraded journal refuses all mutations (WP04-03E.6). Recovery at
     * startup handles committed-incomplete transactions before any
     * mutation is attempted.
     */
    private void checkJournalNotDegraded() {
        WriteAheadJournal.JournalScan scan;
        try {
            scan = journal.scan();
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Journal could not be scanned; mutations are refused.", exception);
        }
        if (journal.isDegraded() || scan.getDegradedReason() != null) {
            throw new IllegalStateException("Journal is degraded; mutations are refused: "
                    + journal.getDegradedReason());
        }
    }

    /**
     * Executes one complete assessment-creation transaction and returns the
     * persisted record. The in-memory publication (repository append) is
     * the caller-visible result of this method and happens only after
     * COMPLETED is durable.
     *
     * @throws IllegalStateException on any validation or persistence failure
     */
    public PersistedAssessmentRecord createAssessment(FinancialAssessmentResult result,
            AssessmentSnapshot candidateSnapshot, String snapshotPurpose) {
        if (result == null || candidateSnapshot == null) {
            throw new IllegalArgumentException("result and candidateSnapshot are required.");
        }
        if (idManager == null) {
            throw new IllegalStateException(
                    "Assessment and snapshot creation requires an IdCounterManager"
                            + " (blocked pending C-4 shared ID counter contract).");
        }
        // CORRECTION-03: resolve and validate the effective purpose BEFORE any
        // ID allocation, so invalid input never increments counters or touches
        // the WAL, history or snapshot files.
        String effectivePurpose = snapshotPurpose == null
                ? candidateSnapshot.getSnapshotPurpose() : snapshotPurpose;
        if (effectivePurpose == null || effectivePurpose.isBlank()) {
            throw new IllegalArgumentException(
                    "snapshotPurpose must be non-blank (or null to use the candidate"
                            + " snapshot's existing purpose).");
        }
        checkJournalNotDegraded();
        String assessmentId = com.errorocc8.smartstudentbudgettracker.advisor.storage.id
                .FeatureIdFormatter.f3Assessment(idManager.nextValue("F3_ASSESSMENT"));
        String snapshotId = com.errorocc8.smartstudentbudgettracker.advisor.storage.id
                .FeatureIdFormatter.f3Snapshot(idManager.nextValue("F3_SNAPSHOT"));
        if (historyRepository.findByAssessmentId(assessmentId) != null
                || historyRepository.findBySnapshotId(snapshotId) != null
                || snapshotRepository.findBySnapshotId(snapshotId) != null) {
            throw new IllegalStateException("Allocated ID already exists: integrity failure.");
        }
        // Step 3: bidirectional references on the candidate snapshot.
        AssessmentSnapshot snapshot = new AssessmentSnapshot(snapshotId,
                candidateSnapshot.getRecordType(), candidateSnapshot.getSourceRecordIds(),
                candidateSnapshot.getGeneratedTimestamp(),
                candidateSnapshot.getRelevantValues(), candidateSnapshot.getDataPeriod(),
                candidateSnapshot.getMetricRuleVersion(),
                candidateSnapshot.getAggregateSourceStatus(),
                candidateSnapshot.getSourceReferences(),
                effectivePurpose,
                assessmentId);
        PersistedAssessmentRecord record =
                new PersistedAssessmentRecord(assessmentId, snapshotId, result);

        // Steps 4–6: PREPARED, COMMITTED (each forced by the journal).
        long transactionID = nextTransactionSequence;
        String assessmentLine = historyRepository.encodeRecord(record);
        String snapshotLine = snapshotRepository.encodeRecord(snapshot);
        String payload = encodeTransactionPayload(assessmentLine, snapshotLine);
        journal.append(transactionID, transactionID, WriteAheadJournal.TYPE_PREPARED,
                payload);
        String preparedChecksum = lastRecordChecksum();
        journal.append(transactionID + 1, transactionID, WriteAheadJournal.TYPE_COMMITTED,
                transactionID + "|" + preparedChecksum);
        // Steps 7–8: persist destinations, force and verify.
        try {
            historyRepository.appendRecordLine(assessmentLine);
            snapshotRepository.appendRecordLine(snapshotLine);
            verifyDestinationState(record, snapshot);
        } catch (IOException exception) {
            // A failure after COMMITTED is completed through recovery
            // (I-6): never silently aborted; disclose and stop.
            throw new IllegalStateException("Destination persistence failed after COMMITTED;"
                    + " recovery must complete transaction " + transactionID + ".", exception);
        }
        // Step 9: COMPLETED.
        String committedChecksum = lastRecordChecksum();
        journal.append(transactionID + 2, transactionID, WriteAheadJournal.TYPE_COMPLETED,
                transactionID + "|" + committedChecksum);
        // Step 10: publish in-memory state.
        historyRepository.append(record);
        snapshotRepository.append(snapshot);
        // Step 11: report success only after completion. The next
        // transaction's identity continues after this transaction's three
        // records.
        nextTransactionSequence += 3;
        return record;
    }

    /**
     * Executes one snapshot status-update transaction (WP04-02D). Validates
     * the snapshot, source and expected previous status; rejects stale
     * state; builds the immutable replacement preserving RelevantValues;
     * recomputes the aggregate; commits through the complete WAL lifecycle;
     * publishes the replacement only after COMPLETED is durable. The
     * destination and in-memory states are applied to a candidate array
     * first, so a failure before COMPLETED never exposes the replacement
     * as published.
     *
     * @param snapshotId the target snapshot
     * @param sourceId the source whose status changes
     * @param newSourceStatus the requested new per-source status
     * @param expectedPreviousStatus the caller-observed current status
     * @throws IllegalStateException on unknown IDs, stale state, prohibited
     *         transition or persistence failure
     */
    public void updateSnapshotSourceStatus(String snapshotId, String sourceId,
            String newSourceStatus, String expectedPreviousStatus) {
        checkJournalNotDegraded();
        // 1–2. Validate SnapshotID and locate the source.
        int index = snapshotRepository.indexOfSnapshotId(snapshotId);
        if (index < 0) {
            throw new IllegalStateException("Unknown SnapshotID: " + snapshotId);
        }
        AssessmentSnapshot current = snapshotRepository.findBySnapshotId(snapshotId);
        SourceReference[] sources = current.getSourceReferences();
        SourceReference target = null;
        for (SourceReference source : sources) {
            if (source.getSourceId().equals(sourceId)) {
                target = source;
                break;
            }
        }
        if (target == null) {
            throw new IllegalStateException("Unknown SourceID " + sourceId
                    + " in snapshot " + snapshotId + ".");
        }
        // 3–5. Optimistic expected-state validation and transition legality.
        if (!target.getSourceStatus().equals(expectedPreviousStatus)) {
            throw new IllegalStateException("Stale expected status: expected "
                    + expectedPreviousStatus + " but current is "
                    + target.getSourceStatus() + ".");
        }
        if (!isLegalTransition(expectedPreviousStatus, newSourceStatus)) {
            throw new IllegalStateException("Prohibited source-status transition "
                    + expectedPreviousStatus + " → " + newSourceStatus + ".");
        }
        // 6–7. Immutable replacement preserving RelevantValues; aggregate
        // recomputed from per-source statuses (SOURCE_DELETED > SOURCE_MODIFIED
        // > CURRENT).
        SourceReference[] updated = new SourceReference[sources.length];
        for (int i = 0; i < sources.length; i++) {
            if (sources[i].getSourceId().equals(sourceId)) {
                updated[i] = new SourceReference(sources[i].getSourceId(),
                        sources[i].getOwnerFeature(), newSourceStatus);
            } else {
                updated[i] = sources[i];
            }
        }
        String aggregate = deriveAggregateStatus(updated);
        AssessmentSnapshot replacement = current.withUpdatedSourceStatuses(aggregate, updated);

        // Build the candidate in-memory state: a copy of the current array
        // with the replacement applied at the same index. The published
        // repository is untouched until COMPLETED is durable.
        AssessmentSnapshot[] currentArray = snapshotRepository.getAll();
        AssessmentSnapshot[] candidateArray = new AssessmentSnapshot[currentArray.length];
        System.arraycopy(currentArray, 0, candidateArray, 0, currentArray.length);
        candidateArray[index] = replacement;

        // Commit through the complete WAL transaction.
        long transactionID = nextTransactionSequence;
        String snapshotLine = snapshotRepository.encodeRecord(replacement);
        String payload = encodeStatusUpdatePayload(snapshotId, snapshotLine);
        journal.append(transactionID, transactionID, WriteAheadJournal.TYPE_PREPARED,
                payload);
        String preparedChecksum = lastRecordChecksum();
        journal.append(transactionID + 1, transactionID, WriteAheadJournal.TYPE_COMMITTED,
                transactionID + "|" + preparedChecksum);
        try {
            // Persist the candidate state: the affected record is replaced
            // in place, preserving identity, ordering and the 1:1 pairing
            // (no second record with the same SnapshotID is appended).
            snapshotRepository.persistCandidateArray(candidateArray);
            verifySnapshotDurable(replacement);
        } catch (IOException exception) {
            // The in-memory repository was never mutated: the failure is
            // disclosed and recovery must complete the transaction.
            throw new IllegalStateException("Destination persistence failed after COMMITTED;"
                    + " recovery must complete transaction " + transactionID + ".", exception);
        }
        journal.append(transactionID + 2, transactionID, WriteAheadJournal.TYPE_COMPLETED,
                transactionID + "|" + lastRecordChecksum());
        // Publish the candidate array only after COMPLETED is durable.
        snapshotRepository.publish(candidateArray);
        nextTransactionSequence += 3;
    }

    /**
     * Startup recovery (WP04-03F.1): scan the journal, replay
     * committed-incomplete transactions in COMMITTED order (appending the
     * missing COMPLETED record after each successful replay — a committed
     * transaction is completed through recovery, never silently aborted),
     * restore the next journal sequence, then load and verify the
     * destination candidates. A degraded (torn-tail) journal refuses all
     * writes: no replay and no mutations.
     *
     * @throws IllegalStateException on integrity failures (fail closed)
     */
    public RecoveryResult recoverAndLoad() throws IOException,
            com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException {
        WriteAheadJournal.JournalScan scan = journal.scan();
        // Degraded journal: recover only the verified valid prefix where
        // safe is impossible to guarantee for writes — refuse writes
        // outright and report the degraded state (WP04-03E.6).
        boolean degraded = journal.isDegraded() || scan.getDegradedReason() != null;

        // Index the PREPARED payload for each transaction (the COMMITTED
        // record references its PREPARED sequence and checksum; the
        // records to replay live in the PREPARED payload).
        JournalRecord[] records = scan.getRecords();
        long[] preparedTxnIds = new long[records.length + 1];
        String[] preparedPayloadValues = new String[records.length + 1];
        int preparedPayloadCount = 0;
        for (JournalRecord record : records) {
            if (WriteAheadJournal.TYPE_PREPARED.equals(record.getRecordType())) {
                preparedTxnIds[preparedPayloadCount] = record.getTransactionID();
                preparedPayloadValues[preparedPayloadCount] = record.getPayload();
                preparedPayloadCount++;
            }
        }
        // Determine which transactions are committed and incomplete (COMMITTED
        // exists, COMPLETED does not): those are the ones to replay.
        long[] committedTxnIds = new long[records.length + 1];
        int committedTxnCount = 0;
        for (JournalRecord record : records) {
            if (WriteAheadJournal.TYPE_COMMITTED.equals(record.getRecordType())) {
                committedTxnIds[committedTxnCount++] = record.getTransactionID();
            }
        }
        long[] completedTxnIds = new long[records.length + 1];
        int completedTxnCount = 0;
        for (JournalRecord record : records) {
            if (WriteAheadJournal.TYPE_COMPLETED.equals(record.getRecordType())) {
                completedTxnIds[completedTxnCount++] = record.getTransactionID();
            }
        }
        // Restore the highest/next journal sequence from the scan BEFORE
        // replay: recovery COMPLETED appends must continue gaplessly after
        // the highest sequence present (an empty journal starts at 1).
        long highestSequence = 0;
        for (JournalRecord record : records) {
            if (record.getSequence() > highestSequence) {
                highestSequence = record.getSequence();
            }
        }
        this.highestJournalSequence = highestSequence;
        this.nextTransactionSequence = highestSequence + 1;
        this.recovered = true;
        if (!degraded) {
            for (long sequence : scan.getCommittedSequenceOrder()) {
                for (JournalRecord record : records) {
                    if (record.getSequence() == sequence
                            && WriteAheadJournal.TYPE_COMMITTED
                                    .equals(record.getRecordType())
                            && !containsTransaction(completedTxnIds, completedTxnCount,
                                    record.getTransactionID())) {
                        String preparedPayload = null;
                        for (int i = 0; i < preparedPayloadCount; i++) {
                            if (preparedTxnIds[i] == record.getTransactionID()) {
                                preparedPayload = preparedPayloadValues[i];
                                break;
                            }
                        }
                        if (preparedPayload == null) {
                            throw new IllegalStateException("COMMITTED for transaction "
                                    + record.getTransactionID() + " has no PREPARED payload"
                                    + " (fail closed).");
                        }
                        replayCommitted(record, preparedPayload);
                    }
                }
            }
        }
        // Load candidates from the (possibly recovered) destination files.
        PersistedAssessmentRecord[] historyCandidates = historyRepository.loadCandidates();
        AssessmentSnapshot[] snapshotCandidates = snapshotRepository.loadCandidates();
        verifyCrossFileConsistency(historyCandidates, snapshotCandidates);
        return new RecoveryResult(historyCandidates, snapshotCandidates, degraded,
                degraded ? journal.getDegradedReason() : null);
    }

    /**
     * Replays one committed-incomplete transaction idempotently, then
     * appends the missing COMPLETED record so the transaction lifecycle is
     * finished after recovery (a failure after COMMITTED is completed
     * through recovery, never silently aborted).
     */
    private void replayCommitted(JournalRecord committed, String preparedPayload) {
        String[] payloadFields = decodePayloadFields(preparedPayload);
        // Content-based payload discrimination (no contract change): a
        // creation payload is a D-4 count-then-elements record whose count
        // field is "2" followed by the assessment and snapshot record lines;
        // a status-update payload's first field is the target SnapshotID (a
        // prefixed ID string, never a bare count).
        if (payloadFields[0].equals("2")) {
            replayCreationTransaction(committed, payloadFields);
        } else {
            replayStatusUpdateTransaction(committed, payloadFields);
        }
    }

    /**
     * Replays an assessment-creation transaction: applies the assessment
     * and snapshot records to the destinations idempotently (already
     * present ⇒ revalidate only), then forces and revalidates both
     * destination files before appending COMPLETED (F-03: an
     * already-visible record is never taken as proof of durability).
     */
    private void replayCreationTransaction(JournalRecord committed,
            String[] payloadFields) {
        if (payloadFields.length != 3) {
            throw new IllegalStateException("Creation payload for transaction "
                    + committed.getTransactionID() + " does not carry exactly two records"
                    + " (fail closed).");
        }
        String assessmentLine = payloadFields[1];
        String snapshotLine = payloadFields[2];
        try {
            if (!destinationContainsAssessment(assessmentLine)) {
                historyRepository.appendRecordLine(assessmentLine);
            }
            if (!destinationContainsSnapshot(snapshotLine)) {
                snapshotRepository.appendRecordLine(snapshotLine);
            }
            // Force both destinations and revalidate the records exist: even
            // when the records were already present, durability is not
            // assumed from visibility alone.
            historyRepository.force();
            snapshotRepository.force();
            if (!destinationContainsAssessment(assessmentLine)
                    || !destinationContainsSnapshot(snapshotLine)) {
                throw new IOException("Replayed records not found after force (fail"
                        + " closed).");
            }
        } catch (IOException exception) {
            throw new IllegalStateException("Recovery replay failed for transaction "
                    + committed.getTransactionID() + " (fail closed).", exception);
        }
        appendRecoveredCompleted(committed);
    }

    /**
     * Replays a snapshot status-update transaction: identifies the target
     * snapshot by SnapshotID, applies the replacement state in place
     * (identity and ordering preserved — never a second record with the
     * same SnapshotID), idempotently, then forces and revalidates the
     * destination before appending COMPLETED (F-03).
     */
    private void replayStatusUpdateTransaction(JournalRecord committed,
            String[] payloadFields) {
        if (payloadFields.length != 2) {
            throw new IllegalStateException("Status-update payload for transaction "
                    + committed.getTransactionID() + " does not carry exactly the"
                    + " SnapshotID and replacement record (fail closed).");
        }
        String snapshotId = payloadFields[0];
        String snapshotLine = payloadFields[1];
        try {
            AssessmentSnapshot replacement =
                    snapshotRepository.decodeRecord(snapshotLine);
            // Aggregate status must be consistent with the per-source
            // statuses carried by the replacement (D-6 precedence).
            String recomputed =
                    deriveAggregateStatus(replacement.getSourceReferences());
            if (!recomputed.equals(replacement.getAggregateSourceStatus())) {
                throw new IllegalStateException("Recovered replacement snapshot "
                        + snapshotId + " has an aggregate status inconsistent with its"
                        + " per-source statuses (fail closed).");
            }
            // Apply in place: the destination keeps one record per
            // SnapshotID, replaced at its existing position.
            snapshotRepository.replaceRecordLineInPlace(snapshotId, snapshotLine);
            // Force the destination and revalidate: an already-present
            // replacement is not proof of durability.
            snapshotRepository.force();
            if (!destinationContainsSnapshot(snapshotLine)) {
                throw new IOException("Replayed replacement not found after force"
                        + " (fail closed).");
            }
        } catch (IOException
                | com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException exception) {
            throw new IllegalStateException("Recovery replay failed for transaction "
                    + committed.getTransactionID() + " (fail closed).", exception);
        }
        appendRecoveredCompleted(committed);
    }

    /**
     * Appends the COMPLETED record for a transaction that was replayed by
     * recovery: the lifecycle must finish (COMMITTED → COMPLETED) after a
     * successful replay. The record references the COMMITTED sequence and
     * checksum per the approved linkage. The recovered COMPLETED takes the
     * next gapless sequence after the highest one present in the journal
     * (the scan's highest sequence, tracked as recovery appends consume
     * further sequences).
     */
    private void appendRecoveredCompleted(JournalRecord committed) {
        long completedSequence = highestJournalSequence + 1;
        journal.append(completedSequence, committed.getTransactionID(),
                WriteAheadJournal.TYPE_COMPLETED,
                committed.getSequence() + "|" + committed.getChecksum());
        highestJournalSequence = completedSequence;
        this.nextTransactionSequence = completedSequence + 1;
    }

    /**
     * Decodes a PREPARED payload field: a codec record whose fields are
     * either a creation payload (count + element records) or a
     * status-update payload (SnapshotID + replacement record).
     */
    private String[] decodePayloadFields(String payload)
            throws IllegalStateException {
        String[] fields;
        try {
            fields = com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec
                    .decodeRecord(payload);
        } catch (com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException exception) {
            throw new IllegalStateException(
                    "PREPARED payload is malformed (fail closed).", exception);
        }
        if (fields.length < 2) {
            throw new IllegalStateException("PREPARED payload carries too few fields"
                    + " (fail closed).");
        }
        return fields;
    }

    private boolean destinationContainsAssessment(String assessmentLine) throws IOException {
        if (!java.nio.file.Files.isRegularFile(historyRepository.getFilePath())) {
            return false;
        }
        String[] lines = com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec
                .readLines(historyRepository.getFilePath());
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].equals(assessmentLine)) {
                return true;
            }
        }
        return false;
    }

    private boolean destinationContainsSnapshot(String snapshotLine) throws IOException {
        if (!java.nio.file.Files.isRegularFile(snapshotRepository.getFilePath())) {
            return false;
        }
        String[] lines = com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec
                .readLines(snapshotRepository.getFilePath());
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].equals(snapshotLine)) {
                return true;
            }
        }
        return false;
    }

    /** Linear search for a transaction ID in a plain long array. */
    private static boolean containsTransaction(long[] ids, int count, long transactionID) {
        for (int i = 0; i < count; i++) {
            if (ids[i] == transactionID) {
                return true;
            }
        }
        return false;
    }

    private void verifyCrossFileConsistency(PersistedAssessmentRecord[] historyCandidates,
            AssessmentSnapshot[] snapshotCandidates) {
        // I-2: unique IDs.
        String[] assessmentIds = new String[historyCandidates.length];
        int assessmentIdCount = 0;
        String[] snapshotIds = new String[snapshotCandidates.length];
        int snapshotIdCount = 0;
        for (PersistedAssessmentRecord record : historyCandidates) {
            for (int i = 0; i < assessmentIdCount; i++) {
                if (assessmentIds[i].equals(record.getAssessmentId())) {
                    throw new IllegalStateException("Duplicate AssessmentID: "
                            + record.getAssessmentId() + " (fail closed).");
                }
            }
            assessmentIds[assessmentIdCount++] = record.getAssessmentId();
        }
        for (AssessmentSnapshot snapshot : snapshotCandidates) {
            for (int i = 0; i < snapshotIdCount; i++) {
                if (snapshotIds[i].equals(snapshot.getSnapshotId())) {
                    throw new IllegalStateException("Duplicate SnapshotID: "
                            + snapshot.getSnapshotId() + " (fail closed).");
                }
            }
            snapshotIds[snapshotIdCount++] = snapshot.getSnapshotId();
        }
        // I-3: 1:1 pairing; I-1: bidirectional references.
        if (historyCandidates.length != snapshotCandidates.length) {
            throw new IllegalStateException("Cross-file count mismatch: "
                    + historyCandidates.length + " assessments vs "
                    + snapshotCandidates.length + " snapshots (fail closed).");
        }
        for (PersistedAssessmentRecord record : historyCandidates) {
            AssessmentSnapshot paired = null;
            for (AssessmentSnapshot snapshot : snapshotCandidates) {
                if (snapshot.getSnapshotId().equals(record.getSnapshotId())) {
                    paired = snapshot;
                    break;
                }
            }
            if (paired == null) {
                throw new IllegalStateException("Orphaned assessment reference: "
                        + record.getAssessmentId() + " references missing snapshot "
                        + record.getSnapshotId() + " (fail closed).");
            }
            if (!paired.getAssessmentId().equals(record.getAssessmentId())) {
                throw new IllegalStateException("Bidirectional reference mismatch for "
                        + record.getAssessmentId() + " / " + paired.getSnapshotId()
                        + " (fail closed).");
            }
        }
    }

    private void verifyDestinationState(PersistedAssessmentRecord record,
            AssessmentSnapshot snapshot) throws IOException {
        // Verify durable destination state before COMPLETED (brief step 8):
        // re-read the files and confirm both lines exist. The injected
        // DESTINATION_VERIFY failure fires here, before COMPLETED.
        injectFailure("DESTINATION_VERIFY");
        if (!destinationContainsAssessment(historyRepository.encodeRecord(record))) {
            throw new IOException("Assessment line not found after write.");
        }
        if (!destinationContainsSnapshot(snapshotRepository.encodeRecord(snapshot))) {
            throw new IOException("Snapshot line not found after write.");
        }
    }

    private void verifySnapshotDurable(AssessmentSnapshot snapshot) throws IOException {
        // The injected DESTINATION_VERIFY failure fires at this boundary,
        // before COMPLETED is appended.
        injectFailure("DESTINATION_VERIFY");
        if (!destinationContainsSnapshot(snapshotRepository.encodeRecord(snapshot))) {
            throw new IOException("Snapshot replacement not found after write.");
        }
    }

    /** True when the per-source transition is approved (D-6, CLOSED). */
    private static boolean isLegalTransition(String from, String to) {
        if (from.equals(to)) {
            return false; // a status update must change the status
        }
        if (SOURCE_STATUS_CURRENT.equals(from)) {
            return SOURCE_STATUS_MODIFIED.equals(to)
                    || SOURCE_STATUS_DELETED.equals(to);
        }
        if (SOURCE_STATUS_MODIFIED.equals(from)) {
            return SOURCE_STATUS_DELETED.equals(to);
        }
        // SOURCE_DELETED is terminal.
        return false;
    }

    /** Aggregate precedence: SOURCE_DELETED > SOURCE_MODIFIED > CURRENT (I-9). */
    private static String deriveAggregateStatus(SourceReference[] sources) {
        boolean modified = false;
        for (SourceReference source : sources) {
            if (SOURCE_STATUS_DELETED.equals(source.getSourceStatus())) {
                return SOURCE_STATUS_DELETED;
            }
            if (SOURCE_STATUS_MODIFIED.equals(source.getSourceStatus())) {
                modified = true;
            }
        }
        if (modified) {
            return SOURCE_STATUS_MODIFIED;
        }
        return SOURCE_STATUS_CURRENT;
    }

    /**
     * Encodes the creation transaction payload per the D-4
     * count-then-elements grammar: a count field then the element fields.
     */
    private String encodeTransactionPayload(String assessmentLine, String snapshotLine) {
        return com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec
                .encodeRecord(new String[] {"2", assessmentLine, snapshotLine});
    }

    /**
     * Encodes the status-update transaction payload: the target SnapshotID
     * and the replacement snapshot record as consecutive codec fields. The
     * SnapshotID is a prefixed identifier, never a bare count, so the two
     * payload types are distinguishable by content during recovery.
     */
    private String encodeStatusUpdatePayload(String snapshotId, String snapshotLine) {
        return com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec
                .encodeRecord(new String[] {snapshotId, snapshotLine});
    }

    private String lastRecordChecksum() {
        // The checksum of the most recently appended record is the CRC of
        // its canonical prefix + payload; the journal validates framing on
        // scan, so here we recompute from the file's last line.
        try {
            if (!java.nio.file.Files.isRegularFile(journal.getJournalFile())) {
                throw new IllegalStateException("Journal record missing after append.");
            }
            String[] lines = com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec
                    .readLines(journal.getJournalFile());
            String last = lines[lines.length - 1];
            // The checksum field sits between the 6th and 7th delimiters;
            // the CRC prefix excludes it, so the prefix ends at the 6th
            // delimiter (immediately after payloadByteLength).
            int sixth = sixthDelimiterIndex(last);
            int seventh = seventhDelimiterIndex(last);
            String prefix = last.substring(0, sixth + 1);
            String escapedPayload = last.substring(seventh + 1);
            byte[] prefixBytes = prefix.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            byte[] payloadBytes = escapedPayload
                    .getBytes(java.nio.charset.StandardCharsets.UTF_8);
            byte[] input = new byte[prefixBytes.length + payloadBytes.length];
            System.arraycopy(prefixBytes, 0, input, 0, prefixBytes.length);
            System.arraycopy(payloadBytes, 0, input, prefixBytes.length, payloadBytes.length);
            CRC32C crc = new CRC32C();
            crc.update(input);
            return String.format("%08x", crc.getValue());
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Could not read journal checksum after append.", exception);
        }
    }

    private int sixthDelimiterIndex(String line) {
        int delimiters = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '|') {
                int backslashes = 0;
                int scan = i - 1;
                while (scan >= 0 && line.charAt(scan) == '\\') {
                    backslashes++;
                    scan--;
                }
                if (backslashes % 2 == 0) {
                    delimiters++;
                    if (delimiters == 6) {
                        return i;
                    }
                }
            }
        }
        throw new IllegalStateException("Journal record header is malformed.");
    }

    private int seventhDelimiterIndex(String line) {
        // Escape detection uses the codec's parity rule: a delimiter is
        // escaped iff preceded by an odd number of consecutive backslashes.
        int delimiters = 0;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '|') {
                int backslashes = 0;
                int scan = i - 1;
                while (scan >= 0 && line.charAt(scan) == '\\') {
                    backslashes++;
                    scan--;
                }
                if (backslashes % 2 == 0) {
                    delimiters++;
                    if (delimiters == 7) {
                        return i;
                    }
                }
            }
        }
        throw new IllegalStateException("Journal record header is malformed.");
    }

    /** Recovery outcome for publication by the application startup path. */
    public static final class RecoveryResult {
        private final PersistedAssessmentRecord[] historyCandidates;
        private final AssessmentSnapshot[] snapshotCandidates;
        private final boolean degraded;
        private final String degradedReason;

        RecoveryResult(PersistedAssessmentRecord[] historyCandidates,
                AssessmentSnapshot[] snapshotCandidates, boolean degraded,
                String degradedReason) {
            this.historyCandidates = historyCandidates;
            this.snapshotCandidates = snapshotCandidates;
            this.degraded = degraded;
            this.degradedReason = degradedReason;
        }

        public PersistedAssessmentRecord[] getHistoryCandidates() {
            return historyCandidates;
        }

        public AssessmentSnapshot[] getSnapshotCandidates() {
            return snapshotCandidates;
        }

        public boolean isDegraded() {
            return degraded;
        }

        public String getDegradedReason() {
            return degradedReason;
        }
    }
}
