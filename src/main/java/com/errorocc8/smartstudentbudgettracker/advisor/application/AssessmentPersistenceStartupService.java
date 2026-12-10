package com.errorocc8.smartstudentbudgettracker.advisor.application;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.errorocc8.smartstudentbudgettracker.advisor.exception.StateIntegrityException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.IdCounterManager;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.AssessmentSnapshot;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.PersistedAssessmentRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.repository.AssessmentHistoryRepository;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.repository.AssessmentSnapshotRepository;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.repository.AssessmentTransactionCoordinator;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.wal.WriteAheadJournal;

/**
 * Application-layer non-snapshot startup persistence recovery and read-only
 * assessment history service (G-19, Architecture v1.0 §9.3, WP08-02 §4.2).
 *
 * <p>Wires {@link AssessmentTransactionCoordinator}, {@link WriteAheadJournal},
 * {@link AssessmentHistoryRepository}, and {@link AssessmentSnapshotRepository}
 * into the Feature 3 startup path without touching {@code data/id_counters.txt},
 * allocating IDs, or performing snapshot creation/mutation (strictly respecting
 * the C-4 hard boundary and G-02 scoring separation).</p>
 *
 * <p>Startup behaviour:</p>
 * <ul>
 *   <li><strong>Clean first-time empty startup:</strong> when none of the three
 *       persistence files ({@code f3_assessments.txt},
 *       {@code f3_assessment_snapshots.txt}, {@code f3_assessment_journal.txt})
 *       exists, publishes empty in-memory registers and returns
 *       {@link RecoveryStatus#EMPTY_INITIAL_STATE} without creating any files.</li>
 *   <li><strong>Existing persistence state / WAL replay:</strong> invokes
 *       {@link AssessmentTransactionCoordinator#recoverAndLoad()} to scan the
 *       journal under its exclusive dual lock, replay committed-incomplete
 *       transactions idempotently, validate headers/schemas and 1:1 cross-file
 *       consistency, and atomically publish recovered candidates into both
 *       repositories.</li>
 *   <li><strong>Degraded (torn-tail) WAL:</strong> preserves the torn tail
 *       verbatim, publishes valid verified candidates read-only, and discloses
 *       {@link RecoveryStatus#DEGRADED_READ_ONLY} with its reason.</li>
 *   <li><strong>Fail-closed integrity protection:</strong> partial missing files,
 *       corrupt headers, unsupported schema versions, malformed records, cross-file
 *       mismatches, or I/O errors raise {@link StateIntegrityException} without
 *       modifying existing files or publishing partial state.</li>
 * </ul>
 */
public class AssessmentPersistenceStartupService {

    // PKG-04.3 WP04.3-B (B-01): defaults resolve lazily via these methods so
    // class loading never touches AppPaths before the root is frozen. The
    // no-arg constructor resolves paths at construction time, which in
    // production happens strictly after BootstrapRootSelector freeze.
    public static final String DEFAULT_HISTORY_FILE_NAME = "f3_assessments.txt";
    public static final String DEFAULT_SNAPSHOT_FILE_NAME = "f3_assessment_snapshots.txt";
    public static final String DEFAULT_JOURNAL_FILE_NAME = "f3_assessment_journal.txt";
    public static final String DEFAULT_JOURNAL_LOCK_FILE_NAME = "f3_assessment_journal.txt.lock";

    /** Runtime default data directory (resolved on call, after root freeze). */
    public static Path defaultDataDirectory() {
        return com.errorocc8.smartstudentbudgettracker.service.AppPaths.data();
    }

    public static Path defaultHistoryFile() {
        return defaultDataDirectory().resolve(DEFAULT_HISTORY_FILE_NAME);
    }

    public static Path defaultSnapshotFile() {
        return defaultDataDirectory().resolve(DEFAULT_SNAPSHOT_FILE_NAME);
    }

    public static Path defaultJournalFile() {
        return defaultDataDirectory().resolve(DEFAULT_JOURNAL_FILE_NAME);
    }

    public static Path defaultJournalLockFile() {
        return defaultDataDirectory().resolve(DEFAULT_JOURNAL_LOCK_FILE_NAME);
    }

    private static final int DEFAULT_INITIAL_CAPACITY = 16;

    /** Explicit outcome classification for startup assessment persistence recovery. */
    public enum RecoveryStatus {
        EMPTY_INITIAL_STATE,
        RECOVERED,
        DEGRADED_READ_ONLY
    }

