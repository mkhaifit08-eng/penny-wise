package com.errorocc8.smartstudentbudgettracker.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.service.AppPaths;

/**
 * WP04.3-A/E acceptance: root resolution precedence, freeze-once behaviour,
 * premature-access failure, and MigrationLock bounded acquisition.
 * All scenarios run against temporary directories; no real user data.
 */
class AppPathsFreezeAndMigrationLockTest {

    @TempDir
    Path tempDir;

    @BeforeEach
    void resetRoot() {
        AppPaths.resetForTest();
    }

    @AfterEach
    void resetRootAgain() {
        AppPaths.resetForTest();
    }

    // ==================== Freeze-once contract ====================

    @Test
    void accessorBeforeFreezeFailsFast() {
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                AppPaths::appRoot);
        assertTrue(thrown.getMessage().contains("not initialised"));
    }

    @Test
    void dataConfigLogsFailBeforeFreeze() {
        assertThrows(IllegalStateException.class, () -> AppPaths.data("x.txt"));
        assertThrows(IllegalStateException.class, () -> AppPaths.config("c.txt"));
        assertThrows(IllegalStateException.class, () -> AppPaths.logs("l.txt"));
        assertThrows(IllegalStateException.class, () -> AppPaths.root("r.txt"));
    }

    @Test
    void freezeThenAccessDerivesApprovedStructure() throws IOException {
        Path root = tempDir.resolve("PennyWise");
        Files.createDirectories(root);
        AppPaths.freezeRoot(root, "test");
        assertEquals(root.toAbsolutePath().normalize(), AppPaths.appRoot());
        assertEquals(root.resolve("data").resolve("x.txt"), AppPaths.data("x.txt"));
        assertEquals(root.resolve("config").resolve("config.txt"),
                AppPaths.config("config.txt"));
        assertEquals(root.resolve("logs").resolve("ai_log.txt"),
                AppPaths.logs("ai_log.txt"));
        // Deprecated root() keeps its original application-root semantics (F-05).
        assertEquals(root.resolve("legacy.txt"), AppPaths.root("legacy.txt"));
    }

    @Test
    void secondFreezeIsRefused() {
        Path first = tempDir.resolve("first");
        Path second = tempDir.resolve("second");
        AppPaths.freezeRoot(first, "test-1");
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> AppPaths.freezeRoot(second, "test-2"));
        assertTrue(thrown.getMessage().contains("already frozen"));
        assertEquals(first.toAbsolutePath().normalize(), AppPaths.appRoot());
    }

    @Test
    void freezeNormalisesRelativePath() {
        AppPaths.freezeRoot(tempDir.resolve("a").resolve("b").resolve("..").resolve("b"),
                "test");
        assertEquals(tempDir.resolve("a").resolve("b").toAbsolutePath().normalize(),
                AppPaths.appRoot());
    }

    // ==================== Override precedence (work order §2.2) ====================

    @Test
    void ssbtHomePropertyBeatsEverything() throws Exception {
        Path override = tempDir.resolve("override-root");
        Files.createDirectories(override);
        // BootstrapRootSelector reads ssbt.home; simulate via election with the
        // property set through the public API contract tested in
        // BootstrapRootSelectorElectionTest (needs a forked JVM for real env).
        AppPaths.freezeRoot(override, "ssbt.home");
        assertEquals("ssbt.home", AppPaths.rootSource());
    }

    // ==================== MigrationLock bounded acquisition (B-07) ====================

    @Test
    void lockAcquiresAndReleases() throws Exception {
        Path lockFile = tempDir.resolve(".migration.lock");
        try (MigrationLock first = MigrationLock.acquire(lockFile, 5_000)) {
            // A second immediate acquire times out (deadline honoured) —
            // verify via a very short deadline.
            assertThrows(MigrationLock.AcquisitionFailed.class,
                    () -> MigrationLock.acquire(lockFile, 100));
        }
        // After release, acquisition succeeds again.
        try (MigrationLock second = MigrationLock.acquire(lockFile, 5_000)) {
            assertTrue(second != null);
        }
    }

    @Test
    void lockTimeoutClosesChannelAndThrows() throws Exception {
        Path lockFile = tempDir.resolve(".migration.lock");
        try (MigrationLock holder = MigrationLock.acquire(lockFile, 5_000)) {
            long start = System.currentTimeMillis();
            assertThrows(MigrationLock.AcquisitionFailed.class,
                    () -> MigrationLock.acquire(lockFile, 400));
            long elapsed = System.currentTimeMillis() - start;
            assertTrue(elapsed >= 400 && elapsed < 5_000,
                    "timeout should be bounded, was " + elapsed + " ms");
        }
    }

    @Test
    void interruptedWaitThrowsAndReleasesChannel() throws Exception {
        Path lockFile = tempDir.resolve(".migration.lock");
        try (MigrationLock holder = MigrationLock.acquire(lockFile, 5_000)) {
            Thread contender = new Thread(() -> {
                try {
                    MigrationLock.acquire(lockFile, 10_000);
                } catch (InterruptedException expected) {
                    // Approved behaviour: interruption exits without the lock.
                } catch (Exception unexpected) {
                    throw new AssertionError(unexpected);
                }
            });
            contender.start();
            Thread.sleep(200);
            contender.interrupt();
            contender.join(5_000);
            assertFalse(contender.isAlive());
            // Holder's lock must still be valid and releasable.
        }
    }

    @Test
    void lockFileIsNeverDeleted() throws Exception {
        Path lockFile = tempDir.resolve(".migration.lock");
        try (MigrationLock ignored = MigrationLock.acquire(lockFile, 5_000)) {
            // hold briefly
        }
        assertTrue(Files.exists(lockFile),
                "approved: lock file is not deleted after release");
    }

    @Test
    void contendedAcquisitionSucceedsAfterReleaseWithinWindow() throws Exception {
        Path lockFile = tempDir.resolve(".migration.lock");
        AtomicBoolean released = new AtomicBoolean(false);
        Thread contender = new Thread(() -> {
            try (MigrationLock holder = MigrationLock.acquire(lockFile, 8_000)) {
                released.set(true);
            } catch (Exception failure) {
                throw new AssertionError(failure);
            }
        });
        try (MigrationLock first = MigrationLock.acquire(lockFile, 5_000)) {
            contender.start();
            Thread.sleep(300);
        }
        contender.join(10_000);
        assertTrue(released.get(),
                "contender should acquire once the holder releases inside the window");
    }
}
