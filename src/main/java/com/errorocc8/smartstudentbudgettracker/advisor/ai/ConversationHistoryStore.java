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

import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec;

/**
 * Maintains Feature 3 user-visible conversation transcripts ({@code data/f3_conversation_history.txt})
 * separately from {@code ai_log.txt} and {@code data/f3_rejected_requests.txt} (D-A, D-E,
 * D-E-PURGE Option A, BR-22). Never rehydrated into a new session's AI prompt context (PROP-SESSION).
 */
public class ConversationHistoryStore {

    // PKG-04.3 WP04.3-B (B-01): lazy resolution (no eager AppPaths static).
    public static Path defaultHistoryPath() {
        return com.errorocc8.smartstudentbudgettracker.service.AppPaths.data("f3_conversation_history.txt");
    }
    public static final String ENTITY_NAME = "F3_CONVERSATION_HISTORY";
    public static final int SCHEMA_VERSION = 1;
    public static final int DEFAULT_RETENTION_DAYS = 30;

    private static final Object JVM_MONITOR = new Object();

    private final Path historyPath;
    private final Path lockPath;
    private final Clock clock;

    public ConversationHistoryStore() {
        this(defaultHistoryPath(), Clock.systemUTC());
    }

    public ConversationHistoryStore(Path historyPath) {
        this(historyPath, Clock.systemUTC());
    }

    public ConversationHistoryStore(Path historyPath, Clock clock) {
        if (historyPath == null) {
            throw new IllegalArgumentException("historyPath must not be null.");
        }
        if (clock == null) {
            throw new IllegalArgumentException("clock must not be null.");
        }
        this.historyPath = historyPath;
        Path fileName = historyPath.getFileName();
        this.lockPath = historyPath.resolveSibling((fileName != null ? fileName : "f3_conversation_history.txt") + ".lock");
        this.clock = clock;
    }

    public Path getHistoryPath() {
        return historyPath;
    }

    /** Appends one completed query-and-reply exchange via a single {@link FileChannel} + {@code force(true)}. */
    public void appendExchange(String sessionId, String userQuery, String assistantReply)
            throws IOException, PersistenceFormatException {
        if (sessionId == null || sessionId.isBlank()
                || userQuery == null || userQuery.isBlank()
                || assistantReply == null || assistantReply.isBlank()) {
            throw new IllegalArgumentException("sessionId, userQuery, and assistantReply must not be blank.");
        }

        String header = TxtRecordCodec.encodeHeader(ENTITY_NAME, SCHEMA_VERSION);
        String record = TxtRecordCodec.encodeRecord(new String[] {
                clock.instant().toString(),
                sessionId,
                userQuery,
                assistantReply
        });

        synchronized (JVM_MONITOR) {
            Path parent = historyPath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (FileChannel lockChannel = FileChannel.open(lockPath,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    FileLock ignoredLock = lockChannel.lock()) {
                String payload;
                if (Files.exists(historyPath)) {
                    if (!Files.isRegularFile(historyPath)) {
                        throw new IOException("Conversation history path is not a regular file: " + historyPath);
                    }
                    try (BufferedReader reader = Files.newBufferedReader(historyPath, StandardCharsets.UTF_8)) {
                        TxtRecordCodec.validateHeader(reader.readLine(), ENTITY_NAME, SCHEMA_VERSION);
                    }
                    payload = record + "\n";
                } else {
                    payload = header + "\n" + record + "\n";
                }

                byte[] bytes = payload.getBytes(StandardCharsets.UTF_8);
                ByteBuffer buffer = ByteBuffer.wrap(bytes);
                try (FileChannel channel = FileChannel.open(historyPath,
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND)) {
                    while (buffer.hasRemaining()) {
                        channel.write(buffer);
                    }
                    channel.force(true);
                }
            }
        }
    }

    /**
     * Startup automatic purge enforcing 30-day retention (D-E & D-E-PURGE Option A).
     * Preserves header or deletes cleanly; never leaves a 0-byte headerless file.
     */
    public int purgeExpiredEntries() throws IOException, PersistenceFormatException {
        return purgeOlderThanDays(DEFAULT_RETENTION_DAYS);
    }

    public int purgeOlderThanDays(int retentionDays) throws IOException, PersistenceFormatException {
        if (retentionDays <= 0) {
            throw new IllegalArgumentException("retentionDays must be positive.");
        }
        Instant cutoff = clock.instant().minus(retentionDays, ChronoUnit.DAYS);

        synchronized (JVM_MONITOR) {
            if (!Files.exists(historyPath)) {
                return 0;
            }
            Path parent = historyPath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (FileChannel lockChannel = FileChannel.open(lockPath,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    FileLock ignoredLock = lockChannel.lock()) {
                if (!Files.exists(historyPath)) {
                    return 0;
                }
                if (!Files.isRegularFile(historyPath)) {
                    throw new IOException("Conversation history path is not a regular file: " + historyPath);
                }
                String[] lines = TxtRecordCodec.readLines(historyPath);
                if (lines.length == 0) {
                    throw new PersistenceFormatException("Conversation history header is missing (0-byte file).");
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
                                "Corrupt conversation history record at line " + (i + 1) + ".");
                    }
                    Instant recordedAt;
                    try {
                        recordedAt = Instant.parse(fields[0]);
                    } catch (RuntimeException ex) {
                        throw new PersistenceFormatException(
                                "Invalid timestamp at line " + (i + 1) + ".", ex);
                    }
                    if (recordedAt.isBefore(cutoff)) {
                        removedCount++;
                    } else {
                        kept[keptCount++] = line;
                    }
                }

                if (removedCount == 0) {
                    return 0;
                }
                if (keptCount == 1) {
                    Files.deleteIfExists(historyPath);
                    return removedCount;
                }

                String[] exact = new String[keptCount];
                System.arraycopy(kept, 0, exact, 0, keptCount);
                atomicReplace(historyPath, exact);
                return removedCount;
            }
        }
    }

