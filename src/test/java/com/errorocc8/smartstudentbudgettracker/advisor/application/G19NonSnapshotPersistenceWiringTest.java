package com.errorocc8.smartstudentbudgettracker.advisor.application;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import org.junit.jupiter.api.extension.ExtendWith;
import com.errorocc8.smartstudentbudgettracker.bootstrap.TestAppRootExtension;
import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.ai.ConversationHistoryStore;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.RejectedRequestLogger;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.RetentionPurgeService;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AssessmentPersistenceStartupService.RecoveryOutcome;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AssessmentPersistenceStartupService.RecoveryStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.application.Feature3ApplicationLifecycle.LifecycleState;
import com.errorocc8.smartstudentbudgettracker.advisor.application.Feature3ApplicationLifecycle.StartupResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference;
import com.errorocc8.smartstudentbudgettracker.advisor.exception.StateIntegrityException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.array.AssessmentSnapshotStore;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.IdCounterManager;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.AssessmentSnapshot;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.PersistedAssessmentRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.Wp04Fixtures;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.repository.AssessmentHistoryRepository;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.repository.AssessmentSnapshotRepository;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.repository.AssessmentTransactionCoordinator;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.wal.WriteAheadJournal;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
import com.errorocc8.smartstudentbudgettracker.service.AccountBookService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialAdjustmentService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialSummaryService;
import com.errorocc8.smartstudentbudgettracker.service.SavingsService;
import com.errorocc8.smartstudentbudgettracker.service.TransactionService;
import com.errorocc8.smartstudentbudgettracker.store.CategoryStore;
import com.errorocc8.smartstudentbudgettracker.store.FinancialAdjustmentFileStore;
import com.errorocc8.smartstudentbudgettracker.store.FinancialAdjustmentStore;
import com.errorocc8.smartstudentbudgettracker.store.SavingsFileStore;
import com.errorocc8.smartstudentbudgettracker.store.SavingsStore;
import com.errorocc8.smartstudentbudgettracker.store.TransactionStore;

/**
 * Focused verification suite for G-19 (Non-Snapshot Persistence Wiring) and its
 * bundled persistence-wiring companion items G-20 ({@link WriteAheadJournal}
 * exclusive locking) and G-21 ({@link AssessmentSnapshotRepository} delegation
 * to {@link AssessmentSnapshotStore}).
 */
@ExtendWith(TestAppRootExtension.class)
class G19NonSnapshotPersistenceWiringTest {

    private static final Instant NOW = Instant.parse("2026-12-08T06:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @TempDir
    Path tempDir;

    // ==================== 1. Clean First-Time Startup ====================

    @Test
    void cleanFirstTimeStartupPublishesEmptyHistoryWithoutCreatingFilesOrTouchingCounters()
            throws IOException {
        Path dataDir = Files.createDirectories(tempDir.resolve("clean_data"));
        AssessmentPersistenceStartupService persistence =
                new AssessmentPersistenceStartupService(dataDir);
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                isolatedPurgeService("clean"),
                summary -> { },
                persistence);

        assertEquals(LifecycleState.NOT_STARTED, lifecycle.getState());
        assertNull(lifecycle.getLastPersistenceRecoveryOutcome());
        assertThrows(IllegalStateException.class, lifecycle::getPublishedAssessments);
        assertThrows(IllegalStateException.class,
                () -> lifecycle.findPublishedAssessmentById("F3ASM-000001"));

        StartupResult result = lifecycle.start(validF1Bundle(), emptyF2Stub());
        assertEquals(LifecycleState.RUNNING, result.state());

        RecoveryOutcome outcome = lifecycle.getLastPersistenceRecoveryOutcome();
        assertNotNull(outcome);
        assertEquals(RecoveryStatus.EMPTY_INITIAL_STATE, outcome.status());
        assertEquals(0, outcome.recoveredAssessmentCount());
        assertFalse(outcome.degraded());
        assertNull(outcome.degradedReason());

        assertTrue(persistence.isRecovered());
        assertFalse(persistence.isDegradedReadOnly());
        assertEquals(0, persistence.getPublishedAssessmentCount());
        assertEquals(0, persistence.getPublishedSnapshotCount());
        assertEquals(0, lifecycle.getPublishedAssessments().length);
        assertNull(lifecycle.findPublishedAssessmentById("F3ASM-000001"));
        assertNotNull(lifecycle.getAdvisoryFacade());

        // Zero persistence files, lock files, or id_counters.txt created on clean empty startup.
        try (var stream = Files.list(dataDir)) {
            assertEquals(0L, stream.count(),
                    "Clean first-time startup must not create stray persistence or lock files");
        }
        assertFalse(Files.exists(dataDir.resolve("id_counters.txt")));
    }

    // ==================== 2. Reload, Data Reconstruction & Defensive Copy ====================

    @Test
    void startupRecoversPersistedAssessmentsAndReconstructsExactDataWithoutIdCounterAccess()
            throws IOException {
        Path seedDir = Files.createDirectories(tempDir.resolve("seed_data"));
        PersistedAssessmentRecord[] seeded = seedCompletedAssessments(seedDir, 2);

        // Copy only the three F3 persistence files into a clean runtime directory (NO id_counters.txt).
        Path runtimeDir = Files.createDirectories(tempDir.resolve("runtime_data"));
        copyAssessmentFilesWithoutCounters(seedDir, runtimeDir);
        assertFalse(Files.exists(runtimeDir.resolve("id_counters.txt")));

        AssessmentPersistenceStartupService persistence =
                new AssessmentPersistenceStartupService(runtimeDir);
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                isolatedPurgeService("reload"),
                summary -> { },
                persistence);

        StartupResult startup = lifecycle.start(validF1Bundle(), emptyF2Stub());
        assertEquals(LifecycleState.RUNNING, startup.state());

        RecoveryOutcome outcome = lifecycle.getLastPersistenceRecoveryOutcome();
        assertNotNull(outcome);
        assertEquals(RecoveryStatus.RECOVERED, outcome.status());
        assertEquals(2, outcome.recoveredAssessmentCount());
        assertFalse(outcome.degraded());
        assertNull(outcome.degradedReason());
        assertEquals(2, persistence.getPublishedSnapshotCount());

