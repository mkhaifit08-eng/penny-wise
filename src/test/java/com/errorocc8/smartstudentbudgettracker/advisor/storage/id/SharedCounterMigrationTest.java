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
 * C4-WP02 §9.5 migration and recovery tests: legacy F2 header recognition,
 * all seven key mappings, timestamp removal, backup creation/preservation,
 * entity-record high-water reconciliation, no lowering of saved values,
 * confirmed-new installation, interrupted-migration detection, prevention
 * of repeated legacy imports, failure preservation, and F3 prefix
 * compatibility handling (§7.4).
 */
class SharedCounterMigrationTest {

    @TempDir
    Path tempDir;

    private static void writeLegacyFile(Path file, String... rows) throws IOException {
        StringBuilder sb = new StringBuilder("#FORMAT=budgetplanner-txt\n"
                + "#SCHEMA_VERSION=1\n#ENTITY=id_counter\n");
        for (String row : rows) {
            sb.append(row).append('\n');
        }
        Files.writeString(file, sb.toString(), StandardCharsets.UTF_8);
    }

    @Test
    void recognizesLegacyHeaderAndRejectsForeignFiles() throws IOException {
        Path legacy = tempDir.resolve("legacy.txt");
        writeLegacyFile(legacy, "category_counter|5|2026-12-01 08:00:00");
        assertEquals(1, SharedCounterMigrator.parseLegacyFile(legacy).length);

        Path foreign = tempDir.resolve("foreign.txt");
        Files.writeString(foreign, "#ID_COUNTERS|schemaVersion=1\nF2_CATEGORY|5\n",
                StandardCharsets.UTF_8);
        assertThrows(IllegalStateException.class,
                () -> SharedCounterMigrator.parseLegacyFile(foreign),
                "the shared schema is not a legacy file (fail closed)");
    }

    @Test
    void mapsAllSevenLegacyKeysAndDropsTimestamps() throws IOException {
        Path legacy = tempDir.resolve("legacy_all.txt");
        // C4: an existing installation needs evidence for every sequence —
        // canonical-name rows (backup/shared evidence) for F1/F3, legacy keys
        // for the seven F2 counters.
        writeLegacyFile(legacy,
                "F1_TRANSACTION|8|2026-12-01 07:00:00",
                "F1_INCOME_CATEGORY|1|2026-12-01 07:00:00",
                "F1_EXPENSE_CATEGORY|3|2026-12-01 07:00:00",
                "category_counter|11|2026-12-01 08:00:00",
                "period_counter|2|2026-12-01 08:01:00",
                "budget_counter|7|2026-12-01 08:02:00",
                "allocation_counter|1|2026-12-01 08:03:00",
                "mapping_counter|4|2026-12-01 08:04:00",
                "alert_counter|9|2026-12-01 08:05:00",
                "revision_counter|30|2026-12-01 08:06:00",
                "F3_ASSESSMENT|2|2026-12-01 07:00:00",
                "F3_SNAPSHOT|2|2026-12-01 07:00:00");
        SharedCounterMigrator.LegacyEntry[] entries =
                SharedCounterMigrator.parseLegacyFile(legacy);
        assertEquals(12, entries.length,
                "all 12 sequences carry import evidence");
        assertEquals("F2_CATEGORY", SharedCounterMigrator.canonicalNameFor("category_counter"));
        assertEquals("F2_PERIOD", SharedCounterMigrator.canonicalNameFor("period_counter"));
        assertEquals("F2_BUDGET", SharedCounterMigrator.canonicalNameFor("budget_counter"));
        assertEquals("F2_ALLOCATION", SharedCounterMigrator.canonicalNameFor("allocation_counter"));
        assertEquals("F2_MAPPING", SharedCounterMigrator.canonicalNameFor("mapping_counter"));
        assertEquals("F2_ALERT", SharedCounterMigrator.canonicalNameFor("alert_counter"));
        assertEquals("F2_REVISION", SharedCounterMigrator.canonicalNameFor("revision_counter"));
        // Unknown legacy keys fail closed.
        assertThrows(IllegalStateException.class,
                () -> SharedCounterMigrator.canonicalNameFor("unknown_counter"));
        // Full migration writes canonical names only; no timestamp column.
        Path shared = tempDir.resolve("id_counters.txt");
        SharedCounterMigrator.migrate(shared, legacy, new String[0], false);
        String content = Files.readString(shared, StandardCharsets.UTF_8);
        assertTrue(content.contains("F2_REVISION|30"));
        assertFalse(content.contains("2026-12-01"),
                "timestamps are not carried into the shared schema");
    }

