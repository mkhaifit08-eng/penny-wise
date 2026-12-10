package com.errorocc8.smartstudentbudgettracker.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.bootstrap.LegacyMigrationService;
import com.errorocc8.smartstudentbudgettracker.bootstrap.LegacyMigrationService.Result;
import com.errorocc8.smartstudentbudgettracker.bootstrap.LegacyMigrationService.State;

/**
 * PKG-ASSUME-04 verification (work order: persistence recovery at migrated
 * root). Closes the evidence gap between "files were copied" and "recovery
 * replays correctly at the destination".
 *
 * <p>Pending operations are prepared with the real {@link PersistenceCoordinator}
 * write path using its failure-hook injection points — no mocked recovery. Two
 * scenarios, each with its own legacy root (the coordinator's real semantics
 * roll a PREPARED journal back at the start of the next write, so two pending
 * operations cannot coexist in one data root):</p>
 * <ol>
 *   <li><strong>COMMITTED crash</strong> (hook at {@code AFTER_COMMITTED}):
 *       the staged replacement is already applied to the target; recovery at
 *       the destination must verify and accept it exactly once
 *       (idempotent-skip on matching digest).</li>
 *   <li><strong>PREPARED crash</strong> (crash after the PREPARED state is
 *       durable, before any staged apply): recovery at the destination must
 *       roll back (old record intact, staged-new never adopted).</li>
 * </ol>
 *
 * <p>Isolated temporary directories only; no real user data.</p>
 */
class PersistenceRecoveryAtMigratedRootTest {

    @TempDir
    Path tempDir;

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    /**
     * COMMITTED pending operation: migrated, then replayed by a fresh
     * coordinator at the destination; second recovery is idempotent.
     */
    @Test
    void committedPendingOperationMigratesAndReplaysAtDestinationRoot() throws Exception {
        // ==================== Phase A: legacy pending state ====================
        Path legacyRoot = tempDir.resolve("legacy-committed");
        Path legacyData = legacyRoot.resolve("data");
        Files.createDirectories(legacyData);
        Path savings = legacyData.resolve("savings.txt");
        Files.writeString(savings, "legacy-savings");

        PersistenceCoordinator coordinator = new PersistenceCoordinator(legacyData,
                point -> { if ("AFTER_COMMITTED".equals(point)) throw new SimulatedCrash(); });
        assertThrows(SimulatedCrash.class,
                () -> coordinator.writeAtomically(Map.of(savings, bytes("committed-new-savings"))));

        // Genuine COMMITTED journal survived the simulated crash (state file +
        // manifest + staged copy). The staged apply happened before COMMITTED,
        // so the legacy target already holds the new content.
        Path operation = firstOperation(legacyData);
        assertEquals("COMMITTED", Files.readString(operation.resolve("state")).trim());
        assertTrue(Files.exists(operation.resolve("manifest.bin")));
        assertTrue(Files.exists(operation.resolve("staged").resolve("0")));
        assertEquals("committed-new-savings", Files.readString(savings));

        String expectedSavings = "committed-new-savings";

        // ==================== Phase B: migrate ====================
        Path base = tempDir.resolve("base-committed");
        LegacyMigrationService migration = new LegacyMigrationService(legacyRoot, base);
        Result result = migration.migrate();
        assertInstanceOf(Result.Completed.class, result,
                "migration must complete with integrity verification");
        assertEquals(State.COMPLETED, migration.readMarker());
        Path destData = base.resolve("data");
        assertTrue(Files.isDirectory(destData.resolve(".persistence").resolve("operations")),
                ".persistence/ present at destination");
        assertTrue(Files.readString(base.resolve("data/.pkg_migration_manifest"))
                .contains(".persistence"),
                "manifest must record the copied .persistence/ journal state");
        // Legacy source untouched by migration.
        assertEquals("committed-new-savings", Files.readString(legacyData.resolve("savings.txt")));
        assertTrue(Files.exists(firstOperation(legacyData)),
                "legacy pending operation untouched by migration");

        // ==================== Phase C: recover at destination ====================
        PersistenceCoordinator destinationCoordinator = new PersistenceCoordinator(destData);
        destinationCoordinator.recover();

        assertEquals(expectedSavings, Files.readString(destData.resolve("savings.txt")),
                "COMMITTED operation replayed (idempotent re-apply of staged data)");
        assertTrue(remainingOperations(destData).isEmpty(),
                "recovered operation cleaned up after replay; no journal lost or duplicated");

        // Legacy root still untouched by the destination-side recovery.
        assertEquals("committed-new-savings", Files.readString(legacyData.resolve("savings.txt")));
        assertTrue(Files.exists(firstOperation(legacyData)),
                "legacy pending journal remains exactly as migrated");

        // ==================== Phase D: idempotency ====================
        new PersistenceCoordinator(destData).recover();
        assertEquals(expectedSavings, Files.readString(destData.resolve("savings.txt")),
                "second recovery must not re-apply the operation twice");
        assertTrue(remainingOperations(destData).isEmpty(),
                "state remains consistent after second recovery");
    }

