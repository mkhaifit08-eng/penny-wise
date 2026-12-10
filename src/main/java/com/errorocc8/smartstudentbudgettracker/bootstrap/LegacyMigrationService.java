package com.errorocc8.smartstudentbudgettracker.bootstrap;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

import com.errorocc8.smartstudentbudgettracker.service.AppPaths;

/**
 * Legacy → user-data-directory migration engine (PKG-04.2 Rev 3, WP04.3-C).
 *
 * <p>Approved invariants (work order §2.3):</p>
 * <ul>
 *   <li><strong>No-overwrite:</strong> a destination file that is missing is
 *       copied; one whose SHA-256 matches the source is skipped (safe resume);
 *       one that differs is a CONFLICT that aborts migration — user data is
 *       never overwritten.</li>
 *   <li><strong>Legacy preservation:</strong> the legacy tree is only ever
 *       read; nothing is moved, modified or deleted.</li>
 *   <li><strong>Writer exclusion:</strong> domains with existing protocols are
 *       copied under their locks — F2 via the legacy
 *       {@code .persistence/coordinator.lock}, F3 via the legacy
 *       {@code f3_assessment_journal.txt.lock} (the same lock the
 *       {@code WriteAheadJournal} dual-lock protocol uses), and the AI log via
 *       {@code AILogFileLock.withExclusiveLock}. F1 records have no protocol;
 *       the bootstrap quiescence probe plus post-copy hash verification
 *       backstop cover them (B-03).</li>
 *   <li><strong>Lock files are recreated empty</strong> at the destination;
 *       their content is never copied (copying a lock file transfers no OS
 *       lock ownership).</li>
 *   <li><strong>Integrity verification:</strong> every copied file is re-hashed
 *       at the destination and compared against the manifest before the
 *       migration is considered successful. No manifest, no success.</li>
 * </ul>
 *
 * <p>State is a single marker file ({@code <base>/data/.pkg_migration_state})
 * holding the plain-text state name; transitions use tmp + ATOMIC_MOVE, the
 * same pattern {@code PersistenceCoordinator.writeState} uses. Because every
 * copy is idempotent under the no-overwrite rule, an interrupted run resumes
 * safely by simply re-running the copy phase.</p>
 */
public final class LegacyMigrationService {

    /** Marker file name under the destination {@code data/} directory. */
    public static final String MARKER_FILE_NAME = ".pkg_migration_state";
    /** Manifest file name under the destination {@code data/} directory. */
    public static final String MANIFEST_FILE_NAME = ".pkg_migration_manifest";

    /** Terminal migration states recorded in the marker file. */
    public enum State { NOT_STARTED, NOT_NEEDED, PREPARED, MIGRATING, VERIFYING,
        COMPLETED, CONFLICT, FAILED }

    /** Per-file disposition recorded in the manifest. */
    private enum Disposition { COPIED, RESUMED, LOCK_RECREATED, SKIPPED_TEMP }

    /** One manifest row: relative destination path, source path, hash, disposition. */
    private record Entry(String relativeTarget, String sourcePath, long size,
            String sha256, Disposition disposition) {
        String serialise() {
            return relativeTarget + "|" + sourcePath + "|" + size + "|" + sha256
                    + "|" + disposition.name();
        }
    }

    /** Outcome of a full migration attempt. */
    public sealed interface Result {
        record Completed(Path manifestFile) implements Result {}
        record Conflict(List<String> conflictingFiles) implements Result {}
        record Failed(String reason) implements Result {}
        record NotNeeded() implements Result {}
    }

    private final Path legacyRoot;
    private final Path baseRoot;

    public LegacyMigrationService(Path legacyRoot, Path baseRoot) {
        if (legacyRoot == null || baseRoot == null) {
            throw new IllegalArgumentException("legacyRoot and baseRoot are required.");
        }
        this.legacyRoot = legacyRoot.toAbsolutePath().normalize();
        this.baseRoot = baseRoot.toAbsolutePath().normalize();
    }

    public Path markerFile() {
        return baseRoot.resolve(AppPaths.dataDirName()).resolve(MARKER_FILE_NAME);
    }

    /** Reads the current marker state; NOT_STARTED when absent/unreadable. */
    public State readMarker() {
        try {
            String text = Files.readString(markerFile(), StandardCharsets.UTF_8).trim();
            return State.valueOf(text);
        } catch (Exception missingOrUnreadable) {
            return State.NOT_STARTED;
        }
    }

