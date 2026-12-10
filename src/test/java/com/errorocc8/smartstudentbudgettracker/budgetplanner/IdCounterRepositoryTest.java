package com.errorocc8.smartstudentbudgettracker.budgetplanner;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import com.errorocc8.smartstudentbudgettracker.bootstrap.TestAppRootExtension;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.SharedCounterMigrator;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.IdCounterUnavailableException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.IdCounterRepository;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression coverage for the F2 counter boundary over the shared C-4
 * manager (C4-WP02 §8.1): cross-instance allocation safety, duplicate-key
 * and corrupt-file fail-closed behaviour (now surfaced as the shared
 * manager's IllegalStateException — the legacy IdCounterUnavailableException
 * is reserved for the adapter's own argument failures), restart
 * monotonicity, first-run directory creation, and explicit legacy
 * migration before allocation (C4-WP02 Ruling 2: no automatic legacy
 * import during ordinary allocation).
 */
@ExtendWith(TestAppRootExtension.class)
class IdCounterRepositoryTest {

    @TempDir
    Path tempDir;

    /** Writes a legacy-format F2 counter file for migration scenarios. */
    private static void writeLegacyFile(Path file, String... rows) throws Exception {
        try (var w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            w.write("#FORMAT=budgetplanner-txt\n");
            w.write("#SCHEMA_VERSION=1\n");
            w.write("#ENTITY=id_counter\n");
            for (String row : rows) {
                w.write(row + "\n");
            }
        }
    }

    /** Establishes a confirmed-new installation for allocation tests (C1). */
    private void establishConfirmedNew(Path counterFile) throws Exception {
        // PKG-04.3 (B-06 policy): entity-scan evidence must live inside the
        // counter file's permitted data directory; place it beside the
        // counter file so scan-target paths resolve under the approved root.
        SharedCounterMigrator.migrate(counterFile,
                counterFile.resolveSibling("nonexistent-legacy.txt"),
                fullCoverageTargets(counterFile.toAbsolutePath().getParent()
                        .resolve("evidence")), true);
    }

    @Test
    void twoInstancesSharingSameFileNeverAllocateSameId() throws Exception {
        Path counterFile = tempDir.resolve("id_counters.txt");
        establishConfirmedNew(counterFile);
        IdCounterRepository a = new IdCounterRepository(counterFile);
        IdCounterRepository b = new IdCounterRepository(counterFile);

        // Interleaved allocations through the two instances sharing one file:
        // each must see the other's persisted increments (reload-before-increment
        // under an exclusive file lock), so values stay unique and monotonic.
        String a1 = a.nextId("category_counter", "F2CAT");
        String b1 = b.nextId("category_counter", "F2CAT");
        String a2 = a.nextId("category_counter", "F2CAT");
        String b2 = b.nextId("category_counter", "F2CAT");

        assertNotEquals(a1, b1);
        assertNotEquals(a1, a2);
        assertNotEquals(b1, b2);
        assertNotEquals(a2, b2);
        assertEquals("F2CAT-000001", a1);
        assertEquals("F2CAT-000002", b1);
        assertEquals("F2CAT-000003", a2);
        assertEquals("F2CAT-000004", b2);

        // A third instance reads the same file and continues monotonically.
        IdCounterRepository c = new IdCounterRepository(counterFile);
        assertEquals("F2CAT-000005", c.nextId("category_counter", "F2CAT"));
    }

    @Test
    void duplicateKeysRejectedRegardlessOfOrder_failClosed() throws Exception {
        // Duplicate rows in increasing order: second value higher
        Path file = tempDir.resolve("counters_increasing.txt");
        writeLegacyFile(file,
                "category_counter|5|2026-12-01 08:00:00",
                "category_counter|9|2026-12-01 08:01:00");
        // Legacy state must be migrated explicitly before allocation
        // (Ruling 2): the parser fails closed on the duplicate keys.
        assertThrows(IllegalStateException.class,
                () -> SharedCounterMigrator.parseLegacyFile(file),
                "duplicate legacy keys must fail closed even when increasing");

        // Duplicate rows in decreasing order: second value lower — the dangerous
        // case, because honouring it would reuse IDs after restart.
        Path file2 = tempDir.resolve("counters_decreasing.txt");
        writeLegacyFile(file2,
                "category_counter|9|2026-12-01 08:00:00",
                "category_counter|5|2026-12-01 08:01:00");
        assertThrows(IllegalStateException.class,
                () -> SharedCounterMigrator.parseLegacyFile(file2),
                "duplicate keys with a lower later value must never allow ID reuse");

        // The shared manager itself also rejects duplicate keys in its schema.
        Path sharedDup = tempDir.resolve("counters_dup_shared.txt");
        Files.writeString(sharedDup, "#ID_COUNTERS|schemaVersion=1\n"
                + "F2_CATEGORY|5\nF2_CATEGORY|9\n", StandardCharsets.UTF_8);
        IdCounterRepository fromShared = new IdCounterRepository(sharedDup);
        assertThrows(IllegalStateException.class,
                () -> fromShared.nextId("category_counter", "F2CAT"),
                "duplicate keys in the shared schema fail closed");
    }

    @Test
    void monotonicAcrossRestart_neverReused() throws Exception {
        Path counterFile = tempDir.resolve("counters_restart.txt");
        establishConfirmedNew(counterFile);
        IdCounterRepository first = new IdCounterRepository(counterFile);
        assertEquals("F2CAT-000001", first.nextId("category_counter", "F2CAT"));
        assertEquals("F2CAT-000002", first.nextId("category_counter", "F2CAT"));

        // restart: new instance over the same file continues after the last value
        IdCounterRepository restarted = new IdCounterRepository(counterFile);
        assertEquals("F2CAT-000003", restarted.nextId("category_counter", "F2CAT"));
    }

    @Test
    void legacyAllocationRequiresExplicitMigration_first() throws Exception {
        // A legacy-format file at the shared path is NOT the shared schema:
        // the manager fails closed on it (Ruling 2 — no automatic import).
        Path counterFile = tempDir.resolve("counters_corrupt.txt");
        writeLegacyFile(counterFile, "category_counter|7|2026-12-01 08:00:00");
        IdCounterRepository repo = new IdCounterRepository(counterFile);
        assertThrows(IllegalStateException.class,
                () -> repo.nextId("category_counter", "F2CAT"),
                "legacy format is not accepted by ordinary allocation");
        // The legacy file is preserved untouched by the failed allocation.
        assertTrue(Files.readString(counterFile, StandardCharsets.UTF_8)
                .startsWith("#FORMAT=budgetplanner-txt"));
    }

    @Test
    void explicitMigrationImportsLegacyStateThenAllocationContinues()
            throws Exception {
        Path counterFile = tempDir.resolve("migrated.txt");
        Path legacy = tempDir.resolve("legacy.txt");
        // All 12 sequences need reliable evidence in an existing installation
        // (C4): F1 sequences via canonical-name rows (backup/shared evidence),
        // the F2 sequences via legacy keys, F3 via canonical-name rows.
        writeLegacyFile(legacy,
                "F1_TRANSACTION|41|2026-12-01 08:00:00",
                "F1_INCOME_CATEGORY|2|2026-12-01 08:00:00",
                "F1_EXPENSE_CATEGORY|5|2026-12-01 08:00:00",
                "category_counter|7|2026-12-01 08:00:00",
                "period_counter|3|2026-12-01 08:00:00",
                "budget_counter|9|2026-12-01 08:00:00",
                "allocation_counter|1|2026-12-01 08:00:00",
                "mapping_counter|2|2026-12-01 08:00:00",
                "alert_counter|4|2026-12-01 08:00:00",
                "revision_counter|3|2026-12-01 08:05:00",
                "F3_ASSESSMENT|6|2026-12-01 08:00:00",
                "F3_SNAPSHOT|6|2026-12-01 08:00:00");
        // Legacy evidence exists → NOT a confirmed-new installation; the
        // reconciled migration (confirmedNew=false) imports the legacy values.
        SharedCounterMigrator.MigrationResult result = SharedCounterMigrator.migrate(
                counterFile, legacy, new String[0], false);
        assertEquals(12, result.getCount(),
                "all 12 sequences reconciled from the legacy evidence");
        assertEquals("F2CAT-000008",
                new IdCounterRepository(counterFile).nextId("category_counter", "F2CAT"),
                "allocation continues after the imported high-water mark 7");
        // Legacy file retired; backup retained; re-import prevented.
        assertTrue(Files.isRegularFile(tempDir.resolve("legacy.txt.retired")));
        assertTrue(Files.isRegularFile(tempDir.resolve(
                counterFile.getFileName() + ".pre-migration.bak")));
        assertTrue(SharedCounterMigrator.isMigrationCompleted(counterFile));
        assertThrows(IllegalStateException.class,
                () -> SharedCounterMigrator.migrate(counterFile, legacy,
                        fullCoverageTargets(evidenceDir()), true),
                "repeated legacy import is prevented");
    }

    @Test
    void nestedCounterPathWithoutParentDir_worksOnFirstRun() throws Exception {
        // First-run: the lock/data dirs may not exist; allocation must create
        // them, not fail (contract §6.4).
        Path nested = tempDir.resolve("data/deep/id_counters.txt");
        assertFalse(Files.exists(nested.getParent()), "parent dir absent before first run");
        // C1: the explicit confirmed-new initialization path itself creates
        // the nested directories (contract §6.4) and records the state.
        establishConfirmedNew(nested);
        assertTrue(Files.exists(nested.getParent()),
                "initialization created the nested data dirs");
        IdCounterRepository repo = new IdCounterRepository(nested);
        assertEquals("F2CAT-000001", repo.nextId("category_counter", "F2CAT"));
        assertTrue(Files.exists(nested.getParent()), "lock/data dirs created on first run");
    }

    @Test
    void unknownEntityKeyStillFailsClosedAsUnavailable() throws Exception {
        Path unknownKeyFile = tempDir.resolve("unknown_key.txt");
        establishConfirmedNew(unknownKeyFile);
        IdCounterRepository repo = new IdCounterRepository(unknownKeyFile);
        assertThrows(IdCounterUnavailableException.class,
                () -> repo.nextId("not_a_counter", "F2CAT"),
                "the adapter rejects unknown entity keys with the F2 exception type");
    }
    private Path evidenceDir() {
        return tempDir.resolve("evidence");
    }

    /**
     * F1 (final acceptance): builds explicit unused-evidence scan targets for
     * ALL 12 registered sequences — one header-only entity file per counter
     * in the given directory (scan over an existing file with no matching IDs
     * proves the sequence unused).
     */
    private static final String LINE_SEP = "\n";
    public static String[] fullCoverageTargets(Path evidenceDir) throws java.io.IOException {
        String[][] specs = {
            {"F1_TRANSACTION", "TXN"}, {"F1_INCOME_CATEGORY", "INC-CAT"},
            {"F1_EXPENSE_CATEGORY", "EXP-CAT"}, {"F2_CATEGORY", "F2CAT"},
            {"F2_PERIOD", "F2PRD"}, {"F2_BUDGET", "F2BUD"},
            {"F2_ALLOCATION", "F2ALC"}, {"F2_MAPPING", "F2MAP"},
            {"F2_ALERT", "F2ALR"}, {"F2_REVISION", "F2REV"},
            {"F3_ASSESSMENT", "F3ASM"}, {"F3_SNAPSHOT", "F3SNP"}
        };
        Files.createDirectories(evidenceDir);
        String[] targets = new String[specs.length];
        for (int i = 0; i < specs.length; i++) {
            Path evidenceFile = evidenceDir.resolve(specs[i][0].toLowerCase()
                    .replace('_', '-') + "-evidence.txt");
            Files.writeString(evidenceFile, "#EVIDENCE|" + specs[i][0]
                    + "|schemaVersion=1" + LINE_SEP, StandardCharsets.UTF_8);
            targets[i] = specs[i][0] + "|" + specs[i][1] + "|" + evidenceFile;
        }
        return targets;
    }
}