    /**
     * PREPARED pending operation: migrated, then rolled back by a fresh
     * coordinator at the destination; second recovery is idempotent.
     */
    @Test
    void preparedPendingOperationMigratesAndRollsBackAtDestinationRoot() throws Exception {
        // ==================== Phase A: legacy pending state ====================
        Path legacyRoot = tempDir.resolve("legacy-prepared");
        Path legacyData = legacyRoot.resolve("data");
        Files.createDirectories(legacyData);
        Path transactions = legacyData.resolve("transactions.txt");
        Files.writeString(transactions, "legacy-transactions");

        // Crash after PREPARED is durable but before the try block applies any
        // staged data — an Error there is not caught by the coordinator's
        // (IOException|RuntimeException) rollback, so a genuine PREPARED
        // journal survives the "restart".
        PersistenceCoordinator coordinator = new PersistenceCoordinator(legacyData,
                point -> { if ("AFTER_PREPARED".equals(point)) throw new SimulatedCrash(); });
        assertThrows(SimulatedCrash.class,
                () -> coordinator.writeAtomically(Map.of(transactions, bytes("prepared-new-transactions"))));

        Path operation = firstOperation(legacyData);
        assertEquals("PREPARED", Files.readString(operation.resolve("state")).trim());
        assertTrue(Files.exists(operation.resolve("manifest.bin")));
        assertTrue(Files.exists(operation.resolve("staged").resolve("0")));
        assertTrue(Files.exists(operation.resolve("backup").resolve("0")));
        // No staged apply happened: the legacy record is still the old value.
        assertEquals("legacy-transactions", Files.readString(transactions));

        String expectedTransactions = "legacy-transactions";

        // ==================== Phase B: migrate ====================
        Path base = tempDir.resolve("base-prepared");
        LegacyMigrationService migration = new LegacyMigrationService(legacyRoot, base);
        Result result = migration.migrate();
        assertInstanceOf(Result.Completed.class, result,
                "migration must complete with integrity verification");
        assertEquals(State.COMPLETED, migration.readMarker());
        Path destData = base.resolve("data");
        assertTrue(Files.isDirectory(destData.resolve(".persistence").resolve("operations")));
        assertEquals("legacy-transactions", Files.readString(legacyData.resolve("transactions.txt")),
                "legacy source unchanged by migration");

        // ==================== Phase C: recover at destination ====================
        PersistenceCoordinator destinationCoordinator = new PersistenceCoordinator(destData);
        destinationCoordinator.recover();

        assertEquals(expectedTransactions, Files.readString(destData.resolve("transactions.txt")),
                "PREPARED operation rolled back: old record restored, staged-new never adopted");
        assertTrue(remainingOperations(destData).isEmpty(),
                "rolled-back operation cleaned up; nothing lost");
        assertEquals("legacy-transactions", Files.readString(legacyData.resolve("transactions.txt")),
                "legacy root still untouched by destination-side recovery");
        assertTrue(Files.exists(firstOperation(legacyData)),
                "legacy pending journal remains exactly as migrated");

        // ==================== Phase D: idempotency ====================
        new PersistenceCoordinator(destData).recover();
        assertEquals(expectedTransactions, Files.readString(destData.resolve("transactions.txt")),
                "second recovery did not disturb the rolled-back record");
        assertTrue(remainingOperations(destData).isEmpty(),
                "state remains consistent after second recovery");
    }

    /** Directories remaining under .persistence/operations after recovery. */
    private static java.util.List<Path> remainingOperations(Path dataRoot) throws IOException {
        Path operations = dataRoot.resolve(".persistence").resolve("operations");
        if (!Files.isDirectory(operations)) {
            return java.util.List.of();
        }
        try (var stream = Files.list(operations)) {
            return stream.filter(Files::isDirectory).toList();
        }
    }

    private static Path firstOperation(Path dataRoot) throws IOException {
        try (var operations = Files.list(dataRoot.resolve(".persistence").resolve("operations"))) {
            return operations.findFirst().orElseThrow();
        }
    }

    private static final class SimulatedCrash extends Error {
    }
}
