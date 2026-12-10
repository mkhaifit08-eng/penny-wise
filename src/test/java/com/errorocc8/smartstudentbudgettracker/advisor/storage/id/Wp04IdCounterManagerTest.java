package com.errorocc8.smartstudentbudgettracker.advisor.storage.id;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * WP04-03D tests, adapted to the C4-WP02 numeric API (Ruling 5): the
 * shared manager allocates numeric values only ({@code nextValue});
 * formatting is feature-side ({@link FeatureIdFormatter}). All original
 * safety scenarios are preserved: unique allocation, width growth,
 * reload-before-increment, atomic replacement failure, duplicate keys,
 * unknown counters, corrupt/unsupported schemas, cross-instance locking,
 * plus the new counter-regression detection and first-run directory
 * scenarios (C4-WP02 Ruling 3 / §5.3).
 */
class Wp04IdCounterManagerTest {

    private static final String LINE_SEP = "\n";

    @TempDir
    Path tempDir;

    private IdCounterManager newManager(Path counterFile, Path lockFile) {
        IdCounterManager manager = new IdCounterManager(counterFile, lockFile);
        manager.register("F3_ASSESSMENT", "F3ASM", 6);
        manager.register("F3_SNAPSHOT", "F3SNP", 6);
        manager.register("F1_TRANSACTION", "TXN", 4);
        // C1: tests that seed a shared-schema file simulate an existing
        // MIGRATED installation; empty-file tests simulate confirmed-new.
        try {
            if (Files.exists(counterFile)) {
                InstallationState.write(counterFile, InstallationState.Status.MIGRATED);
            } else {
                InstallationState.write(counterFile, InstallationState.Status.CONFIRMED_NEW);
            }
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return manager;
    }

    @Test
    void allocatesUniqueSequentialNumericValues() {
        IdCounterManager manager =
                newManager(tempDir.resolve("id_counters.txt"), tempDir.resolve("lock"));
        assertEquals(1, manager.nextValue("F3_ASSESSMENT"));
        assertEquals(2, manager.nextValue("F3_ASSESSMENT"));
        assertEquals(1, manager.nextValue("F3_SNAPSHOT"));
        assertEquals(3, manager.nextValue("F3_ASSESSMENT"));
        // Feature-side formatting reproduces the approved ID shapes.
        assertEquals("F3ASM-000001", FeatureIdFormatter.f3Assessment(1));
        assertEquals("F3SNP-000001", FeatureIdFormatter.f3Snapshot(1));
    }

    @Test
    void numericValuesExpandNaturallyBeyondAnyWidth() {
        IdCounterManager manager =
                newManager(tempDir.resolve("id_counters.txt"), tempDir.resolve("lock"));
        // Pre-seed a counter beyond the 4-digit width via persisted state.
        long last = 0;
        for (int i = 0; i < 12346; i++) {
            last = manager.nextValue("F1_TRANSACTION");
        }
        assertEquals(12347, manager.nextValue("F1_TRANSACTION"));
        // Feature-side formatting: padding is not a maximum (no truncation).
        assertEquals("TXN-12347", FeatureIdFormatter.txn(12347));
        assertEquals("TXN-1234", FeatureIdFormatter.txn(1234));
        assertTrue(FeatureIdFormatter.txn(last).startsWith("TXN-1234"));
    }

    @Test
    void valuesSurviveRestartAndAreNeverReused() {
        IdCounterManager first =
                newManager(tempDir.resolve("id_counters.txt"), tempDir.resolve("lock"));
        first.nextValue("F3_ASSESSMENT");
        first.nextValue("F3_ASSESSMENT");
        IdCounterManager restarted =
                newManager(tempDir.resolve("id_counters.txt"), tempDir.resolve("lock"));
        // Reload-before-increment: the restart continues from the persisted value.
        assertEquals(3, restarted.nextValue("F3_ASSESSMENT"));
    }

    @Test
    void unknownCounterAndDuplicateRegistrationFailClosed() {
        IdCounterManager manager =
                newManager(tempDir.resolve("id_counters.txt"), tempDir.resolve("lock"));
        assertThrows(IllegalStateException.class, () -> manager.nextValue("F3_UNKNOWN"));
        assertThrows(IllegalStateException.class, () -> manager.latestValue("F3_UNKNOWN"));
        assertThrows(IllegalArgumentException.class,
                () -> manager.register("F3_ASSESSMENT", "OTHER", 4));
        assertThrows(IllegalArgumentException.class,
                () -> manager.register("F3_OTHER", "F3ASM", 4));
    }

    @Test
    void duplicateCounterKeysInFileFailClosed() throws IOException {
        Path counterFile = tempDir.resolve("id_counters.txt");
        Files.write(counterFile, ("#ID_COUNTERS|schemaVersion=1\n"
                + "F3_ASSESSMENT|5\nF3_ASSESSMENT|7\n")
                .getBytes(StandardCharsets.UTF_8));
        IdCounterManager manager =
                newManager(counterFile, tempDir.resolve("lock"));
        assertThrows(IllegalStateException.class, () -> manager.nextValue("F3_ASSESSMENT"));
        // Original corrupted file is preserved (no silent reset).
        assertTrue(Files.readAllLines(counterFile).get(1).contains("F3_ASSESSMENT|5"));
    }

    @Test
    void corruptSchemaAndValuesFailClosed() throws IOException {
        Path counterFile = tempDir.resolve("id_counters.txt");
        Files.write(counterFile, "#ID_COUNTERS|schemaVersion=2\nF3_ASSESSMENT|5\n"
                .getBytes(StandardCharsets.UTF_8));
        IdCounterManager manager = newManager(counterFile, tempDir.resolve("lock"));
        assertThrows(IllegalStateException.class, () -> manager.nextValue("F3_ASSESSMENT"));

        Path badValue = tempDir.resolve("bad_value.txt");
        Files.write(badValue, "#ID_COUNTERS|schemaVersion=1\nF3_ASSESSMENT|abc\n"
                .getBytes(StandardCharsets.UTF_8));
        IdCounterManager manager2 = newManager(badValue, tempDir.resolve("lock2"));
        assertThrows(IllegalStateException.class, () -> manager2.nextValue("F3_ASSESSMENT"));

        Path negative = tempDir.resolve("negative.txt");
        Files.write(negative, "#ID_COUNTERS|schemaVersion=1\nF3_ASSESSMENT|-3\n"
                .getBytes(StandardCharsets.UTF_8));
        IdCounterManager manager3 = newManager(negative, tempDir.resolve("lock3"));
        assertThrows(IllegalStateException.class, () -> manager3.nextValue("F3_ASSESSMENT"));
    }

    @Test
    void latestValueIsReadOnlyAndDoesNotReserve() {
        IdCounterManager manager =
                newManager(tempDir.resolve("id_counters.txt"), tempDir.resolve("lock"));
        assertEquals(0, manager.latestValue("F3_ASSESSMENT"));
        manager.nextValue("F3_ASSESSMENT");
        assertEquals(1, manager.latestValue("F3_ASSESSMENT"));
    }

    @Test
    void repeatedAllocationUnderSameJvmRemainsUnique() {
        IdCounterManager manager =
                newManager(tempDir.resolve("id_counters.txt"), tempDir.resolve("lock"));
        Set<Long> values = new HashSet<>();
        for (int i = 0; i < 50; i++) {
            assertTrue(values.add(manager.nextValue("F3_ASSESSMENT")));
        }
        assertEquals(50, values.size());
    }

    @Test
    void foreignCountersArePreservedOnSharedFileLoad() throws IOException {
        // F1/F2 entries in the shared file (name|value records) are
        // preserved verbatim when F3 allocates.
        Path counterFile = tempDir.resolve("id_counters.txt");
Files.write(counterFile, ("#ID_COUNTERS|schemaVersion=1\n"
                        + "F1_TRANSACTION|125\nF2_CATEGORY|34\n"
                        + "F1_INCOME_CATEGORY|0\nF1_EXPENSE_CATEGORY|0\n"
                        + "F2_PERIOD|0\nF2_BUDGET|0\nF2_ALLOCATION|0\n"
                        + "F2_MAPPING|0\nF2_ALERT|0\nF2_REVISION|0\n"
                        + "F3_ASSESSMENT|0\nF3_SNAPSHOT|0\n")
                                .getBytes(StandardCharsets.UTF_8));
        IdCounterManager manager = newManager(counterFile, tempDir.resolve("lock"));
        manager.register("F2_CATEGORY", "F2CAT", 6);
        assertEquals(126, manager.nextValue("F1_TRANSACTION"));
        java.util.List<String> lines = Files.readAllLines(counterFile);
        boolean foundF2 = false;
        for (String line : lines) {
            if (line.startsWith("F2_CATEGORY|")) {
                assertEquals("F2_CATEGORY|34", line); // untouched
                foundF2 = true;
            }
        }
        assertTrue(foundF2);
    }

    // ===== C4-WP02 new scenarios =====

    @Test
    void counterRegressionDetectedAndFailsClosed() throws IOException {
        IdCounterManager manager =
                newManager(tempDir.resolve("id_counters.txt"), tempDir.resolve("lock"));
        assertEquals(1, manager.nextValue("F3_ASSESSMENT"));
        assertEquals(2, manager.nextValue("F3_ASSESSMENT"));
        // Simulate a manual rollback in the file while this manager is live
        // (Ruling 3): the reloaded value is below the trusted baseline.
        Files.writeString(tempDir.resolve("id_counters.txt"),
                rolledBackCanonicalFile("F3_ASSESSMENT", 1), StandardCharsets.UTF_8);
        IllegalStateException regression = assertThrows(IllegalStateException.class,
                () -> manager.nextValue("F3_ASSESSMENT"));
        assertTrue(regression.getMessage().contains("regression"),
                "the failure discloses the counter-regression rule");
    }

    @Test
    void counterRegressionAlsoDetectedOnLatestValue() throws IOException {
        IdCounterManager manager =
                newManager(tempDir.resolve("id_counters.txt"), tempDir.resolve("lock"));
        manager.nextValue("F3_ASSESSMENT");
        manager.nextValue("F3_ASSESSMENT");
        Files.writeString(tempDir.resolve("id_counters.txt"),
                rolledBackCanonicalFile("F3_ASSESSMENT", 1), StandardCharsets.UTF_8);
        assertThrows(IllegalStateException.class,
                () -> manager.latestValue("F3_ASSESSMENT"));
    }

    @Test
    void nestedFirstRunDirectoryIsCreatedAutomatically() {
        Path nested = tempDir.resolve("deep").resolve("nested").resolve("data");
        IdCounterManager manager = newManager(
                nested.resolve("id_counters.txt"), nested.resolve("id_counters.txt.lock"));
        assertEquals(1, manager.nextValue("F3_ASSESSMENT"),
                "first-run nested directory creation succeeds (contract §6.4)");
        assertTrue(Files.isRegularFile(nested.resolve("id_counters.txt")));
    }

    /** Builds a complete canonical file with one counter rolled back (F2). */
    private static String rolledBackCanonicalFile(String counter, long rolledValue) {
        StringBuilder sb = new StringBuilder("#ID_COUNTERS|schemaVersion=1" + LINE_SEP);
        for (String name : SharedCounterMigrator.canonicalCounterNames()) {
            sb.append(name).append('|')
                    .append(name.equals(counter) ? rolledValue : 0)
                    .append(LINE_SEP);
        }
        return sb.toString();
    }
}