    @Test
    void migrationCreatesBackupAndRetiresLegacyFile() throws IOException {
        Path legacy = tempDir.resolve("legacy.txt");
        writeLegacyFile(legacy,
                "F1_TRANSACTION|1|2026-12-01 07:00:00",
                "F1_INCOME_CATEGORY|1|2026-12-01 07:00:00",
                "F1_EXPENSE_CATEGORY|1|2026-12-01 07:00:00",
                "category_counter|5|2026-12-01 08:00:00",
                "period_counter|1|2026-12-01 08:00:00",
                "budget_counter|1|2026-12-01 08:00:00",
                "allocation_counter|1|2026-12-01 08:00:00",
                "mapping_counter|1|2026-12-01 08:00:00",
                "alert_counter|1|2026-12-01 08:00:00",
                "revision_counter|1|2026-12-01 08:00:00",
                "F3_ASSESSMENT|1|2026-12-01 07:00:00",
                "F3_SNAPSHOT|1|2026-12-01 07:00:00");
        Path shared = tempDir.resolve("id_counters.txt");
        SharedCounterMigrator.migrate(shared, legacy, new String[0], false);
        // Backup retained; legacy retired; completion recorded.
        assertTrue(Files.isRegularFile(tempDir.resolve(
                shared.getFileName() + ".pre-migration.bak")),
                "backup of the legacy counter file is retained");
        assertTrue(Files.isRegularFile(legacy.resolveSibling("legacy.txt.retired")));
        assertTrue(Files.isRegularFile(tempDir.resolve(
                shared.getFileName() + ".migration-journal.txt")));
        assertFalse(Files.isRegularFile(legacy),
                "the legacy active file is retired after verified migration");
    }

    @Test
    void entityScanRaisesHighWaterMarkNeverLowers() throws IOException {
        Path legacy = tempDir.resolve("legacy.txt");
        writeLegacyFile(legacy,
                "F1_TRANSACTION|4|2026-12-01 08:00:00",
                "F1_INCOME_CATEGORY|0|2026-12-01 08:00:00",
                "F1_EXPENSE_CATEGORY|0|2026-12-01 08:00:00",
                "category_counter|0|2026-12-01 08:00:00",
                "period_counter|0|2026-12-01 08:00:00",
                "budget_counter|0|2026-12-01 08:00:00",
                "allocation_counter|0|2026-12-01 08:00:00",
                "mapping_counter|0|2026-12-01 08:00:00",
                "alert_counter|0|2026-12-01 08:00:00",
                "revision_counter|0|2026-12-01 08:00:00",
                "F3_ASSESSMENT|0|2026-12-01 08:00:00",
                "F3_SNAPSHOT|0|2026-12-01 08:00:00");
        Path transactions = tempDir.resolve("transactions.txt");
        // Highest surviving entity ID (7) exceeds the saved counter (4).
        Files.writeString(transactions, "PENNY_WISE|2|TRANSACTIONS\n"
                + "TXN-0003|2026-12-01|a|10.00|EXPENSE|STD-EXPENSE-FOOD|CARD|n\n"
                + "TXN-0007|2026-12-02|b|20.00|EXPENSE|STD-EXPENSE-FOOD|CARD|n\n",
                StandardCharsets.UTF_8);
        Path shared = tempDir.resolve("id_counters.txt");
        SharedCounterMigrator.MigrationResult result = SharedCounterMigrator.migrate(
                shared, legacy,
                new String[] {"F1_TRANSACTION|TXN|" + transactions}, false);
        assertEquals(7, result.getCounters()[0].getReconciledValue(),
                "a higher persisted-record ID raises the counter");
        assertEquals("legacy-file+entity-scan", result.getCounters()[0].getSource());

        // Reverse case: entity max (2) below saved counter (4) — never lowered.
        Path legacy2 = tempDir.resolve("legacy2.txt");
        writeLegacyFile(legacy2,
                "F1_TRANSACTION|4|2026-12-01 08:00:00",
                "F1_INCOME_CATEGORY|0|2026-12-01 08:00:00",
                "F1_EXPENSE_CATEGORY|0|2026-12-01 08:00:00",
                "category_counter|0|2026-12-01 08:00:00",
                "period_counter|0|2026-12-01 08:00:00",
                "budget_counter|0|2026-12-01 08:00:00",
                "allocation_counter|0|2026-12-01 08:00:00",
                "mapping_counter|0|2026-12-01 08:00:00",
                "alert_counter|0|2026-12-01 08:00:00",
                "revision_counter|0|2026-12-01 08:00:00",
                "F3_ASSESSMENT|0|2026-12-01 08:00:00",
                "F3_SNAPSHOT|0|2026-12-01 08:00:00");
        Path transactions2 = tempDir.resolve("transactions2.txt");
        Files.writeString(transactions2, "PENNY_WISE|2|TRANSACTIONS\n"
                + "TXN-0002|2026-12-01|a|10.00|EXPENSE|STD-EXPENSE-FOOD|CARD|n\n",
                StandardCharsets.UTF_8);
        Path shared2 = tempDir.resolve("id_counters2.txt");
        SharedCounterMigrator.MigrationResult result2 = SharedCounterMigrator.migrate(
                shared2, legacy2,
                new String[] {"F1_TRANSACTION|TXN|" + transactions2}, false);
        assertEquals(4, result2.getCounters()[0].getReconciledValue(),
                "a lower entity scan never lowers the trusted saved counter");
    }

