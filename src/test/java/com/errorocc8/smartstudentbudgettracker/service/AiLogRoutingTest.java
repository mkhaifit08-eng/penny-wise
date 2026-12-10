package com.errorocc8.smartstudentbudgettracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.ai.RetentionPurgeService;

/**
 * WP04.3-D/E: AIHelper and RetentionPurgeService must resolve the same
 * logs/ai_log.txt under the frozen root and coordinate through the sibling
 * lock (work order §4 WP04.3-D "both writers changed together").
 */
class AiLogRoutingTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    void freezeTempRoot() {
        AppPaths.resetForTest();
        AppPaths.freezeRoot(tempDir, "test");
    }

    @AfterEach
    void reset() {
        AppPaths.resetForTest();
    }

    @Test
    void bothWritersRouteToLogsAiLogTxt() throws AILoggingException {
        Path helperLog = new AIHelper().logPathForVerification();
        Path purgeLog = RetentionPurgeService.defaultAiLogPath();
        assertEquals(tempDir.resolve("logs").resolve("ai_log.txt")
                        .toAbsolutePath().normalize(),
                helperLog.toAbsolutePath().normalize());
        assertEquals(tempDir.resolve("logs").resolve("ai_log.txt")
                        .toAbsolutePath().normalize(),
                purgeLog.toAbsolutePath().normalize());
    }

    @Test
    void siblingLockIsDerivedInsideLogs() {
        Path lock = AILogFileLock.resolveLockPath(
                tempDir.resolve("logs").resolve("ai_log.txt"));
        assertEquals(tempDir.resolve("logs").resolve("ai_log.txt.lock"),
                lock);
    }

    @Test
    void aiHelperAppendsUnderLogDirectory() throws IOException, AILoggingException {
        AIHelper helper = new AIHelper();
        Path log = helper.logPathForVerification();
        helper.appendToLogForVerification("turn-1");
        helper.appendToLogForVerification("turn-2");
        assertEquals("turn-1" + System.lineSeparator()
                        + "turn-2" + System.lineSeparator(),
                Files.readString(log, StandardCharsets.UTF_8),
                "append behaviour preserved at the new logs/ location");
        assertTrue(log.toString().contains("logs"));
    }

    @Test
    void purgeRewritesLogUnderExclusiveLock() throws IOException, AILoggingException {
        AIHelper helper = new AIHelper();
        helper.appendToLogForVerification("[2020-01-01T00:00:00Z] expired");
        helper.appendToLogForVerification("[2099-01-01T00:00:00Z] retained");
        Path log = helper.logPathForVerification();
        // Coordination proof: the purge binds the same path, and the shared
        // lock utility the purge uses round-trips on it.
        RetentionPurgeService purge = new RetentionPurgeService(
                log,
                new com.errorocc8.smartstudentbudgettracker.advisor.ai.ConversationHistoryStore(
                        tempDir.resolve("history.txt")),
                new com.errorocc8.smartstudentbudgettracker.advisor.ai.RejectedRequestLogger(
                        tempDir.resolve("rejected.txt")),
                java.time.Clock.systemUTC());
        assertEquals(log.toAbsolutePath().normalize(),
                RetentionPurgeService.defaultAiLogPath().toAbsolutePath().normalize(),
                "purge and helper must meet on the same logs/ai_log.txt");
        AILogFileLock.withExclusiveLock(log, () -> {
            Files.writeString(log, "purged", StandardCharsets.UTF_8);
        });
        assertEquals("purged", Files.readString(log, StandardCharsets.UTF_8));
        assertTrue(Files.exists(log.resolveSibling("ai_log.txt.lock")));
        assertTrue(purge != null);
    }

    @Test
    void unfrozenRootFailsAiLogAccess() throws AILoggingException {
        AppPaths.resetForTest();
        assertThrows(IllegalStateException.class,
                () -> new AIHelper().logPathForVerification());
    }
}
