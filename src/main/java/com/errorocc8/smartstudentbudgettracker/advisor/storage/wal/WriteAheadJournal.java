package com.errorocc8.smartstudentbudgettracker.advisor.storage.wal;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.zip.CRC32C;

/**
 * The append-only write-ahead journal for assessment/snapshot transactions
 * (WP04-03E, D-7 CLOSED): printable UTF-8 framing, single writer, torn-tail
 * preservation with read-only degraded mode, idempotent recovery.
 *
 * <p>Record layout — one physical line per record, LF-terminated:</p>
 * <pre>
 * F3WAL|1|sequence|transactionID|recordType|payloadByteLength|CRC32C|payload
 * </pre>
 *
 * <p>D-7 canonical write procedure: the payload is encoded as one escaped
 * field using the {@code TxtRecordCodec} rules; {@code payloadByteLength}
 * is the UTF-8 byte length of those exact escaped payload bytes; the
 * canonical header prefix
 * {@code F3WAL|1|sequence|transactionID|recordType|payloadByteLength|}
 * is concatenated with the escaped payload bytes and the CRC32C is computed
 * over that byte sequence (checksum field and LF excluded from the input).
 * The LF terminator is excluded from both the length and the CRC input.</p>
 *
 * <p>Record types: PREPARED (complete transaction payload), COMMITTED
 * (references its PREPARED sequence and checksum), COMPLETED (references
 * its COMMITTED sequence and checksum). COMMITTED is the durable commit
 * point. No ABORTED type. A torn or corrupted trailing record is preserved
 * and the journal enters read-only degraded mode; no automatic truncation,
 * repair or compaction ever occurs.</p>
 */
public final class WriteAheadJournal {

    /** Approved header literal and journal schema version. */
    public static final String HEADER_MAGIC = "F3WAL";
    public static final int SCHEMA_VERSION = 1;
    public static final String TYPE_PREPARED = "PREPARED";
    public static final String TYPE_COMMITTED = "COMMITTED";
    public static final String TYPE_COMPLETED = "COMPLETED";

    private static final Object JVM_MONITOR = new Object();

    private final Path journalFile;
    private final Path lockFile;
    private boolean degraded;
    private String degradedReason;

    /**
     * Creates a journal bound to the given journal and lock files.
     *
     * <p>All journal reads, appends, and durability forces are serialized
     * through a two-layer exclusive lock (JVM class-level monitor plus OS
     * {@link FileLock} on {@code lockFile}, G-20).</p>
     */
    public WriteAheadJournal(Path journalFile, Path lockFile) {
        if (journalFile == null || lockFile == null) {
            throw new IllegalArgumentException("journalFile and lockFile are required.");
        }
        if (journalFile.toAbsolutePath().normalize().equals(lockFile.toAbsolutePath().normalize())) {
            throw new IllegalArgumentException("lockFile must be distinct from journalFile.");
        }
        // Store canonical (absolute, normalized) forms. A lock path carrying
        // a non-normalized segment (e.g. "nested/../f3_...lock") opens
        // correctly on Windows but races directory creation on POSIX, where
        // FileChannel.open resolves ".." after the parent exists check and
        // can raise NoSuchFileException under concurrency (PKG-04.4 native
        // verification finding). Canonicalization preserves lock identity:
        // nested/../X and X denote the same file on every filesystem.
        this.journalFile = journalFile.toAbsolutePath().normalize();
        this.lockFile = lockFile.toAbsolutePath().normalize();
    }

    public Path getJournalFile() {
        return journalFile;
    }

    public Path getLockFile() {
        return lockFile;
    }

    /** @return true when the journal is in read-only degraded mode */
    public boolean isDegraded() {
        synchronized (JVM_MONITOR) {
            return degraded;
        }
    }

    /** @return the reason the journal entered degraded mode, or null */
    public String getDegradedReason() {
        synchronized (JVM_MONITOR) {
            return degradedReason;
        }
    }

