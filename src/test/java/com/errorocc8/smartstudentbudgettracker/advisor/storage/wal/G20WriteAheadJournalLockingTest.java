package com.errorocc8.smartstudentbudgettracker.advisor.storage.wal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.ReadableByteChannel;
import java.nio.channels.SeekableByteChannel;
import java.nio.channels.WritableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessMode;
import java.nio.file.CopyOption;
import java.nio.file.DirectoryStream;
import java.nio.file.FileStore;
import java.nio.file.FileSystem;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.OpenOption;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.nio.file.StandardOpenOption;
import java.nio.file.WatchService;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.FileAttributeView;
import java.nio.file.attribute.UserPrincipalLookupService;
import java.nio.file.spi.FileSystemProvider;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.application.AssessmentPersistenceStartupService;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AssessmentPersistenceStartupService.RecoveryOutcome;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AssessmentPersistenceStartupService.RecoveryStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.IdCounterManager;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.PersistedAssessmentRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.Wp04Fixtures;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.repository.AssessmentHistoryRepository;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.repository.AssessmentSnapshotRepository;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.repository.AssessmentTransactionCoordinator;

/**
 * Focused verification closeout suite for G-20 ({@link WriteAheadJournal} dual-layer
 * locking under WP08-02-G19-VC01):
 * <ul>
 *   <li>VC02: Same-JVM multi-thread mutual exclusion across equivalent paths without
 *       {@link java.nio.channels.OverlappingFileLockException}</li>
 *   <li>VC03: Cross-JVM two-process mutual exclusion on the OS {@link FileLock}</li>
 *   <li>VC04: Critical-section retention across both write and {@code FileChannel.force(true)}
 *       inside {@link WriteAheadJournal#append} and standalone {@link WriteAheadJournal#force()}</li>
 *   <li>VC05: WAL {@link WriteAheadJournal#scan()} and startup recovery locking coordination</li>
 *   <li>VC06: Lock release after normal completion, write/force I/O failures, scan failures,
 *       and unexpected child-process termination</li>
 * </ul>
 */
class G20WriteAheadJournalLockingTest {

    @TempDir
    Path tempDir;

    // ==================== VC02: Same-JVM Mutual Exclusion ====================

