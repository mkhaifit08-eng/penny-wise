package com.errorocc8.smartstudentbudgettracker.advisor.storage.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.IdCounterManager;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.AssessmentSnapshot;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.PersistedAssessmentRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.Wp04Fixtures;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.wal.WriteAheadJournal;

/**
 * F-01–F-05 durability and integrity hardening tests: crash-safe candidate
 * persistence with deterministic failure injection, strict in-place
 * replacement validation, and recovery force-before-COMPLETED.
 */
class Wp04DurabilityHardeningTest {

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
    }

    private Stack newStack() {
        return new Stack(tempDir);
    }

    private PersistedAssessmentRecord createOne(Stack stack) {
        return stack.coordinator.createAssessment(Wp04Fixtures.makeResult(),
                Wp04Fixtures.makeSnapshot("PENDING", "PENDING"), "Test snapshot");
    }

    private String snapshotDestinationContent(Stack stack) throws IOException {
        return Files.readString(stack.snapshots.getFilePath(), StandardCharsets.UTF_8);
    }

    // ---------- F-04: deterministic failure injection during candidate writes ----------

    @Test
    void tempWriteFailurePreservesOriginalDestination() throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        String snapshotId = record.getSnapshotId();
        String original = snapshotDestinationContent(stack);
        stack.snapshots.setInjectedFailurePoint("TEMP_WRITE");
        try {
            assertThrows(IllegalStateException.class, () -> stack.coordinator
                    .updateSnapshotSourceStatus(snapshotId, "SUM-001",
                            "SOURCE_MODIFIED", "CURRENT"));
        } finally {
            stack.snapshots.setInjectedFailurePoint(null);
        }
        // The original destination is intact, byte for byte.
        assertEquals(original, snapshotDestinationContent(stack));
        // The in-memory register was never published.
        assertEquals("CURRENT",
                stack.snapshots.findBySnapshotId(snapshotId).getAggregateSourceStatus());
        // No temporary files remain.
        assertEquals(0, countTempFiles());
    }

    @Test
    void tempForceFailurePreservesOriginalDestination() throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        String snapshotId = record.getSnapshotId();
        String original = snapshotDestinationContent(stack);
        stack.snapshots.setInjectedFailurePoint("TEMP_FORCE");
        try {
            assertThrows(IllegalStateException.class, () -> stack.coordinator
                    .updateSnapshotSourceStatus(snapshotId, "SUM-001",
                            "SOURCE_MODIFIED", "CURRENT"));
        } finally {
            stack.snapshots.setInjectedFailurePoint(null);
        }
        assertEquals(original, snapshotDestinationContent(stack));
        assertEquals("CURRENT",
                stack.snapshots.findBySnapshotId(snapshotId).getAggregateSourceStatus());
        assertEquals(0, countTempFiles());
    }

    @Test
    void atomicMoveFailurePreservesOriginalDestination() throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        String snapshotId = record.getSnapshotId();
        String original = snapshotDestinationContent(stack);
        stack.snapshots.setInjectedFailurePoint("ATOMIC_MOVE");
        try {
            assertThrows(IllegalStateException.class, () -> stack.coordinator
                    .updateSnapshotSourceStatus(snapshotId, "SUM-001",
                            "SOURCE_MODIFIED", "CURRENT"));
        } finally {
            stack.snapshots.setInjectedFailurePoint(null);
        }
        assertEquals(original, snapshotDestinationContent(stack));
        assertEquals("CURRENT",
                stack.snapshots.findBySnapshotId(snapshotId).getAggregateSourceStatus());
        assertEquals(0, countTempFiles());
    }

    // ---------- F-05: crash-after-replacement before COMPLETED; recovery ----------

    @Test
    void crashAfterAtomicReplacementButBeforeCompletedRecoversCorrectly()
            throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        String snapshotId = record.getSnapshotId();
        // Full update first: destination is replaced, COMPLETED written.
        stack.coordinator.updateSnapshotSourceStatus(snapshotId, "SUM-001",
                "SOURCE_MODIFIED", "CURRENT");
        // Simulate crash after replacement but before COMPLETED: strip the
        // journal's last record.
        stripLastJournalRecord(stack);
        // Recovery replays from the already-replaced destination: forced,
        // revalidated, and COMPLETED appended.
        AssessmentTransactionCoordinator.RecoveryResult result =
                stack.coordinator.recoverAndLoad();
        assertEquals(1, result.getSnapshotCandidates().length);
        assertEquals("SOURCE_MODIFIED",
                result.getSnapshotCandidates()[0].getAggregateSourceStatus());
        // The journal lifecycle finished through recovery.
        List<String> journalLines =
                Files.readAllLines(stack.journal.getJournalFile());
        assertTrue(journalLines.get(journalLines.size() - 1).contains("|COMPLETED|"));
        // Exactly one snapshot record for the SnapshotID.
        List<String> destinationLines =
                Files.readAllLines(stack.snapshots.getFilePath());
        long recordsForId = destinationLines.stream()
                .filter(line -> line.startsWith(snapshotId + "|")).count();
        assertEquals(1, recordsForId);
        assertEquals(0, countTempFiles());
    }

    @Test
    void recoveryForceBeforeCompletedReplaysMissingDestination() throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        String snapshotId = record.getSnapshotId();
        stack.coordinator.updateSnapshotSourceStatus(snapshotId, "SUM-001",
                "SOURCE_MODIFIED", "CURRENT");
        // Crash after COMMITTED with the destination rolled back to the OLD
        // snapshot: recovery must replace it again and only then complete.
        stripLastJournalRecord(stack);
        AssessmentSnapshot original =
                Wp04Fixtures.makeSnapshot(snapshotId, record.getAssessmentId());
        String[] snapshotLines = new String[] {
                TxtRecordCodec.encodeHeader(AssessmentSnapshotRepository.ENTITY_NAME,
                        AssessmentSnapshotRepository.SCHEMA_VERSION),
                stack.snapshots.encodeRecord(original)};
        TxtRecordCodec.writeLines(stack.snapshots.getFilePath(), snapshotLines);

        AssessmentTransactionCoordinator.RecoveryResult result =
                stack.coordinator.recoverAndLoad();
        assertEquals("SOURCE_MODIFIED",
                result.getSnapshotCandidates()[0].getAggregateSourceStatus());
        List<String> journalLines =
                Files.readAllLines(stack.journal.getJournalFile());
        assertTrue(journalLines.get(journalLines.size() - 1).contains("|COMPLETED|"));
    }

    // ---------- F-02: strict validation scenarios ----------

    @Test
    void replacementSnapshotIdMismatchIsRejectedAndDestinationPreserved()
            throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        String snapshotId = record.getSnapshotId();
        String original = snapshotDestinationContent(stack);
        // A replacement record for a DIFFERENT SnapshotID.
        String otherLine = stack.snapshots.encodeRecord(
                Wp04Fixtures.makeSnapshot("F3SNP-999999", "F3ASM-999999"));
        assertThrows(PersistenceFormatException.class,
                () -> stack.snapshots.replaceRecordLineInPlace(snapshotId, otherLine));
        assertEquals(original, snapshotDestinationContent(stack));
    }

    @Test
    void duplicateSnapshotIdInDestinationIsRejectedBeforeModification()
            throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        String snapshotId = record.getSnapshotId();
        String original = snapshotDestinationContent(stack);
        // Inject a duplicate record line for the same SnapshotID.
        // Inject a duplicate record line for the same SnapshotID; the
        // fixture uses a plain array (no-Collections discipline).
        List<String> read = Files.readAllLines(stack.snapshots.getFilePath());
        String[] lines = new String[read.size() + 1];
        for (int i = 0; i < read.size(); i++) {
            lines[i] = read.get(i);
        }
        lines[read.size()] = read.get(1); // duplicate of the only record
        Files.write(stack.snapshots.getFilePath(), (String.join("\n", lines) + "\n")
                .getBytes(StandardCharsets.UTF_8), StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING);
        String corrupted = snapshotDestinationContent(stack);
        String replacementLine = lines[1];
        assertThrows(PersistenceFormatException.class,
                () -> stack.snapshots.replaceRecordLineInPlace(snapshotId,
                        replacementLine));
        // The (corrupted) destination is preserved, not silently repaired.
        assertEquals(corrupted, snapshotDestinationContent(stack));
    }

    @Test
    void invalidSchemaHeaderIsRejectedBeforeModification() throws Exception {
        Stack stack = newStack();
        createOne(stack);
        String original = snapshotDestinationContent(stack);
        // Corrupt the header version.
        Files.writeString(stack.snapshots.getFilePath(), original.replace(
                "#F3_ASSESSMENT_SNAPSHOTS|schemaVersion=1",
                "#F3_ASSESSMENT_SNAPSHOTS|schemaVersion=9"),
                StandardCharsets.UTF_8);
        String corrupted = snapshotDestinationContent(stack);
        assertThrows(PersistenceFormatException.class,
                () -> stack.snapshots.replaceRecordLineInPlace("F3SNP-000001",
                        corrupted.lines().skip(1).findFirst().orElse("x")));
        assertEquals(corrupted, snapshotDestinationContent(stack));
    }

    @Test
    void missingSnapshotIdFailsClosedAndPreservesDestination() throws Exception {
        Stack stack = newStack();
        createOne(stack);
        String original = snapshotDestinationContent(stack);
        String replacementLine = stack.snapshots.encodeRecord(
                Wp04Fixtures.makeSnapshot("F3SNP-000001", "F3ASM-000001"));
        assertThrows(IOException.class,
                () -> stack.snapshots.replaceRecordLineInPlace("F3SNP-404000",
                        replacementLine));
        assertEquals(original, snapshotDestinationContent(stack));
    }

    // ---------- A: unsupported atomic replacement fails closed ----------

    @Test
    void unsupportedAtomicMoveFailsClosedWithClearException() throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        String snapshotId = record.getSnapshotId();
        String original = snapshotDestinationContent(stack);
        // Deterministic injection at the ATOMIC_MOVE boundary: the same
        // fail-closed catch block that handles a genuine
        // AtomicMoveNotSupportedException is exercised (both preserve the
        // destination, delete the temp file and propagate the IOException).
        stack.snapshots.setInjectedFailurePoint("ATOMIC_MOVE");
        try {
            IllegalStateException thrown = assertThrows(IllegalStateException.class,
                    () -> stack.coordinator.updateSnapshotSourceStatus(snapshotId,
                            "SUM-001", "SOURCE_MODIFIED", "CURRENT"));
            // The propagated cause is an IOException at the replacement
            // boundary (the injected failure; a genuine unsupported-atomic
            // filesystem produces the same fail-closed catch block with a
            // message naming the unavailable atomic replacement).
            Throwable cause = thrown.getCause();
            assertTrue(cause instanceof IOException);
        } finally {
            stack.snapshots.setInjectedFailurePoint(null);
        }
    }

    @Test
    void originalDestinationIntactWhenAtomicReplacementUnavailable() throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        String snapshotId = record.getSnapshotId();
        String original = snapshotDestinationContent(stack);
        stack.snapshots.setInjectedFailurePoint("ATOMIC_MOVE");
        try {
            assertThrows(IllegalStateException.class, () -> stack.coordinator
                    .updateSnapshotSourceStatus(snapshotId, "SUM-001",
                            "SOURCE_MODIFIED", "CURRENT"));
        } finally {
            stack.snapshots.setInjectedFailurePoint(null);
        }
        assertEquals(original, snapshotDestinationContent(stack));
    }

    @Test
    void temporaryFilesCleanedUpAfterFailedAtomicReplacement() throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        String snapshotId = record.getSnapshotId();
        stack.snapshots.setInjectedFailurePoint("ATOMIC_MOVE");
        try {
            assertThrows(IllegalStateException.class, () -> stack.coordinator
                    .updateSnapshotSourceStatus(snapshotId, "SUM-001",
                            "SOURCE_MODIFIED", "CURRENT"));
        } finally {
            stack.snapshots.setInjectedFailurePoint(null);
        }
        assertEquals(0, countTempFiles());
    }

    // ---------- B/C: destination verification failure ----------

    @Test
    void destinationVerificationFailurePreventsCompletedAppend() throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        // Inject a failure at the coordinator's destination-verification
        // boundary: COMPLETED must never be appended.
        stack.coordinator.setInjectedFailurePoint("DESTINATION_VERIFY");
        int journalSizeBefore =
                Files.readAllLines(stack.journal.getJournalFile()).size();
        try {
            assertThrows(IllegalStateException.class, () -> stack.coordinator
                    .createAssessment(Wp04Fixtures.makeResult(),
                            Wp04Fixtures.makeSnapshot("P2", "P2"), "second"));
        } finally {
            stack.coordinator.setInjectedFailurePoint(null);
        }
        // The journal gained PREPARED and COMMITTED only — no COMPLETED.
        List<String> journalLines =
                Files.readAllLines(stack.journal.getJournalFile());
        assertEquals(journalSizeBefore + 2, journalLines.size());
        assertTrue(journalLines.get(journalLines.size() - 1).contains("|COMMITTED|"));
        assertTrue(!journalLines.get(journalLines.size() - 1).contains("|COMPLETED|"));
    }

    @Test
    void inMemoryStateUnpublishedWhenDestinationVerificationFails() throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        String snapshotId = record.getSnapshotId();
        AssessmentSnapshot before = stack.snapshots.findBySnapshotId(snapshotId);
        assertEquals("CURRENT", before.getAggregateSourceStatus());
        stack.coordinator.setInjectedFailurePoint("DESTINATION_VERIFY");
        try {
            assertThrows(IllegalStateException.class, () -> stack.coordinator
                    .updateSnapshotSourceStatus(snapshotId, "SUM-001",
                            "SOURCE_MODIFIED", "CURRENT"));
        } finally {
            stack.coordinator.setInjectedFailurePoint(null);
        }
        // The published in-memory register never saw the replacement.
        assertEquals("CURRENT",
                stack.snapshots.findBySnapshotId(snapshotId).getAggregateSourceStatus());
    }

    @Test
    void recoveryCompletesValidCommittedIncompleteTransactionAfterVerifyFailure()
            throws Exception {
        Stack stack = newStack();
        PersistedAssessmentRecord record = createOne(stack);
        String snapshotId = record.getSnapshotId();
        // Fail the verification: the transaction stays COMMITTED-incomplete
        // (no COMPLETED).
        stack.coordinator.setInjectedFailurePoint("DESTINATION_VERIFY");
        try {
            assertThrows(IllegalStateException.class, () -> stack.coordinator
                    .updateSnapshotSourceStatus(snapshotId, "SUM-001",
                            "SOURCE_MODIFIED", "CURRENT"));
        } finally {
            stack.coordinator.setInjectedFailurePoint(null);
        }
        // Recovery subsequently completes the valid committed-incomplete
        // transaction: the destination is verified, forced and COMPLETED
        // is appended.
        AssessmentTransactionCoordinator.RecoveryResult result =
                stack.coordinator.recoverAndLoad();
        assertEquals(1, result.getSnapshotCandidates().length);
        assertEquals("SOURCE_MODIFIED",
                result.getSnapshotCandidates()[0].getAggregateSourceStatus());
        List<String> journalLines =
                Files.readAllLines(stack.journal.getJournalFile());
        assertTrue(journalLines.get(journalLines.size() - 1).contains("|COMPLETED|"));
        // The recovered candidates carry the updated state; publication of
        // the recovered candidates into the in-memory register is the
        // startup path's responsibility (recoverAndLoad returns them).
        assertEquals("SOURCE_MODIFIED",
                result.getSnapshotCandidates()[0].getAggregateSourceStatus());
    }

    // ---------- helpers ----------

    private void stripLastJournalRecord(Stack stack) throws IOException {
        List<String> journalLines = Files.readAllLines(stack.journal.getJournalFile());
        StringBuilder rebuilt = new StringBuilder();
        for (int i = 0; i < journalLines.size() - 1; i++) {
            rebuilt.append(journalLines.get(i)).append('\n');
        }
        Files.write(stack.journal.getJournalFile(),
                rebuilt.toString().getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
    }

    private int countTempFiles() throws IOException {
        try (var stream = Files.list(tempDir)) {
            return (int) stream.filter(path -> path.getFileName().toString()
                    .startsWith("snapshots") && path.getFileName().toString()
                    .endsWith(".tmp")).count();
        }
    }
}
