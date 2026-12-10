package com.errorocc8.smartstudentbudgettracker.advisor.storage.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.IdCounterManager;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.AssessmentSnapshot;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.PersistedAssessmentRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.Wp04Fixtures;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.wal.WriteAheadJournal;

/**
 * WP04-03 corrective-verification regression tests:
 * A — journal-sequence restoration after restart;
 * B — recovery of both transaction payload types (creation and status update);
 * C — candidate-array publication (no premature in-memory mutation);
 * D — recovery appends COMPLETED after replay; degraded journal refuses writes.
 */
class Wp04CorrectiveVerificationTest {

    @TempDir
    Path tempDir;

    private static final class Stack {
        final AssessmentHistoryRepository history;
        final AssessmentSnapshotRepository snapshots;
        final WriteAheadJournal journal;
        final IdCounterManager ids;
        final AssessmentTransactionCoordinator coordinator;

        Stack(Path dir) {
            history = new AssessmentHistoryRepository(
                    dir.resolve("f3_assessments.txt"), 4);
            snapshots = new AssessmentSnapshotRepository(
                    dir.resolve("f3_assessment_snapshots.txt"), 4);
            journal = new WriteAheadJournal(
                    dir.resolve("f3_assessment_journal.txt"),
                    dir.resolve("f3_assessment_journal.txt.lock"));
            ids = new IdCounterManager(
                    dir.resolve("id_counters.txt"), dir.resolve("id_counters.txt.lock"));
            ids.register("F3_ASSESSMENT", "F3ASM", 6);
            ids.register("F3_SNAPSHOT", "F3SNP", 6);
            try {
                InstallationState.write(dir.resolve("id_counters.txt"),
                        InstallationState.Status.CONFIRMED_NEW);
            } catch (java.io.IOException e) {
                throw new IllegalStateException(e);
            }
            coordinator = new AssessmentTransactionCoordinator(history, snapshots,
                    journal, ids);
        }

        Stack(Path dir, AssessmentHistoryRepository history,
                AssessmentSnapshotRepository snapshots, WriteAheadJournal journal,
                IdCounterManager ids) {
            this.history = history;
            this.snapshots = snapshots;
            this.journal = journal;
            this.ids = ids;
            this.coordinator = new AssessmentTransactionCoordinator(history, snapshots,
                    journal, ids);
        }
    }

    private Stack newStack() {
        return new Stack(tempDir);
    }

    private PersistedAssessmentRecord createOne(Stack stack) {
        return stack.coordinator.createAssessment(Wp04Fixtures.makeResult(),
                Wp04Fixtures.makeSnapshot("PENDING", "PENDING"), "Test snapshot");
    }

    // ---------- Issue A: sequence restoration ----------

    @Test
    void restartedCoordinatorContinuesJournalSequencesWithoutReuse() throws Exception {
        Stack stack = newStack();
        createOne(stack);
        // Journal now has sequences 1–3. A fresh coordinator over the same
        // files must restore its next sequence from the scan (not reset to 1).
        Stack restarted = new Stack(tempDir, stack.history, stack.snapshots,
                stack.journal, stack.ids);
        restarted.coordinator.recoverAndLoad();
        createOne(restarted);
        // All sequences strictly increasing and unique, second transaction
        // uses the correct next sequence (4).
        List<String> lines = Files.readAllLines(stack.journal.getJournalFile());
        long[] sequences = new long[lines.size()];
        for (int i = 0; i < lines.size(); i++) {
            String[] fields = TxtRecordCodec.decodeRecord(lines.get(i));
            String header = lines.get(i);
            // Sequence is the 3rd header field of the raw line.
            sequences[i] = Long.parseLong(
                    header.split("(?<!\\\\)\\|", -1)[2]);
        }
        for (int i = 1; i < sequences.length; i++) {
            assertTrue(sequences[i] > sequences[i - 1],
                    "Sequence " + sequences[i] + " must exceed " + sequences[i - 1]);
        }
        // 6 records: 3 per transaction; the second PREPARED is sequence 4.
        assertEquals(6, sequences.length);
        assertEquals(4, sequences[3]);
        String fourthLine = lines.get(3);
        assertTrue(fourthLine.contains("|PREPARED|"));
    }

