package com.errorocc8.smartstudentbudgettracker.advisor.storage.id;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * WP04.3-D/E: B-06 four-case entity-scan path policy.
 */
class SharedCounterMigratorPathPolicyTest {

    @TempDir
    Path tempDir;

    private Path counterFile(Path dataRoot) {
        return dataRoot.resolve("id_counters.txt");
    }

    @Test
    void relativePathResolvesBesideCounterFileNotCwd() {
        Path dataRoot = tempDir.resolve("data");
        Path resolved = SharedCounterMigrator.resolveEntityScanPath(
                counterFile(dataRoot), "savings.txt");
        assertEquals(dataRoot.resolve("savings.txt").toAbsolutePath().normalize(),
                resolved.toAbsolutePath().normalize());
    }

    @Test
    void absolutePathInsideDataRootIsAccepted() {
        Path dataRoot = tempDir.resolve("data");
        Path inside = dataRoot.resolve("savings.txt");
        Path resolved = SharedCounterMigrator.resolveEntityScanPath(
                counterFile(dataRoot), inside.toString());
        assertEquals(inside.toAbsolutePath().normalize(),
                resolved.toAbsolutePath().normalize());
    }

    @Test
    void absolutePathOutsideDataRootIsRejected() {
        Path dataRoot = tempDir.resolve("data");
        Path outside = tempDir.resolve("elsewhere").resolve("savings.txt");
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> SharedCounterMigrator.resolveEntityScanPath(
                        counterFile(dataRoot), outside.toString()));
        assertTrue(thrown.getMessage().contains("escapes the permitted data directory"));
    }

    @Test
    void traversalEscapeIsRejected() {
        Path dataRoot = tempDir.resolve("data");
        IllegalStateException thrown = assertThrows(IllegalStateException.class,
                () -> SharedCounterMigrator.resolveEntityScanPath(
                        counterFile(dataRoot), "../secret.txt"));
        assertTrue(thrown.getMessage().contains("escapes the permitted data directory"));
    }

    @Test
    void nestedRelativePathInsideRootIsAccepted() {
        Path dataRoot = tempDir.resolve("data");
        Path resolved = SharedCounterMigrator.resolveEntityScanPath(
                counterFile(dataRoot), "recovery/x.txt");
        assertEquals(dataRoot.resolve("recovery").resolve("x.txt")
                        .toAbsolutePath().normalize(),
                resolved.toAbsolutePath().normalize());
    }

    @Test
    void blankPathIsRejected() {
        assertThrows(IllegalStateException.class,
                () -> SharedCounterMigrator.resolveEntityScanPath(
                        counterFile(tempDir.resolve("data")), "  "));
    }
}
