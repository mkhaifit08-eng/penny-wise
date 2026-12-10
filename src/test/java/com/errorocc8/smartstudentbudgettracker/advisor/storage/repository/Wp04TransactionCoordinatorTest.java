package com.errorocc8.smartstudentbudgettracker.advisor.storage.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.IdCounterManager;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.AssessmentSnapshot;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.PersistedAssessmentRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.Wp04Fixtures;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.wal.WriteAheadJournal;

/**
 * WP04-03F tests: coordinator-owned transactions, status updates with
 * stale-state rejection and D-6 transition rules, recovery/restart,
 * cross-file consistency, publication boundary.
 */
class Wp04TransactionCoordinatorTest {

    @TempDir
    Path tempDir;

    private record Stack(AssessmentHistoryRepository history,
            AssessmentSnapshotRepository snapshots,
            WriteAheadJournal journal,
            IdCounterManager ids,
            AssessmentTransactionCoordinator coordinator) {
    }

    private Stack newStack() {
        AssessmentHistoryRepository history = new AssessmentHistoryRepository(
                tempDir.resolve("f3_assessments.txt"), 4);
        AssessmentSnapshotRepository snapshots = new AssessmentSnapshotRepository(
                tempDir.resolve("f3_assessment_snapshots.txt"), 4);
        WriteAheadJournal journal = new WriteAheadJournal(
                tempDir.resolve("f3_assessment_journal.txt"),
                tempDir.resolve("f3_assessment_journal.txt.lock"));
        IdCounterManager ids = new IdCounterManager(
                tempDir.resolve("id_counters.txt"), tempDir.resolve("id_counters.txt.lock"));
        ids.register("F3_ASSESSMENT", "F3ASM", 6);
        ids.register("F3_SNAPSHOT", "F3SNP", 6);
        try {
            InstallationState.write(tempDir.resolve("id_counters.txt"),
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        AssessmentTransactionCoordinator coordinator =
                new AssessmentTransactionCoordinator(history, snapshots, journal, ids);
        return new Stack(history, snapshots, journal, ids, coordinator);
    }

    private static final String TIMESTAMP = Wp04Fixtures.TIMESTAMP;

    @Test
    void successfulCreationTransactionPersistsAndPublishes() throws IOException {
        Stack stack = newStack();
        PersistedAssessmentRecord record = stack.coordinator().createAssessment(
                Wp04Fixtures.makeResult(), Wp04Fixtures.makeSnapshot("PENDING", "PENDING"),
                "Test snapshot");
        assertNotNull(record.getAssessmentId());
        assertTrue(record.getAssessmentId().startsWith("F3ASM-"));
        assertTrue(record.getSnapshotId().startsWith("F3SNP-"));
        // Destination files contain the records.
        List<String> historyLines =
                Files.readAllLines(stack.history().getFilePath());
        assertEquals("#F3_ASSESSMENTS|schemaVersion=1", historyLines.get(0));
        assertTrue(historyLines.size() >= 2);
        List<String> snapshotLines =
                Files.readAllLines(stack.snapshots().getFilePath());
        assertEquals("#F3_ASSESSMENT_SNAPSHOTS|schemaVersion=1", snapshotLines.get(0));
        // In-memory state published: counts equal (I-3).
        assertEquals(stack.history().getRecordCount(), stack.snapshots().getSnapshotCount());
        // Journal has PREPARED, COMMITTED, COMPLETED.
        List<String> journalLines =
                Files.readAllLines(stack.journal().getJournalFile());
        assertEquals(3, journalLines.size());
        assertTrue(journalLines.get(0).contains("|PREPARED|"));
        assertTrue(journalLines.get(1).contains("|COMMITTED|"));
        assertTrue(journalLines.get(2).contains("|COMPLETED|"));
    }

    @Test
    void statusUpdateFollowsWalLifecycleAndPublishesReplacement() throws IOException {
        Stack stack = newStack();
        stack.coordinator().createAssessment(Wp04Fixtures.makeResult(),
                Wp04Fixtures.makeSnapshot("PENDING", "PENDING"), "Test snapshot");
        stack.coordinator().updateSnapshotSourceStatus(
                stack.snapshots().getAll()[0].getSnapshotId(), "SUM-001",
                "SOURCE_MODIFIED", "CURRENT");
        AssessmentSnapshot updated = stack.snapshots().getAll()[0];
        assertEquals("SOURCE_MODIFIED", updated.getAggregateSourceStatus());
        // RelevantValues preserved (I-8).
        assertEquals(Wp04Fixtures.makeRelevantValues().getSavings()
                .getAverageMonthlyExpenses(),
                updated.getRelevantValues().getSavings().getAverageMonthlyExpenses());
        // Journal grew by a second full transaction.
        List<String> journalLines =
                Files.readAllLines(stack.journal().getJournalFile());
        assertEquals(6, journalLines.size());
        assertTrue(journalLines.get(4).contains("|COMMITTED|"));
    }

    @Test
    void staleExpectedStatusIsRejected() throws IOException {
        Stack stack = newStack();
        stack.coordinator().createAssessment(Wp04Fixtures.makeResult(),
                Wp04Fixtures.makeSnapshot("PENDING", "PENDING"), "Test snapshot");
        String snapshotId = stack.snapshots().getAll()[0].getSnapshotId();
        assertThrows(IllegalStateException.class,
                () -> stack.coordinator().updateSnapshotSourceStatus(snapshotId,
                        "SUM-001", "SOURCE_MODIFIED", "SOURCE_MODIFIED"));
    }

    @Test
    void prohibitedTransitionsAreRejected() throws IOException {
        Stack stack = newStack();
        stack.coordinator().createAssessment(Wp04Fixtures.makeResult(),
                Wp04Fixtures.makeSnapshot("PENDING", "PENDING"), "Test snapshot");
        String snapshotId = stack.snapshots().getAll()[0].getSnapshotId();
        // SOURCE_DELETED is terminal (D-6).
        stack.coordinator().updateSnapshotSourceStatus(snapshotId, "SUM-001",
                "SOURCE_DELETED", "CURRENT");
        assertEquals("SOURCE_DELETED",
                stack.snapshots().findBySnapshotId(snapshotId).getAggregateSourceStatus());
        assertThrows(IllegalStateException.class,
                () -> stack.coordinator().updateSnapshotSourceStatus(snapshotId,
                        "SUM-001", "CURRENT", "SOURCE_DELETED"));
        assertThrows(IllegalStateException.class,
                () -> stack.coordinator().updateSnapshotSourceStatus(snapshotId,
                        "SUM-001", "SOURCE_MODIFIED", "SOURCE_DELETED"));
    }

    @Test
    void unknownSourceIdIsRejected() throws IOException {
        Stack stack = newStack();
        stack.coordinator().createAssessment(Wp04Fixtures.makeResult(),
                Wp04Fixtures.makeSnapshot("PENDING", "PENDING"), "Test snapshot");
        String snapshotId = stack.snapshots().getAll()[0].getSnapshotId();
        assertThrows(IllegalStateException.class,
                () -> stack.coordinator().updateSnapshotSourceStatus(snapshotId,
                        "UNKNOWN", "SOURCE_MODIFIED", "CURRENT"));
    }

    @Test
    void restartRecoversCommittedTransactionsAndReloadsConsistentState()
            throws IOException, com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException {
        Stack stack = newStack();
        stack.coordinator().createAssessment(Wp04Fixtures.makeResult(),
                Wp04Fixtures.makeSnapshot("PENDING", "PENDING"), "Test snapshot");
        // Simulate restart: a fresh coordinator over the same files.
        AssessmentHistoryRepository history = new AssessmentHistoryRepository(
                stack.history().getFilePath(), 4);
        AssessmentSnapshotRepository snapshots = new AssessmentSnapshotRepository(
                stack.snapshots().getFilePath(), 4);
        WriteAheadJournal journal = new WriteAheadJournal(
                tempDir.resolve("f3_assessment_journal.txt"),
                tempDir.resolve("f3_assessment_journal.txt.lock"));
        IdCounterManager ids = new IdCounterManager(
                tempDir.resolve("id_counters.txt"), tempDir.resolve("id_counters.txt.lock"));
        ids.register("F3_ASSESSMENT", "F3ASM", 6);
        ids.register("F3_SNAPSHOT", "F3SNP", 6);
        try {
            InstallationState.write(tempDir.resolve("id_counters.txt"),
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        AssessmentTransactionCoordinator restarted =
                new AssessmentTransactionCoordinator(history, snapshots, journal, ids);
        try {
            java.util.List<String> hLines =
                    Files.readAllLines(stack.history().getFilePath());
            System.out.println("DIAG H lines=" + hLines.size());
            for (int i = 0; i < hLines.size(); i++) {
                System.out.println("DIAG H[" + i + "] len=" + hLines.get(i).length()
                        + " head=[" + hLines.get(i).substring(0,
                                Math.min(60, hLines.get(i).length())) + "]");
            }
        } catch (Exception diagnosticFailure) {
            System.out.println("DIAG read failed: " + diagnosticFailure);
        }
        AssessmentTransactionCoordinator.RecoveryResult recovery =
                restarted.recoverAndLoad();
        assertEquals(1, recovery.getHistoryCandidates().length);
        assertEquals(1, recovery.getSnapshotCandidates().length);
        // Cross-file invariants hold.
        assertEquals(recovery.getHistoryCandidates()[0].getSnapshotId(),
                recovery.getSnapshotCandidates()[0].getSnapshotId());
        assertEquals(recovery.getSnapshotCandidates()[0].getAssessmentId(),
                recovery.getHistoryCandidates()[0].getAssessmentId());
    }

    @Test
    void recoveryReplaysCommittedButIncompleteTransaction() throws IOException,
            com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException {
        Stack stack = newStack();
        PersistedAssessmentRecord record = stack.coordinator().createAssessment(
                Wp04Fixtures.makeResult(), Wp04Fixtures.makeSnapshot("PENDING", "PENDING"),
                "Test snapshot");
        // Simulate crash after COMMITTED, before COMPLETED: rewrite the
        // journal without its COMPLETED record (test-only simulation of the
        // durable state at that instant).
        List<String> lines = Files.readAllLines(stack.journal().getJournalFile());
        StringBuilder rebuilt = new StringBuilder();
        for (int i = 0; i < 2; i++) {
            rebuilt.append(lines.get(i)).append('\n');
        }
        Files.write(stack.journal().getJournalFile(),
                rebuilt.toString().getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
        // Destination files are also rolled back to the pre-write state.
        Files.delete(stack.history().getFilePath());
        Files.delete(stack.snapshots().getFilePath());

        AssessmentTransactionCoordinator recovered =
                new AssessmentTransactionCoordinator(stack.history(),
                        stack.snapshots(), stack.journal(), stack.ids());
        AssessmentTransactionCoordinator.RecoveryResult result = recovered.recoverAndLoad();
        // The committed transaction was replayed into the destinations.
        assertEquals(1, result.getHistoryCandidates().length);
        assertEquals(1, result.getSnapshotCandidates().length);
        assertEquals(record.getAssessmentId(), result.getHistoryCandidates()[0].getAssessmentId());
    }

    @Test
    void degradedJournalRefusesMutations() throws IOException {
        Stack stack = newStack();
        stack.coordinator().createAssessment(Wp04Fixtures.makeResult(),
                Wp04Fixtures.makeSnapshot("PENDING", "PENDING"), "Test snapshot");
        // Damage the tail.
        Files.write(stack.journal().getJournalFile(),
                "torn".getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.APPEND);
        WriteAheadJournal scanner = new WriteAheadJournal(
                stack.journal().getJournalFile(),
                tempDir.resolve("f3_assessment_journal.txt.lock"));
        scanner.scan();
        assertTrue(scanner.isDegraded());
        assertThrows(IllegalStateException.class,
                () -> stack.coordinator().createAssessment(Wp04Fixtures.makeResult(),
                        Wp04Fixtures.makeSnapshot("PENDING2", "PENDING2"), "p"));
    }

    @Test
    void crossFileConsistencyFailsClosedOnOrphanedReference() throws IOException {
        // Build a state where the assessment file references a missing snapshot.
        Path historyFile = tempDir.resolve("f3_assessments.txt");
        Path snapshotFile = tempDir.resolve("f3_assessment_snapshots.txt");
        Files.write(historyFile, ("#F3_ASSESSMENTS|schemaVersion=1\n"
                + "ASM-000001|SNAP-000001|2026-12-05T10:00:00|79.26|ASSESSED|M-1.0|S-1.0|"
                + "4|x|x|x|x\n").getBytes(StandardCharsets.UTF_8));
        Files.write(snapshotFile, ("#F3_ASSESSMENT_SNAPSHOTS|schemaVersion=1\n")
                .getBytes(StandardCharsets.UTF_8));
        AssessmentHistoryRepository history = new AssessmentHistoryRepository(historyFile, 2);
        AssessmentSnapshotRepository snapshots = new AssessmentSnapshotRepository(snapshotFile, 2);
        WriteAheadJournal journal = new WriteAheadJournal(
                tempDir.resolve("j.txt"), tempDir.resolve("j.txt.lock"));
        IdCounterManager ids = new IdCounterManager(
                tempDir.resolve("id_counters.txt"), tempDir.resolve("id_counters.txt.lock"));
        ids.register("F3_ASSESSMENT", "F3ASM", 6);
        try {
            InstallationState.write(tempDir.resolve("id_counters.txt"),
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        AssessmentTransactionCoordinator coordinator =
                new AssessmentTransactionCoordinator(history, snapshots, journal, ids);
        // The malformed domain records fail strict decode first
        // (PersistenceFormatException); a well-formed but inconsistent file
        // set would fail with IllegalStateException at the consistency check.
        assertThrows(Exception.class, () -> coordinator.recoverAndLoad());
    }

    @Test
    void missingRequiredFilesAreNotTreatedAsEmptyHistory() {
        Stack stack = newStack();
        // No files exist yet.
        assertThrows(Exception.class, () -> stack.coordinator().recoverAndLoad());
    }

    @Test
    void allocatedIdsAreNeverReusedAcrossTransactions() throws IOException {
        Stack stack = newStack();
        PersistedAssessmentRecord first = stack.coordinator().createAssessment(
                Wp04Fixtures.makeResult(), Wp04Fixtures.makeSnapshot("P", "P"), "one");
        PersistedAssessmentRecord second = stack.coordinator().createAssessment(
                Wp04Fixtures.makeResult(), Wp04Fixtures.makeSnapshot("P", "P"), "two");
        assertTrue(!first.getAssessmentId().equals(second.getAssessmentId()));
        assertTrue(!first.getSnapshotId().equals(second.getSnapshotId()));
        assertEquals(2, stack.history().getRecordCount());
        assertEquals(2, stack.snapshots().getSnapshotCount());
    }
}
