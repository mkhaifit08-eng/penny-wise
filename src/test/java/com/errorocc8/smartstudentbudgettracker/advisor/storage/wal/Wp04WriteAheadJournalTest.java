package com.errorocc8.smartstudentbudgettracker.advisor.storage.wal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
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

/**
 * WP04-03E tests: WAL framing, CRC32C, byte-length validation, LF
 * terminator, record lifecycle, torn-tail preservation and degraded mode,
 * idempotent-recovery rules.
 */
class Wp04WriteAheadJournalTest {

    @TempDir
    Path tempDir;

    private static final String PAYLOAD = "2|ASM-1|SNAP-1|record|line";

    private WriteAheadJournal newJournal(String name) {
        return new WriteAheadJournal(tempDir.resolve(name),
                tempDir.resolve(name + ".lock"));
    }

    /**
     * Returns the stored checksum field of the last journal line (the 7th
     * header field) — the same value the journal computed at append time.
     * Recomputing with a private scanner would duplicate the framing logic
     * under test.
     */
    private String checksumOfLastLine(Path journalFile) throws IOException {
        List<String> lines = Files.readAllLines(journalFile);
        String last = lines.get(lines.size() - 1);
        int delimiterCount = 0;
        boolean escaped = false;
        int startOfChecksum = -1;
        for (int i = 0; i < last.length(); i++) {
            char c = last.charAt(i);
            if (c == '\\' && !escaped) {
                escaped = true;
                continue;
            }
            if (escaped) {
                escaped = false;
                continue;
            }
            if (c == '|') {
                delimiterCount++;
                if (delimiterCount == 6) {
                    startOfChecksum = i + 1;
                }
                if (delimiterCount == 7) {
                    return last.substring(startOfChecksum, i);
                }
            }
        }
        throw new IllegalStateException("Test helper: malformed journal line.");
    }

    /**
     * Appends a valid seed record to the named journal and then appends the
     * given raw damaged line. Callers must not have already appended a
     * record to this journal (the seed here is the only valid record).
     */
    private void appendCorruptedTrailingRecord(WriteAheadJournal journal, String name,
            String line) throws IOException {
        journal.append(1, 1, WriteAheadJournal.TYPE_PREPARED, PAYLOAD);
        Files.write(tempDir.resolve(name), line.getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.APPEND);
    }

    @Test
    void appendsAndScansValidPreparedCommittedCompletedSequence() throws IOException {
        WriteAheadJournal journal = newJournal("journal.txt");
        journal.append(1, 1, WriteAheadJournal.TYPE_PREPARED, PAYLOAD);
        String preparedChecksum = checksumOfLastLine(tempDir.resolve("journal.txt"));
        journal.append(2, 1, WriteAheadJournal.TYPE_COMMITTED, "1|" + preparedChecksum);
        String committedChecksum = checksumOfLastLine(tempDir.resolve("journal.txt"));
        journal.append(3, 1, WriteAheadJournal.TYPE_COMPLETED, "2|" + committedChecksum);

        WriteAheadJournal.JournalScan scan = journal.scan();
        assertEquals(3, scan.getRecords().length);
        assertEquals(WriteAheadJournal.TYPE_PREPARED, scan.getRecords()[0].getRecordType());
        assertEquals(PAYLOAD, scan.getRecords()[0].getPayload());
        assertEquals(1, scan.getCommittedSequenceOrder().length);
        assertFalse(journal.isDegraded());
        assertNull(scan.getDegradedReason());
    }