    /**
     * Reads every persisted conversation transcript (G-11, spec §9/BR-22):
     * one {@link ConversationTranscript} per valid record, ordered as
     * written. Safe against missing (empty result), empty (header-only,
     * empty result) and malformed/corrupt records (fail closed with
     * {@code PersistenceFormatException} — never silently skipped, so a
     * corrupt file cannot be mistaken for a complete history). The result is
     * a defensive copy; no mutable internal storage is exposed.
     *
     * @return the persisted transcripts (possibly empty; never null)
     * @throws IOException on read failure
     * @throws PersistenceFormatException on a malformed or unknown-schema
     *         history file
     */
    public ConversationTranscript[] readAllTranscripts()
            throws IOException, PersistenceFormatException {
        // CR01-07: the read path takes the SAME dual lock as append/purge
        // (JVM monitor + OS-level FileChannel.lock on the sibling .lock
        // file), so a concurrent append or purge in another process cannot
        // be half-read.
        synchronized (JVM_MONITOR) {
            return readAllTranscriptsLocked();
        }
    }

    /** Caller must hold the JVM monitor; acquires the OS-level file lock. */
    private ConversationTranscript[] readAllTranscriptsLocked()
            throws IOException, PersistenceFormatException {
        if (!Files.exists(historyPath)) {
            return new ConversationTranscript[0];
        }
        Path parent = historyPath.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        try (FileChannel lockChannel = FileChannel.open(lockPath,
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                FileLock ignoredLock = lockChannel.lock()) {
            if (!Files.exists(historyPath)) {
                return new ConversationTranscript[0];
            }
            if (!Files.isRegularFile(historyPath)) {
                throw new IOException("Conversation history path is not a regular file: "
                        + historyPath);
            }
            String[] lines = TxtRecordCodec.readLines(historyPath);
            if (lines.length == 0) {
                return new ConversationTranscript[0];
            }
            TxtRecordCodec.validateHeader(lines[0], ENTITY_NAME, SCHEMA_VERSION);
            ConversationTranscript[] transcripts = new ConversationTranscript[lines.length];
            int count = 0;
            for (int i = 1; i < lines.length; i++) {
                String line = lines[i];
                if (line.isBlank()) {
                    continue;
                }
                String[] fields = TxtRecordCodec.decodeRecord(line);
                if (fields.length != 4 || fields[0] == null) {
                    throw new PersistenceFormatException(
                            "Corrupt conversation history record at line "
                            + (i + 1) + ".");
                }
                transcripts[count++] = new ConversationTranscript(fields[0],
                        fields[1], fields[2], fields[3]);
            }
            ConversationTranscript[] exact = new ConversationTranscript[count];
            System.arraycopy(transcripts, 0, exact, 0, count);
            return exact;
        }
    }

    /**
     * Reads the persisted transcripts for one guidance session (G-11).
     *
     * @param sessionId the session identifier to filter by; must not be null
     *        or blank
     * @return the matching transcripts in file order (possibly empty)
     * @throws IOException on read failure
     * @throws PersistenceFormatException on a malformed history file
     */
    public ConversationTranscript[] readTranscriptsForSession(String sessionId)
            throws IOException, PersistenceFormatException {
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("sessionId must not be blank.");
        }
        ConversationTranscript[] all = readAllTranscripts();
        int matches = 0;
        for (ConversationTranscript transcript : all) {
            if (transcript.getSessionId().equals(sessionId)) {
                matches++;
            }
        }
        ConversationTranscript[] matching = new ConversationTranscript[matches];
        int index = 0;
        for (ConversationTranscript transcript : all) {
            if (transcript.getSessionId().equals(sessionId)) {
                matching[index++] = transcript;
            }
        }
        return matching;
    }

    /**
     * @return the number of persisted transcripts, or 0 when the history
     *         file is missing or header-only
     * @throws IOException on read failure
     * @throws PersistenceFormatException on a malformed history file
     */
    public int countTranscripts() throws IOException, PersistenceFormatException {
        return readAllTranscripts().length;
    }

    /** One persisted conversation transcript (immutable value record, G-11). */
    public static final class ConversationTranscript {
        private final String recordedAt;
        private final String sessionId;
        private final String userQuery;
        private final String assistantReply;

        ConversationTranscript(String recordedAt, String sessionId,
                String userQuery, String assistantReply) {
            this.recordedAt = recordedAt;
            this.sessionId = sessionId;
            this.userQuery = userQuery;
            this.assistantReply = assistantReply;
        }

        /** @return the persisted timestamp (ISO-8601 string) */
        public String getRecordedAt() {
            return recordedAt;
        }

        /** @return the guidance session identifier */
        public String getSessionId() {
            return sessionId;
        }

        /** @return the user query */
        public String getUserQuery() {
            return userQuery;
        }

        /** @return the assistant reply */
        public String getAssistantReply() {
            return assistantReply;
        }
    }

    private static void atomicReplace(Path targetPath, String[] lines) throws IOException {
        Path parent = targetPath.getParent();
        Path temp = parent != null
                ? Files.createTempFile(parent, "f3_history_purge_", ".tmp")
                : Files.createTempFile("f3_history_purge_", ".tmp");
        try {
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < lines.length; i++) {
                sb.append(lines[i]).append('\n');
            }
            ByteBuffer buffer = ByteBuffer.wrap(sb.toString().getBytes(StandardCharsets.UTF_8));
            try (FileChannel channel = FileChannel.open(temp,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }
            try {
                Files.move(temp, targetPath,
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException unsupportedAtomic) {
                Files.move(temp, targetPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
