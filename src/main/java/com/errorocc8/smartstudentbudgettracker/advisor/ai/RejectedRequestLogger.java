package com.errorocc8.smartstudentbudgettracker.advisor.ai;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.errorocc8.smartstudentbudgettracker.advisor.exception.RejectedRequestLoggingException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec;

/**
 * Dedicated fail-closed audit logger for rejected non-scope AI requests
 * (PROP-PATH, PROP-SCHEMA, D-E / D-E-PURGE Option A, SG-13).
 *
 * <p>Persists strictly 4 columns ({@code eventTimestamp | eventType |
 * rejectionReasonCode | validatorRuleVersion}) via one single {@link FileChannel}
 * and {@code channel.force(true)} under dual locking ({@code JVM_MONITOR} + OS
 * {@link FileLock} on {@code .lock}). Never logs raw queries or financial data,
 * and never uses {@code IdCounterManager} ({@code C-4}).</p>
 */
public class RejectedRequestLogger {

    // PKG-04.3 WP04.3-B (B-01): lazy resolution (no eager AppPaths static).
    public static Path defaultLogPath() {
        return com.errorocc8.smartstudentbudgettracker.service.AppPaths.data("f3_rejected_requests.txt");
    }
    public static final String ENTITY_NAME = "F3_REJECTED_REQUESTS";
    public static final int SCHEMA_VERSION = 1;
    public static final String EVENT_TYPE = "REJECTED_NON_SCOPE_REQUEST";
    public static final int DEFAULT_RETENTION_DAYS = 90;

    private static final Object JVM_MONITOR = new Object();

    private final Path logPath;
    private final Path lockPath;
    private final Clock clock;

    /** Creates the logger using the approved runtime path {@code data/f3_rejected_requests.txt}. */
    public RejectedRequestLogger() {
        this(defaultLogPath(), Clock.systemUTC());
    }

    /** Creates a logger writing to the injected path (for {@code @TempDir} verification tests). */
    public RejectedRequestLogger(Path logPath) {
        this(logPath, Clock.systemUTC());
    }

    /** Creates a logger writing to {@code logPath} with an injectable {@link Clock}. */
    public RejectedRequestLogger(Path logPath, Clock clock) {
        if (logPath == null) {
            throw new IllegalArgumentException("logPath must not be null.");
        }
        if (clock == null) {
            throw new IllegalArgumentException("clock must not be null.");
        }
        this.logPath = logPath;
        this.lockPath = deriveLockPath(logPath);
        this.clock = clock;
    }

    public Path getLogPath() {
        return logPath;
    }

    public Path getLockPath() {
        return lockPath;
    }

