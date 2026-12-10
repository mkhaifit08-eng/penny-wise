package com.errorocc8.smartstudentbudgettracker.advisor.insight;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.Arrays;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec;

/**
 * Persists insight records to the project's approved TXT conventions
 * (work order A7): {@code data/f3_insights.txt} with schema
 * {@code #F3_INSIGHTS|schemaVersion=1}, dual locking (JVM monitor + OS file
 * lock on a sibling {@code .lock} file), atomic temp-file replacement for
 * rewrites and {@code force(true)} durability.
 *
 * <p>ID discipline (C-4 compliant): InsightIDs are F3-local UUID strings
 * supplied by the caller (same pattern as WP09 session IDs); this service
 * never touches {@code id_counters.txt} or any shared counter.</p>
 *
 * <p>Schema: one pipe-delimited record per insight with the §13.3 core
 * fields (InsightID, InsightFamilyID, PreviousInsightID, OccurrenceNumber,
 * LifecycleStatus, Severity, TriggerTimestamp, EvidenceReference); the
 * fingerprint components are persisted as their deterministic family id plus
 * the components encoded in the record. History arrays are rebuildable from
 * the lifecycle records.</p>
 */
public final class InsightPersistenceService {

    /** Default insight persistence path (F3-owned data directory). */
    // PKG-04.3 WP04.3-B (B-01): lazy resolution (no eager AppPaths static).
    public static Path defaultInsightsPath() {
        return com.errorocc8.smartstudentbudgettracker.service.AppPaths.data("f3_insights.txt");
    }
    /** Entity name for the TXT header. */
    public static final String ENTITY_NAME = "F3_INSIGHTS";
    /** Schema version. */
    public static final int SCHEMA_VERSION = 1;

    private static final Object JVM_MONITOR = new Object();

    private final Path insightsPath;
    private final Path lockPath;

    public InsightPersistenceService() {
        this(defaultInsightsPath());
    }

    public InsightPersistenceService(Path insightsPath) {
        if (insightsPath == null) {
            throw new IllegalArgumentException("insightsPath must not be null.");
        }
        this.insightsPath = insightsPath;
        Path fileName = insightsPath.getFileName();
        this.lockPath = insightsPath.resolveSibling(
                (fileName != null ? fileName : "f3_insights.txt") + ".lock");
    }

    /** @return the insight persistence path */
    public Path getInsightsPath() {
        return insightsPath;
    }

