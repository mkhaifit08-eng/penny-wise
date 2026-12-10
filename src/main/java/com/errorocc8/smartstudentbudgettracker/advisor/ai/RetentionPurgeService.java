package com.errorocc8.smartstudentbudgettracker.advisor.ai;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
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
import com.errorocc8.smartstudentbudgettracker.service.AILogFileLock;

/**
 * Coordinates startup automatic retention purge across all three independent log files
 * (D-A, D-E, D-E-PURGE Option A, approved 7 December 2026):
 * <ul>
 *   <li>{@code ai_log.txt}: 30 days (coordinated with Amzar's {@code AIHelper} entry format
 *       {@code [<Instant>]\n<reply>\n\n}; never alters {@code AIHelper.ask(String)})</li>
 *   <li>{@code data/f3_conversation_history.txt}: 30 days</li>
 *   <li>{@code data/f3_rejected_requests.txt}: 90 days</li>
 * </ul>
 *
 * <p>Safe cleanup failure behaviour: each target is purged independently; failures do not
 * corrupt existing files, do not erase sibling logs, and do not crash core startup (CF-10).</p>
 */
public class RetentionPurgeService {

    // PKG-04.3 WP04.3-D: logs/ai_log.txt — must stay identical to AIHelper's
    // DEFAULT_LOG_PATH (same change-set) so the AILogFileLock contract holds.
    // PKG-04.3 WP04.3-B (B-01): lazy resolution so class load never touches
    // AppPaths before root freeze. Must stay identical to AIHelper's default
    // log path (same change-set) so the AILogFileLock contract holds.
    public static Path defaultAiLogPath() {
        return com.errorocc8.smartstudentbudgettracker.service.AppPaths.logs("ai_log.txt");
    }
    public static final int AI_LOG_RETENTION_DAYS = 30;
    public static final int CONVERSATION_HISTORY_RETENTION_DAYS = ConversationHistoryStore.DEFAULT_RETENTION_DAYS;
    public static final int REJECTED_REQUEST_RETENTION_DAYS = RejectedRequestLogger.DEFAULT_RETENTION_DAYS;

    private final Path aiLogPath;
    private final ConversationHistoryStore historyStore;
    private final RejectedRequestLogger rejectedRequestLogger;
    private final Clock clock;

    /** Immutable per-startup summary capturing independent purge counts and safe cleanup errors. */
    public record PurgeSummary(
            int aiLogEntriesRemoved,
            boolean aiLogSucceeded,
            String aiLogError,
            int conversationEntriesRemoved,
            boolean conversationHistorySucceeded,
            String conversationHistoryError,
            int rejectedEntriesRemoved,
            boolean rejectedRequestsSucceeded,
            String rejectedRequestsError) {

        public boolean allSucceeded() {
            return aiLogSucceeded && conversationHistorySucceeded && rejectedRequestsSucceeded;
        }
    }

    public RetentionPurgeService() {
        this(defaultAiLogPath(),
                new ConversationHistoryStore(),
                new RejectedRequestLogger(),
                Clock.systemUTC());
    }

    public RetentionPurgeService(
            Path aiLogPath,
            ConversationHistoryStore historyStore,
            RejectedRequestLogger rejectedRequestLogger,
            Clock clock) {
        if (aiLogPath == null || historyStore == null || rejectedRequestLogger == null || clock == null) {
            throw new IllegalArgumentException("All RetentionPurgeService dependencies are required.");
        }
        this.aiLogPath = aiLogPath;
        this.historyStore = historyStore;
        this.rejectedRequestLogger = rejectedRequestLogger;
        this.clock = clock;
    }

    /** Runs independent startup automatic purge across all three log files safely. */
    public PurgeSummary runStartupPurge() {
        int aiRemoved = 0;
        boolean aiOk = true;
        String aiErr = null;
        try {
            aiRemoved = purgeAiLog(AI_LOG_RETENTION_DAYS);
        } catch (IOException | PersistenceFormatException exception) {
            aiOk = false;
            aiErr = exception.getMessage();
        }

        int historyRemoved = 0;
        boolean historyOk = true;
        String historyErr = null;
        try {
            historyRemoved = historyStore.purgeOlderThanDays(CONVERSATION_HISTORY_RETENTION_DAYS);
        } catch (IOException | PersistenceFormatException exception) {
            historyOk = false;
            historyErr = exception.getMessage();
        }

        int rejectedRemoved = 0;
        boolean rejectedOk = true;
        String rejectedErr = null;
        try {
            rejectedRemoved = rejectedRequestLogger.purgeOlderThanDays(REJECTED_REQUEST_RETENTION_DAYS);
        } catch (RejectedRequestLoggingException exception) {
            rejectedOk = false;
            rejectedErr = exception.getMessage();
        }

        return new PurgeSummary(
                aiRemoved, aiOk, aiErr,
                historyRemoved, historyOk, historyErr,
                rejectedRemoved, rejectedOk, rejectedErr);
    }

