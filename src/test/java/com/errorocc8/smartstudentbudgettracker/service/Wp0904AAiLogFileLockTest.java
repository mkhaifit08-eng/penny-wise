package com.errorocc8.smartstudentbudgettracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.errorocc8.smartstudentbudgettracker.advisor.ai.ConversationHistoryStore;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.RejectedRequestLogger;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.RetentionPurgeService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * WP09-04-A focused tests for {@link AILogFileLock} and its integration with
 * {@link AIHelper} and {@link RetentionPurgeService}:
 * <ul>
 *   <li>Path normalisation and sibling lock-file derivation</li>
 *   <li>Test A: Concurrent same-JVM access (zero OverlappingFileLockException, mutual exclusion)</li>
 *   <li>Test B: Concurrent AIHelper reply appends (no lost/interleaved/corrupted blocks)</li>
 *   <li>Test C: Concurrent append and retention purge coordination</li>
 *   <li>Test D: Guaranteed lock release after IO, checked, and runtime failures</li>
 *   <li>Test E: Regression checks (log-before-display, AILoggingException hierarchy, retention, zero JCF)</li>
 *   <li>Test F: Separate-process (cross-JVM) OS-level exclusive locking</li>
 * </ul>
 */
class Wp0904AAiLogFileLockTest {

    @TempDir
    Path tempDir;

    // ==================== Path resolution & contract validation ====================

    @Test
    void equivalentRelativeAndAbsolutePathsResolveToIdenticalLockFile() {
        Path direct = tempDir.resolve("ai_log.txt");
        Path withDotSegments = tempDir.resolve("nested").resolve("..").resolve("ai_log.txt");

        Path lock1 = AILogFileLock.resolveLockPath(direct);
        Path lock2 = AILogFileLock.resolveLockPath(withDotSegments);

        assertEquals(lock1, lock2);
        assertEquals("ai_log.txt.lock", lock1.getFileName().toString());
        assertEquals(direct.toAbsolutePath().normalize().getParent(), lock1.getParent());
    }

    @Test
    void rejectsNullArgumentsAndRootPaths() {
        Path logPath = tempDir.resolve("ai_log.txt");
        assertThrows(IllegalArgumentException.class, () -> AILogFileLock.resolveLockPath(null));
        Path root = logPath.toAbsolutePath().getRoot();
        if (root != null) {
            assertThrows(IllegalArgumentException.class, () -> AILogFileLock.resolveLockPath(root));
        }
        assertThrows(IllegalArgumentException.class,
                () -> AILogFileLock.withExclusiveLock(logPath, null));
    }

    // ==================== Test A: Concurrent same-JVM access ====================

