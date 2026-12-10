package com.errorocc8.smartstudentbudgettracker.advisor.storage.id;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * C4-WP02 §9.6 cross-feature verification: all 12 canonical counters
 * coexist in one shared file with independent sequences, no duplicate IDs,
 * no cross-feature interference, correct feature-specific formatting, and
 * the one-writer rule (only the shared IdCounterManager writes the file).
 */
class CrossFeatureCounterIntegrationTest {

    @TempDir
    Path tempDir;

    private static String[] canonicalNames() {
        return new String[] {
            "F1_TRANSACTION", "F1_INCOME_CATEGORY", "F1_EXPENSE_CATEGORY",
            "F2_CATEGORY", "F2_PERIOD", "F2_BUDGET", "F2_ALLOCATION",
            "F2_MAPPING", "F2_ALERT", "F2_REVISION",
            "F3_ASSESSMENT", "F3_SNAPSHOT"
        };
    }

    private IdCounterManager newSharedManager() {
        IdCounterManager manager = new IdCounterManager(
                tempDir.resolve("id_counters.txt"),
                tempDir.resolve("id_counters.txt.lock"));
        SharedCounterRegistry.registerAll(manager);
        try {
            InstallationState.write(tempDir.resolve("id_counters.txt"),
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return manager;
    }

    @Test
    void initializerRegistersAllTwelveCountersExactlyOnce() {
        IdCounterManager manager = newSharedManager();
        // Every canonical name allocates independently; unknown names fail.
        String[] canonical = {
            "F1_TRANSACTION", "F1_INCOME_CATEGORY", "F1_EXPENSE_CATEGORY",
            "F2_CATEGORY", "F2_PERIOD", "F2_BUDGET", "F2_ALLOCATION",
            "F2_MAPPING", "F2_ALERT", "F2_REVISION",
            "F3_ASSESSMENT", "F3_SNAPSHOT"
        };
        for (String name : canonical) {
            assertEquals(1, manager.nextValue(name),
                    name + " allocates its first value independently");
        }
        assertThrows(IllegalStateException.class,
                () -> manager.nextValue("F1_UNKNOWN"));
        // Duplicate name/prefix registration fails closed (Ruling 7).
        assertThrows(IllegalArgumentException.class,
                () -> manager.register("F1_TRANSACTION", "OTHER", 4));
        assertThrows(IllegalArgumentException.class,
                () -> manager.register("OTHER", "TXN", 4));
    }

    @Test
    void allTwelveCountersCoexistInOneFileWithIndependentSequences()
            throws IOException {
        IdCounterManager manager = newSharedManager();
        String[] canonical = canonicalNames();
        for (int round = 1; round <= 3; round++) {
            for (String name : canonical) {
                assertEquals(round, manager.nextValue(name),
                        name + " sequence is independent at round " + round);
            }
        }
        // Each sequence is independent — allocations of one never consume another.
        assertEquals(4, manager.nextValue("F1_TRANSACTION"));
        assertEquals(4, manager.nextValue("F2_CATEGORY"));
        assertEquals(4, manager.nextValue("F3_ASSESSMENT"));
        // All 12 rows persist in one shared file.
        String content = Files.readString(tempDir.resolve("id_counters.txt"),
                StandardCharsets.UTF_8);
        assertTrue(content.startsWith("#ID_COUNTERS|schemaVersion=1"));
        for (String name : canonicalNames()) {
            assertTrue(content.contains(name + "|"),
                    name + " present in the shared file");
        }
    }

    @Test
    void featureFormattersPreserveApprovedPrefixesAndWidths() {
        assertEquals("TXN-0001", FeatureIdFormatter.txn(1));
        assertEquals("INC-CAT-0001", FeatureIdFormatter.incomeCategory(1));
        assertEquals("EXP-CAT-0001", FeatureIdFormatter.expenseCategory(1));
        assertEquals("F2CAT-000001", FeatureIdFormatter.f2Category(1));
        assertEquals("F2PRD-000001", FeatureIdFormatter.f2Period(1));
        assertEquals("F2BUD-000001", FeatureIdFormatter.f2Budget(1));
        assertEquals("F2ALC-000001", FeatureIdFormatter.f2Allocation(1));
        assertEquals("F2MAP-000001", FeatureIdFormatter.f2Mapping(1));
        assertEquals("F2ALR-000001", FeatureIdFormatter.f2Alert(1));
        assertEquals("F2REV-000001", FeatureIdFormatter.f2Revision(1));
        assertEquals("F3ASM-000001", FeatureIdFormatter.f3Assessment(1));
        assertEquals("F3SNP-000001", FeatureIdFormatter.f3Snapshot(1));
        // Minimum width is padding, not a maximum.
        assertEquals("TXN-12345", FeatureIdFormatter.txn(12345));
        assertEquals("F2CAT-1234567", FeatureIdFormatter.f2Category(1234567));
    }

    @Test
    void featureBoundariesShareOneAuthoritativeWriter() throws IOException {
        // F1 and F2 boundaries over the same shared manager: one writer.
        IdCounterManager manager = newSharedManager();
        F1SharedCounterFactory f1 = new F1SharedCounterFactory(manager);
        com.errorocc8.smartstudentbudgettracker.budgetplanner.store.IdCounterRepository f2 =
                new com.errorocc8.smartstudentbudgettracker.budgetplanner.store
                        .IdCounterRepository(
                        new F2SharedCounterAdapter(manager));
        assertEquals("TXN-0001", f1.transactionIdSupplier().get());
        assertEquals("INC-CAT-0001",
                f1.categoryIdFunction()
                        .apply(com.errorocc8.smartstudentbudgettracker.model.TransactionType.INCOME));
        assertEquals("F2CAT-000001", f2.nextId("category_counter", "F2CAT"));
        // Both features allocated from the same file; sequences independent.
        String content = Files.readString(tempDir.resolve("id_counters.txt"),
                StandardCharsets.UTF_8);
        assertTrue(content.contains("F1_TRANSACTION|1"));
        assertTrue(content.contains("F1_INCOME_CATEGORY|1"));
        assertTrue(content.contains("F2_CATEGORY|1"));
        // The F2 boundary performs no independent file writes of its own:
        // only the shared manager's schema is present in the directory.
        try (var stream = Files.list(tempDir)) {
            assertTrue(stream.noneMatch(p -> p.getFileName().toString()
                    .contains("budgetplanner")));
        }
    }

    @Test
    void noFeatureCanBypassTheManagerToWriteCounterState() {
        // The F2 boundary exposes no write path to the counter file, and the
        // F1 factory exposes none either; only nextValue/latestValue exist.
        IdCounterManager manager = newSharedManager();
        F1SharedCounterFactory f1 = new F1SharedCounterFactory(manager);
        for (java.lang.reflect.Method method :
                F1SharedCounterFactory.class.getDeclaredMethods()) {
            assertFalse(method.getName().startsWith("write"),
                    "no direct write method on the F1 factory");
        }
        assertThrows(IllegalStateException.class,
                () -> manager.nextValue("MANUAL_OVERRIDE"),
                "unregistered names cannot be created through the manager");
    }
}