    @Test
    void writtenFileUsesApprovedHeaderShapeAndLfTerminators() throws IOException {
        WriteAheadJournal journal = newJournal("j.txt");
        journal.append(1, 1, WriteAheadJournal.TYPE_PREPARED, PAYLOAD);
        String content = Files.readString(tempDir.resolve("j.txt"));
        assertTrue(content.startsWith("F3WAL|1|1|1|PREPARED|"));
        assertTrue(content.endsWith("\n"));
        assertFalse(content.contains("\r"));
        // The 7th field is the CRC32C: 8 lowercase hex digits, read from the
        // stored line (the checksum field between the 6th and 7th delimiters).
        String storedChecksum = checksumOfLastLine(tempDir.resolve("j.txt"));
        assertTrue(storedChecksum.matches("[0-9a-f]{8}"));
        assertTrue(content.contains("|" + storedChecksum + "|"));
    }

    @Test
    void degradedModeBlocksFurtherAppends() throws IOException {
        WriteAheadJournal journal = newJournal("j.txt");
        journal.append(1, 1, WriteAheadJournal.TYPE_PREPARED, PAYLOAD);
        // Corrupt the tail: append a torn line without LF.
        Files.write(tempDir.resolve("j.txt"),
                "F3WAL|1|2|1|COMMITTED|5|deadbeef|abc".getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.APPEND);
        WriteAheadJournal.JournalScan scan = journal.scan();
        assertTrue(journal.isDegraded());
        assertTrue(scan.getTornTailText() != null);
        // The valid prefix remains recoverable.
        assertEquals(1, scan.getRecords().length);
        assertThrows(IllegalStateException.class,
                () -> journal.append(2, 1, WriteAheadJournal.TYPE_COMMITTED, "x"));
    }

    @Test
    void checksumMismatchOnTrailingRecordDegrades() throws IOException {
        WriteAheadJournal journal = newJournal("j.txt");
        appendCorruptedTrailingRecord(journal, "j.txt",
                "F3WAL|1|2|1|COMMITTED|5|deadbeef|abcde\n");
        journal.scan();
        assertTrue(journal.isDegraded());
    }

    @Test
    void lengthMismatchOnTrailingRecordDegrades() throws IOException {
        WriteAheadJournal journal = newJournal("j.txt");
        appendCorruptedTrailingRecord(journal, "j.txt",
                "F3WAL|1|2|1|COMMITTED|999|be5af7f2|abcde\n");
        journal.scan();
        assertTrue(journal.isDegraded());
    }

    @Test
    void corruptionBeforeTheTailFailsClosed() throws IOException {
        WriteAheadJournal journal = newJournal("j.txt");
        journal.append(1, 1, WriteAheadJournal.TYPE_PREPARED, PAYLOAD);
        String preparedChecksum = checksumOfLastLine(tempDir.resolve("j.txt"));
        journal.append(2, 1, WriteAheadJournal.TYPE_COMMITTED, "1|" + preparedChecksum);
        // Corrupt record 1 in place (not the tail): rewrite its checksum.
        String content = Files.readString(tempDir.resolve("j.txt"));
        String corrupted = content.replaceFirst("PREPARED\\|\\d+\\|[0-9a-f]{8}",
                "PREPARED|17|00000000");
        Files.writeString(tempDir.resolve("j.txt"), corrupted);
        WriteAheadJournal scanner = newJournal("j.txt");
        assertThrows(IllegalStateException.class, () -> scanner.scan());
    }

    @Test
    void sequenceGapFailsClosed() throws IOException {
        WriteAheadJournal journal = newJournal("j.txt");
        journal.append(1, 1, WriteAheadJournal.TYPE_PREPARED, PAYLOAD);
        // Sequence 3 next: gap of one. The record is well-formed, so this is
        // a schema violation, not a torn tail: fail closed.
        String payloadEscaped = "x";
        java.util.zip.CRC32C crc = new java.util.zip.CRC32C();
        String prefix = "F3WAL|1|3|3|PREPARED|1|";
        crc.update((prefix + payloadEscaped).getBytes(StandardCharsets.UTF_8));
        String line = prefix + String.format("%08x", crc.getValue()) + "|"
                + payloadEscaped + "\n";
        Files.write(tempDir.resolve("j.txt"), line.getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.APPEND);
        WriteAheadJournal scanner = newJournal("j.txt");
        assertThrows(IllegalStateException.class, () -> scanner.scan());
    }

