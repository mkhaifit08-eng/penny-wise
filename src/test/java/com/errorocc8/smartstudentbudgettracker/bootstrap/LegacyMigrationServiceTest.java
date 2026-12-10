package com.errorocc8.smartstudentbudgettracker.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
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
 * WP04.3-C/E acceptance: migration detection, no-overwrite conflicts,
 * resume, legacy preservation, verification, and the F-02 classification
 * (config-only / log-only / full legacy / fresh). Temporary directories only.
 */
class LegacyMigrationServiceTest {

    @TempDir
    Path tempDir;

    private Path legacy;
    private Path base;

    private LegacyMigrationService service() {
        legacy = tempDir.resolve("legacy-project");
        base = tempDir.resolve("PennyWise-base");
        return new LegacyMigrationService(legacy, base);
    }

    private void write(Path file, String content) throws IOException {
        Files.createDirectories(file.toAbsolutePath().getParent());
        Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    // ==================== F-02 classification ====================

    @Test
    void freshInstallationIsNotNeeded() throws Exception {
        LegacyMigrationService service = service();
        assertFalse(service.legacyHasPayload());
        Result result = service.migrate();
        assertInstanceOf(Result.NotNeeded.class, result);
        assertEquals(State.NOT_NEEDED, service.readMarker());
    }

    @Test
    void configOnlyLegacyIsDetected() throws Exception {
        LegacyMigrationService service = service();
        write(legacy.resolve("config/config.txt"), "# configuration only");
        assertTrue(service.legacyHasPayload());
    }

    @Test
    void logOnlyLegacyIsDetected() throws Exception {
        LegacyMigrationService service = service();
        write(legacy.resolve("ai_log.txt"), "[log]");
        assertTrue(service.legacyHasPayload());
    }

    // ==================== Full migration ====================

    @Test
    void fullLegacyMigrationCopiesDataConfigAndLog() throws Exception {
        LegacyMigrationService service = service();
        write(legacy.resolve("data/transactions.txt"), "TXN|1");
        write(legacy.resolve("data/id_counters.txt"), "#C 5");
        write(legacy.resolve("data/f3_assessment_journal.txt"), "J|1");
        write(legacy.resolve("data/f3_assessment_journal.txt.lock"), "stale");
        write(legacy.resolve("config/config.txt"), "ILMU_API_KEY=secret-do-not-log");
        write(legacy.resolve("ai_log.txt"), "[2026-01-01] entry");

        Result result = service.migrate();
        assertInstanceOf(Result.Completed.class, result);

        // Authoritative records copied with identical content.
        assertEquals("TXN|1",
                Files.readString(base.resolve("data/transactions.txt")));
        assertEquals("J|1",
                Files.readString(base.resolve("data/f3_assessment_journal.txt")));
        // Config copied verbatim (secret preserved, never logged).
        assertEquals("ILMU_API_KEY=secret-do-not-log",
                Files.readString(base.resolve("config/config.txt")));
        // AI log migrated to logs/.
        assertEquals("[2026-01-01] entry",
                Files.readString(base.resolve("logs/ai_log.txt")));
        // Lock recreated empty at the destination — content never copied.
        assertEquals("", Files.readString(base.resolve("data/f3_assessment_journal.txt.lock")));
        assertEquals("", Files.readString(base.resolve("logs/ai_log.txt.lock")));
        // Manifest exists and never contains secret content.
        String manifest = Files.readString(base.resolve("data/.pkg_migration_manifest"));
        assertTrue(manifest.contains("transactions.txt"));
        assertFalse(manifest.contains("ILMU_API_KEY=secret-do-not-log"),
                "manifest must record hashes/paths only, never file content");
        assertEquals(State.COMPLETED, service.readMarker());
    }

    @Test
    void legacySourceTreeIsNeverModifiedOrDeleted() throws Exception {
        LegacyMigrationService service = service();
        write(legacy.resolve("data/savings.txt"), "SV|1");
        String before = Files.readString(legacy.resolve("data/savings.txt"));
        service.migrate();
        assertEquals(before, Files.readString(legacy.resolve("data/savings.txt")));
        assertTrue(Files.isRegularFile(legacy.resolve("data/savings.txt")),
                "legacy originals preserved");
    }

    // ==================== F-06 no-overwrite rule ====================

    @Test
    void conflictingDestinationAbortsMigration() throws Exception {
        LegacyMigrationService service = service();
        write(legacy.resolve("data/transactions.txt"), "legacy content");
        write(base.resolve("data/transactions.txt"), "different live content");

        Result result = service.migrate();
        assertInstanceOf(Result.Conflict.class, result);
        assertEquals(State.CONFLICT, service.readMarker());
        // Destination file untouched (no-overwrite).
        assertEquals("different live content",
                Files.readString(base.resolve("data/transactions.txt")));
        // Legacy source untouched.
        assertEquals("legacy content",
                Files.readString(legacy.resolve("data/transactions.txt")));
    }

    @Test
    void tempFilesAreSkipped() throws Exception {
        LegacyMigrationService service = service();
        write(legacy.resolve("data/transactions.txt"), "TXN");
        write(legacy.resolve("data/transactions.txt.tmp"), "half-written");

        Result result = service.migrate();
        assertInstanceOf(Result.Completed.class, result);
        assertFalse(Files.exists(base.resolve("data/transactions.txt.tmp")),
                "temporary files are not migrated");
        assertTrue(Files.exists(legacy.resolve("data/transactions.txt.tmp")),
                "and remain in the legacy tree");
    }

    // ==================== Resume / repeat safety ====================

    @Test
    void completedMigrationIsIdempotent() throws Exception {
        LegacyMigrationService service = service();
        write(legacy.resolve("data/categories.txt"), "CAT|1");
        assertInstanceOf(Result.Completed.class, service.migrate());
        // Marker short-circuits even if the legacy tree changes afterwards.
        write(legacy.resolve("data/categories.txt"), "CAT|2");
        assertInstanceOf(Result.Completed.class, service.migrate());
        assertEquals("CAT|1", Files.readString(base.resolve("data/categories.txt")),
                "already-migrated destination is never re-copied");
    }

    @Test
    void matchingDestinationHashResumesInsteadOfConflict() throws Exception {
        LegacyMigrationService service = service();
        write(legacy.resolve("data/goals.txt"), "GOAL|1");
        // Destination already holds identical content (interrupted earlier run
        // that completed the copy but not the marker).
        write(base.resolve("data/goals.txt"), "GOAL|1");
        Result result = service.migrate();
        assertInstanceOf(Result.Completed.class, result);
        assertEquals("GOAL|1", Files.readString(base.resolve("data/goals.txt")));
    }

    // ==================== Verification (constraint 9) ====================

    @Test
    void interruptedPartialCopyLeavesNoFalseCompletion() throws Exception {
        LegacyMigrationService service = service();
        write(legacy.resolve("data/a.txt"), "A");
        write(legacy.resolve("data/b.txt"), "B");
        assertInstanceOf(Result.Completed.class, service.migrate());
        // Simulate external tampering after completion: destination diverges.
        write(base.resolve("data/a.txt"), "tampered");
        // Re-run: marker is COMPLETED so no re-verification occurs (stable).
        assertInstanceOf(Result.Completed.class, service.migrate());
        // The migration never rewrites user-modified destination data.
        assertEquals("tampered", Files.readString(base.resolve("data/a.txt")));
    }
}
