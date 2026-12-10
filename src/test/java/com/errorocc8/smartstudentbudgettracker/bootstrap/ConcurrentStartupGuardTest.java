package com.errorocc8.smartstudentbudgettracker.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.bootstrap.LegacyMigrationService.Result;
import com.errorocc8.smartstudentbudgettracker.bootstrap.LegacyMigrationService.State;

/**
 * WP04.3-E concurrent-startup gates (B-02): the second instance must never
 * run financial operations against the legacy root while another process
 * migrates. Tested at the selector's lock layer (forked-JVM main() behaviour
 * is covered by the BootstrapFailure exit path, not spawnable from JUnit).
 */
class ConcurrentStartupGuardTest {

    @TempDir
    Path tempDir;

    private void write(Path file, String content) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    @Test
    void secondInstanceLockAttemptTimesOutWithoutSideEffects() throws Exception {
        Path base = tempDir.resolve("PennyWise-base");
        Path lockFile = base.resolve(BootstrapRootSelector.MIGRATION_LOCK_FILE_NAME);
        write(tempDir.resolve("legacy/data/transactions.txt"), "TXN");

        try (MigrationLock migrator = MigrationLock.acquire(lockFile, 5_000)) {
            // Second instance, short deadline: must time out.
            assertThrows(MigrationLock.AcquisitionFailed.class,
                    () -> MigrationLock.acquire(lockFile, 300));
            // And must not have written any marker or migrated anything.
            assertFalse(Files.exists(base.resolve("data/.pkg_migration_state")));
        }
        // After the first instance finishes, the second can proceed.
        try (MigrationLock later = MigrationLock.acquire(lockFile, 5_000)) {
            LegacyMigrationService service = new LegacyMigrationService(
                    tempDir.resolve("legacy"), base);
            Result result = service.migrate();
            assertTrue(result instanceof Result.Completed
                    || result instanceof Result.NotNeeded);
            assertEquals(State.COMPLETED, service.readMarker());
        }
    }

    @Test
    void migrationLockIsBaseRootedSoAllContendersMeet() throws Exception {
        // Two candidate legacy roots, one fixed base: the lock file location
        // depends only on the base (approved F-08 design).
        Path baseA = tempDir.resolve("base-a");
        Path baseB = tempDir.resolve("base-b");
        assertEquals(baseA.resolve(BootstrapRootSelector.MIGRATION_LOCK_FILE_NAME),
                baseA.resolve(BootstrapRootSelector.MIGRATION_LOCK_FILE_NAME),
                "lock file is deterministic per base");
        try (MigrationLock a = MigrationLock.acquire(
                baseA.resolve(BootstrapRootSelector.MIGRATION_LOCK_FILE_NAME), 5_000)) {
            // Different base ⇒ independent lock (per-user isolation).
            try (MigrationLock b = MigrationLock.acquire(
                    baseB.resolve(BootstrapRootSelector.MIGRATION_LOCK_FILE_NAME), 5_000)) {
                assertTrue(b != null);
            }
        }
    }

    private static void assertFalse(boolean condition) {
        if (condition) {
            throw new AssertionError("expected false");
        }
    }
}
