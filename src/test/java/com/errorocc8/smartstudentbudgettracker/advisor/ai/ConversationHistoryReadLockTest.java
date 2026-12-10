package com.errorocc8.smartstudentbudgettracker.advisor.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * CR01-07/G-11 corrective test: direct cross-process evidence that the
 * {@code readAllTranscripts} read path holds the same OS-level file lock as
 * append/purge — an external process holding the lock blocks the reader, and
 * after release the reader completes and the lock is handed back.
 *
 * <p>Pattern reused from {@code Wp0904AAiLogFileLockTest.testF}: a child JVM
 * holds the OS lock on the history lock file; the parent's read must block
 * while the child holds it.</p>
 */
class ConversationHistoryReadLockTest {

    @TempDir
    Path tempDir;

    @Test
    void externalJvmOsLockBlocksReadUntilReleased() throws Exception {
        Path history = tempDir.resolve("f3_conversation_history.txt");
        Files.writeString(history,
                "#F3_CONVERSATION_HISTORY|schemaVersion=1\n"
                + "2026-12-08T00:00:00Z|SESS-A|query|reply\n",
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
        Path lockPath = history.resolveSibling(
                history.getFileName() + ".lock");
        Path acquiredMarker = tempDir.resolve("child_acquired.marker");
        Path releaseSignal = tempDir.resolve("child_release.signal");

        String javaExecutable = Path.of(System.getProperty("java.home"), "bin",
                "java").toString();
        String classpath = System.getProperty("java.class.path");

        Process child = new ProcessBuilder(
                javaExecutable, "-cp", classpath,
                ConversationHistoryReadLockTest.ChildLockHolder.class.getName(),
                lockPath.toAbsolutePath().toString(),
                acquiredMarker.toAbsolutePath().toString(),
                releaseSignal.toAbsolutePath().toString())
                .redirectErrorStream(true)
                .start();

        ExecutorService parentPool = Executors.newSingleThreadExecutor();
        try {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
            while (!Files.exists(acquiredMarker) && System.nanoTime() < deadline) {
                assertTrue(child.isAlive(), () -> "Child JVM exited early");
                Thread.sleep(25);
            }
            assertTrue(Files.exists(acquiredMarker),
                    "Child JVM did not acquire the OS lock in time");

            // The parent's read must block while the child JVM holds the
            // OS-level lock (CR01-07: the read path takes the same lock).
            CountDownLatch readFinished = new CountDownLatch(1);
            ConversationHistoryStore store = new ConversationHistoryStore(history);
            Future<Integer> readTask = parentPool.submit(store::countTranscripts);
            CountDownLatch started = new CountDownLatch(1);
            Thread watchdog = new Thread(() -> {
                started.countDown();
                try {
                    Integer ignored = readTask.get(10, TimeUnit.SECONDS);
                    readFinished.countDown();
                } catch (Exception e) {
                    readFinished.countDown(); // a failure also ends the read
                }
            });
            watchdog.setDaemon(true);
            watchdog.start();
            started.await();
            boolean finishedWhileLocked = readFinished.await(350,
                    TimeUnit.MILLISECONDS);
            assertFalse(finishedWhileLocked,
                    "the read must block while the child JVM holds the OS-level"
                    + " lock (CR01-07)");

            // Release the child lock; the read must then complete.
            Files.writeString(releaseSignal, "release", StandardCharsets.UTF_8);
            assertTrue(child.waitFor(15, TimeUnit.SECONDS),
                    "Child JVM did not exit in time");
            Integer count = readTask.get(15, TimeUnit.SECONDS);
            assertEquals(1, count, "the read completes after lock release");
        } finally {
            Files.writeString(releaseSignal, "release", StandardCharsets.UTF_8);
            child.destroyForcibly();
            parentPool.shutdownNow();
        }
    }

    @Test
    void readCompletesAndReleasesLockForSubsequentAppends() throws Exception {
        Path history = tempDir.resolve("f3_conversation_history.txt");
        ConversationHistoryStore store = new ConversationHistoryStore(history);
        store.appendExchange("SESS-A", "query", "reply");
        store.readAllTranscripts();
        store.appendExchange("SESS-A", "query 2", "reply 2");
        assertEquals(2, store.countTranscripts());
    }

    /**
     * Standalone entry point spawned in a child JVM by
     * {@link #externalJvmOsLockBlocksReadUntilReleased}: holds an OS-level
     * exclusive lock on the given lock file until the release signal appears.
     */
    public static final class ChildLockHolder {
        public static void main(String[] args) throws Exception {
            Path lockPath = Path.of(args[0]);
            Path acquiredMarker = Path.of(args[1]);
            Path releaseSignal = Path.of(args[2]);
            try (java.nio.channels.FileChannel channel = java.nio.channels.FileChannel
                    .open(lockPath, StandardOpenOption.CREATE,
                            StandardOpenOption.WRITE);
                    java.nio.channels.FileLock ignored = channel.lock()) {
                Files.writeString(acquiredMarker, "locked",
                        StandardCharsets.UTF_8);
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(15);
                while (!Files.exists(releaseSignal)
                        && System.nanoTime() < deadline) {
                    Thread.sleep(25);
                }
            }
        }

        private static String readProcessOutput(Process process) {
            try {
                InputStream stream = process.getInputStream();
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8));
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    sb.append(line).append('\n');
                }
                return sb.toString();
            } catch (Exception e) {
                return "";
            }
        }
    }
}