    /**
     * Persists all records atomically (full-file rewrite via a temp file and
     * atomic move, dual-locked).
     *
     * @param records the records to persist (all retained records)
     * @throws IOException on write failure
     * @throws PersistenceFormatException on codec failure
     */
    public void persistAll(InsightRecord[] records)
            throws IOException, PersistenceFormatException {
        if (records == null) {
            throw new IllegalArgumentException("records must not be null.");
        }
        String header = TxtRecordCodec.encodeHeader(ENTITY_NAME, SCHEMA_VERSION);
        StringBuilder payload = new StringBuilder(header + "\n");
        for (InsightRecord record : records) {
            payload.append(TxtRecordCodec.encodeRecord(new String[] {
                    record.getInsightId(),
                    record.getInsightFamilyId(),
                    record.getPreviousInsightId() == null
                            ? "" : record.getPreviousInsightId(),
                    String.valueOf(record.getOccurrenceNumber()),
                    record.getFingerprint().getCategory().name(),
                    record.getFingerprint().getTriggerType().name(),
                    record.getFingerprint().getTriggerDefinition(),
                    record.getFingerprint().getAffectedEntity(),
                    record.getFingerprint().getMetricCondition(),
                    record.getTriggerTimestamp().toString(),
                    record.getEvidenceReference(),
                    record.getLifecycle().name(),
                    record.getSeverity().name(),
                    record.getResolutionTimestamp() == null
                            ? "" : record.getResolutionTimestamp().toString(),
                    record.getRecurrenceReason() == null
                            ? "" : record.getRecurrenceReason(),
                    // CR01-06: the ACTUAL severity history persists
                    // (timestamp@severity pairs), never synthesized
                    // from lifecycle transitions.
                    encodeSeverityHistory(record),
            })).append("\n");
        }
        synchronized (JVM_MONITOR) {
            Path parent = insightsPath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (FileChannel lockChannel = FileChannel.open(lockPath,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    FileLock ignored = lockChannel.lock()) {
                Path temp = insightsPath.resolveSibling(
                        insightsPath.getFileName() + ".tmp");
                byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
                ByteBuffer buffer = ByteBuffer.wrap(bytes);
                try (FileChannel channel = FileChannel.open(temp,
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                        StandardOpenOption.TRUNCATE_EXISTING)) {
                    while (buffer.hasRemaining()) {
                        channel.write(buffer);
                    }
                    channel.force(true);
                }
                Files.move(temp, insightsPath,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        }
    }

    /**
     * Loads all persisted insight records. Missing file → empty array;
     * malformed records fail closed with
     * {@code PersistenceFormatException} (never silently skipped).
     *
     * @return the loaded records
     * @throws IOException on read failure
     * @throws PersistenceFormatException on a malformed or unknown-schema file
     */
    public InsightRecord[] loadAll() throws IOException, PersistenceFormatException {
        synchronized (JVM_MONITOR) {
            if (!Files.exists(insightsPath)) {
                return new InsightRecord[0];
            }
            InsightRecord[] records = new InsightRecord[16];
            int count = 0;
            try (BufferedReader reader = Files.newBufferedReader(insightsPath,
                    StandardCharsets.UTF_8)) {
                TxtRecordCodec.validateHeader(reader.readLine(), ENTITY_NAME,
                        SCHEMA_VERSION);
                String line;
                while ((line = reader.readLine()) != null) {
                    if (line.isBlank()) {
                        continue;
                    }
                    String[] fields = TxtRecordCodec.decodeRecord(line);
                    InsightRecord record = toRecord(fields);
                    if (count == records.length) {
                        records = Arrays.copyOf(records, records.length * 2);
                    }
                    records[count++] = record;
                }
            }
            InsightRecord[] exact = new InsightRecord[count];
            System.arraycopy(records, 0, exact, 0, count);
            return exact;
        }
    }

    /**
     * Rebuilds a record from persisted fields. CR01-05: recurrence records
     * are reconstructed DIRECTLY from the persisted identity fields (family,
     * previous InsightID, occurrence number, recurrence reason) — never by
     * chaining through the firstOccurrence/recurrence factories, whose
     * terminal-previous-record precondition cannot hold during
     * deserialization. CR01-06: the persisted ACTUAL severity history is
     * restored verbatim. Malformed records fail closed with
     * PersistenceFormatException.
     */
    private InsightRecord toRecord(String[] fields)
            throws PersistenceFormatException {
        if (fields.length < 15) {
            throw new PersistenceFormatException(
                    "Malformed insight record: expected 15 fields, got "
                    + fields.length + ".");
        }
        try {
            TriggerFingerprint fingerprint = new TriggerFingerprint(
                    InsightCategory.valueOf(fields[4]),
                    InsightTriggerType.valueOf(fields[5]),
                    fields[6], fields[7], fields[8]);
            InsightLifecycle lifecycle = InsightLifecycle.valueOf(fields[11]);
            InsightSeverity severity = InsightSeverity.valueOf(fields[12]);
            Instant triggerTimestamp = Instant.parse(fields[9]);
            Instant resolutionTimestamp = fields[13].isBlank()
                    ? null : Instant.parse(fields[13]);
            String recurrenceReason = fields[14].isBlank()
                    ? null : fields[14];
            Instant[] severityStamps;
            InsightSeverity[] severityValues;
            if (fields.length >= 16 && !fields[15].isBlank()) {
                String[] pairs = fields[15].split("~");
                severityStamps = new Instant[pairs.length];
                severityValues = new InsightSeverity[pairs.length];
                for (int i = 0; i < pairs.length; i++) {
                    String[] pair = pairs[i].split("@", 2);
                    if (pair.length != 2) {
                        throw new PersistenceFormatException(
                                "Malformed severity-history pair in insight "
                                + fields[0] + ".");
                    }
                    severityStamps[i] = Instant.parse(pair[0]);
                    severityValues[i] = InsightSeverity.valueOf(pair[1]);
                }
            } else {
                severityStamps = new Instant[] {triggerTimestamp};
                severityValues = new InsightSeverity[] {severity};
            }
            int occurrence = Integer.parseInt(fields[3]);
            if (occurrence < 1) {
                throw new PersistenceFormatException(
                        "Malformed occurrence number in insight " + fields[0]
                        + ".");
            }
            if (occurrence > 1 && fields[2].isBlank()) {
                throw new PersistenceFormatException(
                        "Recurrence insight " + fields[0]
                        + " is missing its previous InsightID.");
            }
            if (occurrence == 1 && !fields[2].isBlank()) {
                throw new PersistenceFormatException(
                        "First-occurrence insight " + fields[0]
                        + " must not carry a previous InsightID.");
            }
            if (lifecycle == InsightLifecycle.RESOLVED
                    && resolutionTimestamp == null) {
                throw new PersistenceFormatException(
                        "Resolved insight " + fields[0]
                        + " is missing its resolution timestamp.");
            }
            return InsightRecord.restore(fields[0], fields[1],
                    fields[2].isBlank() ? null : fields[2], occurrence,
                    fingerprint, triggerTimestamp, fields[10], lifecycle,
                    severity, severityStamps, severityValues,
                    resolutionTimestamp, recurrenceReason);
        } catch (IllegalArgumentException exception) {
            throw new PersistenceFormatException(
                    "Malformed insight record: " + exception.getMessage(),
                    exception);
        }
    }

    /** Encodes the ACTUAL severity history as timestamp@value~... (CR01-06). */
    static String encodeSeverityHistory(InsightRecord record) {
        StringBuilder sb = new StringBuilder();
        Instant[] stamps = record.getSeverityTimestamps();
        InsightSeverity[] values = record.getSeverityValues();
        for (int i = 0; i < stamps.length; i++) {
            if (i > 0) {
                sb.append('~');
            }
            sb.append(stamps[i].toString()).append('@')
                    .append(values[i].name());
        }
        return sb.toString();
    }

}