    /** Immutable summary of the startup recovery and publication step. */
    public record RecoveryOutcome(
            RecoveryStatus status,
            int recoveredAssessmentCount,
            boolean degraded,
            String degradedReason) {

        public RecoveryOutcome {
            if (status == null) {
                throw new IllegalArgumentException("status must not be null.");
            }
            if (recoveredAssessmentCount < 0) {
                throw new IllegalArgumentException(
                        "recoveredAssessmentCount must not be negative.");
            }
            if (status == RecoveryStatus.EMPTY_INITIAL_STATE) {
                if (recoveredAssessmentCount != 0 || degraded || degradedReason != null) {
                    throw new IllegalArgumentException(
                            "EMPTY_INITIAL_STATE requires count=0, degraded=false, degradedReason=null.");
                }
            } else if (status == RecoveryStatus.RECOVERED) {
                if (degraded || degradedReason != null) {
                    throw new IllegalArgumentException(
                            "RECOVERED requires degraded=false and degradedReason=null.");
                }
            } else if (status == RecoveryStatus.DEGRADED_READ_ONLY) {
                if (!degraded || degradedReason == null || degradedReason.isBlank()) {
                    throw new IllegalArgumentException(
                            "DEGRADED_READ_ONLY requires degraded=true and non-blank degradedReason.");
                }
            }
        }
    }

    private final Object persistenceLock = new Object();
    private final Path historyFile;
    private final Path snapshotFile;
    private final Path journalFile;
    private final Path journalLockFile;
    private final AssessmentHistoryRepository historyRepository;
    private final AssessmentSnapshotRepository snapshotRepository;
    private final WriteAheadJournal journal;
    private final AssessmentTransactionCoordinator coordinator;

    private boolean recovered;
    private RecoveryOutcome lastRecoveryOutcome;

    /** Creates the startup persistence service bound to the standard {@code data/} paths. */
    public AssessmentPersistenceStartupService() {
        this(defaultHistoryFile(), defaultSnapshotFile(),
                defaultJournalFile(), defaultJournalLockFile());
    }

    /**
     * Creates the startup persistence service bound to the standard F3 filenames
     * inside {@code dataDirectory}.
     *
     * @param dataDirectory non-null directory for Feature 3 assessment persistence files
     */
    public AssessmentPersistenceStartupService(Path dataDirectory) {
        this(requireDirectory(dataDirectory).resolve(DEFAULT_HISTORY_FILE_NAME),
                dataDirectory.resolve(DEFAULT_SNAPSHOT_FILE_NAME),
                dataDirectory.resolve(DEFAULT_JOURNAL_FILE_NAME),
                dataDirectory.resolve(DEFAULT_JOURNAL_LOCK_FILE_NAME));
    }

    /**
     * Creates the startup persistence service bound to explicit file paths
     * (used for isolated verification without touching the workspace {@code data/} directory).
     */
    public AssessmentPersistenceStartupService(
            Path historyFile,
            Path snapshotFile,
            Path journalFile,
            Path journalLockFile) {
        this(historyFile, snapshotFile, journalFile, journalLockFile, null);
    }

    /**
     * C-4 integration point, activated by C4-WP02 (work order §8.2):
     * wires the shared {@link IdCounterManager} (with
     * {@code F3_ASSESSMENT}/{@code F3_SNAPSHOT} registered via
     * {@code SharedCounterRegistry}) into the internal
     * {@link AssessmentTransactionCoordinator}, so assessment creation
     * allocates real identities through the shared counter file. Passing
     * {@code null} retains the recovery-only fail-closed coordinator
     * (creation blocked pending migration readiness) — fail-closed
     * behaviour is never weakened.
     */
    public AssessmentPersistenceStartupService(
            Path historyFile,
            Path snapshotFile,
            Path journalFile,
            Path journalLockFile,
            IdCounterManager idCounterManager) {
        if (historyFile == null || snapshotFile == null
                || journalFile == null || journalLockFile == null) {
            throw new IllegalArgumentException(
                    "historyFile, snapshotFile, journalFile and journalLockFile are required.");
        }
        this.historyFile = historyFile;
        this.snapshotFile = snapshotFile;
        this.journalFile = journalFile;
        this.journalLockFile = journalLockFile;
        this.historyRepository =
                new AssessmentHistoryRepository(historyFile, DEFAULT_INITIAL_CAPACITY);
        this.snapshotRepository =
                new AssessmentSnapshotRepository(snapshotFile, DEFAULT_INITIAL_CAPACITY);
        this.journal = new WriteAheadJournal(journalFile, journalLockFile);
        this.coordinator = idCounterManager == null
                ? new AssessmentTransactionCoordinator(
                        this.historyRepository, this.snapshotRepository, this.journal)
                : new AssessmentTransactionCoordinator(
                        this.historyRepository, this.snapshotRepository, this.journal,
                        idCounterManager);
    }