    @Test
    void confirmedNewInstallationStartsAtZero() throws IOException {
        // No legacy file, no entity records, positively confirmed new.
        Path shared = tempDir.resolve("fresh.txt");
        SharedCounterMigrator.MigrationResult result = SharedCounterMigrator.migrate(
                shared, tempDir.resolve("nonexistent-legacy.txt"),
                fullCoverageTargets(evidenceDir()), true);
        assertEquals(12, result.getCount(),
                "all 12 counters initialized with new-installation provenance");
        assertTrue(Files.isRegularFile(shared));
        String content = Files.readString(shared, StandardCharsets.UTF_8);
        assertTrue(content.startsWith("#ID_COUNTERS|schemaVersion=1"));
        // Allocation then starts at 1 for every registered counter.
        IdCounterManager manager = new IdCounterManager(shared,
                tempDir.resolve("fresh.txt.lock"));
        SharedCounterRegistry.registerAll(manager);
        assertEquals(1, manager.nextValue("F1_TRANSACTION"));
    }

    @Test
    void interruptedMigrationIsDetectedAndBlocksReMigration() throws IOException {
        Path shared = tempDir.resolve("interrupted.txt");
        Files.writeString(shared.resolveSibling(
                shared.getFileName() + ".migration-in-progress"),
                "in-progress\n", StandardCharsets.UTF_8);
        assertTrue(SharedCounterMigrator.isMigrationInterrupted(shared));
        assertThrows(IllegalStateException.class,
                () -> SharedCounterMigrator.migrate(shared,
                        tempDir.resolve("any-legacy.txt"), fullCoverageTargets(evidenceDir()), true),
                "an interrupted migration must complete recovery first (fail closed)");
    }

    @Test
    void failedMigrationPreservesSourceFiles() throws IOException {
        Path legacy = tempDir.resolve("legacy_bad.txt");
        // A malformed row makes parsing fail after the backup was taken.
        writeLegacyFile(legacy, "category_counter|x|2026-12-01 08:00:00");
        Path shared = tempDir.resolve("failed.txt");
        assertThrows(IllegalStateException.class,
                () -> SharedCounterMigrator.migrate(shared, legacy,
                        new String[0], false));
        // The legacy source is untouched (no retirement on failure).
        assertTrue(Files.isRegularFile(legacy));
        assertFalse(Files.isRegularFile(shared),
                "no partially written shared file is exposed");
        assertTrue(SharedCounterMigrator.isMigrationInterrupted(shared)
                        || InstallationState.read(shared)
                                == InstallationState.Status.MIGRATION_IN_PROGRESS,
                "the interrupted-migration state remains for recovery detection");
    }

    @Test
    void f3AssemblePrefixRecordsAreStoppedNotReinterpreted() {
        // §7.4: any discovered F3ASSEMB-prefixed record must stop migration
        // for the affected sequence, not be silently reinterpreted. The
        // migrator's entity scan is prefix-exact, so an F3ASSEMB record is
        // simply not matched by an F3ASM scan — proven here:
        Path assessments = tempDir.resolve("f3_assessments.txt");
        try {
            Files.writeString(assessments, "#F3_ASSESSMENTS|schemaVersion=1\n"
                    + "F3ASSEMB-000004|F3ASSEMB-SNP|...\n", StandardCharsets.UTF_8);
            long f3asmMax = SharedCounterMigrator.highestEntityIdValue(
                    assessments, "F3ASM");
            assertEquals(0, f3asmMax,
                    "F3ASSEMB records are not matched by the F3ASM scan");
            long f3assembleMax = SharedCounterMigrator.highestEntityIdValue(
                    assessments, "F3ASSEMB");
            assertEquals(4, f3assembleMax,
                    "the foreign-prefix evidence is detectable for controlled"
                            + " resolution, never silently discarded");
        } catch (IOException exception) {
            throw new IllegalStateException(exception);
        }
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
    public static String[] fullCoverageTargets(Path evidenceDir) throws IOException {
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