    /**
     * Appends one 4-column {@code REJECTED_NON_SCOPE_REQUEST} audit entry and forces it to disk
     * through a single {@link FileChannel} inside the dual lock.
     *
     * @param reasonCode coarse policy rejection code
     * @param validatorRuleVersion classifier rule revision
     * @throws RejectedRequestLoggingException on invalid arguments, missing/corrupt header,
     *         collision with a directory, or any I/O failure (fail closed)
     */
    public void logRejectedRequest(RejectionReasonCode reasonCode, String validatorRuleVersion) {
        if (reasonCode == null) {
            throw new RejectedRequestLoggingException("reasonCode must not be null.");
        }
        if (validatorRuleVersion == null || validatorRuleVersion.isBlank()) {
            throw new RejectedRequestLoggingException("validatorRuleVersion must not be blank.");
        }

        String header = TxtRecordCodec.encodeHeader(ENTITY_NAME, SCHEMA_VERSION);
        String record = TxtRecordCodec.encodeRecord(new String[] {
                clock.instant().toString(),
                EVENT_TYPE,
                reasonCode.name(),
                validatorRuleVersion.trim()
        });

        synchronized (JVM_MONITOR) {
            try {
                Path parent = logPath.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                try (FileChannel lockChannel = FileChannel.open(lockPath,
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                        FileLock ignoredLock = lockChannel.lock()) {

                    String payloadToWrite;
                    if (Files.exists(logPath)) {
                        if (!Files.isRegularFile(logPath)) {
                            throw new RejectedRequestLoggingException(
                                    "Audit log path exists but is not a regular file: " + logPath);
                        }
                        validateExistingHeader(logPath);
                        payloadToWrite = record + "\n";
                    } else {
                        payloadToWrite = header + "\n" + record + "\n";
                    }

                    writeAndForceSingleChannel(logPath, payloadToWrite);
                }
            } catch (RejectedRequestLoggingException exception) {
                throw exception;
            } catch (PersistenceFormatException | IOException exception) {
                throw new RejectedRequestLoggingException(
                        "Failed to write rejected-request audit record safely.", exception);
            }
        }
    }

    /**
     * Startup automatic purge enforcing the approved 90-day retention window (D-E & D-E-PURGE Option A).
     *
     * <p>Runs inside the dual lock. Never leaves a 0-byte headerless file: rewrites atomically via a
     * temp file preserving {@code #F3_REJECTED_REQUESTS|schemaVersion=1} when records remain or deletes
     * cleanly when zero records remain. On malformed headers or I/O errors, throws
     * {@link RejectedRequestLoggingException} while leaving the existing file untouched.</p>
     *
     * @return number of expired audit entries removed
     */
    public int purgeExpiredEntries() {
        return purgeOlderThanDays(DEFAULT_RETENTION_DAYS);
    }

    /** Purges audit entries strictly older than {@code retentionDays} days inside the dual lock. */
    public int purgeOlderThanDays(int retentionDays) {
        if (retentionDays <= 0) {
            throw new IllegalArgumentException("retentionDays must be positive.");
        }
        Instant cutoff = clock.instant().minus(retentionDays, ChronoUnit.DAYS);

        synchronized (JVM_MONITOR) {
            if (!Files.exists(logPath)) {
                return 0;
            }
            try {
                Path parent = logPath.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                try (FileChannel lockChannel = FileChannel.open(lockPath,
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                        FileLock ignoredLock = lockChannel.lock()) {

                    if (!Files.exists(logPath)) {
                        return 0;
                    }
                    if (!Files.isRegularFile(logPath)) {
                        throw new RejectedRequestLoggingException(
                                "Audit log path exists but is not a regular file: " + logPath);
                    }
                    String[] lines = TxtRecordCodec.readLines(logPath);
                    if (lines.length == 0) {
                        throw new PersistenceFormatException("Audit log header is missing (0-byte file).");
                    }
                    TxtRecordCodec.validateHeader(lines[0], ENTITY_NAME, SCHEMA_VERSION);

                    String[] kept = new String[lines.length];
                    int keptCount = 0;
                    kept[keptCount++] = lines[0];
                    int removedCount = 0;

                    for (int i = 1; i < lines.length; i++) {
                        String line = lines[i];
                        if (line.isBlank()) {
                            continue;
                        }
                        String[] fields = TxtRecordCodec.decodeRecord(line);
                        if (fields.length != 4 || fields[0] == null) {
                            throw new PersistenceFormatException(
                                    "Corrupt rejected-request record at line " + (i + 1) + ".");
                        }
                        Instant entryTime = parseTimestamp(fields[0], i + 1);
                        if (entryTime.isBefore(cutoff)) {
                            removedCount++;
                        } else {
                            kept[keptCount++] = line;
                        }
                    }

                    if (removedCount == 0) {
                        return 0;
                    }

                    if (keptCount == 1) {
                        // Zero records left after purge: delete cleanly so next append writes fresh header.
                        Files.deleteIfExists(logPath);
                        return removedCount;
                    }

                    String[] exactLines = new String[keptCount];
                    System.arraycopy(kept, 0, exactLines, 0, keptCount);
                    atomicReplaceWithLines(logPath, exactLines);
                    return removedCount;
                }
            } catch (RejectedRequestLoggingException exception) {
                throw exception;
            } catch (PersistenceFormatException | IOException exception) {
                throw new RejectedRequestLoggingException(
                        "Safe retention purge failed for rejected-request audit log.", exception);
            }
        }
    }

    /** Hook for testing single-FileChannel write / force I/O failures without mutating state. */
    protected void writeAndForceSingleChannel(Path targetPath, String payload) throws IOException {
        byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = ByteBuffer.wrap(bytes);
        try (FileChannel channel = FileChannel.open(targetPath,
                StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND)) {
            while (buffer.hasRemaining()) {
                channel.write(buffer);
            }
            channel.force(true);
        }
    }

    private static void validateExistingHeader(Path targetPath)
            throws IOException, PersistenceFormatException {
        try (BufferedReader reader = Files.newBufferedReader(targetPath, StandardCharsets.UTF_8)) {
            String firstLine = reader.readLine();
            TxtRecordCodec.validateHeader(firstLine, ENTITY_NAME, SCHEMA_VERSION);
        }
    }

    private static Instant parseTimestamp(String raw, int lineNumber) throws PersistenceFormatException {
        try {
            return Instant.parse(raw);
        } catch (RuntimeException exception) {
            throw new PersistenceFormatException(
                    "Invalid ISO-8601 timestamp at line " + lineNumber + ".", exception);
        }
    }

    private static void atomicReplaceWithLines(Path targetPath, String[] lines) throws IOException {
        Path parent = targetPath.getParent();
        Path tempPath = parent != null
                ? Files.createTempFile(parent, "f3_rejected_purge_", ".tmp")
                : Files.createTempFile("f3_rejected_purge_", ".tmp");
        try {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < lines.length; i++) {
                sb.append(lines[i]).append('\n');
            }
            byte[] bytes = sb.toString().getBytes(StandardCharsets.UTF_8);
            ByteBuffer buffer = ByteBuffer.wrap(bytes);
            try (FileChannel channel = FileChannel.open(tempPath,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }
            try {
                Files.move(tempPath, targetPath,
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicUnsupported) {
                Files.move(tempPath, targetPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tempPath);
        }
    }

    private static Path deriveLockPath(Path path) {
        Path fileName = path.getFileName();
        String lockName = (fileName != null ? fileName.toString() : "f3_rejected_requests.txt") + ".lock";
        return path.resolveSibling(lockName);
    }
}
