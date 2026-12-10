package com.errorocc8.smartstudentbudgettracker.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PersistenceCoordinatorTest {
    @TempDir Path root;

    @Test
    void replacesMultipleFilesAndCanRecoverCommittedOperation() throws Exception {
        Path transactions = root.resolve("transactions.txt");
        Path savings = root.resolve("savings.txt");
        Files.writeString(transactions, "old-transactions");
        Files.writeString(savings, "old-savings");
        Map<Path, byte[]> writes = new LinkedHashMap<>();
        writes.put(transactions, bytes("new-transactions"));
        writes.put(savings, bytes("new-savings"));

        PersistenceCoordinator coordinator = new PersistenceCoordinator(root,
                point -> { if ("AFTER_COMMITTED".equals(point)) throw new SimulatedCrash(); });
        assertThrows(SimulatedCrash.class, () -> coordinator.writeAtomically(writes));

        new PersistenceCoordinator(root).recover();
        assertEquals("new-transactions", Files.readString(transactions));
        assertEquals("new-savings", Files.readString(savings));
    }

    @Test
    void preparedOperationRollsBackAllFilesAfterRestart() throws Exception {
        Path transactions = root.resolve("transactions.txt");
        Path savings = root.resolve("savings.txt");
        Files.writeString(transactions, "old-transactions");
        Map<Path, byte[]> writes = new LinkedHashMap<>();
        writes.put(transactions, bytes("new-transactions"));
        writes.put(savings, bytes("new-savings"));

        PersistenceCoordinator coordinator = new PersistenceCoordinator(root,
                point -> { if ("AFTER_REPLACEMENT".equals(point)) throw new SimulatedCrash(); });
        assertThrows(SimulatedCrash.class, () -> coordinator.writeAtomically(writes));

        new PersistenceCoordinator(root).recover();
        assertEquals("old-transactions", Files.readString(transactions));
        assertFalse(Files.exists(savings));
    }

    @Test
    void rejectsWritesOutsideTheDataRoot() {
        PersistenceCoordinator coordinator = new PersistenceCoordinator(root);
        assertThrows(IllegalArgumentException.class,
                () -> coordinator.writeAtomically(Map.of(root.getParent().resolve("outside.txt"), bytes("x"))));
    }

    @Test
    void committedRecoveryCanFinishAfterCleanupRemovedAStageFile() throws Exception {
        Path transactions = root.resolve("transactions.txt");
        Map<Path, byte[]> writes = Map.of(transactions, bytes("new-transactions"));
        PersistenceCoordinator coordinator = new PersistenceCoordinator(root,
                point -> { if ("AFTER_COMMITTED".equals(point)) throw new SimulatedCrash(); });
        assertThrows(SimulatedCrash.class, () -> coordinator.writeAtomically(writes));

        Path operation = firstOperation();
        Files.delete(operation.resolve("staged/0"));
        new PersistenceCoordinator(root).recover();
        assertEquals("new-transactions", Files.readString(transactions));
    }

    @Test
    void rollbackRecoveryCanFinishAfterCleanupRemovedABackup() throws Exception {
        Path transactions = root.resolve("transactions.txt");
        Files.writeString(transactions, "old-transactions");
        Map<Path, byte[]> writes = Map.of(transactions, bytes("new-transactions"));
        PersistenceCoordinator coordinator = new PersistenceCoordinator(root,
                point -> { if ("AFTER_REPLACEMENT".equals(point)) throw new SimulatedCrash(); });
        assertThrows(SimulatedCrash.class, () -> coordinator.writeAtomically(writes));

        Path operation = firstOperation();
        Files.writeString(transactions, "old-transactions");
        Files.delete(operation.resolve("backup/0"));
        new PersistenceCoordinator(root).recover();
        assertEquals("old-transactions", Files.readString(transactions));
    }

    private Path firstOperation() throws Exception {
        try (var operations = Files.list(root.resolve(".persistence/operations"))) {
            return operations.findFirst().orElseThrow();
        }
    }
    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    private static final class SimulatedCrash extends Error {}
}