        PersistedAssessmentRecord[] loaded = lifecycle.getPublishedAssessments();
        assertEquals(2, loaded.length);
        for (int i = 0; i < seeded.length; i++) {
            assertEquals(seeded[i].getAssessmentId(), loaded[i].getAssessmentId());
            assertEquals(seeded[i].getSnapshotId(), loaded[i].getSnapshotId());
            assertEquals(seeded[i].getResult().getGeneratedAt(),
                    loaded[i].getResult().getGeneratedAt());
            assertEquals(seeded[i].getResult().getFhsValue(),
                    loaded[i].getResult().getFhsValue());
            assertEquals(seeded[i].getResult().getFhsValue().scale(),
                    loaded[i].getResult().getFhsValue().scale());
            assertEquals(seeded[i].getResult().getFhsStatus(),
                    loaded[i].getResult().getFhsStatus());
            assertEquals(seeded[i].getResult().getMetricRuleVersion(),
                    loaded[i].getResult().getMetricRuleVersion());
            assertEquals(seeded[i].getResult().getScoringRuleVersion(),
                    loaded[i].getResult().getScoringRuleVersion());
            assertEquals(4, loaded[i].getResult().getDomains().length);
        }

        // Exact lookup + defensive-copy isolation + fail-fast blank-ID validation.
        PersistedAssessmentRecord second =
                lifecycle.findPublishedAssessmentById(seeded[1].getAssessmentId());
        assertNotNull(second);
        assertEquals(seeded[1].getSnapshotId(), second.getSnapshotId());
        assertNull(lifecycle.findPublishedAssessmentById("F3ASM-999999"));
        assertThrows(IllegalArgumentException.class,
                () -> lifecycle.findPublishedAssessmentById(null));
        assertThrows(IllegalArgumentException.class,
                () -> lifecycle.findPublishedAssessmentById("   "));

        loaded[0] = null;
        assertNotNull(lifecycle.getPublishedAssessments()[0]);

