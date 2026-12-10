package com.errorocc8.smartstudentbudgettracker.service;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Anchors every default data/config/log path to the application's runtime
 * root, selected once per JVM (PKG-04.2 Rev 3, WP04.3-A).
 *
 * <p>Root resolution precedence (approved PKG-DEC-01 / work order §2.2):</p>
 * <ol>
 *   <li>{@code ssbt.home} system property — absolute root, suppresses
 *       automatic legacy migration;</li>
 *   <li>{@code SSBT_HOME} environment variable — same rule;</li>
 *   <li>OS-standard user data directory:
 *       <ul>
 *         <li>Windows: {@code %LOCALAPPDATA%\PennyWise}</li>
 *         <li>macOS: {@code ~/Library/Application Support/Penny Wise}
 *             (the space in the directory name is intentional per the owner
 *             decision and is never normalised);</li>
 *         <li>Linux: {@code $XDG_DATA_HOME/penny-wise}, falling back to
 *             {@code ~/.local/share/penny-wise} when {@code XDG_DATA_HOME}
 *             is unset, blank or not absolute.</li>
 *       </ul></li>
 * </ol>
 *
 * <p><strong>Freeze-once contract:</strong> the root is elected and frozen by
 * the bootstrap phase ({@code BootstrapRootSelector}) before any path-dependent
 * component is constructed. Every accessor throws {@link IllegalStateException}
 * if called before freeze, so premature static initialization fails fast rather
 * than silently anchoring to the wrong root. The root cannot change after
 * freeze; a second freeze attempt fails.</p>
 *
 * <p>When an override ({@code ssbt.home}/{@code SSBT_HOME}) is present the
 * override root is frozen directly with no migration. Otherwise the bootstrap
 * phase runs the legacy migration protocol (PKG-04.3 WP04.3-C) and freezes the
 * elected root.</p>
 */
public final class AppPaths {

    /** Directory names under the application root (approved structure). */
    private static final String DATA_DIR_NAME = "data";
    private static final String CONFIG_DIR_NAME = "config";
    private static final String LOGS_DIR_NAME = "logs";

    private static Path frozenRoot;
    private static String rootSource;

    private AppPaths() {
    }

    /**
     * Freezes the application root for the lifetime of this JVM. Called exactly
     * once by the bootstrap phase before any component touches paths.
     *
     * @param root the elected application root (made absolute and normalised)
     * @param source diagnostic label for the selection (e.g. "ssbt.home")
     * @throws IllegalStateException if the root was already frozen
     */
    public static void freezeRoot(Path root, String source) {
        if (frozenRoot != null) {
            throw new IllegalStateException("Application root already frozen to "
                    + frozenRoot + " (" + rootSource + "); refusing re-freeze to "
                    + root + ". Mixed-root startup is not permitted.");
        }
        if (root == null) {
            throw new IllegalArgumentException("Frozen root must not be null.");
        }
        frozenRoot = root.toAbsolutePath().normalize();
        rootSource = source;
    }

    /**
     * Package-private test hook: resets the frozen root so tests can exercise
     * resolution chains in isolation. Production code must never call this.
     */
    public static void resetForTest() {
        frozenRoot = null;
        rootSource = null;
    }

    /** True once the root has been frozen by the bootstrap phase. */
    public static boolean isFrozen() {
        return frozenRoot != null;
    }

    /** Diagnostic label of how the frozen root was selected, or null. */
    public static String rootSource() {
        return rootSource;
    }

    /**
     * Computes the OS-standard default user data directory without freezing.
     * Used by the bootstrap phase for migration preflight before election.
     */
    public static Path defaultUserDataBase() {
        String os = System.getProperty("os.name", "").toLowerCase();
        if (os.contains("win")) {
            String localAppData = System.getenv("LOCALAPPDATA");
            if (localAppData == null || localAppData.isBlank()) {
                throw new IllegalStateException("LOCALAPPDATA is not set; cannot"
                        + " resolve the Windows default user data directory.");
            }
            return Path.of(localAppData, "PennyWise");
        }
        if (os.contains("mac") || os.contains("darwin")) {
            String home = System.getProperty("user.home");
            return Path.of(home, "Library", "Application Support", "Penny Wise");
        }
        // Linux and other Unix-like platforms: XDG_DATA_HOME with fallback.
        String xdg = System.getenv("XDG_DATA_HOME");
        if (xdg != null && !xdg.isBlank()) {
            Path xdgPath = Path.of(xdg);
            if (xdgPath.isAbsolute()) {
                return xdgPath.resolve("penny-wise");
            }
        }
        return Path.of(System.getProperty("user.home"), ".local", "share", "penny-wise");
    }

    /**
     * Resolves the legacy (PKG-04.1-era) application root for migration
     * preflight: walks up from the code source looking for a {@code data/}
     * directory, falling back to the current working directory.
     *
     * @return the legacy anchor, or null when it cannot be determined
     */
    public static Path legacyAppRoot() {
        Path codeLocation = locateCodeSource();
        if (codeLocation != null) {
            Path dir = codeLocation;
            for (int depth = 0; dir != null && depth < 6; depth++) {
                if (Files.isDirectory(dir.resolve(DATA_DIR_NAME))) {
                    return dir;
                }
                dir = dir.getParent();
            }
        }
        Path cwd = Path.of("").toAbsolutePath().normalize();
        return Files.isDirectory(cwd.resolve(DATA_DIR_NAME)) ? cwd : null;
    }

    private static Path locateCodeSource() {
        try {
            Path cls = Path.of(
                    AppPaths.class.getProtectionDomain().getCodeSource().getLocation().toURI());
            return Files.isRegularFile(cls) ? cls.getParent() : cls;
        } catch (Exception unresolvable) {
            return null;
        }
    }

    private static Path requireFrozen() {
        if (frozenRoot == null) {
            throw new IllegalStateException("Application root not initialised."
                    + " BootstrapRootSelector must freeze the root before any"
                    + " path accessor is used (PKG-04.2 Rev 3, B-01).");
        }
        return frozenRoot;
    }

    /** Application root that contains {@code data/}, {@code config/}, {@code logs/}. */
    public static Path appRoot() {
        return requireFrozen();
    }

    /** Path under the application root's {@code data/} directory. */
    public static Path data(String... parts) {
        return requireFrozen().resolve(DATA_DIR_NAME).resolve(Path.of("", parts));
    }

    /** Path under the application root's {@code config/} directory. */
    public static Path config(String name) {
        return requireFrozen().resolve(CONFIG_DIR_NAME).resolve(name);
    }

    /** Path under the application root's {@code logs/} directory. */
    public static Path logs(String name) {
        return requireFrozen().resolve(LOGS_DIR_NAME).resolve(name);
    }

    /**
     * Path in the application root itself.
     *
     * @deprecated Retained with its original semantics (resolves against the
     * application root, not {@code logs/}) for binary compatibility. AI-log
     * callers must use {@link #logs(String)}; new code should not call this.
     */
    @Deprecated
    public static Path root(String name) {
        return requireFrozen().resolve(name);
    }

    /** Directory name constants exposed for the migration inventory. */
    public static String dataDirName() {
        return DATA_DIR_NAME;
    }

    public static String configDirName() {
        return CONFIG_DIR_NAME;
    }

    public static String logsDirName() {
        return LOGS_DIR_NAME;
    }
}
