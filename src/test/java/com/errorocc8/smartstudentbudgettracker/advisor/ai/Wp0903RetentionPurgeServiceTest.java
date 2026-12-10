package com.errorocc8.smartstudentbudgettracker.advisor.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec;

/**
 * Unit tests for startup automatic purge across independent 30 / 30 / 90 day
 * retention windows and safe cleanup failure behaviour (D-E, D-E-PURGE Option A).
 */
class Wp0903RetentionPurgeServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void startupPurgeApplies30_30_90DayWindowsIndependently() throws Exception {
        Instant now = Instant.parse("2026-12-07T12:00:00Z");
        Instant old31Days = now.minusSeconds(31L * 24 * 3600);
        Instant recent10Days = now.minusSeconds(10L * 24 * 3600);
        Instant old60Days = now.minusSeconds(60L * 24 * 3600);
        Instant old95Days = now.minusSeconds(95L * 24 * 3600);

        Path aiLog = tempDir.resolve("ai_log.txt");
        Files.writeString(aiLog,
                "[" + old31Days + "]\nOld reply line 1\nOld reply line 2\n\n"
                        + "[" + recent10Days + "]\nFresh reply\n\n",
                StandardCharsets.UTF_8);

        Path historyLog = tempDir.resolve("f3_conversation_history.txt");
        TxtRecordCodec.writeLines(historyLog, new String[] {
                TxtRecordCodec.encodeHeader("F3_CONVERSATION_HISTORY", 1),
                TxtRecordCodec.encodeRecord(new String[] { old31Days.toString(), "sess-1", "q1", "r1" }),
                TxtRecordCodec.encodeRecord(new String[] { recent10Days.toString(), "sess-2", "q2", "r2" })
        });

        Path rejectedLog = tempDir.resolve("f3_rejected_requests.txt");
        TxtRecordCodec.writeLines(rejectedLog, new String[] {
                TxtRecordCodec.encodeHeader("F3_REJECTED_REQUESTS", 1),
                TxtRecordCodec.encodeRecord(new String[] { old95Days.toString(), "REJECTED_NON_SCOPE_REQUEST", "NON_SSBT_TOPIC", "1.0" }),
                TxtRecordCodec.encodeRecord(new String[] { old60Days.toString(), "REJECTED_NON_SCOPE_REQUEST", "INPUT_BOUND_EXCEEDED", "1.0" })
        });

        Clock fixedClock = Clock.fixed(now, ZoneOffset.UTC);
        RetentionPurgeService service = new RetentionPurgeService(
                aiLog,
                new ConversationHistoryStore(historyLog, fixedClock),
                new RejectedRequestLogger(rejectedLog, fixedClock),
                fixedClock);

        RetentionPurgeService.PurgeSummary summary = service.runStartupPurge();

        assertTrue(summary.allSucceeded());
        assertEquals(1, summary.aiLogEntriesRemoved());
        assertEquals(1, summary.conversationEntriesRemoved());
        assertEquals(1, summary.rejectedEntriesRemoved());

        String remainingAi = Files.readString(aiLog, StandardCharsets.UTF_8);
        assertFalse(remainingAi.contains("Old reply"));
        assertTrue(remainingAi.contains("Fresh reply"));

        String[] remainingHistory = TxtRecordCodec.readLines(historyLog);
        assertEquals(2, remainingHistory.length);
        assertTrue(remainingHistory[1].contains("sess-2"));

        // 60-day rejected entry must survive the 90-day retention window.
        String[] remainingRejected = TxtRecordCodec.readLines(rejectedLog);
        assertEquals(2, remainingRejected.length);
        assertTrue(remainingRejected[1].contains("INPUT_BOUND_EXCEEDED"));
    }

    @Test
    void cleanupFailureOnOneFileDoesNotCrashOrCorruptSiblingLogs() throws Exception {
        Instant now = Instant.parse("2026-12-07T12:00:00Z");
        Instant old31Days = now.minusSeconds(31L * 24 * 3600);

        Path aiLog = tempDir.resolve("ai_log.txt");
        Files.writeString(aiLog, "corrupt leading line without bracket timestamp\n", StandardCharsets.UTF_8);

        Path historyLog = tempDir.resolve("f3_conversation_history.txt");
        TxtRecordCodec.writeLines(historyLog, new String[] {
                TxtRecordCodec.encodeHeader("F3_CONVERSATION_HISTORY", 1),
                TxtRecordCodec.encodeRecord(new String[] { old31Days.toString(), "s1", "q", "r" })
        });

        Path rejectedLog = tempDir.resolve("f3_rejected_requests.txt");
        // Corrupt header on rejectedLog too? Leave valid with no old entries to test clean isolation.
        TxtRecordCodec.writeLines(rejectedLog, new String[] {
                TxtRecordCodec.encodeHeader("F3_REJECTED_REQUESTS", 1),
                TxtRecordCodec.encodeRecord(new String[] { now.toString(), "REJECTED_NON_SCOPE_REQUEST", "NON_SSBT_TOPIC", "1.0" })
        });

        Clock fixedClock = Clock.fixed(now, ZoneOffset.UTC);
        RetentionPurgeService service = new RetentionPurgeService(
                aiLog,
                new ConversationHistoryStore(historyLog, fixedClock),
                new RejectedRequestLogger(rejectedLog, fixedClock),
                fixedClock);

        RetentionPurgeService.PurgeSummary summary = service.runStartupPurge();

        assertFalse(summary.allSucceeded());
        assertFalse(summary.aiLogSucceeded());
        assertNotNull(summary.aiLogError());
        assertEquals("corrupt leading line without bracket timestamp\n",
                Files.readString(aiLog, StandardCharsets.UTF_8));

        // Sibling cleanup still completed safely without crashing.
        assertTrue(summary.conversationHistorySucceeded());
        assertEquals(1, summary.conversationEntriesRemoved());
        assertFalse(Files.exists(historyLog));
        assertTrue(summary.rejectedRequestsSucceeded());
        assertEquals(0, summary.rejectedEntriesRemoved());
    }
}