    @Test
    void testA_concurrentSameJvmAccessAvoidsOverlappingLockAndSerializes() throws Exception {
        Path canonicalLog = tempDir.resolve("ai_log.txt");
        Path altLog = tempDir.resolve("sub").resolve("..").resolve("ai_log.txt");

        int threadCount = 8;
        int iterationsPerThread = 15;
        int expectedEntries = threadCount * iterationsPerThread;

        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startGate = new CountDownLatch(1);
        AtomicInteger activeHolders = new AtomicInteger(0);
        AtomicInteger maxConcurrentHolders = new AtomicInteger(0);
        List<Future<?>> futures = new ArrayList<>();

        try {
            for (int t = 0; t < threadCount; t++) {
                final int threadId = t;
                futures.add(pool.submit(() -> {
                    startGate.await();
                    for (int i = 0; i < iterationsPerThread; i++) {
                        Path target = ((threadId + i) % 2 == 0) ? canonicalLog : altLog;
                        final String marker = "T" + threadId + "-I" + i;
                        AILogFileLock.withExclusiveLock(target, () -> {
                            int current = activeHolders.incrementAndGet();
                            maxConcurrentHolders.accumulateAndGet(current, Math::max);
                            try {
                                Files.writeString(canonicalLog, marker + "\n", StandardCharsets.UTF_8,
                                        StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
                            } finally {
                                activeHolders.decrementAndGet();
                            }
                        });
                    }
                    return null;
                }));
            }
            startGate.countDown();
            for (Future<?> future : futures) {
                future.get(20, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertEquals(1, maxConcurrentHolders.get(), "Lock must enforce strict mutual exclusion");
        List<String> lines = Files.readAllLines(canonicalLog, StandardCharsets.UTF_8);
        assertEquals(expectedEntries, lines.size());
        assertEquals(expectedEntries, new HashSet<>(lines).size());
    }

    // ==================== Test B: Concurrent AIHelper appends ====================

    @Test
    void testB_concurrentAiHelperAppendsProduceCompleteNonCorruptedLogBlocks() throws Exception {
        Path configPath = tempDir.resolve("config.txt");
        Path logPath = tempDir.resolve("ai_log.txt");
        Files.writeString(configPath, "ILMU_API_KEY=test-secret\n", StandardCharsets.UTF_8);

        AtomicInteger counter = new AtomicInteger(0);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            exchange.getRequestBody().readAllBytes();
            int id = counter.incrementAndGet();
            String body = "{\"choices\":[{\"message\":{\"content\":\"REPLY-TOKEN-" + id
                    + "\\nSecond line for " + id + "\"}}]}";
            sendJson(exchange, 200, body);
        });
        server.setExecutor(Executors.newFixedThreadPool(8));
        server.start();

        int threadCount = 8;
        int callsPerThread = 4;
        int totalCalls = threadCount * callsPerThread;
        ExecutorService pool = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Future<List<String>>> futures = new ArrayList<>();

        try {
            String endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions";
            for (int t = 0; t < threadCount; t++) {
                futures.add(pool.submit(() -> {
                    AIHelper helper = new AIHelper(endpoint, "ilmu-glm-5.3", configPath, logPath, 5_000, 5_000);
                    List<String> threadReplies = new ArrayList<>();
                    startGate.await();
                    for (int i = 0; i < callsPerThread; i++) {
                        threadReplies.add(helper.ask("Give budgeting advice."));
                    }
                    return threadReplies;
                }));
            }
            startGate.countDown();
            Set<String> returnedReplies = new HashSet<>();
            for (Future<List<String>> future : futures) {
                returnedReplies.addAll(future.get(30, TimeUnit.SECONDS));
            }
            assertEquals(totalCalls, returnedReplies.size());

            // Parse ai_log.txt strictly as [<Instant>]\n<line1>\n<line2> blocks and verify zero corruption
            String content = Files.readString(logPath, StandardCharsets.UTF_8);
            String[] lines = content.split("\r?\n", -1);
            List<String> loggedReplies = new ArrayList<>();
            int idx = 0;
            while (idx < lines.length) {
                if (lines[idx].isBlank()) {
                    idx++;
                    continue;
                }
                String headerLine = lines[idx];
                assertTrue(isValidTimestampHeader(headerLine),
                        () -> "Expected timestamp header, found: " + headerLine);
                String line1 = lines[idx + 1];
                String line2 = lines[idx + 2];
                loggedReplies.add(line1 + "\n" + line2);
                idx += 3;
            }
            assertEquals(totalCalls, loggedReplies.size(), "All AI replies must be logged without loss");
            assertEquals(returnedReplies, new HashSet<>(loggedReplies),
                    "Logged replies must exactly match returned replies without interleaving");
        } finally {
            pool.shutdownNow();
            server.stop(0);
        }
    }

    // ==================== Test C: Append and purge coordination ====================

    @Test
    void testC_appendAndPurgeCoordinateWithoutLosingCurrentEntries() throws Exception {
        Path configPath = tempDir.resolve("config.txt");
        Path logPath = tempDir.resolve("ai_log.txt");
        Path historyPath = tempDir.resolve("f3_conversation_history.txt");
        Path rejectedPath = tempDir.resolve("f3_rejected_requests.txt");
        Files.writeString(configPath, "ILMU_API_KEY=test-secret\n", StandardCharsets.UTF_8);

        // Seed expired entries (40 days old) prior to concurrent append + purge
        Instant expired1 = Instant.now().minusSeconds(40L * 24 * 3600);
        Instant expired2 = Instant.now().minusSeconds(35L * 24 * 3600);
        Files.writeString(logPath,
                "[" + expired1 + "]\nEXPIRED-ENTRY-1\n\n"
                        + "[" + expired2 + "]\nEXPIRED-ENTRY-2\n\n",
                StandardCharsets.UTF_8);

        AtomicInteger counter = new AtomicInteger(0);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            exchange.getRequestBody().readAllBytes();
            int id = counter.incrementAndGet();
            sendJson(exchange, 200,
                    "{\"choices\":[{\"message\":{\"content\":\"FRESH-ENTRY-" + id + "\"}}]}");
        });
        server.setExecutor(Executors.newFixedThreadPool(6));
        server.start();

        ExecutorService pool = Executors.newFixedThreadPool(6);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Future<String>> appendFutures = new ArrayList<>();
        List<Future<RetentionPurgeService.PurgeSummary>> purgeFutures = new ArrayList<>();

        try {
            String endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions";
            for (int i = 0; i < 12; i++) {
                appendFutures.add(pool.submit(() -> {
                    AIHelper helper = new AIHelper(endpoint, "ilmu-glm-5.3", configPath, logPath, 5_000, 5_000);
                    startGate.await();
                    return helper.ask("Explain emergency savings.");
                }));
            }
            for (int i = 0; i < 4; i++) {
                purgeFutures.add(pool.submit(() -> {
                    RetentionPurgeService purge = new RetentionPurgeService(
                            logPath,
                            new ConversationHistoryStore(historyPath, Clock.systemUTC()),
                            new RejectedRequestLogger(rejectedPath, Clock.systemUTC()),
                            Clock.systemUTC());
                    startGate.await();
                    return purge.runStartupPurge();
                }));
            }
            startGate.countDown();

            Set<String> freshReplies = new HashSet<>();
            for (Future<String> future : appendFutures) {
                freshReplies.add(future.get(30, TimeUnit.SECONDS));
            }
            int totalRemoved = 0;
            for (Future<RetentionPurgeService.PurgeSummary> future : purgeFutures) {
                RetentionPurgeService.PurgeSummary summary = future.get(30, TimeUnit.SECONDS);
                assertTrue(summary.aiLogSucceeded(), () -> "Purge failed: " + summary.aiLogError());
                totalRemoved += summary.aiLogEntriesRemoved();
            }

            // Final purge after all appends settle: must remove 0 and retain all 12 fresh entries
            RetentionPurgeService finalPurge = new RetentionPurgeService(
                    logPath,
                    new ConversationHistoryStore(historyPath, Clock.systemUTC()),
                    new RejectedRequestLogger(rejectedPath, Clock.systemUTC()),
                    Clock.systemUTC());
            RetentionPurgeService.PurgeSummary finalSummary = finalPurge.runStartupPurge();
            assertTrue(finalSummary.aiLogSucceeded());
            assertEquals(0, finalSummary.aiLogEntriesRemoved());
            assertEquals(2, totalRemoved, "Exactly the 2 expired entries must be purged across concurrent purges");

            String content = Files.readString(logPath, StandardCharsets.UTF_8);
            assertFalse(content.contains("EXPIRED-ENTRY-1"));
            assertFalse(content.contains("EXPIRED-ENTRY-2"));
            for (String fresh : freshReplies) {
                assertTrue(content.contains(fresh), () -> "Fresh entry lost during concurrent purge: " + fresh);
            }
        } finally {
            pool.shutdownNow();
            server.stop(0);
        }
    }

