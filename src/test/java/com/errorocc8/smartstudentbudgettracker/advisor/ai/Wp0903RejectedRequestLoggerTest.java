package com.errorocc8.smartstudentbudgettracker.advisor.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.exception.RejectedRequestLoggingException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec;

/**
 * Unit tests for {@link RejectedRequestLogger} (PROP-PATH, PROP-SCHEMA, D-E, D-E-PURGE Option A, F-01).
 */
class Wp0903RejectedRequestLoggerTest {

    @TempDir
    Path tempDir;

    @Test
    void writesHeaderAnd4ColumnRecordWithDedicatedLockAndNoSensitiveData() throws Exception {
        Path logFile = tempDir.resolve("f3_rejected_requests.txt");
        Clock fixed = Clock.fixed(Instant.parse("2026-12-07T12:00:00Z"), ZoneOffset.UTC);
        RejectedRequestLogger logger = new RejectedRequestLogger(logFile, fixed);

        logger.logRejectedRequest(RejectionReasonCode.NON_SSBT_TOPIC, "1.0");
        logger.logRejectedRequest(RejectionReasonCode.SECURITY_OR_PROMPT_INJECTION, "1.0");

        assertTrue(Files.exists(logFile));
        assertTrue(Files.exists(logger.getLockPath()));

        String[] lines = TxtRecordCodec.readLines(logFile);
        assertEquals(3, lines.length);
        assertEquals("#F3_REJECTED_REQUESTS|schemaVersion=1", lines[0]);

        String[] firstFields = TxtRecordCodec.decodeRecord(lines[1]);
        assertEquals(4, firstFields.length);
        assertEquals("2026-12-07T12:00:00Z", firstFields[0]);
        assertEquals("REJECTED_NON_SCOPE_REQUEST", firstFields[1]);
        assertEquals("NON_SSBT_TOPIC", firstFields[2]);
        assertEquals("1.0", firstFields[3]);

        String rawContent = Files.readString(logFile, StandardCharsets.UTF_8);
        assertFalse(rawContent.contains("languageProfile"));
        assertFalse(rawContent.contains("RM"));
    }

    @Test
    void concurrentInitializationWritesSingleHeaderWithoutTornLines() throws Exception {
        Path logFile = tempDir.resolve("concurrent_rejected.txt");
        RejectedRequestLogger logger = new RejectedRequestLogger(logFile);

        int threads = 8;
        int writesPerThread = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        CountDownLatch doneGate = new CountDownLatch(threads);
        AtomicInteger failures = new AtomicInteger(0);

        for (int t = 0; t < threads; t++) {
            pool.submit(() -> {
                try {
                    startGate.await();
                    for (int w = 0; w < writesPerThread; w++) {
                        logger.logRejectedRequest(RejectionReasonCode.NON_SSBT_TOPIC, "1.0");
                    }
                } catch (Exception e) {
                    failures.incrementAndGet();
                } finally {
                    doneGate.countDown();
                }
            });
        }
        startGate.countDown();
        assertTrue(doneGate.await(15, TimeUnit.SECONDS));
        pool.shutdown();

        assertEquals(0, failures.get());
        String[] lines = TxtRecordCodec.readLines(logFile);
        assertEquals(1 + threads * writesPerThread, lines.length);
        assertEquals("#F3_REJECTED_REQUESTS|schemaVersion=1", lines[0]);
        for (int i = 1; i < lines.length; i++) {
            String[] fields = TxtRecordCodec.decodeRecord(lines[i]);
            assertEquals(4, fields.length);
            assertEquals("REJECTED_NON_SCOPE_REQUEST", fields[1]);
        }
    }

    @Test
    void failsClosedOnZeroByteCorruptHeaderDirectoryCollisionAndWriteIoFailure() throws Exception {
        Path zeroByte = tempDir.resolve("empty.txt");
        Files.write(zeroByte, new byte[0]);
        RejectedRequestLogger emptyLogger = new RejectedRequestLogger(zeroByte);
        assertThrows(RejectedRequestLoggingException.class,
                () -> emptyLogger.logRejectedRequest(RejectionReasonCode.NON_SSBT_TOPIC, "1.0"));
        assertEquals(0L, Files.size(zeroByte));

        Path corruptHeader = tempDir.resolve("corrupt.txt");
        Files.writeString(corruptHeader, "#WRONG_ENTITY|schemaVersion=1\n", StandardCharsets.UTF_8);
        RejectedRequestLogger corruptLogger = new RejectedRequestLogger(corruptHeader);
        assertThrows(RejectedRequestLoggingException.class,
                () -> corruptLogger.logRejectedRequest(RejectionReasonCode.NON_SSBT_TOPIC, "1.0"));
        assertEquals("#WRONG_ENTITY|schemaVersion=1\n", Files.readString(corruptHeader, StandardCharsets.UTF_8));

        Path dirCollision = tempDir.resolve("dir_target.txt");
        Files.createDirectory(dirCollision);
        RejectedRequestLogger dirLogger = new RejectedRequestLogger(dirCollision);
        assertThrows(RejectedRequestLoggingException.class,
                () -> dirLogger.logRejectedRequest(RejectionReasonCode.NON_SSBT_TOPIC, "1.0"));

        Path ioFailFile = tempDir.resolve("io_fail.txt");
        RejectedRequestLogger ioFailLogger = new RejectedRequestLogger(ioFailFile) {
            @Override
            protected void writeAndForceSingleChannel(Path targetPath, String payload) throws IOException {
                throw new IOException("Simulated disk write failure");
            }
        };
        assertThrows(RejectedRequestLoggingException.class,
                () -> ioFailLogger.logRejectedRequest(RejectionReasonCode.NON_SSBT_TOPIC, "1.0"));
    }

    @Test
    void startupPurgeRemovesEntriesOlderThan90DaysSafelyAndKeepsRecentOnes() throws Exception {
        Path logFile = tempDir.resolve("purge_rejected.txt");
        Instant now = Instant.parse("2026-12-07T00:00:00Z");
        Instant expired = Instant.parse("2026-09-07T23:59:59Z"); // > 90 days before 2026-12-07
        Instant fresh = Instant.parse("2026-11-15T00:00:00Z");

        String header = TxtRecordCodec.encodeHeader("F3_REJECTED_REQUESTS", 1);
        String oldRow = TxtRecordCodec.encodeRecord(new String[] {
                expired.toString(), "REJECTED_NON_SCOPE_REQUEST", "NON_SSBT_TOPIC", "1.0"
        });
        String newRow = TxtRecordCodec.encodeRecord(new String[] {
                fresh.toString(), "REJECTED_NON_SCOPE_REQUEST", "PROHIBITED_REGULATED_ADVICE", "1.0"
        });
        TxtRecordCodec.writeLines(logFile, new String[] { header, oldRow, newRow });

        RejectedRequestLogger logger = new RejectedRequestLogger(logFile, Clock.fixed(now, ZoneOffset.UTC));
        int removed = logger.purgeExpiredEntries();

        assertEquals(1, removed);
        String[] remaining = TxtRecordCodec.readLines(logFile);
        assertEquals(2, remaining.length);
        assertEquals(header, remaining[0]);
        assertTrue(remaining[1].contains("2026-11-15T00:00:00Z"));
    }
}