    /**
     * True when the legacy tree holds any migration-relevant payload (data
     * directory content, config/config.txt, or ai_log.txt) — the F-02
     * classification, not just financial files.
     */
    public boolean legacyHasPayload() {
        Path legacyData = legacyRoot.resolve(AppPaths.dataDirName());
        if (Files.isDirectory(legacyData) && hasRegularFile(legacyData)) {
            return true;
        }
        if (Files.isRegularFile(legacyRoot.resolve(AppPaths.configDirName())
                .resolve("config.txt"))) {
            return true;
        }
        return Files.isRegularFile(legacyRoot.resolve("ai_log.txt"));
    }

    /** Records NOT_NEEDED for a fresh installation (idempotent). */
    public void recordNotNeeded() {
        try {
            if (readMarker() == State.NOT_STARTED) {
                writeMarker(State.NOT_NEEDED);
            }
        } catch (IOException markerFailure) {
            // A missing NOT_NEEDED marker only costs a re-classification on
            // the next launch; never block startup on it.
        }
    }

    private static boolean hasRegularFile(Path dir) {
        try (Stream<Path> stream = Files.walk(dir)) {
            return stream.anyMatch(Files::isRegularFile);
        } catch (IOException unreadable) {
            return false;
        }
    }

    /**
     * Runs the full migration. Repeat-safe: a COMPLETED marker short-circuits;
     * partial runs resume idempotently; conflicts and failures fail closed
     * without touching existing destination files.
     */
    public Result migrate() throws IOException, InterruptedException {
        State current = readMarker();
        if (current == State.COMPLETED) {
            return new Result.Completed(baseRoot.resolve(AppPaths.dataDirName())
                    .resolve(MANIFEST_FILE_NAME));
        }
        if (current == State.NOT_STARTED && !legacyHasPayload()) {
            // Fresh installation: nothing to migrate (F-02 classification).
            writeMarker(State.NOT_NEEDED);
            return new Result.NotNeeded();
        }
        if (current == State.CONFLICT) {
            // Re-derive conflicts by re-running the copy phase in dry conflict
            // detection; simplest safe path: report and let the caller elect
            // the legacy root (F-04).
            return new Result.Failed("Migration previously ended in CONFLICT;"
                    + " owner resolution required.");
        }
        writeMarker(State.PREPARED);
        writeMarker(State.MIGRATING);
        List<Entry> manifest = new ArrayList<>();
        List<String> conflicts = new ArrayList<>();
        try {
            copyDataTree(manifest, conflicts);
            copyConfig(manifest, conflicts);
            copyAiLogUnderLock(manifest, conflicts);
            if (!conflicts.isEmpty()) {
                writeMarker(State.CONFLICT);
                return new Result.Conflict(conflicts);
            }
            writeMarker(State.VERIFYING);
            String verifyFailure = verify(manifest);
            if (verifyFailure != null) {
                writeMarker(State.FAILED);
                return new Result.Failed(verifyFailure);
            }
            writeManifest(manifest);
            writeMarker(State.COMPLETED);
            return new Result.Completed(baseRoot.resolve(AppPaths.dataDirName())
                    .resolve(MANIFEST_FILE_NAME));
        } catch (IOException | RuntimeException failure) {
            writeMarker(State.FAILED);
            return new Result.Failed(failure.getMessage() == null
                    ? failure.getClass().getSimpleName() : failure.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // Copy phases
    // ------------------------------------------------------------------

    /**
     * Copies the legacy {@code data/} tree. The bulk (F1 records, F2 store
     * files, recovery files, {@code .persistence/} journal and operations
     * state) is copied under the legacy coordinator lock where it exists,
     * serialising against any instance using the F2 write protocol; the F3
     * assessment quartet is copied under the legacy journal lock so the WAL
     * domain can never be captured torn.
     */
    private void copyDataTree(List<Entry> manifest, List<String> conflicts)
            throws IOException, InterruptedException {
        Path legacyData = legacyRoot.resolve(AppPaths.dataDirName());
        if (!Files.isDirectory(legacyData)) {
            return;
        }
        Path destData = baseRoot.resolve(AppPaths.dataDirName());
        Files.createDirectories(destData);

        // F3 assessment integrity domain under the legacy journal lock (B-03/F-03).
        Path legacyJournalLock = legacyData.resolve("f3_assessment_journal.txt.lock");
        List<String> f3Domain = List.of("f3_assessment_history.txt",
                "f3_assessment_snapshots.txt", "f3_assessment_journal.txt");
        if (Files.exists(legacyJournalLock)) {
            try (FileChannel channel = FileChannel.open(legacyJournalLock,
                    StandardOpenOption.WRITE);
                    FileLock ignored = channel.lock()) {
                copyRelativeFiles(legacyData, destData, f3Domain, manifest, conflicts,
                        true);
                recreateLock(destData.resolve("f3_assessment_journal.txt.lock"),
                        manifest);
            }
        }

        // Everything else under the legacy coordinator lock (F2 protocol).
        Path coordinatorLock = legacyData.resolve(".persistence").resolve("coordinator.lock");
        try (Stream<Path> walk = Files.walk(legacyData)) {
            List<Path> files = walk.filter(Files::isRegularFile)
                    .filter(p -> !f3Domain.contains(p.getFileName().toString()))
                    .filter(p -> !p.getFileName().toString().endsWith(".lock"))
                    .toList();
            if (Files.exists(coordinatorLock)) {
                try (FileChannel channel = FileChannel.open(coordinatorLock,
                        StandardOpenOption.WRITE);
                        FileLock ignored = channel.lock()) {
                    copyBulk(files, legacyData, destData, manifest, conflicts);
                }
            } else {
                copyBulk(files, legacyData, destData, manifest, conflicts);
            }
        }

        // Recreate sibling lock files empty at the destination (never copy content).
        try (Stream<Path> walk = Files.walk(legacyData)) {
            List<Path> locks = walk.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".lock"))
                    .toList();
            for (Path lock : locks) {
                Path relative = legacyData.relativize(lock);
                recreateLock(destData.resolve(relative), manifest);
            }
        }
    }

    private void copyBulk(List<Path> files, Path legacyData, Path destData,
            List<Entry> manifest, List<String> conflicts) throws IOException {
        for (Path source : files) {
            String name = source.getFileName().toString();
            if (name.endsWith(".tmp") || name.equals(".pkg_migration_state")
                    || name.equals(MANIFEST_FILE_NAME)) {
                manifest.add(new Entry(legacyData.relativize(source).toString(),
                        source.toString(), size(source), "-",
                        Disposition.SKIPPED_TEMP));
                continue;
            }
            Path relative = legacyData.relativize(source);
            copyFile(source, destData.resolve(relative),
                    relative.toString(), manifest, conflicts);
        }
    }

    private void copyRelativeFiles(Path legacyDir, Path destDir, List<String> names,
            List<Entry> manifest, List<String> conflicts, boolean underDomainLock)
            throws IOException {
        for (String name : names) {
            Path source = legacyDir.resolve(name);
            if (Files.isRegularFile(source)) {
                copyFile(source, destDir.resolve(name), name, manifest, conflicts);
            }
        }
        // underDomainLock is documentation of the caller's lock scope.
        assert underDomainLock;
    }

    private void copyConfig(List<Entry> manifest, List<String> conflicts)
            throws IOException {
        Path legacyConfig = legacyRoot.resolve(AppPaths.configDirName()).resolve("config.txt");
        if (!Files.isRegularFile(legacyConfig)) {
            return;
        }
        Path destConfigDir = baseRoot.resolve(AppPaths.configDirName());
        Files.createDirectories(destConfigDir);
        // Secret-safety: hash only; never log or manifest file content.
        copyFile(legacyConfig, destConfigDir.resolve("config.txt"),
                "config/config.txt", manifest, conflicts);
    }

    private void copyAiLogUnderLock(List<Entry> manifest, List<String> conflicts)
            throws IOException, InterruptedException {
        Path legacyLog = legacyRoot.resolve("ai_log.txt");
        if (!Files.isRegularFile(legacyLog)) {
            return;
        }
        Path destLogs = baseRoot.resolve(AppPaths.logsDirName());
        Files.createDirectories(destLogs);
        Path destLog = destLogs.resolve("ai_log.txt");
        com.errorocc8.smartstudentbudgettracker.service.AILogFileLock.withExclusiveLock(
                legacyLog, () -> {
                    copyFile(legacyLog, destLog, "logs/ai_log.txt", manifest, conflicts);
                });
        recreateLock(destLogs.resolve("ai_log.txt.lock"), manifest);
    }

    /**
     * The F-06 no-overwrite rule: missing destination ⇒ copy; matching hash ⇒
     * safe resume (skip); differing hash ⇒ conflict (stop).
     */
    private void copyFile(Path source, Path target, String relativeLabel,
            List<Entry> manifest, List<String> conflicts) throws IOException {
        String sourceHash = sha256(source);
        long sourceSize = size(source);
        if (Files.exists(target)) {
            String targetHash = sha256(target);
            if (targetHash.equals(sourceHash) && size(target) == sourceSize) {
                manifest.add(new Entry(relativeLabel, source.toString(),
                        sourceSize, sourceHash, Disposition.RESUMED));
                return;
            }
            conflicts.add(relativeLabel + " (destination differs from legacy source)");
            return;
        }
        Files.createDirectories(target.toAbsolutePath().getParent());
        // Copy to a sibling temp first so a crash never leaves a partial
        // destination that a later run would classify as a conflict.
        Path temp = target.resolveSibling(target.getFileName() + ".pkg-migrating.tmp");
        Files.copy(source, temp, StandardCopyOption.REPLACE_EXISTING);
        atomicMove(temp, target);
        manifest.add(new Entry(relativeLabel, source.toString(), sourceSize,
                sourceHash, Disposition.COPIED));
    }

    private void recreateLock(Path lockTarget, List<Entry> manifest) throws IOException {
        Files.createDirectories(lockTarget.toAbsolutePath().getParent());
        if (!Files.exists(lockTarget)) {
            Files.createFile(lockTarget);
        }
        manifest.add(new Entry(baseRoot.relativize(lockTarget).toString(),
                "(recreated empty)", 0, "-", Disposition.LOCK_RECREATED));
    }

    // ------------------------------------------------------------------
    // Verification (work order §5 constraint 9: no success without verification)
    // ------------------------------------------------------------------

    private String verify(List<Entry> manifest) throws IOException {
        Path destData = baseRoot.resolve(AppPaths.dataDirName());
        for (Entry entry : manifest) {
            if (entry.disposition() == Disposition.SKIPPED_TEMP
                    || entry.disposition() == Disposition.LOCK_RECREATED) {
                continue;
            }
            Path target;
            if (entry.relativeTarget().startsWith("config/")
                    || entry.relativeTarget().startsWith("logs/")) {
                target = baseRoot.resolve(entry.relativeTarget());
            } else {
                target = destData.resolve(entry.relativeTarget());
            }
            if (!Files.isRegularFile(target)) {
                return "Verification failed: destination missing for "
                        + entry.relativeTarget();
            }
            if (!sha256(target).equals(entry.sha256())) {
                return "Verification failed: hash mismatch for " + entry.relativeTarget();
            }
        }
        return null;
    }

    private void writeManifest(List<Entry> manifest) throws IOException {
        Path manifestFile = baseRoot.resolve(AppPaths.dataDirName()).resolve(MANIFEST_FILE_NAME);
        StringBuilder text = new StringBuilder();
        text.append("#PKG042_MIGRATION_MANIFEST|schema=1|legacyRoot=")
                .append(legacyRoot).append('\n');
        for (Entry entry : manifest) {
            text.append(entry.serialise()).append('\n');
        }
        atomicWrite(manifestFile, text.toString());
    }

    private void writeMarker(State state) throws IOException {
        atomicWrite(markerFile(), state.name() + System.lineSeparator());
    }

    private void atomicWrite(Path target, String content) throws IOException {
        Files.createDirectories(target.toAbsolutePath().getParent());
        Path temp = target.resolveSibling(target.getFileName() + ".tmp");
        Files.writeString(temp, content, StandardCharsets.UTF_8);
        atomicMove(temp, target);
    }

    private void atomicMove(Path from, Path to) throws IOException {
        try {
            Files.move(from, to, StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static long size(Path file) {
        try {
            return Files.size(file);
        } catch (IOException unreadable) {
            return -1;
        }
    }

    static String sha256(Path file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
        try (var in = Files.newInputStream(file, StandardOpenOption.READ)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
        }
        StringBuilder hex = new StringBuilder();
        for (byte b : digest.digest()) {
            hex.append(String.format("%02x", b));
        }
        return hex.toString().toLowerCase(Locale.ROOT);
    }
}