    // ==================== Test D: Lock release after failure ====================

    @Test
    void testD_lockIsReleasedAfterIoAndRuntimeFailures() throws Exception {
        Path logPath = tempDir.resolve("ai_log.txt");

        IOException ioFailure = new IOException("simulated I/O failure");
        IOException thrownIo = assertThrows(IOException.class,
                () -> AILogFileLock.withExclusiveLock(logPath, () -> {
                    throw ioFailure;
                }));
        assertSame(ioFailure, thrownIo);

        IllegalStateException runtimeFailure = new IllegalStateException("simulated runtime failure");
        IllegalStateException thrownRuntime = assertThrows(IllegalStateException.class,
                () -> AILogFileLock.withExclusiveLock(logPath, () -> {
                    throw runtimeFailure;
                }));
        assertSame(runtimeFailure, thrownRuntime);

        // Lock must be completely released so a subsequent valid operation succeeds cleanly
        AILogFileLock.withExclusiveLock(logPath, () ->
                Files.writeString(logPath, "RECOVERED\n", StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND));
        assertEquals("RECOVERED\n", Files.readString(logPath, StandardCharsets.UTF_8));
    }

    // ==================== Test E: Existing behaviour regression ====================

    @Test
    void testE_loggingFailureThrowsAiLoggingExceptionSubclassAndWithholdsReply() throws Exception {
        Path configPath = tempDir.resolve("config.txt");
        Files.writeString(configPath, "ILMU_API_KEY=test-secret\n", StandardCharsets.UTF_8);
        Path occupiedFile = tempDir.resolve("occupied");
        Files.writeString(occupiedFile, "not a directory", StandardCharsets.UTF_8);

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            exchange.getRequestBody().readAllBytes();
            sendJson(exchange, 200, "{\"choices\":[{\"message\":{\"content\":\"Secret reply\"}}]}");
        });
        server.start();
        try {
            String endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions";
            AIHelper helper = new AIHelper(endpoint, "ilmu-glm-5.3", configPath,
                    occupiedFile.resolve("ai_log.txt"), 2_000, 2_000);

            AIServiceException ex = assertThrows(AIServiceException.class,
                    () -> helper.ask("Explain savings."));
            assertInstanceOf(AILoggingException.class, ex);
            assertTrue(ex.getMessage().contains("cannot be displayed"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void testE_aiLogFileLockUsesZeroJavaCollectionsAndPreservesRetentionFailureSafety() throws Exception {
        Path lockSource = Path.of("src", "main", "java", "com", "errorocc8",
                "smartstudentbudgettracker", "service", "AILogFileLock.java");
        String source = Files.readString(lockSource, StandardCharsets.UTF_8);
        for (String banned : new String[] {
                "java.util.List", "java.util.ArrayList", "java.util.Map",
                "java.util.HashMap", "java.util.ConcurrentHashMap",
                "java.util.Set", "java.util.Collections" }) {
            assertFalse(source.contains(banned), () -> "Forbidden collection in AILogFileLock: " + banned);
        }

        // Malformed ai_log.txt must still fail safely and leave lock released
        Path aiLog = tempDir.resolve("malformed_ai_log.txt");
        Files.writeString(aiLog, "corrupt entry\n", StandardCharsets.UTF_8);
        Clock fixed = Clock.fixed(Instant.parse("2026-12-07T12:00:00Z"), ZoneOffset.UTC);
        RetentionPurgeService service = new RetentionPurgeService(
                aiLog,
                new ConversationHistoryStore(tempDir.resolve("h.txt"), fixed),
                new RejectedRequestLogger(tempDir.resolve("r.txt"), fixed),
                fixed);
        RetentionPurgeService.PurgeSummary summary = service.runStartupPurge();
        assertFalse(summary.aiLogSucceeded());
        assertEquals("corrupt entry\n", Files.readString(aiLog, StandardCharsets.UTF_8));
        // Subsequent lock acquisition succeeds (not leaked by malformed failure)
        AILogFileLock.withExclusiveLock(aiLog, () -> assertTrue(Files.exists(aiLog)));
    }

    // ==================== Test F: Cross-JVM separate-process OS-level lock ====================

    @Test
    void testF_separateJvmProcessCoordinatesViaOsLevelFileLock() throws Exception {
        Path aiLog = tempDir.resolve("cross_jvm_ai_log.txt");
        Path acquiredMarker = tempDir.resolve("child_acquired.marker");
        Path releaseSignal = tempDir.resolve("child_release.signal");

        String javaExecutable = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("java.class.path");

        Process child = new ProcessBuilder(
                javaExecutable,
                "-cp", classpath,
                CrossJvmLockHolder.class.getName(),
                aiLog.toAbsolutePath().toString(),
                acquiredMarker.toAbsolutePath().toString(),
                releaseSignal.toAbsolutePath().toString())
                .redirectErrorStream(true)
                .start();

        ExecutorService parentPool = Executors.newSingleThreadExecutor();
        try {
            // Wait for child JVM to acquire the OS-level exclusive lock
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            while (!Files.exists(acquiredMarker) && System.nanoTime() < deadline) {
                assertTrue(child.isAlive(), () -> "Child JVM exited early: " + readProcessOutput(child));
                Thread.sleep(25);
            }
            assertTrue(Files.exists(acquiredMarker), "Child JVM did not acquire lock in time");

            // Attempt lock acquisition from the parent JVM while child holds the OS lock
            CountDownLatch parentAcquired = new CountDownLatch(1);
            Future<?> parentTask = parentPool.submit(() -> {
                AILogFileLock.withExclusiveLock(aiLog, () -> {
                    parentAcquired.countDown();
                    Files.writeString(aiLog, "PARENT_AFTER_CHILD\n", StandardCharsets.UTF_8,
                            StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
                });
                return null;
            });

            // Parent must remain blocked while child JVM holds the OS lock
            assertFalse(parentAcquired.await(350, TimeUnit.MILLISECONDS),
                    "Parent JVM must block on OS file lock while child JVM holds it");

            // Signal child to write its closing line and release the lock
            Files.writeString(releaseSignal, "release", StandardCharsets.UTF_8);

            assertTrue(child.waitFor(15, TimeUnit.SECONDS), "Child JVM did not exit in time");
            assertEquals(0, child.exitValue(), () -> "Child JVM failed: " + readProcessOutput(child));

            parentTask.get(15, TimeUnit.SECONDS);

            List<String> lines = Files.readAllLines(aiLog, StandardCharsets.UTF_8);
            assertEquals(List.of("CHILD_HOLDING", "CHILD_RELEASING", "PARENT_AFTER_CHILD"), lines);
        } finally {
            Files.writeString(releaseSignal, "release", StandardCharsets.UTF_8);
            child.destroyForcibly();
            parentPool.shutdownNow();
        }
    }

    /** Standalone entry point spawned in a child JVM by {@link #testF_separateJvmProcessCoordinatesViaOsLevelFileLock()}. */
    public static final class CrossJvmLockHolder {
        public static void main(String[] args) throws Exception {
            Path aiLog = Path.of(args[0]);
            Path acquiredMarker = Path.of(args[1]);
            Path releaseSignal = Path.of(args[2]);

            AILogFileLock.withExclusiveLock(aiLog, () -> {
                Files.writeString(aiLog, "CHILD_HOLDING\n", StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
                Files.writeString(acquiredMarker, "locked", StandardCharsets.UTF_8);
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
                while (!Files.exists(releaseSignal) && System.nanoTime() < deadline) {
                    try {
                        Thread.sleep(25);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        throw new IOException("Interrupted waiting for release signal", interrupted);
                    }
                }
                Files.writeString(aiLog, "CHILD_RELEASING\n", StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
            });
        }
    }

    // ==================== helpers ====================

    private static boolean isValidTimestampHeader(String line) {
        if (line == null || line.length() < 3 || line.charAt(0) != '[' || line.charAt(line.length() - 1) != ']') {
            return false;
        }
        try {
            Instant.parse(line.substring(1, line.length() - 1));
            return true;
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static String readProcessOutput(Process process) {
        try {
            return new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            return "<unreadable: " + ex.getMessage() + ">";
        }
    }
}