    /**
     * Purges expired {@code [<Instant>]} entries from {@code ai_log.txt}.
     * Fails safely if a timestamp block is malformed, leaving {@code ai_log.txt} intact.
     */
    int purgeAiLog(int retentionDays) throws IOException, PersistenceFormatException {
        if (retentionDays <= 0) {
            throw new IllegalArgumentException("retentionDays must be positive.");
        }
        Instant cutoff = clock.instant().minus(retentionDays, ChronoUnit.DAYS);

        final int[] removedResult = new int[1];
        final PersistenceFormatException[] formatFailure = new PersistenceFormatException[1];
        AILogFileLock.withExclusiveLock(aiLogPath, () -> {
            try {
                removedResult[0] = purgeAiLogLocked(cutoff);
            } catch (PersistenceFormatException exception) {
                formatFailure[0] = exception;
            }
        });
        if (formatFailure[0] != null) {
            throw formatFailure[0];
        }
        return removedResult[0];
    }

    private int purgeAiLogLocked(Instant cutoff) throws IOException, PersistenceFormatException {
        if (!Files.exists(aiLogPath)) {
            return 0;
        }
        if (!Files.isRegularFile(aiLogPath)) {
            throw new IOException("ai_log path exists but is not a regular file: " + aiLogPath);
        }
        String content = Files.readString(aiLogPath, StandardCharsets.UTF_8);
        if (content.isBlank()) {
            return 0;
        }

        String[] lines = content.split("\r?\n", -1);
        String[] keptBlocks = new String[lines.length];
        int keptCount = 0;
        int removedCount = 0;

        StringBuilder currentBlock = null;
        Instant currentTimestamp = null;
        boolean sawHeader = false;

        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            Instant parsed = tryParseEntryHeader(line);
            if (parsed != null) {
                if (currentBlock != null) {
                    if (currentTimestamp.isBefore(cutoff)) {
                        removedCount++;
                    } else {
                        keptBlocks[keptCount++] = currentBlock.toString();
                    }
                }
                sawHeader = true;
                currentTimestamp = parsed;
                currentBlock = new StringBuilder();
                currentBlock.append(line).append('\n');
            } else {
                if (!sawHeader) {
                    if (line.isBlank()) {
                        continue;
                    }
                    throw new PersistenceFormatException(
                            "Unrecognised leading line in ai_log.txt before timestamp header at line "
                                    + (i + 1) + ".");
                }
                currentBlock.append(line).append('\n');
            }
        }

        if (currentBlock != null) {
            if (currentTimestamp.isBefore(cutoff)) {
                removedCount++;
            } else {
                keptBlocks[keptCount++] = currentBlock.toString();
            }
        }

        if (removedCount == 0) {
            return 0;
        }

        if (keptCount == 0) {
            Files.deleteIfExists(aiLogPath);
            return removedCount;
        }

        StringBuilder rebuilt = new StringBuilder();
        for (int i = 0; i < keptCount; i++) {
            rebuilt.append(keptBlocks[i]);
        }
        atomicWriteString(aiLogPath, rebuilt.toString());
        return removedCount;
    }

    private static Instant tryParseEntryHeader(String line) {
        if (line == null || line.length() < 3 || line.charAt(0) != '[' || line.charAt(line.length() - 1) != ']') {
            return null;
        }
        String inner = line.substring(1, line.length() - 1);
        try {
            return Instant.parse(inner);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private static void atomicWriteString(Path target, String content) throws IOException {
        Path parent = target.getParent();
        Path temp = parent != null
                ? Files.createTempFile(parent, "ai_log_purge_", ".tmp")
                : Files.createTempFile("ai_log_purge_", ".tmp");
        try {
            ByteBuffer buffer = ByteBuffer.wrap(content.getBytes(StandardCharsets.UTF_8));
            try (FileChannel channel = FileChannel.open(temp,
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING)) {
                while (buffer.hasRemaining()) {
                    channel.write(buffer);
                }
                channel.force(true);
            }
            try {
                Files.move(temp, target,
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException unsupportedAtomic) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