        // C-4 hard boundary: id_counters.txt was never created or touched during startup recovery.
        assertFalse(Files.exists(runtimeDir.resolve("id_counters.txt")));
    }

    // ==================== 3. Strict Startup Ordering & Lifecycle Guards ====================

    @Test
    void startupRunsPurgeThenPersistenceRecoveryThenCompositionAndGuardsAccessByState()
            throws IOException {
        Path dataDir = Files.createDirectories(tempDir.resolve("ordered_data"));
        List<String> events = Collections.synchronizedList(new ArrayList<>());
        AtomicReference<Feature3ApplicationLifecycle> lifecycleRef = new AtomicReference<>();

        RetentionPurgeService recordingPurge = new RetentionPurgeService(
                tempDir.resolve("ord_ai.txt"),
                new ConversationHistoryStore(tempDir.resolve("ord_hist.txt"), FIXED_CLOCK),
                new RejectedRequestLogger(tempDir.resolve("ord_rej.txt"), FIXED_CLOCK),
                FIXED_CLOCK) {
            @Override
            public PurgeSummary runStartupPurge() {
                events.add("PURGE");
                return super.runStartupPurge();
            }
        };

        AssessmentPersistenceStartupService recordingPersistence =
                new AssessmentPersistenceStartupService(dataDir) {
                    @Override
                    public RecoveryOutcome recoverAndPublishOnStartup() {
                        events.add("RECOVERY");
                        assertEquals(LifecycleState.INITIALIZING, lifecycleRef.get().getState());
                        assertThrows(IllegalStateException.class,
                                () -> lifecycleRef.get().getAdvisoryFacade());
                        assertThrows(IllegalStateException.class,
                                () -> lifecycleRef.get().getPublishedAssessments());
                        return super.recoverAndPublishOnStartup();
                    }
                };

        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                recordingPurge,
                summary -> {
                    events.add("REPORT");
                    assertEquals(LifecycleState.INITIALIZING, lifecycleRef.get().getState());
                },
                recordingPersistence,
                (f1, f2) -> {
                    events.add("COMPOSE");
                    assertEquals(LifecycleState.INITIALIZING, lifecycleRef.get().getState());
                    assertTrue(recordingPersistence.isRecovered());
                    assertThrows(IllegalStateException.class,
                            () -> lifecycleRef.get().getPublishedAssessments());
                    return new Feature3CompositionRoot().createFacade(f1, f2);
                });
        lifecycleRef.set(lifecycle);

        lifecycle.start(validF1Bundle(), emptyF2Stub());
        assertEquals(List.of("PURGE", "REPORT", "RECOVERY", "COMPOSE"), events);
        assertEquals(LifecycleState.RUNNING, lifecycle.getState());
        assertEquals(0, lifecycle.getPublishedAssessments().length);

        lifecycle.shutdown();
        assertEquals(LifecycleState.SHUT_DOWN, lifecycle.getState());
        assertThrows(IllegalStateException.class, lifecycle::getAdvisoryFacade);
        assertThrows(IllegalStateException.class, lifecycle::getPublishedAssessments);
        assertThrows(IllegalStateException.class,
                () -> lifecycle.findPublishedAssessmentById("F3ASM-000001"));
    }

    // ==================== 4. WAL Crash-Recovery Replay Through Lifecycle ====================

    @Test
    void startupReplaysCommittedIncompleteCreationTransactionWithoutDestinationFiles()
            throws IOException {
        Path seedDir = Files.createDirectories(tempDir.resolve("replay_create_seed"));
        PersistedAssessmentRecord seeded = seedCompletedAssessments(seedDir, 1)[0];

        // Simulate crash immediately after COMMITTED (before destination writes & COMPLETED):
        // copy ONLY PREPARED + COMMITTED journal lines into a fresh runtime dir with no destinations.
        Path runtimeDir = Files.createDirectories(tempDir.resolve("replay_create_runtime"));
        List<String> journalLines =
                Files.readAllLines(seedDir.resolve("f3_assessment_journal.txt"));
        assertEquals(3, journalLines.size());
        Files.writeString(runtimeDir.resolve("f3_assessment_journal.txt"),
                journalLines.get(0) + "\n" + journalLines.get(1) + "\n",
                StandardCharsets.UTF_8);

        AssessmentPersistenceStartupService persistence =
                new AssessmentPersistenceStartupService(runtimeDir);
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                isolatedPurgeService("replay_create"),
                summary -> { },
                persistence);

        lifecycle.start(validF1Bundle(), emptyF2Stub());

        RecoveryOutcome outcome = lifecycle.getLastPersistenceRecoveryOutcome();
        assertNotNull(outcome);
        assertEquals(RecoveryStatus.RECOVERED, outcome.status());
        assertEquals(1, outcome.recoveredAssessmentCount());
        assertFalse(outcome.degraded());

        // Destination files recreated with approved headers and records, COMPLETED appended to WAL.
        List<String> historyLines = Files.readAllLines(runtimeDir.resolve("f3_assessments.txt"));
        List<String> snapshotLines =
                Files.readAllLines(runtimeDir.resolve("f3_assessment_snapshots.txt"));
        List<String> recoveredJournal =
                Files.readAllLines(runtimeDir.resolve("f3_assessment_journal.txt"));
        assertEquals("#F3_ASSESSMENTS|schemaVersion=1", historyLines.get(0));
        assertEquals(2, historyLines.size());
        assertEquals("#F3_ASSESSMENT_SNAPSHOTS|schemaVersion=1", snapshotLines.get(0));
        assertEquals(2, snapshotLines.size());
        assertEquals(3, recoveredJournal.size());
        assertTrue(recoveredJournal.get(2).contains("|COMPLETED|"));

        // Published into in-memory repositories without touching id_counters.txt.
        PersistedAssessmentRecord recovered =
                lifecycle.findPublishedAssessmentById(seeded.getAssessmentId());
        assertNotNull(recovered);
        assertEquals(seeded.getSnapshotId(), recovered.getSnapshotId());
        assertEquals(1, persistence.getPublishedSnapshotCount());
        assertFalse(Files.exists(runtimeDir.resolve("id_counters.txt")));
    }

    @Test
    void startupReplaysCommittedIncompleteStatusUpdateTransactionAndPublishesUpdatedState()
            throws IOException, PersistenceFormatException {
        Path seedDir = Files.createDirectories(tempDir.resolve("replay_status_seed"));
        AssessmentHistoryRepository history = new AssessmentHistoryRepository(
                seedDir.resolve("f3_assessments.txt"), 4);
        AssessmentSnapshotRepository snapshots = new AssessmentSnapshotRepository(
                seedDir.resolve("f3_assessment_snapshots.txt"), 4);
        WriteAheadJournal journal = new WriteAheadJournal(
                seedDir.resolve("f3_assessment_journal.txt"),
                seedDir.resolve("f3_assessment_journal.txt.lock"));
        IdCounterManager ids = new IdCounterManager(
                seedDir.resolve("id_counters.txt"),
                seedDir.resolve("id_counters.txt.lock"));
        ids.register("F3_ASSESSMENT", "F3ASM", 6);
        ids.register("F3_SNAPSHOT", "F3SNP", 6);
        try {
            InstallationState.write(seedDir.resolve("id_counters.txt"),
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        AssessmentTransactionCoordinator coordinator =
                new AssessmentTransactionCoordinator(history, snapshots, journal, ids);

        PersistedAssessmentRecord created = coordinator.createAssessment(
                Wp04Fixtures.makeResult(),
                Wp04Fixtures.makeSnapshot("PENDING", "PENDING"),
                "Initial snapshot");
        coordinator.updateSnapshotSourceStatus(
                created.getSnapshotId(), "SUM-001", "SOURCE_MODIFIED", "CURRENT");

        // Roll back snapshot file to CURRENT and drop the final COMPLETED line to simulate crash.
        Path runtimeDir = Files.createDirectories(tempDir.resolve("replay_status_runtime"));
        Files.copy(seedDir.resolve("f3_assessments.txt"),
                runtimeDir.resolve("f3_assessments.txt"));
        AssessmentSnapshotRepository revertedSnapshots = new AssessmentSnapshotRepository(
                runtimeDir.resolve("f3_assessment_snapshots.txt"), 2);
        revertedSnapshots.append(Wp04Fixtures.makeSnapshot(
                created.getSnapshotId(), created.getAssessmentId()));
        revertedSnapshots.persistAll();

        List<String> seedJournal = Files.readAllLines(seedDir.resolve("f3_assessment_journal.txt"));
        assertEquals(6, seedJournal.size());
        StringBuilder withoutLastCompleted = new StringBuilder();
        for (int i = 0; i < 5; i++) {
            withoutLastCompleted.append(seedJournal.get(i)).append('\n');
        }
        Files.writeString(runtimeDir.resolve("f3_assessment_journal.txt"),
                withoutLastCompleted.toString(), StandardCharsets.UTF_8);

        AssessmentPersistenceStartupService persistence =
                new AssessmentPersistenceStartupService(runtimeDir);
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                isolatedPurgeService("replay_status"),
                summary -> { },
                persistence);

        lifecycle.start(validF1Bundle(), emptyF2Stub());

        assertEquals(RecoveryStatus.RECOVERED,
                lifecycle.getLastPersistenceRecoveryOutcome().status());
        assertEquals(1, lifecycle.getPublishedAssessments().length);
        List<String> journalAfter =
                Files.readAllLines(runtimeDir.resolve("f3_assessment_journal.txt"));
        assertEquals(6, journalAfter.size());
        assertTrue(journalAfter.get(5).contains("|COMPLETED|"));

        // Verify the snapshot destination file was updated in place to SOURCE_MODIFIED.
        AssessmentSnapshotRepository verifier = new AssessmentSnapshotRepository(
                runtimeDir.resolve("f3_assessment_snapshots.txt"), 2);
        AssessmentSnapshot[] verified = verifier.loadCandidates();
        assertEquals(1, verified.length);
        assertEquals("SOURCE_MODIFIED", verified[0].getAggregateSourceStatus());
        assertFalse(Files.exists(runtimeDir.resolve("id_counters.txt")));
    }

    // ==================== 5. Degraded Torn-Tail WAL Disclosure ====================

    @Test
    void startupPreservesTornTailVerbatimAndDisclosesDegradedReadOnlyMode() throws IOException {
        Path seedDir = Files.createDirectories(tempDir.resolve("degraded_seed"));
        PersistedAssessmentRecord seeded = seedCompletedAssessments(seedDir, 1)[0];

        Path runtimeDir = Files.createDirectories(tempDir.resolve("degraded_runtime"));
        copyAssessmentFilesWithoutCounters(seedDir, runtimeDir);

        Path runtimeJournal = runtimeDir.resolve("f3_assessment_journal.txt");
        String tornTail = "F3WAL|1|4|4|PREPARED|99|deadbeef|partial_unterminated";
        Files.writeString(runtimeJournal, tornTail, StandardCharsets.UTF_8,
                StandardOpenOption.APPEND);
        byte[] expectedBytes = Files.readAllBytes(runtimeJournal);

        AssessmentPersistenceStartupService persistence =
                new AssessmentPersistenceStartupService(runtimeDir);
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                isolatedPurgeService("degraded"),
                summary -> { },
                persistence);

        lifecycle.start(validF1Bundle(), emptyF2Stub());

        RecoveryOutcome outcome = lifecycle.getLastPersistenceRecoveryOutcome();
        assertNotNull(outcome);
        assertEquals(RecoveryStatus.DEGRADED_READ_ONLY, outcome.status());
        assertTrue(outcome.degraded());
        assertNotNull(outcome.degradedReason());
        assertFalse(outcome.degradedReason().isBlank());
        assertEquals(1, outcome.recoveredAssessmentCount());
        assertTrue(persistence.isDegradedReadOnly());

        // Valid prefix record is published read-only; torn tail is preserved verbatim on disk.
        assertNotNull(lifecycle.findPublishedAssessmentById(seeded.getAssessmentId()));
        assertArrayEquals(expectedBytes, Files.readAllBytes(runtimeJournal));
    }

    // ==================== 6. Fail-Closed Integrity & Preservation ====================

    @Test
    void partialMissingPairedFilesFailClosedAndPreserveOriginalFiles() throws IOException {
        Path seedDir = Files.createDirectories(tempDir.resolve("partial_seed"));
        seedCompletedAssessments(seedDir, 1);

        // Case A: f3_assessments.txt exists without f3_assessment_snapshots.txt.
        Path missingSnapshotDir = Files.createDirectories(tempDir.resolve("missing_snapshot"));
        Path histOnly = missingSnapshotDir.resolve("f3_assessments.txt");
        Files.copy(seedDir.resolve("f3_assessments.txt"), histOnly);
        byte[] originalHistoryBytes = Files.readAllBytes(histOnly);

        Feature3ApplicationLifecycle lifecycleA = new Feature3ApplicationLifecycle(
                isolatedPurgeService("partial_a"),
                summary -> { },
                new AssessmentPersistenceStartupService(missingSnapshotDir));

        StateIntegrityException exA = assertThrows(StateIntegrityException.class,
                () -> lifecycleA.start(validF1Bundle(), emptyF2Stub()));
        assertTrue(exA.getCause() instanceof PersistenceFormatException);
        assertEquals(LifecycleState.FAILED, lifecycleA.getState());
        assertThrows(IllegalStateException.class, lifecycleA::getAdvisoryFacade);
        assertThrows(IllegalStateException.class, lifecycleA::getPublishedAssessments);
        assertArrayEquals(originalHistoryBytes, Files.readAllBytes(histOnly));

        // Case B: f3_assessment_snapshots.txt exists without f3_assessments.txt.
        Path missingHistoryDir = Files.createDirectories(tempDir.resolve("missing_history"));
        Path snapOnly = missingHistoryDir.resolve("f3_assessment_snapshots.txt");
        Files.copy(seedDir.resolve("f3_assessment_snapshots.txt"), snapOnly);
        byte[] originalSnapBytes = Files.readAllBytes(snapOnly);

        Feature3ApplicationLifecycle lifecycleB = new Feature3ApplicationLifecycle(
                isolatedPurgeService("partial_b"),
                summary -> { },
                new AssessmentPersistenceStartupService(missingHistoryDir));

        StateIntegrityException exB = assertThrows(StateIntegrityException.class,
                () -> lifecycleB.start(validF1Bundle(), emptyF2Stub()));
        assertTrue(exB.getCause() instanceof PersistenceFormatException);
        assertEquals(LifecycleState.FAILED, lifecycleB.getState());
        assertArrayEquals(originalSnapBytes, Files.readAllBytes(snapOnly));
    }

    @Test
    void invalidHeaderUnsupportedSchemaAndMalformedRecordsFailClosedPreservingOriginalFiles()
            throws IOException {
        // Case A: Unsupported schema version 2.
        Path badSchemaDir = Files.createDirectories(tempDir.resolve("bad_schema"));
        Path badSchemaHistory = badSchemaDir.resolve("f3_assessments.txt");
        String unsupportedContent = "#F3_ASSESSMENTS|schemaVersion=2\nASM-1|SNAP-1|x\n";
        Files.writeString(badSchemaHistory, unsupportedContent, StandardCharsets.UTF_8);
        Files.writeString(badSchemaDir.resolve("f3_assessment_snapshots.txt"),
                "#F3_ASSESSMENT_SNAPSHOTS|schemaVersion=1\n", StandardCharsets.UTF_8);

        Feature3ApplicationLifecycle lifecycleA = new Feature3ApplicationLifecycle(
                isolatedPurgeService("bad_schema"),
                summary -> { },
                new AssessmentPersistenceStartupService(badSchemaDir));
        StateIntegrityException exA = assertThrows(StateIntegrityException.class,
                () -> lifecycleA.start(validF1Bundle(), emptyF2Stub()));
        assertTrue(exA.getCause() instanceof PersistenceFormatException);
        assertEquals(LifecycleState.FAILED, lifecycleA.getState());
        assertEquals(unsupportedContent,
                Files.readString(badSchemaHistory, StandardCharsets.UTF_8));

        // Case B: Malformed record line.
        Path malformedDir = Files.createDirectories(tempDir.resolve("malformed_rec"));
        Path malformedHistory = malformedDir.resolve("f3_assessments.txt");
        String malformedContent = "#F3_ASSESSMENTS|schemaVersion=1\nbroken|record|fields\n";
        Files.writeString(malformedHistory, malformedContent, StandardCharsets.UTF_8);
        Files.writeString(malformedDir.resolve("f3_assessment_snapshots.txt"),
                "#F3_ASSESSMENT_SNAPSHOTS|schemaVersion=1\n", StandardCharsets.UTF_8);

        Feature3ApplicationLifecycle lifecycleB = new Feature3ApplicationLifecycle(
                isolatedPurgeService("malformed"),
                summary -> { },
                new AssessmentPersistenceStartupService(malformedDir));
        assertThrows(StateIntegrityException.class,
                () -> lifecycleB.start(validF1Bundle(), emptyF2Stub()));
        assertEquals(LifecycleState.FAILED, lifecycleB.getState());
        assertEquals(malformedContent, Files.readString(malformedHistory, StandardCharsets.UTF_8));
    }

    @Test
    void crossFileConsistencyMismatchAndDirectoryIoCollisionFailClosedIntoFailedState()
            throws IOException {
        Path seedDir = Files.createDirectories(tempDir.resolve("mismatch_seed"));
        seedCompletedAssessments(seedDir, 1);

        // Case A: 1 assessment record vs 0 snapshot records (cross-file count mismatch).
        Path mismatchDir = Files.createDirectories(tempDir.resolve("mismatch_runtime"));
        Files.copy(seedDir.resolve("f3_assessments.txt"),
                mismatchDir.resolve("f3_assessments.txt"));
        Files.writeString(mismatchDir.resolve("f3_assessment_snapshots.txt"),
                "#F3_ASSESSMENT_SNAPSHOTS|schemaVersion=1\n", StandardCharsets.UTF_8);

        AtomicInteger composeCalls = new AtomicInteger(0);
        Feature3ApplicationLifecycle lifecycleA = new Feature3ApplicationLifecycle(
                isolatedPurgeService("mismatch"),
                summary -> { },
                new AssessmentPersistenceStartupService(mismatchDir),
                (f1, f2) -> {
                    composeCalls.incrementAndGet();
                    return new Feature3CompositionRoot().createFacade(f1, f2);
                });
        assertThrows(StateIntegrityException.class,
                () -> lifecycleA.start(validF1Bundle(), emptyF2Stub()));
        assertEquals(LifecycleState.FAILED, lifecycleA.getState());
        assertEquals(0, composeCalls.get());

        // Case B: History path is a directory (non-regular-file I/O collision).
        Path ioDir = Files.createDirectories(tempDir.resolve("io_collision"));
        Files.createDirectories(ioDir.resolve("f3_assessments.txt"));
        Feature3ApplicationLifecycle lifecycleB = new Feature3ApplicationLifecycle(
                isolatedPurgeService("io_collision"),
                summary -> { },
                new AssessmentPersistenceStartupService(ioDir));
        assertThrows(StateIntegrityException.class,
                () -> lifecycleB.start(validF1Bundle(), emptyF2Stub()));
        assertEquals(LifecycleState.FAILED, lifecycleB.getState());
    }

    @Test
    void recoveryFailureTakesFailedPrecedenceOverConcurrentShutdownAndSuccessAbortsCleanly()
            throws Exception {
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            // Case A: Recovery fails after concurrent shutdown() -> FAILED takes precedence.
            Path dirA = Files.createDirectories(tempDir.resolve("conc_fail"));
            CountDownLatch enteredA = new CountDownLatch(1);
            CountDownLatch releaseA = new CountDownLatch(1);
            StateIntegrityException recoveryBoom =
                    new StateIntegrityException("Simulated recovery failure during shutdown");
            AtomicInteger composeA = new AtomicInteger(0);

            AssessmentPersistenceStartupService failingService =
                    new AssessmentPersistenceStartupService(dirA) {
                        @Override
                        public RecoveryOutcome recoverAndPublishOnStartup() {
                            enteredA.countDown();
                            awaitLatch(releaseA);
                            throw recoveryBoom;
                        }
                    };
            Feature3ApplicationLifecycle lifecycleA = new Feature3ApplicationLifecycle(
                    isolatedPurgeService("conc_a"),
                    summary -> { },
                    failingService,
                    (f1, f2) -> {
                        composeA.incrementAndGet();
                        return new Feature3CompositionRoot().createFacade(f1, f2);
                    });

            Future<Throwable> futureA = pool.submit(() -> assertThrows(
                    StateIntegrityException.class,
                    () -> lifecycleA.start(validF1Bundle(), emptyF2Stub())));
            assertTrue(enteredA.await(5, TimeUnit.SECONDS));
            lifecycleA.shutdown();
            releaseA.countDown();

            assertSame(recoveryBoom, futureA.get(5, TimeUnit.SECONDS));
            assertEquals(LifecycleState.FAILED, lifecycleA.getState());
            assertEquals(0, composeA.get());

            // Case B: Recovery succeeds after concurrent shutdown() -> cooperative SHUT_DOWN abort.
            Path dirB = Files.createDirectories(tempDir.resolve("conc_abort"));
            CountDownLatch enteredB = new CountDownLatch(1);
            CountDownLatch releaseB = new CountDownLatch(1);
            AtomicInteger composeB = new AtomicInteger(0);

            AssessmentPersistenceStartupService pausingService =
                    new AssessmentPersistenceStartupService(dirB) {
                        @Override
                        public RecoveryOutcome recoverAndPublishOnStartup() {
                            enteredB.countDown();
                            awaitLatch(releaseB);
                            return super.recoverAndPublishOnStartup();
                        }
                    };
            Feature3ApplicationLifecycle lifecycleB = new Feature3ApplicationLifecycle(
                    isolatedPurgeService("conc_b"),
                    summary -> { },
                    pausingService,
                    (f1, f2) -> {
                        composeB.incrementAndGet();
                        return new Feature3CompositionRoot().createFacade(f1, f2);
                    });

            Future<Throwable> futureB = pool.submit(() -> assertThrows(
                    IllegalStateException.class,
                    () -> lifecycleB.start(validF1Bundle(), emptyF2Stub())));
            assertTrue(enteredB.await(5, TimeUnit.SECONDS));
            lifecycleB.shutdown();
            releaseB.countDown();

            assertNotNull(futureB.get(5, TimeUnit.SECONDS));
            assertEquals(LifecycleState.SHUT_DOWN, lifecycleB.getState());
            assertEquals(0, composeB.get());
            assertThrows(IllegalStateException.class, lifecycleB::getAdvisoryFacade);
        } finally {
            pool.shutdownNow();
        }
    }

    // ==================== 7. C-4 Boundary Enforcement ====================

    @Test
    void recoveryOnlyCoordinatorRefusesCreateAssessmentWithoutTouchingDiskOrCounters()
            throws IOException {
        Path c4Dir = Files.createDirectories(tempDir.resolve("c4_boundary"));
        AssessmentHistoryRepository history =
                new AssessmentHistoryRepository(c4Dir.resolve("f3_assessments.txt"), 4);
        AssessmentSnapshotRepository snapshots =
                new AssessmentSnapshotRepository(c4Dir.resolve("f3_assessment_snapshots.txt"), 4);
        WriteAheadJournal journal = new WriteAheadJournal(
                c4Dir.resolve("f3_assessment_journal.txt"),
                c4Dir.resolve("f3_assessment_journal.txt.lock"));

        assertThrows(IllegalArgumentException.class,
                () -> new AssessmentTransactionCoordinator(null, snapshots, journal));
        assertThrows(IllegalArgumentException.class,
                () -> new AssessmentTransactionCoordinator(history, null, journal));
        assertThrows(IllegalArgumentException.class,
                () -> new AssessmentTransactionCoordinator(history, snapshots, null));
        assertThrows(IllegalArgumentException.class,
                () -> new AssessmentPersistenceStartupService((Path) null));
        assertThrows(IllegalArgumentException.class,
                () -> new Feature3ApplicationLifecycle(isolatedPurgeService("null_ps"), s -> { },
                        (AssessmentPersistenceStartupService) null));

        AssessmentTransactionCoordinator recoveryOnly =
                new AssessmentTransactionCoordinator(history, snapshots, journal);
        IllegalStateException blocked = assertThrows(IllegalStateException.class,
                () -> recoveryOnly.createAssessment(
                        Wp04Fixtures.makeResult(),
                        Wp04Fixtures.makeSnapshot("PENDING", "PENDING"),
                        "Blocked snapshot"));
        assertTrue(blocked.getMessage().contains("C-4")
                || blocked.getMessage().contains("IdCounterManager"));

        try (var stream = Files.list(c4Dir)) {
            assertEquals(0L, stream.count(),
                    "Refused createAssessment must not create any journal, destination, or counter file");
        }
    }

    // ==================== 8. G-20 WriteAheadJournal Dual Exclusive Locking ====================

    @Test
    void writeAheadJournalEnforcesExclusiveLockFileAndSerializesConcurrentAccess()
            throws Exception {
        Path lockDir = Files.createDirectories(tempDir.resolve("wal_locking"));
        Path journalFile = lockDir.resolve("f3_assessment_journal.txt");
        Path lockFile = lockDir.resolve("f3_assessment_journal.txt.lock");

        // Same path for journalFile and lockFile must be rejected fail-fast.
        assertThrows(IllegalArgumentException.class,
                () -> new WriteAheadJournal(journalFile, journalFile));

        // Clean missing scan must not create stray journal or lock files.
        WriteAheadJournal emptyJournal = new WriteAheadJournal(journalFile, lockFile);
        // PKG-04.4: the journal canonicalizes paths (absolute + normalized),
        // so compare canonically — a @TempDir path may itself carry
        // platform-specific segments.
        assertEquals(lockFile.toAbsolutePath().normalize(),
                emptyJournal.getLockFile());
        assertEquals(0, emptyJournal.scan().getRecords().length);
        assertFalse(Files.exists(journalFile));
        assertFalse(Files.exists(lockFile));

        // Lock-file I/O collision (lockFile is a directory) fails closed with 0 bytes written.
        Path badLockDir = Files.createDirectories(lockDir.resolve("bad_lock_as_dir"));
        Path blockedJournalPath = lockDir.resolve("blocked_journal.txt");
        WriteAheadJournal blockedJournal = new WriteAheadJournal(blockedJournalPath, badLockDir);
        assertThrows(IllegalStateException.class,
                () -> blockedJournal.append(1, 1, WriteAheadJournal.TYPE_PREPARED, "payload"));
        assertFalse(Files.exists(blockedJournalPath));

        // Concurrent appends + scans across multiple threads sharing two WriteAheadJournal instances
        // pointing at the same journal & lock file must serialize without OverlappingFileLockException.
        WriteAheadJournal writerA = new WriteAheadJournal(journalFile, lockFile);
        WriteAheadJournal writerB = new WriteAheadJournal(journalFile, lockFile);
        AtomicLong nextSeq = new AtomicLong(1);
        int writers = 4;
        int appendsPerWriter = 10;

        ExecutorService pool = Executors.newFixedThreadPool(writers + 1);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Future<?>> futures = new ArrayList<>();
        try {
            for (int t = 0; t < writers; t++) {
                final WriteAheadJournal instance = (t % 2 == 0) ? writerA : writerB;
                futures.add(pool.submit(() -> {
                    awaitLatch(startGate);
                    for (int i = 0; i < appendsPerWriter; i++) {
                        long seq = nextSeq.getAndIncrement();
                        instance.append(seq, seq, WriteAheadJournal.TYPE_PREPARED,
                                "2|ASM-" + seq + "|SNAP-" + seq);
                    }
                }));
            }
            // Concurrent scanner verifying no OverlappingFileLockException during active appends.
            futures.add(pool.submit(() -> {
                awaitLatch(startGate);
                for (int i = 0; i < 10; i++) {
                    try {
                        writerB.scan();
                    } catch (IllegalStateException expectedOutOfOrderDuringConcurrentSeqAlloc) {
                        // Sequence numbers may be written out of order across racing threads;
                        // the invariant here is lock serialization with zero OverlappingFileLockException.
                    } catch (IOException ioEx) {
                        throw new AssertionError("Unexpected I/O failure under dual lock", ioEx);
                    }
                }
            }));

            startGate.countDown();
            for (Future<?> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertTrue(Files.exists(lockFile), "WAL lock file must be created and acquired on append");
        List<String> lines = Files.readAllLines(journalFile, StandardCharsets.UTF_8);
        assertEquals(writers * appendsPerWriter, lines.size());
        for (String line : lines) {
            assertTrue(line.startsWith("F3WAL|1|"), "Uninterleaved WAL framing required: " + line);
        }
    }

    // ==================== 9. G-21 AssessmentSnapshotRepository -> AssessmentSnapshotStore ====================

    @Test
    void assessmentSnapshotRepositoryDelegatesStorageToAssessmentSnapshotStore()
            throws IOException, PersistenceFormatException {
        boolean hasStoreField = false;
        boolean hasRawArrayField = false;
        for (Field field : AssessmentSnapshotRepository.class.getDeclaredFields()) {
            if (field.getType() == AssessmentSnapshotStore.class) {
                hasStoreField = true;
            }
            if (field.getType() == AssessmentSnapshot[].class) {
                hasRawArrayField = true;
            }
        }
        assertTrue(hasStoreField,
                "AssessmentSnapshotRepository must delegate to AssessmentSnapshotStore (G-21)");
        assertFalse(hasRawArrayField,
                "AssessmentSnapshotRepository must not maintain a duplicate AssessmentSnapshot[]");

        Path file = tempDir.resolve("g21_snapshots.txt");
        AssessmentSnapshotRepository repo = new AssessmentSnapshotRepository(file, 1);
        AssessmentSnapshot s1 = Wp04Fixtures.makeSnapshot("SNAP-000001", "ASM-000001");
        AssessmentSnapshot s2 = Wp04Fixtures.makeSnapshot("SNAP-000002", "ASM-000002");

        repo.append(s1);
        repo.append(s2); // exercises store growth
        assertEquals(2, repo.getSnapshotCount());
        assertEquals(0, repo.indexOfSnapshotId("SNAP-000001"));
        assertEquals(1, repo.indexOfSnapshotId("SNAP-000002"));
        assertSame(s2, repo.findBySnapshotId("SNAP-000002"));
        assertThrows(IllegalArgumentException.class, () -> repo.append(s1));

        // Approved replacement via delegated store.
        AssessmentSnapshot s1Modified = s1.withUpdatedSourceStatuses("SOURCE_MODIFIED",
                new SourceReference[] {Wp04Fixtures.source("SUM-001", "SOURCE_MODIFIED")});
        repo.replace(0, s1Modified);
        assertEquals("SOURCE_MODIFIED",
                repo.findBySnapshotId("SNAP-000001").getAggregateSourceStatus());
        assertThrows(IllegalArgumentException.class, () -> repo.replace(0, s2));

        // Atomic publish validation: rejecting null or duplicate entries leaves prior state intact.
        assertThrows(IllegalArgumentException.class,
                () -> repo.publish(new AssessmentSnapshot[] {s1Modified, null}));
        assertThrows(IllegalArgumentException.class,
                () -> repo.publish(new AssessmentSnapshot[] {s1Modified, s1}));
        assertEquals(2, repo.getSnapshotCount());
        assertEquals("SOURCE_MODIFIED",
                repo.findBySnapshotId("SNAP-000001").getAggregateSourceStatus());

        // Persist and reload round-trip.
        repo.persistAll();
        AssessmentSnapshotRepository reloaded = new AssessmentSnapshotRepository(file, 1);
        AssessmentSnapshot[] candidates = reloaded.loadCandidates();
        reloaded.publish(candidates);
        assertEquals(2, reloaded.getSnapshotCount());
        assertEquals("SOURCE_MODIFIED",
                reloaded.findBySnapshotId("SNAP-000001").getAggregateSourceStatus());
    }

    // ==================== 10. Structural Compliance ====================

    @Test
    void g19ProductionSourcesComplyWithZeroJcfZeroGenericsAndNoBackgroundThreads()
            throws IOException {
        Path base = Path.of("src", "main", "java", "com", "errorocc8",
                "smartstudentbudgettracker", "advisor");
        Path[] modifiedAndNewSources = {
                base.resolve(Path.of("application", "AssessmentPersistenceStartupService.java")),
                base.resolve(Path.of("application", "Feature3ApplicationLifecycle.java")),
                base.resolve(Path.of("storage", "wal", "WriteAheadJournal.java")),
                base.resolve(Path.of("storage", "repository", "AssessmentSnapshotRepository.java")),
                base.resolve(Path.of("storage", "repository",
                        "AssessmentTransactionCoordinator.java"))
        };

        for (Path sourcePath : modifiedAndNewSources) {
            String src = Files.readString(sourcePath, StandardCharsets.UTF_8);
            assertFalse(src.contains("java.util.List"), sourcePath + " must not use List");
            assertFalse(src.contains("java.util.ArrayList"), sourcePath + " must not use ArrayList");
            assertFalse(src.contains("java.util.Map"), sourcePath + " must not use Map");
            assertFalse(src.contains("java.util.HashMap"), sourcePath + " must not use HashMap");
            assertFalse(src.contains("java.util.Set"), sourcePath + " must not use Set");
            assertFalse(src.contains("java.util.Collections"),
                    sourcePath + " must not use Collections");
            assertFalse(src.contains("addShutdownHook"),
                    sourcePath + " must not register shutdown hooks");
            assertFalse(src.contains("ScheduledExecutorService"),
                    sourcePath + " must not use ScheduledExecutorService");
            assertFalse(src.contains("java.util.Timer"), sourcePath + " must not use Timer");
            assertFalse(src.contains("new Thread"), sourcePath + " must not spawn threads");
        }

        // Preserve WP09-04-B strict zero-generics invariant on Feature3ApplicationLifecycle.java.
        String lifecycleSrc = Files.readString(
                base.resolve(Path.of("application", "Feature3ApplicationLifecycle.java")),
                StandardCharsets.UTF_8);
        String stripped = lifecycleSrc
                .replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("//.*", "");
        assertFalse(stripped.contains("<"),
                "Feature3ApplicationLifecycle.java must remain strictly free of generics");
    }

    // ==================== Helpers ====================

    private PersistedAssessmentRecord[] seedCompletedAssessments(Path dir, int count) {
        AssessmentHistoryRepository history =
                new AssessmentHistoryRepository(dir.resolve("f3_assessments.txt"), 4);
        AssessmentSnapshotRepository snapshots =
                new AssessmentSnapshotRepository(dir.resolve("f3_assessment_snapshots.txt"), 4);
        WriteAheadJournal journal = new WriteAheadJournal(
                dir.resolve("f3_assessment_journal.txt"),
                dir.resolve("f3_assessment_journal.txt.lock"));
        IdCounterManager ids = new IdCounterManager(
                dir.resolve("id_counters.txt"),
                dir.resolve("id_counters.txt.lock"));
        ids.register("F3_ASSESSMENT", "F3ASM", 6);
        ids.register("F3_SNAPSHOT", "F3SNP", 6);
        try {
            InstallationState.write(dir.resolve("id_counters.txt"),
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        AssessmentTransactionCoordinator coordinator =
                new AssessmentTransactionCoordinator(history, snapshots, journal, ids);

        PersistedAssessmentRecord[] created = new PersistedAssessmentRecord[count];
        for (int i = 0; i < count; i++) {
            created[i] = coordinator.createAssessment(
                    Wp04Fixtures.makeResult(),
                    Wp04Fixtures.makeSnapshot("PENDING", "PENDING"),
                    "Seeded assessment " + (i + 1));
        }
        return created;
    }

    private static void copyAssessmentFilesWithoutCounters(Path fromDir, Path toDir)
            throws IOException {
        Files.copy(fromDir.resolve("f3_assessments.txt"),
                toDir.resolve("f3_assessments.txt"));
        Files.copy(fromDir.resolve("f3_assessment_snapshots.txt"),
                toDir.resolve("f3_assessment_snapshots.txt"));
        Files.copy(fromDir.resolve("f3_assessment_journal.txt"),
                toDir.resolve("f3_assessment_journal.txt"));
    }

    private RetentionPurgeService isolatedPurgeService(String prefix) {
        return new RetentionPurgeService(
                tempDir.resolve(prefix + "_ai_log.txt"),
                new ConversationHistoryStore(
                        tempDir.resolve(prefix + "_conv_hist.txt"), FIXED_CLOCK),
                new RejectedRequestLogger(
                        tempDir.resolve(prefix + "_rej_req.txt"), FIXED_CLOCK),
                FIXED_CLOCK);
    }

    private Feature3CompositionRoot.F1AdapterServices validF1Bundle() {
        OpeningBalance opening = new OpeningBalance(LocalDate.of(2026, 1, 1),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO,
                new com.errorocc8.smartstudentbudgettracker
                        .model.SavingsTargetOpeningAllocation[0]);
        AccountBookService accountBook = new AccountBookService(opening);
        SavingsService savings = new SavingsService(new SavingsStore(),
                new SavingsFileStore(tempDir.resolve("savings_" + System.nanoTime() + ".txt")),
                () -> "TEST-000001");
        FinancialAdjustmentService adjustments = new FinancialAdjustmentService(
                new FinancialAdjustmentStore(),
                new FinancialAdjustmentFileStore(
                        tempDir.resolve("adjustments_" + System.nanoTime() + ".txt")),
                () -> "TEST-000001", accountBook, savings);
        FinancialSummaryService summary = new FinancialSummaryService(accountBook, savings,
                () -> new com.errorocc8.smartstudentbudgettracker
                        .model.FinancialAdjustment[0]);
        TransactionService transactions = new TransactionService(new TransactionStore(),
                new CategoryStore(), () -> "TEST-000001",
                new com.errorocc8.smartstudentbudgettracker.store.TransactionFileStore(
                        tempDir.resolve("transactions_" + System.nanoTime() + ".txt")),
                accountBook,
                () -> new com.errorocc8.smartstudentbudgettracker
                        .model.FinancialAdjustment[0],
                () -> new com.errorocc8.smartstudentbudgettracker
                        .model.DebtPaymentAllocation[0]);
        return new Feature3CompositionRoot.F1AdapterServices(
                transactions, summary, accountBook, adjustments,
                null, null, null, null, null, null);
    }

    private static F2ReadAdapter emptyF2Stub() {
        return new F2ReadAdapter() {
            @Override
            public MonthlyBudgetInfo[] getMonthlyBudgets(String budgetPeriodId) {
                return new MonthlyBudgetInfo[0];
            }

            @Override
            public MonthlyBudgetInfo getMonthlyBudget(String budgetPeriodId, String categoryId) {
                return new MonthlyBudgetInfo(null, budgetPeriodId, categoryId, null, false,
                        SourceStatus.UNAVAILABLE);
            }

            @Override
            public IncomeAllocationInfo[] getIncomeAllocations(String budgetPeriodId) {
                return new IncomeAllocationInfo[0];
            }

            @Override
            public IncomeAllocationInfo getIncomeAllocation(String budgetPeriodId,
                    String categoryId) {
                return new IncomeAllocationInfo(null, budgetPeriodId, categoryId, null, null, null,
                        SourceStatus.MISSING);
            }

            @Override
            public UtilisationInfo getUtilisation(String budgetPeriodId, String categoryId) {
                return new UtilisationInfo(budgetPeriodId, categoryId, null, null, null, null, null,
                        null, false, false, SourceStatus.UNAVAILABLE);
            }

            @Override
            public AggregateBURInfo getAggregateBUR(String budgetPeriodId) {
                return new AggregateBURInfo(budgetPeriodId, null, SourceStatus.INSUFFICIENT);
            }

            @Override
            public CategoryInfo[] getActiveBudgetCategories() {
                return new CategoryInfo[0];
            }

            @Override
            public String resolveBudgetCategory(String transactionCategoryId,
                    LocalDate transactionDate) {
                return null;
            }

            @Override
            public String[] getTriggeredAlertIds(String budgetPeriodId) {
                return new String[0];
            }

            @Override
            public String getLatestRevisionId(String entityType, String entityId) {
                return null;
            }

            @Override
            public void addChangeListener(
                    java.util.function.Consumer<ChangeNotification> listener) {
            }
        };
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("Timed out waiting on test synchronization latch.");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while waiting on test latch.", interrupted);
        }
    }
}
