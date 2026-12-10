package com.errorocc8.smartstudentbudgettracker.service;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Anchors every default data/config/log path to the application's install
 * root (the directory that contains {@code data/} and {@code config/}).
 *
 * <p>Default paths are relative ({@code Path.of("data", ...)}), so they
 * resolve against the current working directory of the launching process.
 * When the app is started from a parent folder (e.g. running
 * {@code mvnw javafx:run} from {@code VIVAS AND PROJECTS}), records would
 * otherwise be created in the wrong place. This class re-anchors them to the
 * directory containing the compiled application (target/classes or the jar),
 * which is the project root in the standard layout.</p>
 *
 * <p>Override with the {@code SSBT_HOME} environment variable or the
 * {@code ssbt.home} system property when running from an unusual layout.</p>
 */
public final class AppPaths {

    private static final Path APP_ROOT = resolveAppRoot();

    private AppPaths() {
    }

    private static Path resolveAppRoot() {
        String override = System.getProperty("ssbt.home");
        if (override == null || override.isBlank()) {
            override = System.getenv("SSBT_HOME");
        }
        if (override != null && !override.isBlank()) {
            return Path.of(override).toAbsolutePath().normalize();
        }
        Path codeLocation = locateCodeSource();
        if (codeLocation != null) {
            Path dir = codeLocation;
            // Walk up from the code location looking for a data/ directory:
            // target/classes -> target -> project root; module dirs handled too.
            for (int depth = 0; dir != null && depth < 6; depth++) {
                if (Files.isDirectory(dir.resolve("data"))) {
                    return dir;
                }
                dir = dir.getParent();
            }
        }
        return Path.of("").toAbsolutePath().normalize();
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

    /** Application root that contains {@code data/} and {@code config/}. */
    public static Path appRoot() {
        return APP_ROOT;
    }

    /** Path under the application root, e.g. {@code data("transactions.txt")}. */
    public static Path data(String... parts) {
        return appRoot().resolve("data").resolve(Path.of("", parts));
    }

    /** Path in the application root itself, e.g. {@code ai_log.txt}. */
    public static Path root(String name) {
        return appRoot().resolve(name);
    }

    /** Path under the application root's {@code config/} directory. */
    public static Path config(String name) {
        return appRoot().resolve("config").resolve(name);
    }
}