    /**
     * Runs synchronous non-snapshot startup recovery and publishes verified
     * candidates into the in-memory repositories.
     *
     * @return immutable {@link RecoveryOutcome}
     * @throws StateIntegrityException on missing paired files, invalid headers,
     *         unsupported schema versions, malformed records, cross-file integrity
     *         violations, or I/O failures (fail closed)
     */
    public RecoveryOutcome recoverAndPublishOnStartup() {
        synchronized (persistenceLock) {
            boolean historyExists = Files.exists(historyFile);
            boolean snapshotExists = Files.exists(snapshotFile);
            boolean journalExists = Files.exists(journalFile);

            if (!historyExists && !snapshotExists && !journalExists) {
                historyRepository.publish(new PersistedAssessmentRecord[0]);
                snapshotRepository.publish(new AssessmentSnapshot[0]);
                RecoveryOutcome outcome = new RecoveryOutcome(
                        RecoveryStatus.EMPTY_INITIAL_STATE, 0, false, null);
                this.lastRecoveryOutcome = outcome;
                this.recovered = true;
                return outcome;
            }

            try {
                AssessmentTransactionCoordinator.RecoveryResult result =
                        coordinator.recoverAndLoad();
                PersistedAssessmentRecord[] historyCandidates = result.getHistoryCandidates();
                AssessmentSnapshot[] snapshotCandidates = result.getSnapshotCandidates();
                snapshotRepository.publish(snapshotCandidates);
                historyRepository.publish(historyCandidates);

                RecoveryOutcome outcome;
                if (result.isDegraded()) {
                    String reason = result.getDegradedReason();
                    if (reason == null || reason.isBlank()) {
                        reason = "Write-ahead journal entered read-only degraded mode.";
                    }
                    outcome = new RecoveryOutcome(
                            RecoveryStatus.DEGRADED_READ_ONLY,
                            historyCandidates.length,
                            true,
                            reason);
                } else {
                    outcome = new RecoveryOutcome(
                            RecoveryStatus.RECOVERED,
                            historyCandidates.length,
                            false,
                            null);
                }
                this.lastRecoveryOutcome = outcome;
                this.recovered = true;
                return outcome;
            } catch (StateIntegrityException integrityException) {
                this.recovered = false;
                this.lastRecoveryOutcome = null;
                throw integrityException;
            } catch (IOException | PersistenceFormatException | IllegalStateException failure) {
                this.recovered = false;
                this.lastRecoveryOutcome = null;
                throw new StateIntegrityException(
                        "Feature 3 startup assessment persistence recovery failed: "
                                + failure.getMessage(),
                        failure);
            }
        }
    }

    /**
     * Returns a defensive copy of all published assessment records in append order.
     *
     * @throws StateIntegrityException if startup recovery has not completed
     */
    public PersistedAssessmentRecord[] getPublishedAssessments() {
        synchronized (persistenceLock) {
            requireRecovered();
            return historyRepository.getAll();
        }
    }