    @Test
    void sameJvmConcurrentAppendForceAndScanEnforceStrictMutualExclusionWithoutOverlappingLock()
            throws Exception {
        Path walDir = Files.createDirectories(tempDir.resolve("vc02_same_jvm"));
        Path realJournal = walDir.resolve("f3_assessment_journal.txt");
        Path canonicalLock = walDir.resolve("f3_assessment_journal.txt.lock");
        Path nonNormalizedLock = walDir.resolve("nested").resolve("..")
                .resolve("f3_assessment_journal.txt.lock");

        AtomicInteger activeHolders = new AtomicInteger(0);
        AtomicInteger maxConcurrentHolders = new AtomicInteger(0);
        AtomicInteger forceCount = new AtomicInteger(0);

        ChannelHook exclusivityHook = new ChannelHook() {
            @Override
            public void onOpen() {
                int current = activeHolders.incrementAndGet();
                maxConcurrentHolders.accumulateAndGet(current, Math::max);
            }

            @Override
            public void onForce(boolean metaData) {
                forceCount.incrementAndGet();
            }

            @Override
            public void onClose() {
                activeHolders.decrementAndGet();
            }
        };

        Path observedJournal = wrapJournalPath(realJournal, exclusivityHook);
        WriteAheadJournal instanceA = new WriteAheadJournal(observedJournal, canonicalLock);
        WriteAheadJournal instanceB = new WriteAheadJournal(observedJournal, nonNormalizedLock);

        int writerThreads = 6;
        int appendsPerWriter = 8;
        int totalAppends = writerThreads * appendsPerWriter;
        AtomicLong nextSeq = new AtomicLong(1);
        CountDownLatch startGate = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(writerThreads + 4);
        List<Future<?>> futures = new ArrayList<>();

        try {
            for (int t = 0; t < writerThreads; t++) {
                final WriteAheadJournal target = (t % 2 == 0) ? instanceA : instanceB;
                futures.add(pool.submit(() -> {
                    awaitLatch(startGate);
                    for (int i = 0; i < appendsPerWriter; i++) {
                        long seq = nextSeq.getAndIncrement();
                        target.append(seq, seq, WriteAheadJournal.TYPE_PREPARED,
                                "2|ASM-" + seq + "|SNAP-" + seq);
                    }
                    return null;
                }));
            }
            for (int t = 0; t < 2; t++) {
                final WriteAheadJournal target = (t == 0) ? instanceA : instanceB;
                futures.add(pool.submit(() -> {
                    awaitLatch(startGate);
                    for (int i = 0; i < 6; i++) {
                        if (Files.exists(realJournal)) {
                            target.force();
                        }
                    }
                    return null;
                }));
            }
            for (int t = 0; t < 2; t++) {
                final WriteAheadJournal target = (t == 0) ? instanceA : instanceB;
                futures.add(pool.submit(() -> {
                    awaitLatch(startGate);
                    for (int i = 0; i < 6; i++) {
                        try {
                            target.scan();
                        } catch (IllegalStateException expectedWhenConcurrentSeqsCommitOutOfOrder) {
                            // Thread sequence assignment is external to journal.append;
                            // lock mutual exclusion and zero OverlappingFileLockException are asserted.
                        }
                    }
                    return null;
                }));
            }

            startGate.countDown();
            for (Future<?> future : futures) {
                future.get(15, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertEquals(1, maxConcurrentHolders.get(),
                "At most one thread may hold an open WAL journal channel inside the dual lock");
        assertEquals(0, activeHolders.get(), "All journal channels must be closed on exit");
        assertTrue(forceCount.get() >= totalAppends,
                "Every append must execute FileChannel.force(true) inside the lock");

        List<String> lines = Files.readAllLines(realJournal, StandardCharsets.UTF_8);
        assertEquals(totalAppends, lines.size());
        String rawText = Files.readString(realJournal, StandardCharsets.UTF_8);
        assertFalse(rawText.contains("\r"), "WAL framing must remain strictly LF-terminated");
        for (String line : lines) {
            assertTrue(line.startsWith("F3WAL|1|"), "Uninterleaved D-7 framing required: " + line);
        }
    }

    // ==================== VC03: Cross-JVM Two-Process Mutual Exclusion ====================

    @Test
    void crossJvmProcessBBlocksWhileProcessAHoldsWalLockAndCompletesAfterRelease()
            throws Exception {
        Path walDir = Files.createDirectories(tempDir.resolve("vc03_cross_jvm"));
        Path journalFile = walDir.resolve("f3_assessment_journal.txt");
        Path lockFile = walDir.resolve("f3_assessment_journal.txt.lock");

        Path processAAcquired = walDir.resolve("processA_acquired.marker");
        Path releaseProcessA = walDir.resolve("processA_release.signal");
        Path processBAttempting = walDir.resolve("processB_attempting.marker");
        Path processBCompleted = walDir.resolve("processB_completed.marker");

        Process processA = null;
        Process processB = null;
        try {
            // Process A acquires WAL lock via WriteAheadJournal.append (paused inside critical section).
            processA = startChildJvm(
                    CrossJvmWalWorker.MODE_HOLD_DURING_APPEND,
                    journalFile.toAbsolutePath().toString(),
                    lockFile.toAbsolutePath().toString(),
                    "1",
                    "payload-from-process-A",
                    processAAcquired.toAbsolutePath().toString(),
                    releaseProcessA.toAbsolutePath().toString());

            waitForMarker(processAAcquired, processA, 15);

            // Process B (separate JVM) attempts WriteAheadJournal.append on the same WAL & lock file.
            processB = startChildJvm(
                    CrossJvmWalWorker.MODE_APPEND_WITH_MARKERS,
                    journalFile.toAbsolutePath().toString(),
                    lockFile.toAbsolutePath().toString(),
                    "2",
                    "payload-from-process-B",
                    processBAttempting.toAbsolutePath().toString(),
                    processBCompleted.toAbsolutePath().toString());

            waitForMarker(processBAttempting, processB, 15);

            // Process B must NOT enter the protected region or complete while Process A holds the lock.
            assertFalse(processB.waitFor(350, TimeUnit.MILLISECONDS),
                    "Process B must remain blocked while Process A holds the OS WAL lock");
            assertFalse(Files.exists(processBCompleted),
                    "Process B must not complete append before Process A releases the WAL lock");

            // Release Process A so it writes record 1, forces durability, and releases the OS lock.
            Files.writeString(releaseProcessA, "release", StandardCharsets.UTF_8);

            assertTrue(processA.waitFor(15, TimeUnit.SECONDS), "Process A did not exit in time");
            assertEquals(0, processA.exitValue(),
                    "Process A failed: " + readProcessOutput(processA));

            // Process B must now acquire the lock, append record 2, and terminate cleanly.
            assertTrue(processB.waitFor(15, TimeUnit.SECONDS), "Process B did not exit in time");
            assertEquals(0, processB.exitValue(),
                    "Process B failed: " + readProcessOutput(processB));
            assertTrue(Files.exists(processBCompleted),
                    "Process B must write completion marker after acquiring released lock");

            // Verify durable WAL contents: strict [seq=1 (Process A), seq=2 (Process B)] with valid CRC32C.
            WriteAheadJournal verifier = new WriteAheadJournal(journalFile, lockFile);
            WriteAheadJournal.JournalScan scan = verifier.scan();
            assertFalse(verifier.isDegraded());
            assertEquals(2, scan.getRecords().length);
            assertEquals(1L, scan.getRecords()[0].getSequence());
            assertEquals("payload-from-process-A", scan.getRecords()[0].getPayload());
            assertEquals(2L, scan.getRecords()[1].getSequence());
            assertEquals("payload-from-process-B", scan.getRecords()[1].getPayload());
        } finally {
            safeWriteSignal(releaseProcessA);
            destroyProcessQuietly(processA);
            destroyProcessQuietly(processB);
        }
    }

    // ==================== VC04: Append-and-Force & Standalone Force Lock Coverage ====================

    @Test
    void appendHoldsOsLockAcrossCompleteWriteAndForceStepBlockingOtherJvmUntilForceReturns()
            throws Exception {
        Path walDir = Files.createDirectories(tempDir.resolve("vc04_append_force"));
        Path realJournal = walDir.resolve("f3_assessment_journal.txt");
        Path lockFile = walDir.resolve("f3_assessment_journal.txt.lock");
        Path childAttempting = walDir.resolve("child_attempting.marker");
        Path childCompleted = walDir.resolve("child_completed.marker");

        List<String> sequenceEvents = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch forceEntered = new CountDownLatch(1);
        CountDownLatch allowForceReturn = new CountDownLatch(1);

        Path observedJournal = wrapJournalPath(realJournal, new ChannelHook() {
            @Override
            public void onOpen() {
                sequenceEvents.add("CHANNEL_OPEN");
            }

            @Override
            public void afterWrite(int bytesWritten) {
                sequenceEvents.add("WRITE_COMPLETED");
            }

            @Override
            public void onForce(boolean metaData) throws IOException {
                sequenceEvents.add("FORCE_ENTERED");
                forceEntered.countDown();
                awaitLatchAsIo(allowForceReturn);
            }

            @Override
            public void afterForce(boolean metaData) {
                sequenceEvents.add("FORCE_COMPLETED");
            }

            @Override
            public void onClose() {
                sequenceEvents.add("CHANNEL_CLOSED");
            }
        });

        WriteAheadJournal parentJournal = new WriteAheadJournal(observedJournal, lockFile);
        ExecutorService parentPool = Executors.newSingleThreadExecutor();
        Process childB = null;
        try {
            Future<?> appendFuture = parentPool.submit(() ->
                    parentJournal.append(1, 1, WriteAheadJournal.TYPE_PREPARED, "first-record"));

            // Wait until write() has completed AND execution is paused inside journalChannel.force(true).
            assertTrue(forceEntered.await(10, TimeUnit.SECONDS),
                    "append() did not reach FileChannel.force(true)");
            assertTrue(Files.size(realJournal) > 0,
                    "Bytes must already be written to the journal channel before force(true) finishes");

            // Launch separate child JVM attempting to append sequence 2 while parent is mid-force(true).
            childB = startChildJvm(
                    CrossJvmWalWorker.MODE_APPEND_WITH_MARKERS,
                    realJournal.toAbsolutePath().toString(),
                    lockFile.toAbsolutePath().toString(),
                    "2",
                    "second-after-force",
                    childAttempting.toAbsolutePath().toString(),
                    childCompleted.toAbsolutePath().toString());

            waitForMarker(childAttempting, childB, 15);

            // Child JVM must remain blocked while parent is still inside force(true).
            assertFalse(childB.waitFor(350, TimeUnit.MILLISECONDS),
                    "Other JVM must not enter append while first operation is inside force(true)");
            assertFalse(Files.exists(childCompleted),
                    "Other JVM must not complete before force(true) finishes and lock releases");
            assertEquals(1, Files.readAllLines(realJournal, StandardCharsets.UTF_8).size(),
                    "Only the first record's bytes may exist before force(true) finishes");

            // Allow force(true) to complete and release the lock.
            allowForceReturn.countDown();
            appendFuture.get(10, TimeUnit.SECONDS);

            assertEquals(
                    List.of("CHANNEL_OPEN", "WRITE_COMPLETED", "FORCE_ENTERED",
                            "FORCE_COMPLETED", "CHANNEL_CLOSED"),
                    sequenceEvents);

            assertTrue(childB.waitFor(15, TimeUnit.SECONDS), "Child JVM did not finish in time");
            assertEquals(0, childB.exitValue(),
                    "Child JVM failed: " + readProcessOutput(childB));
            assertTrue(Files.exists(childCompleted));

            WriteAheadJournal.JournalScan scan =
                    new WriteAheadJournal(realJournal, lockFile).scan();
            assertEquals(2, scan.getRecords().length);
            assertEquals("first-record", scan.getRecords()[0].getPayload());
            assertEquals("second-after-force", scan.getRecords()[1].getPayload());
        } finally {
            allowForceReturn.countDown();
            destroyProcessQuietly(childB);
            parentPool.shutdownNow();
        }
    }

    @Test
    void standaloneForceHoldsOsLockAcrossForceExecutionBlockingOtherJvm() throws Exception {
        Path walDir = Files.createDirectories(tempDir.resolve("vc04_standalone_force"));
        Path realJournal = walDir.resolve("f3_assessment_journal.txt");
        Path lockFile = walDir.resolve("f3_assessment_journal.txt.lock");
        Path childAttempting = walDir.resolve("child_scan_attempting.marker");
        Path childCompleted = walDir.resolve("child_scan_completed.marker");

        // Seed 1 valid record first.
        new WriteAheadJournal(realJournal, lockFile)
                .append(1, 1, WriteAheadJournal.TYPE_PREPARED, "seeded-for-force");

        CountDownLatch forceEntered = new CountDownLatch(1);
        CountDownLatch allowForceReturn = new CountDownLatch(1);
        AtomicInteger standaloneForces = new AtomicInteger(0);

        Path observedJournal = wrapJournalPath(realJournal, new ChannelHook() {
            @Override
            public void onForce(boolean metaData) throws IOException {
                standaloneForces.incrementAndGet();
                forceEntered.countDown();
                awaitLatchAsIo(allowForceReturn);
            }
        });

        WriteAheadJournal forcingJournal = new WriteAheadJournal(observedJournal, lockFile);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        Process childScanner = null;
        try {
            Future<?> forceFuture = pool.submit(() -> {
                forcingJournal.force();
                return null;
            });
            assertTrue(forceEntered.await(10, TimeUnit.SECONDS));

            // Child JVM attempting scan() must block while standalone force() holds the OS lock.
            childScanner = startChildJvm(
                    CrossJvmWalWorker.MODE_SCAN_WITH_MARKERS,
                    realJournal.toAbsolutePath().toString(),
                    lockFile.toAbsolutePath().toString(),
                    "1",
                    "unused",
                    childAttempting.toAbsolutePath().toString(),
                    childCompleted.toAbsolutePath().toString());

            waitForMarker(childAttempting, childScanner, 15);
            assertFalse(childScanner.waitFor(350, TimeUnit.MILLISECONDS),
                    "Child scan() must block while standalone force() holds OS lock");
            assertFalse(Files.exists(childCompleted));

            allowForceReturn.countDown();
            forceFuture.get(10, TimeUnit.SECONDS);
            assertEquals(1, standaloneForces.get());

            assertTrue(childScanner.waitFor(15, TimeUnit.SECONDS));
            assertEquals(0, childScanner.exitValue(),
                    "Child scanner failed: " + readProcessOutput(childScanner));
            assertTrue(Files.exists(childCompleted));
        } finally {
            allowForceReturn.countDown();
            destroyProcessQuietly(childScanner);
            pool.shutdownNow();
        }
    }

    // ==================== VC05: Scan & Startup Recovery Locking Coordination ====================

    @Test
    void startupRecoveryScanAndReplayBlockOnCrossJvmWalLockAndCompleteAfterRelease()
            throws Exception {
        Path seedDir = Files.createDirectories(tempDir.resolve("vc05_seed"));
        PersistedAssessmentRecord seeded = seedOneCompletedTransaction(seedDir);

        // Prepare committed-incomplete WAL (PREPARED + COMMITTED, no COMPLETED; no destinations).
        Path runtimeDir = Files.createDirectories(tempDir.resolve("vc05_runtime"));
        Path runtimeJournal = runtimeDir.resolve("f3_assessment_journal.txt");
        Path runtimeLock = runtimeDir.resolve("f3_assessment_journal.txt.lock");
        List<String> seedLines =
                Files.readAllLines(seedDir.resolve("f3_assessment_journal.txt"),
                        StandardCharsets.UTF_8);
        Files.writeString(runtimeJournal,
                seedLines.get(0) + "\n" + seedLines.get(1) + "\n",
                StandardCharsets.UTF_8);

        Path childAcquired = runtimeDir.resolve("child_lock_acquired.marker");
        Path releaseChild = runtimeDir.resolve("child_lock_release.signal");
        Process childHolder = null;
        ExecutorService recoveryPool = Executors.newSingleThreadExecutor();
        try {
            childHolder = startChildJvm(
                    CrossJvmWalWorker.MODE_HOLD_RAW_LOCK,
                    runtimeJournal.toAbsolutePath().toString(),
                    runtimeLock.toAbsolutePath().toString(),
                    "0",
                    "unused",
                    childAcquired.toAbsolutePath().toString(),
                    releaseChild.toAbsolutePath().toString());

            waitForMarker(childAcquired, childHolder, 15);

            AssessmentPersistenceStartupService startupService =
                    new AssessmentPersistenceStartupService(runtimeDir);
            CountDownLatch recoveryFinished = new CountDownLatch(1);
            Future<RecoveryOutcome> recoveryFuture = recoveryPool.submit(() -> {
                RecoveryOutcome outcome = startupService.recoverAndPublishOnStartup();
                recoveryFinished.countDown();
                return outcome;
            });

            // Startup recovery (calling journal.scan() + replay + journal.append(COMPLETED))
            // must wait until the external JVM releases the WAL lock.
            assertFalse(recoveryFinished.await(350, TimeUnit.MILLISECONDS),
                    "Startup WAL recovery must block while another JVM holds the WAL lock");
            assertFalse(recoveryFuture.isDone(),
                    "Recovery future must remain blocked while external JVM holds WAL lock");
            assertFalse(Files.exists(runtimeDir.resolve("f3_assessments.txt")),
                    "Destination replay must not begin before WAL scan acquires the OS lock");

            Files.writeString(releaseChild, "release", StandardCharsets.UTF_8);
            assertTrue(childHolder.waitFor(15, TimeUnit.SECONDS));
            assertEquals(0, childHolder.exitValue(),
                    "Child holder failed: " + readProcessOutput(childHolder));

            RecoveryOutcome outcome = recoveryFuture.get(15, TimeUnit.SECONDS);
            assertEquals(RecoveryStatus.RECOVERED, outcome.status());
            assertEquals(1, outcome.recoveredAssessmentCount());
            assertNotNull(startupService.findPublishedAssessmentById(seeded.getAssessmentId()));
            assertEquals(3,
                    Files.readAllLines(runtimeJournal, StandardCharsets.UTF_8).size(),
                    "Recovery must append COMPLETED after acquiring the released WAL lock");
        } finally {
            safeWriteSignal(releaseChild);
            destroyProcessQuietly(childHolder);
            recoveryPool.shutdownNow();
        }
    }

    // ==================== VC06: Lock Release on Success, I/O Errors & Process Crash ====================

    @Test
    void locksAreReleasedAfterSuccessWriteIoErrorForceIoErrorMissingForceAndMidScanCorruption()
            throws Exception {
        Path walDir = Files.createDirectories(tempDir.resolve("vc06_error_release"));
        Path realJournal = walDir.resolve("f3_assessment_journal.txt");
        Path lockFile = walDir.resolve("f3_assessment_journal.txt.lock");

        // 1. Standalone force() on non-existent journal throws IOException and releases lock.
        WriteAheadJournal plainJournal = new WriteAheadJournal(realJournal, lockFile);
        assertThrows(IOException.class, plainJournal::force);
        assertCrossJvmCanAcquireAndReleaseLock(realJournal, lockFile, walDir.resolve("p1"));

        // 2. Simulated IOException during write() inside append() throws IllegalStateException & releases lock.
        Path failingWriteJournalPath = wrapJournalPath(realJournal, new ChannelHook() {
            @Override
            public void beforeWrite() throws IOException {
                throw new IOException("Simulated disk write failure while holding WAL lock");
            }
        });
        WriteAheadJournal failingWriteJournal =
                new WriteAheadJournal(failingWriteJournalPath, lockFile);
        IllegalStateException writeEx = assertThrows(IllegalStateException.class,
                () -> failingWriteJournal.append(1, 1, WriteAheadJournal.TYPE_PREPARED, "x"));
        assertNotNull(writeEx.getCause());
        assertCrossJvmCanAcquireAndReleaseLock(realJournal, lockFile, walDir.resolve("p2"));

        // 3. Simulated IOException during force(true) inside append() throws IllegalStateException & releases lock.
        Path failingForceJournalPath = wrapJournalPath(realJournal, new ChannelHook() {
            @Override
            public void onForce(boolean metaData) throws IOException {
                throw new IOException("Simulated disk force failure while holding WAL lock");
            }
        });
        WriteAheadJournal failingForceJournal =
                new WriteAheadJournal(failingForceJournalPath, lockFile);
        IllegalStateException forceEx = assertThrows(IllegalStateException.class,
                () -> failingForceJournal.append(1, 1, WriteAheadJournal.TYPE_PREPARED, "x"));
        assertNotNull(forceEx.getCause());
        assertCrossJvmCanAcquireAndReleaseLock(realJournal, lockFile, walDir.resolve("p3"));

        // 4. Clean out unforced test file, write a mid-file sequence-gap violation, and verify
        //    scan() throws IllegalStateException and still releases both JVM and OS locks.
        Files.deleteIfExists(realJournal);
        plainJournal.append(1, 1, WriteAheadJournal.TYPE_PREPARED, "valid-seq-1");
        // Append sequence 3 directly to trigger fail-closed sequence-gap IllegalStateException in scan().
        plainJournal.append(3, 3, WriteAheadJournal.TYPE_PREPARED, "gap-seq-3");
        assertThrows(IllegalStateException.class, plainJournal::scan);
        assertCrossJvmCanAcquireAndReleaseLock(realJournal, lockFile, walDir.resolve("p4"));
    }

    @Test
    void osFileLockIsReleasedByKernelWhenHoldingChildJvmTerminatesUnexpectedly()
            throws Exception {
        Path walDir = Files.createDirectories(tempDir.resolve("vc06_crash_release"));
        Path journalFile = walDir.resolve("f3_assessment_journal.txt");
        Path lockFile = walDir.resolve("f3_assessment_journal.txt.lock");
        Path childAcquired = walDir.resolve("crashing_child_acquired.marker");
        Path neverSignaled = walDir.resolve("never_written_release.signal");

        Process crashingChild = null;
        try {
            crashingChild = startChildJvm(
                    CrossJvmWalWorker.MODE_HOLD_RAW_LOCK,
                    journalFile.toAbsolutePath().toString(),
                    lockFile.toAbsolutePath().toString(),
                    "0",
                    "unused",
                    childAcquired.toAbsolutePath().toString(),
                    neverSignaled.toAbsolutePath().toString());

            waitForMarker(childAcquired, crashingChild, 15);

            // Abruptly kill the lock-holding JVM process without allowing graceful release.
            crashingChild.destroyForcibly();
            assertTrue(crashingChild.waitFor(10, TimeUnit.SECONDS),
                    "Forcibly terminated child JVM must exit promptly");

            // Parent JVM must now be able to acquire the OS lock cleanly, append, and scan.
            WriteAheadJournal recoveredJournal = new WriteAheadJournal(journalFile, lockFile);
            recoveredJournal.append(1, 1, WriteAheadJournal.TYPE_PREPARED,
                    "recovered-after-child-crash");
            WriteAheadJournal.JournalScan scan = recoveredJournal.scan();
            assertFalse(recoveredJournal.isDegraded());
            assertEquals(1, scan.getRecords().length);
            assertEquals("recovered-after-child-crash", scan.getRecords()[0].getPayload());
        } finally {
            destroyProcessQuietly(crashingChild);
        }
    }

    // ==================== VC03/VC04/VC05 R1: Direct Cross-JVM OS Lock-State Probes ====================

    @Test
    void directCrossJvmTryLockProbeAndKernelLockEntryProveContentionAndPostReleaseAcquirability()
            throws Exception {
        Path walDir = Files.createDirectories(tempDir.resolve("vc03_r1_direct_probe"));
        Path journalFile = walDir.resolve("f3_assessment_journal.txt");
        Path lockFile = walDir.resolve("f3_assessment_journal.txt.lock");

        Path processAAcquired = walDir.resolve("processA_acquired.marker");
        Path releaseProcessA = walDir.resolve("processA_release.signal");
        Path processBAtKernelLock = walDir.resolve("processB_at_kernel_lock.marker");
        Path processBAcquiredKernelLock = walDir.resolve("processB_acquired_kernel_lock.marker");
        Path processBCompleted = walDir.resolve("processB_completed.marker");

        Process processA = null;
        Process processB = null;
        try {
            // 1. Process A enters WriteAheadJournal.append and holds the OS FileLock.
            processA = startChildJvm(
                    CrossJvmWalWorker.MODE_HOLD_DURING_APPEND,
                    journalFile.toAbsolutePath().toString(),
                    lockFile.toAbsolutePath().toString(),
                    "1",
                    "r1-payload-A",
                    processAAcquired.toAbsolutePath().toString(),
                    releaseProcessA.toAbsolutePath().toString());
            waitForMarker(processAAcquired, processA, 15);

            // 2. Direct OS-level tryLock() probe from a separate JVM must observe non-acquirable lock.
            assertEquals(CrossJvmWalWorker.PROBE_CONTENDED_NULL,
                    probeCrossJvmTryLockStatus(lockFile, walDir.resolve("probe_while_A_holds.txt")));

            // 3. Process B starts and deterministically reaches FileChannel.lock(...) inside WriteAheadJournal.append.
            processB = startChildJvm(
                    CrossJvmWalWorker.MODE_APPEND_OBSERVING_KERNEL_LOCK,
                    journalFile.toAbsolutePath().toString(),
                    lockFile.toAbsolutePath().toString(),
                    "2",
                    "r1-payload-B",
                    processBAtKernelLock.toAbsolutePath().toString(),
                    processBAcquiredKernelLock.toAbsolutePath().toString(),
                    processBCompleted.toAbsolutePath().toString());
            waitForMarker(processBAtKernelLock, processB, 15);

            // Process B has reached the OS lock call and has NOT acquired it or completed append.
            assertFalse(Files.exists(processBAcquiredKernelLock),
                    "Process B must remain blocked in FileChannel.lock() while Process A holds the lock");
            assertFalse(Files.exists(processBCompleted),
                    "Process B must not complete append while Process A holds the lock");

            // Second direct separate-JVM tryLock() probe confirms the OS lock remains unavailable.
            assertEquals(CrossJvmWalWorker.PROBE_CONTENDED_NULL,
                    probeCrossJvmTryLockStatus(lockFile,
                            walDir.resolve("probe_while_B_queued_at_lock.txt")));

            // 4. Release Process A; verify Process A and Process B complete in strict lock order.
            Files.writeString(releaseProcessA, "release", StandardCharsets.UTF_8);
            assertTrue(processA.waitFor(15, TimeUnit.SECONDS), "Process A did not exit in time");
            assertEquals(0, processA.exitValue(),
                    "Process A failed: " + readProcessOutput(processA));

            assertTrue(processB.waitFor(15, TimeUnit.SECONDS), "Process B did not exit in time");
            assertEquals(0, processB.exitValue(),
                    "Process B failed: " + readProcessOutput(processB));
            assertTrue(Files.exists(processBAcquiredKernelLock),
                    "Process B must record kernel lock acquisition after Process A releases");
            assertTrue(Files.exists(processBCompleted),
                    "Process B must complete append after acquiring released lock");

            // 5. Post-release direct separate-JVM tryLock() probe confirms lock is acquirable again.
            assertEquals(CrossJvmWalWorker.PROBE_ACQUIRED_EXCLUSIVE,
                    probeCrossJvmTryLockStatus(lockFile,
                            walDir.resolve("probe_after_release.txt")));

            WriteAheadJournal.JournalScan scan =
                    new WriteAheadJournal(journalFile, lockFile).scan();
            assertEquals(2, scan.getRecords().length);
            assertEquals("r1-payload-A", scan.getRecords()[0].getPayload());
            assertEquals("r1-payload-B", scan.getRecords()[1].getPayload());
        } finally {
            safeWriteSignal(releaseProcessA);
            destroyProcessQuietly(processA);
            destroyProcessQuietly(processB);
        }
    }

    @Test
    void directCrossJvmTryLockProbeProvesOsLockHeldThroughoutAppendForceAndStandaloneForce()
            throws Exception {
        Path walDir = Files.createDirectories(tempDir.resolve("vc04_r1_force_probe"));
        Path realJournal = walDir.resolve("f3_assessment_journal.txt");
        Path lockFile = walDir.resolve("f3_assessment_journal.txt.lock");

        // Part A: Pause inside journalChannel.force(true) during WriteAheadJournal.append(...).
        CountDownLatch appendForceEntered = new CountDownLatch(1);
        CountDownLatch allowAppendForceReturn = new CountDownLatch(1);
        Path appendObservedPath = wrapJournalPath(realJournal, new ChannelHook() {
            @Override
            public void onForce(boolean metaData) throws IOException {
                appendForceEntered.countDown();
                awaitLatchAsIo(allowAppendForceReturn);
            }
        });

        WriteAheadJournal appendJournal = new WriteAheadJournal(appendObservedPath, lockFile);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<?> appendFuture = pool.submit(() ->
                    appendJournal.append(1, 1, WriteAheadJournal.TYPE_PREPARED, "r1-force-record"));
            assertTrue(appendForceEntered.await(10, TimeUnit.SECONDS));
            assertTrue(Files.size(realJournal) > 0,
                    "Record bytes must already be written when force(true) is entered");

            // Direct OS-level separate-JVM tryLock() probe during append's force(true) step.
            assertEquals(CrossJvmWalWorker.PROBE_CONTENDED_NULL,
                    probeCrossJvmTryLockStatus(lockFile,
                            walDir.resolve("probe_mid_append_force.txt")));

            allowAppendForceReturn.countDown();
            appendFuture.get(10, TimeUnit.SECONDS);

            // Immediately acquirable once append() + force(true) exits.
            assertEquals(CrossJvmWalWorker.PROBE_ACQUIRED_EXCLUSIVE,
                    probeCrossJvmTryLockStatus(lockFile,
                            walDir.resolve("probe_post_append_force.txt")));

            // Part B: Pause inside channel.force(true) during standalone WriteAheadJournal.force().
            CountDownLatch standaloneForceEntered = new CountDownLatch(1);
            CountDownLatch allowStandaloneForceReturn = new CountDownLatch(1);
            Path standaloneObservedPath = wrapJournalPath(realJournal, new ChannelHook() {
                @Override
                public void onForce(boolean metaData) throws IOException {
                    standaloneForceEntered.countDown();
                    awaitLatchAsIo(allowStandaloneForceReturn);
                }
            });

            WriteAheadJournal standaloneJournal =
                    new WriteAheadJournal(standaloneObservedPath, lockFile);
            Future<?> standaloneFuture = pool.submit(() -> {
                standaloneJournal.force();
                return null;
            });
            assertTrue(standaloneForceEntered.await(10, TimeUnit.SECONDS));

            assertEquals(CrossJvmWalWorker.PROBE_CONTENDED_NULL,
                    probeCrossJvmTryLockStatus(lockFile,
                            walDir.resolve("probe_mid_standalone_force.txt")));

            allowStandaloneForceReturn.countDown();
            standaloneFuture.get(10, TimeUnit.SECONDS);

            assertEquals(CrossJvmWalWorker.PROBE_ACQUIRED_EXCLUSIVE,
                    probeCrossJvmTryLockStatus(lockFile,
                            walDir.resolve("probe_post_standalone_force.txt")));
        } finally {
            allowAppendForceReturn.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void directCrossJvmTryLockProbeProvesOsLockHeldDuringScanAndStartupRecovery()
            throws Exception {
        Path seedDir = Files.createDirectories(tempDir.resolve("vc05_r1_seed"));
        PersistedAssessmentRecord seeded = seedOneCompletedTransaction(seedDir);

        Path runtimeDir = Files.createDirectories(tempDir.resolve("vc05_r1_runtime"));
        Path runtimeJournal = runtimeDir.resolve("f3_assessment_journal.txt");
        Path runtimeLock = runtimeDir.resolve("f3_assessment_journal.txt.lock");
        List<String> seedLines =
                Files.readAllLines(seedDir.resolve("f3_assessment_journal.txt"),
                        StandardCharsets.UTF_8);
        Files.writeString(runtimeJournal,
                seedLines.get(0) + "\n" + seedLines.get(1) + "\n",
                StandardCharsets.UTF_8);

        // Part A: Pause inside Files.readAllBytes(journalFile) during WriteAheadJournal.scan()
        // and directly probe the OS lock from a separate JVM.
        CountDownLatch scanReadEntered = new CountDownLatch(1);
        CountDownLatch allowScanReadContinue = new CountDownLatch(1);
        Path scanObservedPath = wrapJournalPath(runtimeJournal, new ChannelHook() {
            @Override
            public void onOpenByteChannel() throws IOException {
                scanReadEntered.countDown();
                awaitLatchAsIo(allowScanReadContinue);
            }
        });

        WriteAheadJournal scanningJournal = new WriteAheadJournal(scanObservedPath, runtimeLock);
        ExecutorService pool = Executors.newSingleThreadExecutor();
        Process childHolder = null;
        Path releaseChild = runtimeDir.resolve("r1_child_release.signal");
        try {
            Future<WriteAheadJournal.JournalScan> scanFuture = pool.submit(scanningJournal::scan);
            assertTrue(scanReadEntered.await(10, TimeUnit.SECONDS),
                    "scan() did not enter byte-channel read");

            assertEquals(CrossJvmWalWorker.PROBE_CONTENDED_NULL,
                    probeCrossJvmTryLockStatus(runtimeLock,
                            runtimeDir.resolve("probe_mid_scan.txt")));

            allowScanReadContinue.countDown();
            WriteAheadJournal.JournalScan scanResult = scanFuture.get(10, TimeUnit.SECONDS);
            assertEquals(2, scanResult.getRecords().length);

            assertEquals(CrossJvmWalWorker.PROBE_ACQUIRED_EXCLUSIVE,
                    probeCrossJvmTryLockStatus(runtimeLock,
                            runtimeDir.resolve("probe_post_scan.txt")));

            // Part B: External JVM holds runtimeLock; direct tryLock() probe confirms lock
            // unavailability while AssessmentPersistenceStartupService awaits lock release,
            // followed by replay completion and post-recovery tryLock() acquirability.
            Path childAcquired = runtimeDir.resolve("r1_child_acquired.marker");
            childHolder = startChildJvm(
                    CrossJvmWalWorker.MODE_HOLD_RAW_LOCK,
                    runtimeJournal.toAbsolutePath().toString(),
                    runtimeLock.toAbsolutePath().toString(),
                    "0",
                    "unused",
                    childAcquired.toAbsolutePath().toString(),
                    releaseChild.toAbsolutePath().toString());
            waitForMarker(childAcquired, childHolder, 15);

            assertEquals(CrossJvmWalWorker.PROBE_CONTENDED_NULL,
                    probeCrossJvmTryLockStatus(runtimeLock,
                            runtimeDir.resolve("probe_during_recovery_hold.txt")));

            AssessmentPersistenceStartupService startupService =
                    new AssessmentPersistenceStartupService(runtimeDir);
            Future<RecoveryOutcome> recoveryFuture =
                    pool.submit(startupService::recoverAndPublishOnStartup);
            assertFalse(recoveryFuture.isDone());
            assertFalse(Files.exists(runtimeDir.resolve("f3_assessments.txt")));

            Files.writeString(releaseChild, "release", StandardCharsets.UTF_8);
            assertTrue(childHolder.waitFor(15, TimeUnit.SECONDS));
            assertEquals(0, childHolder.exitValue(),
                    "Child holder failed: " + readProcessOutput(childHolder));

            RecoveryOutcome outcome = recoveryFuture.get(15, TimeUnit.SECONDS);
            assertEquals(RecoveryStatus.RECOVERED, outcome.status());
            assertEquals(1, outcome.recoveredAssessmentCount());
            assertNotNull(startupService.findPublishedAssessmentById(seeded.getAssessmentId()));

            assertEquals(CrossJvmWalWorker.PROBE_ACQUIRED_EXCLUSIVE,
                    probeCrossJvmTryLockStatus(runtimeLock,
                            runtimeDir.resolve("probe_post_recovery.txt")));
        } finally {
            allowScanReadContinue.countDown();
            safeWriteSignal(releaseChild);
            destroyProcessQuietly(childHolder);
            pool.shutdownNow();
        }
    }

    // ==================== Child JVM Worker Entry Point ====================

    /**
     * Dedicated child-process entry point used by cross-JVM WAL locking tests.
     * Operates strictly on caller-supplied {@code @TempDir} paths.
     */
    public static final class CrossJvmWalWorker {

        static final String MODE_HOLD_DURING_APPEND = "HOLD_DURING_APPEND";
        static final String MODE_APPEND_WITH_MARKERS = "APPEND_WITH_MARKERS";
        static final String MODE_APPEND_OBSERVING_KERNEL_LOCK = "APPEND_OBSERVING_KERNEL_LOCK";
        static final String MODE_SCAN_WITH_MARKERS = "SCAN_WITH_MARKERS";
        static final String MODE_HOLD_RAW_LOCK = "HOLD_RAW_LOCK";
        static final String MODE_PROBE_TRY_LOCK = "PROBE_TRY_LOCK";

        static final String PROBE_CONTENDED_NULL = "TRY_LOCK_CONTENDED_NULL";
        static final String PROBE_ACQUIRED_EXCLUSIVE = "TRY_LOCK_ACQUIRED_EXCLUSIVE";

        public static void main(String[] args) throws Exception {
            String mode = args[0];
            Path journalFile = Path.of(args[1]);
            Path lockFile = Path.of(args[2]);
            long sequence = Long.parseLong(args[3]);
            String payload = args[4];
            Path firstMarker = Path.of(args[5]);
            Path secondMarkerOrSignal = Path.of(args[6]);
            Path thirdMarker = args.length > 7 ? Path.of(args[7]) : null;

            if (MODE_HOLD_DURING_APPEND.equals(mode)) {
                Path hookedJournal = wrapJournalPath(journalFile, new ChannelHook() {
                    @Override
                    public void beforeWrite() throws IOException {
                        Files.writeString(firstMarker, "locked-in-append", StandardCharsets.UTF_8);
                        waitForFileOrTimeout(secondMarkerOrSignal, 20);
                    }
                });
                WriteAheadJournal journal = new WriteAheadJournal(hookedJournal, lockFile);
                journal.append(sequence, sequence, WriteAheadJournal.TYPE_PREPARED, payload);
                return;
            }

            if (MODE_APPEND_WITH_MARKERS.equals(mode)) {
                WriteAheadJournal journal = new WriteAheadJournal(journalFile, lockFile);
                Files.writeString(firstMarker, "attempting-append", StandardCharsets.UTF_8);
                journal.append(sequence, sequence, WriteAheadJournal.TYPE_PREPARED, payload);
                Files.writeString(secondMarkerOrSignal, "completed-append", StandardCharsets.UTF_8);
                return;
            }

            if (MODE_SCAN_WITH_MARKERS.equals(mode)) {
                WriteAheadJournal journal = new WriteAheadJournal(journalFile, lockFile);
                Files.writeString(firstMarker, "attempting-scan", StandardCharsets.UTF_8);
                WriteAheadJournal.JournalScan scan = journal.scan();
                if (scan.getRecords().length != (int) sequence) {
                    throw new IllegalStateException(
                            "Expected " + sequence + " records, found " + scan.getRecords().length);
                }
                Files.writeString(secondMarkerOrSignal, "completed-scan", StandardCharsets.UTF_8);
                return;
            }

            if (MODE_HOLD_RAW_LOCK.equals(mode)) {
                Path parent = lockFile.toAbsolutePath().getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                try (FileChannel lockChannel = FileChannel.open(lockFile,
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                        FileLock ignored = lockChannel.lock()) {
                    Files.writeString(firstMarker, "raw-lock-held", StandardCharsets.UTF_8);
                    waitForFileOrTimeout(secondMarkerOrSignal, 25);
                }
                return;
            }

            if (MODE_APPEND_OBSERVING_KERNEL_LOCK.equals(mode)) {
                if (thirdMarker == null) {
                    throw new IllegalArgumentException("thirdMarker is required for " + mode);
                }
                Path hookedLock = wrapJournalPath(lockFile, new ChannelHook() {
                    @Override
                    public void beforeLock() throws IOException {
                        Files.writeString(firstMarker, "entering-kernel-lock",
                                StandardCharsets.UTF_8);
                    }

                    @Override
                    public void afterLock() throws IOException {
                        Files.writeString(secondMarkerOrSignal, "acquired-kernel-lock",
                                StandardCharsets.UTF_8);
                    }
                });
                WriteAheadJournal journal = new WriteAheadJournal(journalFile, hookedLock);
                journal.append(sequence, sequence, WriteAheadJournal.TYPE_PREPARED, payload);
                Files.writeString(thirdMarker, "completed-append", StandardCharsets.UTF_8);
                return;
            }

            if (MODE_PROBE_TRY_LOCK.equals(mode)) {
                Path parent = lockFile.toAbsolutePath().getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                try (FileChannel probeChannel = FileChannel.open(lockFile,
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
                    // Never catch OverlappingFileLockException: this runs in a separate JVM
                    // with a single channel, so same-JVM overlap must never occur or be masked.
                    FileLock probeLock = probeChannel.tryLock();
                    if (probeLock == null) {
                        Files.writeString(firstMarker, PROBE_CONTENDED_NULL,
                                StandardCharsets.UTF_8);
                    } else {
                        boolean validExclusive = probeLock.isValid() && !probeLock.isShared();
                        probeLock.release();
                        if (!validExclusive) {
                            throw new IllegalStateException(
                                    "Expected valid exclusive FileLock from tryLock().");
                        }
                        Files.writeString(firstMarker, PROBE_ACQUIRED_EXCLUSIVE,
                                StandardCharsets.UTF_8);
                    }
                }
                return;
            }

            throw new IllegalArgumentException("Unknown worker mode: " + mode);
        }

        private static void waitForFileOrTimeout(Path signal, int timeoutSeconds)
                throws IOException {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds);
            while (!Files.exists(signal) && System.nanoTime() < deadline) {
                try {
                    Thread.sleep(20);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Interrupted waiting for signal " + signal, interrupted);
                }
            }
            if (!Files.exists(signal)) {
                throw new IOException("Timed out waiting for signal: " + signal);
            }
        }
    }

    // ==================== Test-Only NIO Channel Observer (Zero Production Changes) ====================

    private interface ChannelHook {
        default void onOpen() throws IOException {
        }

        default void onOpenByteChannel() throws IOException {
        }

        default void beforeLock() throws IOException {
        }

        default void afterLock() throws IOException {
        }

        default void beforeWrite() throws IOException {
        }

        default void afterWrite(int bytesWritten) throws IOException {
        }

        default void onForce(boolean metaData) throws IOException {
        }

        default void afterForce(boolean metaData) throws IOException {
        }

        default void onClose() throws IOException {
        }
    }

    private static Path wrapJournalPath(Path realJournalPath, ChannelHook hook) {
        FileSystem realFs = realJournalPath.getFileSystem();
        FileSystemProvider realProvider = realFs.provider();
        ObservingFileSystemProvider observingProvider =
                new ObservingFileSystemProvider(realProvider, hook);
        FileSystem observingFs = new ObservingFileSystem(realFs, observingProvider);
        return createPathProxy(realJournalPath, observingFs);
    }

    private static final class ObservingFileSystem extends FileSystem {
        private final FileSystem delegate;
        private final FileSystemProvider provider;

        ObservingFileSystem(FileSystem delegate, FileSystemProvider provider) {
            this.delegate = delegate;
            this.provider = provider;
        }

        @Override
        public FileSystemProvider provider() {
            return provider;
        }

        @Override
        public void close() throws IOException {
            delegate.close();
        }

        @Override
        public boolean isOpen() {
            return delegate.isOpen();
        }

        @Override
        public boolean isReadOnly() {
            return delegate.isReadOnly();
        }

        @Override
        public String getSeparator() {
            return delegate.getSeparator();
        }

        @Override
        public Iterable<Path> getRootDirectories() {
            return delegate.getRootDirectories();
        }

        @Override
        public Iterable<FileStore> getFileStores() {
            return delegate.getFileStores();
        }

        @Override
        public Set<String> supportedFileAttributeViews() {
            return delegate.supportedFileAttributeViews();
        }

        @Override
        public Path getPath(String first, String... more) {
            return delegate.getPath(first, more);
        }

        @Override
        public PathMatcher getPathMatcher(String syntaxAndPattern) {
            return delegate.getPathMatcher(syntaxAndPattern);
        }

        @Override
        public UserPrincipalLookupService getUserPrincipalLookupService() {
            return delegate.getUserPrincipalLookupService();
        }

        @Override
        public WatchService newWatchService() throws IOException {
            return delegate.newWatchService();
        }
    }

    private static Path createPathProxy(Path realPath, FileSystem proxyFs) {
        InvocationHandler handler = (proxy, method, args) -> {
            String name = method.getName();
            if ("getFileSystem".equals(name)) {
                return proxyFs;
            }
            if ("toAbsolutePath".equals(name)) {
                return createPathProxy(realPath.toAbsolutePath(), proxyFs);
            }
            if ("normalize".equals(name)) {
                return createPathProxy(realPath.normalize(), proxyFs);
            }
            if ("equals".equals(name)) {
                Object other = args[0];
                if (other instanceof Path otherPath) {
                    return realPath.equals(unwrapPath(otherPath));
                }
                return false;
            }
            if ("hashCode".equals(name)) {
                return realPath.hashCode();
            }
            if ("toString".equals(name)) {
                return realPath.toString();
            }
            Object unwrappedArg0 = (args != null && args.length == 1 && args[0] instanceof Path p)
                    ? unwrapPath(p)
                    : null;
            if (unwrappedArg0 != null) {
                return invokeUnderlying(method, realPath, new Object[] {unwrappedArg0});
            }
            return invokeUnderlying(method, realPath, args);
        };
        return (Path) Proxy.newProxyInstance(
                G20WriteAheadJournalLockingTest.class.getClassLoader(),
                new Class<?>[] {Path.class, WrappedRealPath.class},
                (proxy, method, args) -> {
                    if ("unwrapRealPath".equals(method.getName())) {
                        return realPath;
                    }
                    return handler.invoke(proxy, method, args);
                });
    }

    private interface WrappedRealPath {
        Path unwrapRealPath();
    }

    private static Path unwrapPath(Path path) {
        if (path instanceof WrappedRealPath wrapped) {
            return wrapped.unwrapRealPath();
        }
        return path;
    }

    private static Object invokeUnderlying(Method method, Object target, Object[] args)
            throws Throwable {
        try {
            return method.invoke(target, args);
        } catch (InvocationTargetException ex) {
            throw ex.getTargetException();
        }
    }

    private static final class ObservingFileSystemProvider extends FileSystemProvider {
        private final FileSystemProvider delegate;
        private final ChannelHook hook;

        ObservingFileSystemProvider(FileSystemProvider delegate, ChannelHook hook) {
            this.delegate = delegate;
            this.hook = hook;
        }

        @Override
        public FileChannel newFileChannel(Path path, Set<? extends OpenOption> options,
                FileAttribute<?>... attrs) throws IOException {
            FileChannel realChannel = delegate.newFileChannel(unwrapPath(path), options, attrs);
            hook.onOpen();
            return new ObservingFileChannel(realChannel, hook);
        }

        @Override
        public SeekableByteChannel newByteChannel(Path path, Set<? extends OpenOption> options,
                FileAttribute<?>... attrs) throws IOException {
            SeekableByteChannel channel =
                    delegate.newByteChannel(unwrapPath(path), options, attrs);
            try {
                hook.onOpenByteChannel();
                return channel;
            } catch (IOException | RuntimeException | Error failure) {
                channel.close();
                throw failure;
            }
        }

        @Override
        public String getScheme() {
            return delegate.getScheme();
        }

        @Override
        public FileSystem newFileSystem(URI uri, Map<String, ?> env) throws IOException {
            return delegate.newFileSystem(uri, env);
        }

        @Override
        public FileSystem getFileSystem(URI uri) {
            return delegate.getFileSystem(uri);
        }

        @Override
        public Path getPath(URI uri) {
            return delegate.getPath(uri);
        }

        @Override
        public DirectoryStream<Path> newDirectoryStream(Path dir,
                DirectoryStream.Filter<? super Path> filter) throws IOException {
            return delegate.newDirectoryStream(unwrapPath(dir), filter);
        }

        @Override
        public void createDirectory(Path dir, FileAttribute<?>... attrs) throws IOException {
            delegate.createDirectory(unwrapPath(dir), attrs);
        }

        @Override
        public void delete(Path path) throws IOException {
            delegate.delete(unwrapPath(path));
        }

        @Override
        public void copy(Path source, Path target, CopyOption... options) throws IOException {
            delegate.copy(unwrapPath(source), unwrapPath(target), options);
        }

        @Override
        public void move(Path source, Path target, CopyOption... options) throws IOException {
            delegate.move(unwrapPath(source), unwrapPath(target), options);
        }

        @Override
        public boolean isSameFile(Path path, Path path2) throws IOException {
            return delegate.isSameFile(unwrapPath(path), unwrapPath(path2));
        }

        @Override
        public boolean isHidden(Path path) throws IOException {
            return delegate.isHidden(unwrapPath(path));
        }

        @Override
        public FileStore getFileStore(Path path) throws IOException {
            return delegate.getFileStore(unwrapPath(path));
        }

        @Override
        public void checkAccess(Path path, AccessMode... modes) throws IOException {
            delegate.checkAccess(unwrapPath(path), modes);
        }

        @Override
        public <V extends FileAttributeView> V getFileAttributeView(Path path, Class<V> type,
                LinkOption... options) {
            return delegate.getFileAttributeView(unwrapPath(path), type, options);
        }

        @Override
        public <A extends BasicFileAttributes> A readAttributes(Path path, Class<A> type,
                LinkOption... options) throws IOException {
            return delegate.readAttributes(unwrapPath(path), type, options);
        }

        @Override
        public Map<String, Object> readAttributes(Path path, String attributes,
                LinkOption... options) throws IOException {
            return delegate.readAttributes(unwrapPath(path), attributes, options);
        }

        @Override
        public void setAttribute(Path path, String attribute, Object value, LinkOption... options)
                throws IOException {
            delegate.setAttribute(unwrapPath(path), attribute, value, options);
        }
    }

    private static final class ObservingFileChannel extends FileChannel {
        private final FileChannel delegate;
        private final ChannelHook hook;

        ObservingFileChannel(FileChannel delegate, ChannelHook hook) {
            this.delegate = delegate;
            this.hook = hook;
        }

        @Override
        public int write(ByteBuffer src) throws IOException {
            hook.beforeWrite();
            int written = delegate.write(src);
            hook.afterWrite(written);
            return written;
        }

        @Override
        public void force(boolean metaData) throws IOException {
            hook.onForce(metaData);
            delegate.force(metaData);
            hook.afterForce(metaData);
        }

        @Override
        protected void implCloseChannel() throws IOException {
            try {
                delegate.close();
            } finally {
                hook.onClose();
            }
        }

        @Override
        public int read(ByteBuffer dst) throws IOException {
            return delegate.read(dst);
        }

        @Override
        public long read(ByteBuffer[] dsts, int offset, int length) throws IOException {
            return delegate.read(dsts, offset, length);
        }

        @Override
        public long write(ByteBuffer[] srcs, int offset, int length) throws IOException {
            return delegate.write(srcs, offset, length);
        }

        @Override
        public long position() throws IOException {
            return delegate.position();
        }

        @Override
        public FileChannel position(long newPosition) throws IOException {
            delegate.position(newPosition);
            return this;
        }

        @Override
        public long size() throws IOException {
            return delegate.size();
        }

        @Override
        public FileChannel truncate(long size) throws IOException {
            delegate.truncate(size);
            return this;
        }

        @Override
        public long transferTo(long position, long count, WritableByteChannel target)
                throws IOException {
            return delegate.transferTo(position, count, target);
        }

        @Override
        public long transferFrom(ReadableByteChannel src, long position, long count)
                throws IOException {
            return delegate.transferFrom(src, position, count);
        }

        @Override
        public int read(ByteBuffer dst, long position) throws IOException {
            return delegate.read(dst, position);
        }

        @Override
        public int write(ByteBuffer src, long position) throws IOException {
            return delegate.write(src, position);
        }

        @Override
        public MappedByteBuffer map(MapMode mode, long position, long size) throws IOException {
            return delegate.map(mode, position, size);
        }

        @Override
        public FileLock lock(long position, long size, boolean shared) throws IOException {
            hook.beforeLock();
            FileLock acquired = delegate.lock(position, size, shared);
            hook.afterLock();
            return acquired;
        }

        @Override
        public FileLock tryLock(long position, long size, boolean shared) throws IOException {
            return delegate.tryLock(position, size, shared);
        }
    }

    // ==================== Subprocess & Fixture Helpers ====================

    private String probeCrossJvmTryLockStatus(Path lockFile, Path resultFile) throws Exception {
        Files.deleteIfExists(resultFile);
        Process probe = null;
        try {
            probe = startChildJvm(
                    CrossJvmWalWorker.MODE_PROBE_TRY_LOCK,
                    lockFile.resolveSibling("unused_probe_journal.txt").toAbsolutePath().toString(),
                    lockFile.toAbsolutePath().toString(),
                    "0",
                    "unused",
                    resultFile.toAbsolutePath().toString(),
                    resultFile.toAbsolutePath().toString());
            assertTrue(probe.waitFor(15, TimeUnit.SECONDS),
                    "Cross-JVM tryLock() probe timed out (tryLock must be non-blocking)");
            assertEquals(0, probe.exitValue(),
                    "Cross-JVM tryLock() probe failed: " + readProcessOutput(probe));
            assertTrue(Files.exists(resultFile),
                    "Cross-JVM tryLock() probe did not write result file");
            return Files.readString(resultFile, StandardCharsets.UTF_8).trim();
        } finally {
            destroyProcessQuietly(probe);
        }
    }

    private void assertCrossJvmCanAcquireAndReleaseLock(
            Path journalFile, Path lockFile, Path markerPrefix) throws Exception {
        Path acquired = Path.of(markerPrefix.toString() + "_acquired.marker");
        Path release = Path.of(markerPrefix.toString() + "_release.signal");
        Files.writeString(release, "immediate-release", StandardCharsets.UTF_8);

        Process probe = null;
        try {
            probe = startChildJvm(
                    CrossJvmWalWorker.MODE_HOLD_RAW_LOCK,
                    journalFile.toAbsolutePath().toString(),
                    lockFile.toAbsolutePath().toString(),
                    "0",
                    "unused",
                    acquired.toAbsolutePath().toString(),
                    release.toAbsolutePath().toString());
            assertTrue(probe.waitFor(15, TimeUnit.SECONDS),
                    "Lock must be released so a separate JVM can acquire it immediately");
            assertEquals(0, probe.exitValue(),
                    "Cross-JVM lock probe failed: " + readProcessOutput(probe));
            assertTrue(Files.exists(acquired));
        } finally {
            destroyProcessQuietly(probe);
        }
    }

    private PersistedAssessmentRecord seedOneCompletedTransaction(Path dir) {
        AssessmentHistoryRepository history =
                new AssessmentHistoryRepository(dir.resolve("f3_assessments.txt"), 4);
        AssessmentSnapshotRepository snapshots =
                new AssessmentSnapshotRepository(dir.resolve("f3_assessment_snapshots.txt"), 4);
        WriteAheadJournal journal = new WriteAheadJournal(
                dir.resolve("f3_assessment_journal.txt"),
                dir.resolve("f3_assessment_journal.txt.lock"));
        IdCounterManager ids = new IdCounterManager(
                dir.resolve("id_counters.txt"),
                dir.resolve("id_counters.txt.lock"));
        ids.register("F3_ASSESSMENT", "F3ASM", 6);
        ids.register("F3_SNAPSHOT", "F3SNP", 6);
        try {
            InstallationState.write(dir.resolve("id_counters.txt"),
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        AssessmentTransactionCoordinator coordinator =
                new AssessmentTransactionCoordinator(history, snapshots, journal, ids);
        return coordinator.createAssessment(
                Wp04Fixtures.makeResult(),
                Wp04Fixtures.makeSnapshot("PENDING", "PENDING"),
                "Seeded for VC05");
    }

    private static Process startChildJvm(String... workerArgs) throws IOException {
        String javaExecutable =
                Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String classpath = System.getProperty("java.class.path");
        List<String> command = new ArrayList<>();
        command.add(javaExecutable);
        command.add("-cp");
        command.add(classpath);
        command.add(CrossJvmWalWorker.class.getName());
        Collections.addAll(command, workerArgs);
        return new ProcessBuilder(command)
                .redirectErrorStream(true)
                .start();
    }

    private static void waitForMarker(Path marker, Process process, int timeoutSeconds)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(timeoutSeconds);
        while (!Files.exists(marker) && System.nanoTime() < deadline) {
            assertTrue(process.isAlive(),
                    () -> "Child JVM exited before writing marker " + marker + ": "
                            + readProcessOutput(process));
            Thread.sleep(20);
        }
        assertTrue(Files.exists(marker), "Timed out waiting for child JVM marker: " + marker);
    }

    private static void safeWriteSignal(Path signalPath) {
        try {
            if (signalPath != null) {
                Files.writeString(signalPath, "release", StandardCharsets.UTF_8);
            }
        } catch (IOException ignored) {
            // Best-effort cleanup signal in finally.
        }
    }

    private static void destroyProcessQuietly(Process process) {
        if (process != null && process.isAlive()) {
            process.destroyForcibly();
            try {
                process.waitFor(5, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static String readProcessOutput(Process process) {
        try {
            return new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            return "<unreadable: " + ex.getMessage() + ">";
        }
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new AssertionError("Timed out waiting on latch.");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted waiting on latch.", interrupted);
        }
    }

    private static void awaitLatchAsIo(CountDownLatch latch) throws IOException {
        try {
            if (!latch.await(10, TimeUnit.SECONDS)) {
                throw new IOException("Timed out waiting on force latch.");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted waiting on force latch.", interrupted);
        }
    }
}