    @Test
    void recoveryWithJournalContainingOnlyCompleteTransactionsKeepsSequence()
            throws Exception {
        Stack stack = newStack();
        // Sequence behaviour after recovery of a fully-complete journal.
        createOne(stack);
        Stack restarted = new Stack(tempDir, stack.history, stack.snapshots,
                stack.journal, stack.ids);
        restarted.coordinator.recoverAndLoad();
        // Sequence restored past the completed transaction: next is 4.
        createOne(restarted);
        List<String> lines = Files.readAllLines(stack.journal.getJournalFile());
        assertEquals(6, lines.size());
        String secondPrepared = lines.get(3);
        assertTrue(secondPrepared.startsWith("F3WAL|1|4|4|PREPARED|"));
    }

    @Test
    void recoveryAfterJournalEndingWithPreparedWithoutCommittedKeepsSequencePastIt()
            throws Exception {
        Stack stack = newStack();
        createOne(stack);
        // Simulate a crash: append a trailing PREPARED (no COMMITTED) with
        // sequence 4 by hand.
        Files.write(stack.journal.getJournalFile(),
                ("F3WAL|1|4|4|PREPARED|1|" + fakeCrc("F3WAL|1|4|4|PREPARED|1|x")
                        + "|x\n").getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.APPEND);
        AssessmentTransactionCoordinator.RecoveryResult result =
                stack.coordinator.recoverAndLoad();
        assertNotNull(result);
        // The incomplete PREPARED is preserved and never replayed; the next
        // transaction continues AFTER sequence 4 (no reuse).
        createOne(stack);
        List<String> lines = Files.readAllLines(stack.journal.getJournalFile());
        String nextPrepared = lines.get(4);
        assertTrue(nextPrepared.startsWith("F3WAL|1|5|"),
                "Next transaction must continue after the trailing PREPARED: "
                        + nextPrepared);
    }

    // ---------- Issue B: recovery of status-update transactions ----------

    @Test
    void statusUpdateReachesCommittedNotCompletedThenRecoveryAppliesReplacement()
            throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        String snapshotId = record.getSnapshotId();
        stack.coordinator.updateSnapshotSourceStatus(snapshotId, "SUM-001",
                "SOURCE_MODIFIED", "CURRENT");
        // Simulate crash before COMPLETED: strip the journal's last record
        // (the COMPLETED of the status update).
        List<String> journalLines = Files.readAllLines(stack.journal.getJournalFile());
        StringBuilder rebuilt = new StringBuilder();
        for (int i = 0; i < journalLines.size() - 1; i++) {
            rebuilt.append(journalLines.get(i)).append('\n');
        }
        Files.write(stack.journal.getJournalFile(),
                rebuilt.toString().getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
        // Also roll back the destination to the pre-update snapshot state
        // (old snapshot still present): rebuild the snapshot file with the
        // original record.
        AssessmentSnapshot original = Wp04Fixtures.makeSnapshot(snapshotId,
                record.getAssessmentId());
        String[] snapshotLines = new String[] {
                TxtRecordCodec.encodeHeader(AssessmentSnapshotRepository.ENTITY_NAME,
                        AssessmentSnapshotRepository.SCHEMA_VERSION),
                stack.snapshots.encodeRecord(original)};
        TxtRecordCodec.writeLines(stack.snapshots.getFilePath(), snapshotLines);

        // Restart and recover.
        Stack restarted = new Stack(tempDir, stack.history, stack.snapshots,
                stack.journal, stack.ids);
        AssessmentTransactionCoordinator.RecoveryResult result =
                restarted.coordinator.recoverAndLoad();
        // The updated source status is present after recovery.
        AssessmentSnapshot[] candidates = result.getSnapshotCandidates();
        assertEquals(1, candidates.length);
        assertEquals("SOURCE_MODIFIED",
                candidates[0].getSourceReferences()[0].getSourceStatus());
        // Aggregate is correct (single source modified).
        assertEquals("SOURCE_MODIFIED", candidates[0].getAggregateSourceStatus());
        // Exactly one snapshot record for the SnapshotID: no duplicate.
        List<String> destinationLines =
                Files.readAllLines(stack.snapshots.getFilePath());
        int recordsForId = 0;
        for (int i = 1; i < destinationLines.size(); i++) {
            if (destinationLines.get(i).startsWith(snapshotId + "|")) {
                recordsForId++;
            }
        }
        assertEquals(1, recordsForId);
    }