    @Test
    void committedWithoutPreparedFailsClosed() throws IOException {
        WriteAheadJournal journal = newJournal("j.txt");
        journal.append(1, 7, WriteAheadJournal.TYPE_COMMITTED, "1|00000000");
        WriteAheadJournal scanner = newJournal("j.txt");
        assertThrows(IllegalStateException.class, () -> scanner.scan());
    }

    @Test
    void preparedWithoutCommittedIsNeverReplayedButLaterTransactionsRemainRecoverable()
            throws IOException {
        WriteAheadJournal journal = newJournal("j.txt");
        journal.append(1, 1, WriteAheadJournal.TYPE_PREPARED, PAYLOAD);
        // A later transaction completes normally.
        journal.append(2, 2, WriteAheadJournal.TYPE_PREPARED, "second");
        String checksum = checksumOfLastLine(tempDir.resolve("j.txt"));
        journal.append(3, 2, WriteAheadJournal.TYPE_COMMITTED, "2|" + checksum);

        WriteAheadJournal.JournalScan scan = journal.scan();
        assertEquals(3, scan.getRecords().length);
        assertFalse(journal.isDegraded());
        // Only transaction 2 is committed: replay order contains only it.
        // The COMMITTED record's journal sequence is 3 (the uncommitted
        // transaction's PREPARED occupies sequence 2).
        assertEquals(1, scan.getCommittedSequenceOrder().length);
        assertEquals(3, scan.getCommittedSequenceOrder()[0]);
    }

    @Test
    void duplicatePreparedFailsClosed() throws IOException {
        WriteAheadJournal journal = newJournal("j.txt");
        journal.append(1, 1, WriteAheadJournal.TYPE_PREPARED, PAYLOAD);
        // Same transactionID, new sequence — duplicate PREPARED.
        journal.append(2, 1, WriteAheadJournal.TYPE_PREPARED, PAYLOAD);
        WriteAheadJournal scanner = newJournal("j.txt");
        assertThrows(IllegalStateException.class, () -> scanner.scan());
    }

    @Test
    void missingJournalScansAsEmpty() throws IOException {
        WriteAheadJournal journal = newJournal("never-created.txt");
        WriteAheadJournal.JournalScan scan = journal.scan();
        assertEquals(0, scan.getRecords().length);
        assertFalse(journal.isDegraded());
    }

    @Test
    void carriageReturnInsideRecordDegrades() throws IOException {
        WriteAheadJournal journal = newJournal("j.txt");
        // The helper seeds record 1; this test only adds the damaged tail.
        appendCorruptedTrailingRecord(journal, "j.txt",
                "F3WAL|1|2|1|COMMIT\rTED|5|deadbeef|abcde");
        journal.scan();
        assertTrue(journal.isDegraded());
    }

    @Test
    void invalidEscapeInTrailingPayloadDegrades() throws IOException {
        WriteAheadJournal journal = newJournal("j.txt");
        // Invalid escape \q inside the payload; framing otherwise valid.
        appendCorruptedTrailingRecord(journal, "j.txt",
                "F3WAL|1|2|1|PREPARED|2|00000000|ab\\qcd\n");
        journal.scan();
        assertTrue(journal.isDegraded());
    }

    @Test
    void malformedUtf8InTrailingPayloadDegrades() throws IOException {
        WriteAheadJournal journal = newJournal("j.txt");
        journal.append(1, 1, WriteAheadJournal.TYPE_PREPARED, PAYLOAD);
        // Raw invalid UTF-8 continuation byte appended as the trailing record.
        byte[] bad = {(byte) 0xC3, (byte) 0x28, '\n'};
        Files.write(tempDir.resolve("j.txt"), bad,
                StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.APPEND);
        journal.scan();
        assertTrue(journal.isDegraded());
    }
}