    /**
     * Appends one record and forces it to durable storage inside the dual
     * exclusive lock ({@code JVM_MONITOR} + OS {@link FileLock} on {@code lockFile}).
     *
     * @param sequence the record's 1-based journal sequence
     * @param transactionID the transaction identity (the PREPARED sequence)
     * @param recordType PREPARED, COMMITTED or COMPLETED
     * @param payload the decoded logical payload; encoded per the codec
     * @throws IllegalStateException when the journal is degraded, or a
     *         durability failure occurs (the record is not treated as
     *         written)
     */
    public void append(long sequence, long transactionID, String recordType, String payload) {
        synchronized (JVM_MONITOR) {
            if (degraded) {
                throw new IllegalStateException("Journal is in read-only degraded mode: "
                        + degradedReason);
            }
            String escapedPayload = com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec
                    .encodeRecord(new String[] {payload});
            byte[] payloadBytes = escapedPayload.getBytes(StandardCharsets.UTF_8);
            String prefix = HEADER_MAGIC + "|" + SCHEMA_VERSION + "|" + sequence + "|"
                    + transactionID + "|" + recordType + "|" + payloadBytes.length + "|";
            byte[] crcInput = concat(prefix.getBytes(StandardCharsets.UTF_8), payloadBytes);
            String checksum = formatCrc(crc32c(crcInput));
            String line = prefix + checksum + "|" + escapedPayload + "\n";
            try {
                ensureParentDirectory(lockFile);
                ensureParentDirectory(journalFile);
                try (FileChannel lockChannel = FileChannel.open(lockFile,
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                        FileLock ignoredLock = lockChannel.lock()) {
                    byte[] bytes = line.getBytes(StandardCharsets.UTF_8);
                    ByteBuffer buffer = ByteBuffer.wrap(bytes);
                    try (FileChannel journalChannel = FileChannel.open(journalFile,
                            StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                            StandardOpenOption.APPEND)) {
                        while (buffer.hasRemaining()) {
                            journalChannel.write(buffer);
                        }
                        journalChannel.force(true);
                    }
                }
            } catch (IOException exception) {
                // No false success: a record whose durable write fails is not
                // treated as written.
                throw new IllegalStateException("Journal append failed; the record was not"
                        + " durably written.", exception);
            }
        }
    }

    /** Forces journal contents and metadata to durable storage inside the dual lock. */
    public void force() throws IOException {
        synchronized (JVM_MONITOR) {
            ensureParentDirectory(lockFile);
            try (FileChannel lockChannel = FileChannel.open(lockFile,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    FileLock ignoredLock = lockChannel.lock()) {
                try (FileChannel channel = FileChannel.open(
                        journalFile, StandardOpenOption.WRITE)) {
                    channel.force(true);
                }
            }
        }
    }

    /**
     * Scans the journal inside the dual exclusive lock, validating every
     * record's framing and returning the parsed records. A torn or corrupted
     * <strong>trailing</strong> record is preserved (its raw text is carried
     * in the result) and the journal enters read-only degraded mode; corruption
     * before the tail fails closed. Missing file returns an empty scan without
     * creating the journal or lock file (creation is the first write's
     * responsibility).
     *
     * @throws IOException when the journal path exists but is not a regular
     *         file, or when reading/locking fails
     * @throws IllegalStateException on mid-file corruption or a schema
     *         violation (fail closed)
     */
    public JournalScan scan() throws IOException {
        synchronized (JVM_MONITOR) {
            JournalScan scan = new JournalScan();
            if (!Files.exists(journalFile) && !Files.exists(lockFile)) {
                return scan;
            }
            ensureParentDirectory(lockFile);
            try (FileChannel lockChannel = FileChannel.open(lockFile,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    FileLock ignoredLock = lockChannel.lock()) {
                if (!Files.exists(journalFile)) {
                    return scan;
                }
                if (!Files.isRegularFile(journalFile)) {
                    throw new IOException("Journal path exists but is not a regular file: "
                            + journalFile);
                }
                byte[] raw = Files.readAllBytes(journalFile);
                return scanRawBytes(scan, raw);
            }
        }
    }

    private JournalScan scanRawBytes(JournalScan scan, byte[] raw) {
        int recordStart = 0;
        long expectedSequence = 1;
        // Plain-array bookkeeping with separate counters (no Collections).
        long[] preparedTxnIds = new long[16];
        String[] preparedChecksumValues = new String[16];
        int preparedCount = 0;
        long[] committedTxnIds = new long[16];
        int committedCount = 0;
        long[] completedTxnIds = new long[16];
        int completedCount = 0;
        int i = 0;
        while (i < raw.length) {
            // Find the LF terminator for this record span.
            int lf = -1;
            for (int j = i; j < raw.length; j++) {
                if (raw[j] == '\n') {
                    lf = j;
                    break;
                }
                if (raw[j] == '\r') {
                    return tornTail(scan, raw, recordStart,
                            "Carriage return inside journal record (invalid framing).");
                }
            }
            if (lf < 0) {
                return tornTail(scan, raw, recordStart,
                        "Final journal line has no LF terminator.");
            }
            int recordEnd = lf; // exclusive of LF
            String recordText = new String(raw, recordStart, recordEnd - recordStart,
                    StandardCharsets.UTF_8);
            String[] fields = splitTopLevel(recordText);
            if (fields.length != 8) {
                return tornTail(scan, raw, recordStart,
                        "Record header does not have 8 fields.");
            }
            if (!HEADER_MAGIC.equals(fields[0]) || !Integer.toString(SCHEMA_VERSION)
                    .equals(fields[1])) {
                return tornTail(scan, raw, recordStart,
                        "Record header magic or schema version mismatch.");
            }
            long sequence;
            long transactionID;
            long declaredLength;
            try {
                sequence = Long.parseLong(fields[2]);
                transactionID = Long.parseLong(fields[3]);
                declaredLength = Long.parseLong(fields[5]);
            } catch (NumberFormatException exception) {
                return tornTail(scan, raw, recordStart,
                        "Record header contains a non-numeric field.");
            }
            if (sequence != expectedSequence) {
                // A well-formed record with a wrong sequence is a schema
                // violation, not framing damage: fail closed regardless of
                // position.
                throw new IllegalStateException("Journal sequence gap or regression at "
                        + sequence + " (expected " + expectedSequence + "): fail closed.");
            }
            String recordType = fields[4];
            if (!TYPE_PREPARED.equals(recordType) && !TYPE_COMMITTED.equals(recordType)
                    && !TYPE_COMPLETED.equals(recordType)) {
                throw new IllegalStateException(
                        "Unknown journal record type: " + recordType + " (fail closed).");
            }
            // Exact escaped payload byte length: from after the 7th
            // delimiter to the LF.
            int payloadStart = computePayloadStart(raw, recordStart, lf);
            if (payloadStart < 0) {
                return tornTail(scan, raw, recordStart, "Record header is incomplete.");
            }
            byte[] payloadBytes = new byte[lf - payloadStart];
            System.arraycopy(raw, payloadStart, payloadBytes, 0, payloadBytes.length);
            if (payloadBytes.length != declaredLength) {
                if (isLastRecord(raw, recordStart)) {
                    return tornTail(scan, raw, recordStart,
                            "Declared payload length " + declaredLength + " does not match"
                                    + " actual " + payloadBytes.length + ".");
                }
                throw new IllegalStateException("Payload length mismatch at sequence "
                        + sequence + ": fail closed.");
            }
            // CRC over canonical header prefix + exact escaped payload bytes.
            String canonicalPrefix = HEADER_MAGIC + "|" + SCHEMA_VERSION + "|" + sequence
                    + "|" + transactionID + "|" + recordType + "|" + declaredLength + "|";
            byte[] crcInput = concat(canonicalPrefix.getBytes(StandardCharsets.UTF_8),
                    payloadBytes);
            String recomputed = formatCrc(crc32c(crcInput));
            if (!recomputed.equals(fields[6])) {
                if (isLastRecord(raw, recordStart)) {
                    return tornTail(scan, raw, recordStart,
                            "CRC32C mismatch (stored " + fields[6] + ", recomputed "
                                    + recomputed + ").");
                }
                throw new IllegalStateException("CRC32C mismatch at sequence " + sequence
                        + ": fail closed.");
            }
            // Byte framing is valid: decode the payload with the codec only now.
            String decodedPayload;
            try {
                String[] payloadFields =
                        com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec
                                .decodeRecord(new String(payloadBytes,
                                        StandardCharsets.UTF_8));
                decodedPayload = payloadFields.length == 1 ? payloadFields[0]
                        : new String(payloadBytes, StandardCharsets.UTF_8);
            } catch (com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException exception) {
                if (isLastRecord(raw, recordStart)) {
                    return tornTail(scan, raw, recordStart,
                            "Payload contains an invalid escape sequence.");
                }
                throw new IllegalStateException("Payload escape error at sequence "
                        + sequence + ": fail closed.", exception);
            }
            // Lifecycle and identity validation.
            if (TYPE_PREPARED.equals(recordType)) {
                if (transactionID != sequence) {
                    throw new IllegalStateException("PREPARED transactionID " + transactionID
                            + " must equal its sequence " + sequence + ": fail closed.");
                }
                if (containsTransaction(preparedTxnIds, preparedCount, transactionID)) {
                    throw new IllegalStateException("Duplicate PREPARED for transaction "
                            + transactionID + ": fail closed.");
                }
                if (preparedCount == preparedTxnIds.length) {
                    preparedTxnIds = appendLong(preparedTxnIds, preparedCount, transactionID);
                    preparedChecksumValues = growStringArray(preparedChecksumValues,
                            preparedCount);
                }
                preparedTxnIds[preparedCount] = transactionID;
                preparedChecksumValues[preparedCount] = fields[6];
                preparedCount++;
            } else if (TYPE_COMMITTED.equals(recordType)) {
                if (!containsTransaction(preparedTxnIds, preparedCount, transactionID)) {
                    throw new IllegalStateException("COMMITTED for transaction "
                            + transactionID + " without PREPARED: fail closed.");
                }
                if (containsTransaction(committedTxnIds, committedCount, transactionID)) {
                    throw new IllegalStateException("Duplicate COMMITTED for transaction "
                            + transactionID + ": fail closed.");
                }
                verifyReference(decodedPayload, transactionID, TYPE_PREPARED,
                        preparedTxnIds, preparedChecksumValues, preparedCount);
                if (committedCount == committedTxnIds.length) {
                    committedTxnIds = appendLong(committedTxnIds, committedCount,
                            transactionID);
                }
                committedTxnIds[committedCount] = transactionID;
                committedCount++;
                scan.addCommittedSequence(sequence);
            } else {
                if (!containsTransaction(committedTxnIds, committedCount, transactionID)) {
                    throw new IllegalStateException("COMPLETED for transaction "
                            + transactionID + " without COMMITTED: fail closed.");
                }
                if (containsTransaction(completedTxnIds, completedCount, transactionID)) {
                    throw new IllegalStateException("Duplicate COMPLETED for transaction "
                            + transactionID + ": fail closed.");
                }
                verifyReference(decodedPayload, transactionID, TYPE_COMMITTED,
                        preparedTxnIds, preparedChecksumValues, preparedCount);
                if (completedCount == completedTxnIds.length) {
                    completedTxnIds = appendLong(completedTxnIds, completedCount,
                            transactionID);
                }
                completedTxnIds[completedCount] = transactionID;
                completedCount++;
            }
            JournalRecord record = new JournalRecord(sequence, transactionID, recordType,
                    decodedPayload, fields[6]);
            scan.addRecord(record);
            expectedSequence++;
            i = lf + 1;
            recordStart = i;
        }
        return scan;
    }

    /** Holds the outcome of a journal scan. */
    public static final class JournalScan {
        private JournalRecord[] records = new JournalRecord[16];
        private int recordCount = 0;
        private long[] committedSequenceOrder = new long[16];
        private int committedSequenceCount = 0;
        String degradedReason;
        String tornTailText;

        void addRecord(JournalRecord record) {
            if (recordCount == records.length) {
                JournalRecord[] grown = new JournalRecord[records.length
                        + (records.length >> 1) + 1];
                System.arraycopy(records, 0, grown, 0, recordCount);
                records = grown;
            }
            records[recordCount++] = record;
        }

        void addCommittedSequence(long sequence) {
            if (committedSequenceCount == committedSequenceOrder.length) {
                long[] grown = new long[committedSequenceOrder.length
                        + (committedSequenceOrder.length >> 1) + 1];
                System.arraycopy(committedSequenceOrder, 0, grown, 0,
                        committedSequenceCount);
                committedSequenceOrder = grown;
            }
            committedSequenceOrder[committedSequenceCount++] = sequence;
        }

        /** @return the parsed records in journal order */
        public JournalRecord[] getRecords() {
            JournalRecord[] copy = new JournalRecord[recordCount];
            System.arraycopy(records, 0, copy, 0, recordCount);
            return copy;
        }

        /** @return COMMITTED sequences in journal order */
        public long[] getCommittedSequenceOrder() {
            long[] copy = new long[committedSequenceCount];
            System.arraycopy(committedSequenceOrder, 0, copy, 0, committedSequenceCount);
            return copy;
        }

        /** @return the degraded-mode reason, or null when the scan is clean */
        public String getDegradedReason() {
            return degradedReason;
        }

        /** @return the raw preserved torn-tail text, or null when clean */
        public String getTornTailText() {
            return tornTailText;
        }
    }

    /** One parsed journal record. */
    public static final class JournalRecord {
        private final long sequence;
        private final long transactionID;
        private final String recordType;
        private final String payload;
        private final String checksum;

        JournalRecord(long sequence, long transactionID, String recordType,
                String payload, String checksum) {
            this.sequence = sequence;
            this.transactionID = transactionID;
            this.recordType = recordType;
            this.payload = payload;
            this.checksum = checksum;
        }

        public long getSequence() {
            return sequence;
        }

        public long getTransactionID() {
            return transactionID;
        }

        public String getRecordType() {
            return recordType;
        }

        public String getPayload() {
            return payload;
        }

        public String getChecksum() {
            return checksum;
        }
    }

    private JournalScan tornTail(JournalScan scan, byte[] raw, int recordStart,
            String reason) {
        // Preserve the raw damaged tail text verbatim; never truncate.
        String tail = new String(raw, recordStart, raw.length - recordStart,
                StandardCharsets.UTF_8);
        scan.degradedReason = reason;
        scan.tornTailText = tail;
        this.degraded = true;
        this.degradedReason = reason;
        return scan;
    }

    private boolean isLastRecord(byte[] raw, int recordStart) {
        // A record is the last one when no further LF terminator exists
        // after its own terminating LF. The current record's LF is found
        // first; the search then continues after it.
        int lf = -1;
        for (int j = recordStart; j < raw.length; j++) {
            if (raw[j] == '\n') {
                lf = j;
                break;
            }
        }
        if (lf < 0) {
            return true;
        }
        for (int j = lf + 1; j < raw.length; j++) {
            if (raw[j] == '\n') {
                return false;
            }
        }
        return true;
    }

    /** Grows a plain String array via System.arraycopy. */
    private static String[] growStringArray(String[] array, int count) {
        String[] grown = new String[array.length + (array.length >> 1) + 1];
        System.arraycopy(array, 0, grown, 0, count);
        return grown;
    }

    /** Appends to a growable plain long array via System.arraycopy. */
    private static long[] appendLong(long[] array, int count, long value) {
        if (count == array.length) {
            long[] grown = new long[array.length + (array.length >> 1) + 1];
            System.arraycopy(array, 0, grown, 0, count);
            return grown;
        }
        return array;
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

    private void verifyReference(String decodedPayload, long transactionID,
            String expectedType, long[] preparedTxnIds, String[] preparedChecksumValues,
            int preparedCount) throws IllegalStateException {
        String[] parts = decodedPayload.split("\\|");
        if (parts.length != 2) {
            throw new IllegalStateException("Reference payload must be "
                    + "<sequence>|<checksum>: fail closed (transaction " + transactionID
                    + ").");
        }
        long referencedSequence;
        try {
            referencedSequence = Long.parseLong(parts[0]);
        } catch (NumberFormatException exception) {
            throw new IllegalStateException("Reference payload sequence is not numeric"
                    + " (fail closed).", exception);
        }
        if (TYPE_PREPARED.equals(expectedType)) {
            String expectedChecksum = null;
            for (int i = 0; i < preparedCount; i++) {
                if (preparedTxnIds[i] == transactionID) {
                    expectedChecksum = preparedChecksumValues[i];
                    break;
                }
            }
            if (expectedChecksum == null || !expectedChecksum.equals(parts[1])) {
                throw new IllegalStateException("COMMITTED reference checksum does not"
                        + " match the PREPARED record (fail closed).");
            }
        }
    }

    /**
     * Whether the character at {@code index} is escaped: preceded by an odd
     * number of consecutive backslashes — the same parity semantics the
     * codec's parser uses, so escaped-backslash-then-pipe sequences
     * (e.g. the encoded form of {@code \\|}) are handled correctly.
     */
    private static boolean isEscapedAt(String text, int index) {
        int backslashes = 0;
        int scan = index - 1;
        while (scan >= 0 && text.charAt(scan) == '\\') {
            backslashes++;
            scan--;
        }
        return backslashes % 2 == 1;
    }

    /** Byte offset of the payload: after the 7th top-level delimiter. */
    private int computePayloadStart(byte[] raw, int recordStart, int lf) {
        String recordText = new String(raw, recordStart, lf - recordStart,
                StandardCharsets.UTF_8);
        int delimiters = 0;
        for (int i = 0; i < recordText.length(); i++) {
            char c = recordText.charAt(i);
            if (c == '|' && !isEscapedAt(recordText, i)) {
                delimiters++;
                if (delimiters == 7) {
                    // '|' and '\' are single-byte in UTF-8, so the char
                    // offset maps directly onto the byte offset.
                    return recordStart + i + 1;
                }
            }
        }
        return -1;
    }

    /** Splits the record on top-level unescaped delimiters (no decode). */
    private String[] splitTopLevel(String recordText) {
        // Count unescaped delimiters first to size the plain array.
        int delimiterCount = 0;
        for (int i = 0; i < recordText.length(); i++) {
            char c = recordText.charAt(i);
            if (c == '|' && !isEscapedAt(recordText, i)) {
                delimiterCount++;
            }
        }
        String[] fields = new String[delimiterCount + 1];
        StringBuilder current = new StringBuilder();
        int fieldIndex = 0;
        for (int i = 0; i < recordText.length(); i++) {
            char c = recordText.charAt(i);
            if (c == '|' && !isEscapedAt(recordText, i)) {
                fields[fieldIndex++] = current.toString();
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        fields[fieldIndex] = current.toString();
        return fields;
    }

    private long crc32c(byte[] data) {
        CRC32C crc = new CRC32C();
        crc.update(data);
        return crc.getValue();
    }

    private String formatCrc(long value) {
        return String.format("%08x", value);
    }

    private static void ensureParentDirectory(Path path) throws IOException {
        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
    }

    private byte[] concat(byte[] first, byte[] second) {
        byte[] combined = new byte[first.length + second.length];
        System.arraycopy(first, 0, combined, 0, first.length);
        System.arraycopy(second, 0, combined, first.length, second.length);
        return combined;
    }
}