    @Test
    void repeatedRecoveryOfStatusUpdateIsIdempotent() throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        stack.coordinator.updateSnapshotSourceStatus(record.getSnapshotId(),
                "SUM-001", "SOURCE_MODIFIED", "CURRENT");
        // Recovery over the fully completed journal: no replay needed, and
        // running it twice changes nothing.
        AssessmentTransactionCoordinator.RecoveryResult first =
                stack.coordinator.recoverAndLoad();
        AssessmentTransactionCoordinator.RecoveryResult second =
                stack.coordinator.recoverAndLoad();
        assertEquals(1, second.getSnapshotCandidates().length);
        assertEquals("SOURCE_MODIFIED",
                second.getSnapshotCandidates()[0].getAggregateSourceStatus());
        List<String> destinationLines =
                Files.readAllLines(stack.snapshots.getFilePath());
        assertEquals(2, destinationLines.size()); // header + one record
    }

    @Test
    void statusUpdateRecoveryWhenDestinationAlreadyContainsReplacement() throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        String snapshotId = record.getSnapshotId();
        // Apply the status update fully (destination has the replacement).
        stack.coordinator.updateSnapshotSourceStatus(snapshotId, "SUM-001",
                "SOURCE_MODIFIED", "CURRENT");
        // Strip only the COMPLETED record: recovery must replay idempotently
        // (the destination already contains the replacement — no second
        // record, no change).
        List<String> journalLines = Files.readAllLines(stack.journal.getJournalFile());
        StringBuilder rebuilt = new StringBuilder();
        for (int i = 0; i < journalLines.size() - 1; i++) {
            rebuilt.append(journalLines.get(i)).append('\n');
        }
        Files.write(stack.journal.getJournalFile(),
                rebuilt.toString().getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
        AssessmentTransactionCoordinator.RecoveryResult result =
                stack.coordinator.recoverAndLoad();
        assertEquals(1, result.getSnapshotCandidates().length);
        assertEquals("SOURCE_MODIFIED",
                result.getSnapshotCandidates()[0].getAggregateSourceStatus());
        List<String> destinationLines =
                Files.readAllLines(stack.snapshots.getFilePath());
        assertEquals(2, destinationLines.size());
    }

    // ---------- Issue C: candidate-array publication ----------

    @Test
    void statusUpdateFailureBeforeCompletionDoesNotPublishInMemory() throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        String snapshotId = record.getSnapshotId();
        AssessmentSnapshot before = stack.snapshots.findBySnapshotId(snapshotId);
        assertEquals("CURRENT", before.getAggregateSourceStatus());
        // Deterministic failure injection: block the persistence write.
        // PKG-04.4 native finding: on POSIX, the write path stages a sibling
        // temp file and renames it, so file-level writability does not block
        // it (this test passed on Windows and failed on macOS/Linux).
        // Making the parent DIRECTORY read-only blocks the staging write on
        // both Windows and POSIX.
        Path snapshotFile = stack.snapshots.getFilePath();
        Path parentDir = snapshotFile.toAbsolutePath().getParent();
        boolean restored = parentDir.toFile().setWritable(false);
        if (!restored && parentDir.toFile().canWrite()) {
            // Directory writability not enforceable on this filesystem;
            // fall back to the file-level injection for the Windows case.
            snapshotFile.toFile().setWritable(false);
        }
        try {
            assertThrows(IllegalStateException.class, () -> stack.coordinator
                    .updateSnapshotSourceStatus(snapshotId, "SUM-001",
                            "SOURCE_MODIFIED", "CURRENT"));
        } finally {
            parentDir.toFile().setWritable(true);
            snapshotFile.toFile().setWritable(true);
        }
        // The in-memory repository still holds the original snapshot: the
        // replacement was never published.
        AssessmentSnapshot after = stack.snapshots.findBySnapshotId(snapshotId);
        assertEquals("CURRENT", after.getAggregateSourceStatus());
        // Recovery subsequently produces the correct durable state: the
        // committed transaction is replayed.
        AssessmentTransactionCoordinator.RecoveryResult result =
                stack.coordinator.recoverAndLoad();
        assertEquals("SOURCE_MODIFIED",
                result.getSnapshotCandidates()[0].getAggregateSourceStatus());
    }

    @Test
    void successfulStatusUpdatePublishesOnlyAfterCompletion() throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        String snapshotId = record.getSnapshotId();
        stack.coordinator.updateSnapshotSourceStatus(snapshotId, "SUM-001",
                "SOURCE_MODIFIED", "CURRENT");
        // Published state matches the replacement.
        assertEquals("SOURCE_MODIFIED",
                stack.snapshots.findBySnapshotId(snapshotId).getAggregateSourceStatus());
        // The durable destination matches.
        List<String> destinationLines =
                Files.readAllLines(stack.snapshots.getFilePath());
        assertEquals(2, destinationLines.size());
        assertTrue(destinationLines.get(1).contains("|SOURCE_MODIFIED|"));
        // The journal lifecycle is complete for both transactions.
        List<String> journalLines =
                Files.readAllLines(stack.journal.getJournalFile());
        assertEquals(6, journalLines.size());
        assertTrue(journalLines.get(5).contains("|COMPLETED|"));
    }

    // ---------- Issue D: recovery completes transactions; degraded refusal ----------

    @Test
    void recoveryAppendsCompletedAfterReplayingCommittedIncompleteTransaction()
            throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        // Crash after COMMITTED, before destinations and COMPLETED: rebuild
        // the journal with only PREPARED+COMMITTED, delete destinations.
        List<String> journalLines = Files.readAllLines(stack.journal.getJournalFile());
        StringBuilder rebuilt = new StringBuilder();
        for (int i = 0; i < 2; i++) {
            rebuilt.append(journalLines.get(i)).append('\n');
        }
        Files.write(stack.journal.getJournalFile(),
                rebuilt.toString().getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
        Files.delete(stack.history.getFilePath());
        Files.delete(stack.snapshots.getFilePath());

        AssessmentTransactionCoordinator.RecoveryResult result =
                stack.coordinator.recoverAndLoad();
        assertEquals(1, result.getHistoryCandidates().length);
        // The journal now carries the recovered COMPLETED record: the
        // transaction lifecycle finished through recovery.
        List<String> after = Files.readAllLines(stack.journal.getJournalFile());
        assertEquals(3, after.size());
        assertTrue(after.get(2).contains("|COMPLETED|"));
        // And a subsequent recovery is a no-op (COMPLETED exists).
        AssessmentTransactionCoordinator.RecoveryResult again =
                stack.coordinator.recoverAndLoad();
        assertEquals(1, again.getHistoryCandidates().length);
        List<String> afterAgain = Files.readAllLines(stack.journal.getJournalFile());
        assertEquals(3, afterAgain.size());
    }

    @Test
    void degradedJournalRefusesRecoveryWritesAndMutations() throws Exception {
        Stack stack = newStack();
        createOne(stack);
        // Damage the journal tail (torn record, no LF).
        Files.write(stack.journal.getJournalFile(),
                "F3WAL|1|4|4|COMMIT".getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.APPEND);
        AssessmentTransactionCoordinator.RecoveryResult result =
                stack.coordinator.recoverAndLoad();
        assertTrue(result.isDegraded());
        // Mutations are refused while degraded.
        assertThrows(IllegalStateException.class,
                () -> createOne(stack));
        // The damaged journal is preserved verbatim: its torn tail remains.
        byte[] raw = Files.readAllBytes(stack.journal.getJournalFile());
        String text = new String(raw, StandardCharsets.UTF_8);
        assertTrue(text.endsWith("F3WAL|1|4|4|COMMIT"));
    }

    // ---------- helpers ----------

    private static String fakeCrc(String input) {
        java.util.zip.CRC32C crc = new java.util.zip.CRC32C();
        crc.update(input.getBytes(StandardCharsets.UTF_8));
        return String.format("%08x", crc.getValue());
    }
}
