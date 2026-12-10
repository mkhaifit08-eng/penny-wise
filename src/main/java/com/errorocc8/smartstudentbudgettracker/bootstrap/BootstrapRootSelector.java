package com.errorocc8.smartstudentbudgettracker.bootstrap;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.errorocc8.smartstudentbudgettracker.service.AppPaths;

/**
 * Phase 0 root election (PKG-04.2 Rev 3, B-01/B-02; WP04.3-B/C).
 *
 * <p>Runs in {@code SmartStudentBudgetTracker.main} <em>before</em>
 * {@code AppLauncher.main} is invoked, so the root is frozen before the
 * {@code AppLauncher} class (whose former {@code DATA_DIR} static initializer
 * touched {@code AppPaths}) or any other path-dependent class loads.</p>
 *
 * <p>Approved precedence (work order §2.2): {@code ssbt.home} system property,
 * then {@code SSBT_HOME} environment variable, then the OS-standard default
 * user data directory. Explicit overrides suppress legacy migration entirely
 * (PKG-ASSUME-01, approved).</p>
 *
 * <p>Migration concurrency (approved B-02 behaviour): all candidates contend
 * on a fixed, base-rooted {@code .migration.lock}. A second instance waits up
 * to the approved 30-second deadline; if the migration completes within the
 * window it proceeds normally, and if the first instance ended in CONFLICT or
 * FAILED that outcome is surfaced. If the lock is still held after the
 * deadline the second instance <strong>refuses to start</strong> — it never
 * begins financial operations against the legacy root while another process
 * is migrating that data.</p>
 */
public final class BootstrapRootSelector {

    /** Fixed migration lock file, rooted at the OS-standard base. */
    public static final String MIGRATION_LOCK_FILE_NAME = ".migration.lock";

    /** Result of Phase 0; startupWarning is shown by the frontend if non-null. */
    public record Election(Path electedRoot, String source, String startupWarning) {}

    private BootstrapRootSelector() {
    }

    /**
     * Elects and freezes the application root. Must be called exactly once,
     * before any {@code AppPaths} accessor or path-dependent class initialises.
     *
     * @throws BootstrapFailure when startup must be refused (concurrent
     *         migration beyond the deadline) — the caller exits without
     *         touching any persistence component.
     */
    public static Election electAndFreeze() throws BootstrapFailure {
        // 1. ssbt.home system property (approved precedence tier 1).
        String property = System.getProperty("ssbt.home");
        if (property != null && !property.isBlank()) {
            return freezeOverride(Path.of(property), "ssbt.home");
        }
        // 2. SSBT_HOME environment variable (tier 2).
        String env = System.getenv("SSBT_HOME");
        if (env != null && !env.isBlank()) {
            return freezeOverride(Path.of(env), "SSBT_HOME");
        }
        // 3. OS-standard default directory with legacy migration (tier 3).
        return electDefaultWithMigration();
    }

    private static Election freezeOverride(Path override, String source) {
        Path root = override.toAbsolutePath().normalize();
        AppPaths.freezeRoot(root, source);
        return new Election(root, source, null);
    }

    private static Election electDefaultWithMigration() throws BootstrapFailure {
        Path base = AppPaths.defaultUserDataBase().toAbsolutePath().normalize();
        Path lockFile = base.resolve(MIGRATION_LOCK_FILE_NAME);
        boolean migrated = false;
        String warning = null;
        try (MigrationLock migrationLock = acquireMigrationLock(lockFile)) {
            Path legacyRoot = legacyRootOrNull();
            if (legacyRoot == null) {
                // No legacy data/ anywhere (e.g. a packaged app double-clicked
                // on a fresh machine): nothing to migrate, use the OS default.
                AppPaths.freezeRoot(base, "os-default");
                return new Election(base, "os-default", null);
            }
            LegacyMigrationService service = new LegacyMigrationService(
                    legacyRoot, base);
            if (!service.legacyHasPayload()) {
                // Fresh installation: no migration needed; marker records it so
                // later launches short-circuit.
                service.recordNotNeeded();
                AppPaths.freezeRoot(base, "os-default");
                return new Election(base, "os-default", null);
            }
            LegacyMigrationService.Result result = service.migrate();
            if (result instanceof LegacyMigrationService.Result.Completed completed) {
                migrated = true;
            } else if (result instanceof LegacyMigrationService.Result.Conflict conflict) {
                // F-04: destination conflicts fail closed to the legacy root;
                // the legacy tree is untouched and remains authoritative.
                warning = "Data migration to the user directory was stopped:"
                        + " existing files in the destination differ from your"
                        + " current data (" + conflict.conflictingFiles().size()
                        + " file(s)). The application will continue using the"
                        + " original location. Contact support before deleting"
                        + " anything.";
                AppPaths.freezeRoot(legacyRootForFallback(), "legacy-fallback-conflict");
                return new Election(legacyRootForFallback(), "legacy-fallback-conflict", warning);
            } else if (result instanceof LegacyMigrationService.Result.Failed failed) {
                warning = "Data migration to the user directory failed ("
                        + failed.reason() + "). The application will continue"
                        + " using the original location; no data was lost or"
                        + " modified.";
                AppPaths.freezeRoot(legacyRootForFallback(), "legacy-fallback-failed");
                return new Election(legacyRootForFallback(), "legacy-fallback-failed", warning);
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new BootstrapFailure("Startup data-migration wait was interrupted.",
                    interrupted);
        } catch (IOException ioFailure) {
            throw new BootstrapFailure("Startup data migration could not run: "
                    + ioFailure.getMessage(), ioFailure);
        }
        AppPaths.freezeRoot(base, migrated ? "os-default-migrated" : "os-default");
        return new Election(base, "os-default", warning);
    }

    private static MigrationLock acquireMigrationLock(Path lockFile)
            throws BootstrapFailure, InterruptedException, IOException {
        try {
            return MigrationLock.acquire(lockFile, MigrationLock.DEFAULT_DEADLINE_MILLIS);
        } catch (MigrationLock.AcquisitionFailed timeout) {
            // Approved B-02 behaviour: never start financial operations against
            // the legacy root while another process migrates it.
            throw new BootstrapFailure(
                    "Another Penny Wise instance is performing first-run data"
                    + " migration. Close it, wait for it to finish, then start"
                    + " this application again.", timeout);
        }
    }

    private static Path legacyRootOrNull() {
        Path legacy = AppPaths.legacyAppRoot();
        // Never treat the elected base itself as its own legacy source.
        if (legacy == null || legacy.equals(AppPaths.defaultUserDataBase()
                .toAbsolutePath().normalize())) {
            return null;
        }
        return legacy;
    }

    private static Path legacyRootForFallback() {
        Path legacy = AppPaths.legacyAppRoot();
        if (legacy != null && !legacy.equals(AppPaths.defaultUserDataBase()
                .toAbsolutePath().normalize())) {
            return legacy;
        }
        // No legacy anchor: fall back to CWD (PKG-04.1 behaviour) rather than
        // leaving the root unfrozen.
        return Path.of("").toAbsolutePath().normalize();
    }

    /** Startup must be refused; no persistence component may be constructed. */
    public static final class BootstrapFailure extends Exception {
        private static final long serialVersionUID = 1L;

        public BootstrapFailure(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /** Exposed for the migration service's marker protocol (NOT_NEEDED record). */
    static void recordNotNeeded(LegacyMigrationService service) {
        service.recordNotNeeded();
    }

    /** Whitelist of allowed failure surfaces kept explicit for review. */
    static final List<String> FAILURE_SURFACE = List.of(
            "BootstrapFailure dialog", "non-zero exit code");
}