    /**
     * G-19(b): post-scoring publication boundary. Publishes one COMPLETED
     * financial assessment — after successful scoring — as a paired
     * assessment-record/snapshot WAL transaction through
     * {@link AssessmentTransactionCoordinator#createAssessment}.
     *
     * <p>Rules enforced here (WP08-02-COMBINED-01 §3): the caller must pass
     * a non-null {@link FinancialAssessmentResult} that carries a produced
     * overall FHS (an incomplete or failed assessment is never published as
     * a successful snapshot); startup recovery must have completed; the
     * candidate snapshot must carry the caller's period and sources. The
     * coordinator allocates {@code F3_ASSESSMENT} / {@code F3_SNAPSHOT}
     * identities via the shared {@code IdCounterManager} — the C-4 shared
     * ID counter contract. Until C-4 is formally resolved and an
     * {@code IdCounterManager} is wired into this service's coordinator,
     * this method <strong>fails closed</strong> with the coordinator's
     * {@code IllegalStateException}; no partial state is written (the
     * failure fires before the WAL PREPARED record).</p>
     *
     * @param result the completed scoring result; required with a produced FHS
     * @param candidateSnapshot the caller-built candidate snapshot whose
     *        {@code assessmentId} placeholder is replaced by the allocated
     *        identity inside the coordinator
     * @param snapshotPurpose the publication purpose; {@code null} selects the
     *        candidate snapshot's own existing purpose, otherwise the supplied
     *        value must be non-blank (empty/whitespace-only is rejected before
     *        any ID allocation or write)
     * @return the persisted assessment record with allocated IDs
     * @throws IllegalArgumentException on a null/incomplete result, null
     *         candidate snapshot, or a blank effective snapshot purpose (the
     *         purpose check runs after the C-4 gate but before any ID counter
     *         increment, WAL, history or snapshot write)
     * @throws IllegalStateException when publication is blocked (C-4 gate)
     *         or a persistence/verification failure occurs after COMMITTED
     * @throws StateIntegrityException when the journal is degraded
     */
    public PersistedAssessmentRecord publishAssessment(
            com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                    .FinancialAssessmentResult result,
            AssessmentSnapshot candidateSnapshot, String snapshotPurpose) {
        if (result == null || candidateSnapshot == null) {
            throw new IllegalArgumentException(
                    "result and candidateSnapshot are required.");
        }
        if (result.getFhsStatus() == null
                || result.getFhsStatus() == com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus.NOT_PRODUCED) {
            throw new IllegalArgumentException(
                    "Only a completed assessment with a produced overall FHS may be"
                            + " published (failed/incomplete assessments are never"
                            + " published as successful snapshots).");
        }
        synchronized (persistenceLock) {
            requireRecovered();
            return coordinator.createAssessment(result, candidateSnapshot,
                    snapshotPurpose);
        }
    }

    /**
     * Finds one published assessment record by its AssessmentID.
     *
     * @param assessmentId required non-blank assessment identifier
     * @return the matching record, or {@code null} when absent
     * @throws IllegalArgumentException if {@code assessmentId} is null or blank
     * @throws StateIntegrityException if startup recovery has not completed
     */
    public PersistedAssessmentRecord findPublishedAssessmentById(String assessmentId) {
        if (assessmentId == null || assessmentId.isBlank()) {
            throw new IllegalArgumentException("assessmentId must not be null or blank.");
        }
        synchronized (persistenceLock) {
            requireRecovered();
            return historyRepository.findByAssessmentId(assessmentId);
        }
    }

    /**
     * @return count of published assessment records
     * @throws StateIntegrityException if startup recovery has not completed
     */
    public int getPublishedAssessmentCount() {
        synchronized (persistenceLock) {
            requireRecovered();
            return historyRepository.getRecordCount();
        }
    }

    /**
     * @return the last completed {@link RecoveryOutcome}, or {@code null} before
     *         recovery completes or after a failed recovery
     */
    public RecoveryOutcome getLastRecoveryOutcome() {
        synchronized (persistenceLock) {
            return lastRecoveryOutcome;
        }
    }

    /** @return {@code true} after startup recovery and publication completed successfully */
    /**
     * G-19(b): exposes the wired coordinator for the production publication
     * boundary. The coordinator's creation path remains C-4-gated (fails
     * closed without an IdCounterManager); only recovery and read-only
     * retrieval are usable until C-4 is resolved.
     *
     * @return the wired coordinator
     */
    AssessmentTransactionCoordinator getCoordinator() {
        return coordinator;
    }

    public boolean isRecovered() {
        synchronized (persistenceLock) {
            return recovered;
        }
    }

    /** @return {@code true} when startup recovery completed in read-only degraded mode */
    public boolean isDegradedReadOnly() {
        synchronized (persistenceLock) {
            return recovered && lastRecoveryOutcome != null && lastRecoveryOutcome.degraded();
        }
    }

    public Path getHistoryFile() {
        return historyFile;
    }

    public Path getSnapshotFile() {
        return snapshotFile;
    }

    public Path getJournalFile() {
        return journalFile;
    }

    public Path getJournalLockFile() {
        return journalLockFile;
    }

    /** Package-private inspection seam for verification tests confirming paired snapshot publication. */
    int getPublishedSnapshotCount() {
        synchronized (persistenceLock) {
            requireRecovered();
            return snapshotRepository.getSnapshotCount();
        }
    }

    private void requireRecovered() {
        if (!recovered) {
            throw new StateIntegrityException(
                    "Assessment persistence has not completed startup recovery.");
        }
    }

    private static Path requireDirectory(Path dataDirectory) {
        if (dataDirectory == null) {
            throw new IllegalArgumentException("dataDirectory must not be null.");
        }
        return dataDirectory;
    }
}
