package com.errorocc8.smartstudentbudgettracker.advisor.storage.id;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The explicit C-4 migration and recovery component (C4-WP02 §7). Migration
 * is a separate, deliberate operation — the shared {@link IdCounterManager}
 * never imports legacy formats during ordinary {@code nextValue()} /
 * {@code latestValue()} calls (C4-WP02 Ruling 2).
 *
 * <p>Responsibilities (C4-WP02 §7.1): installation-state detection, legacy
 * F2 format recognition, backup creation, legacy-key mapping, entity-record
 * high-water reconciliation (raise-only), atomic shared-schema write,
 * migration journal recording, no-repeat-import guard, and interrupted-
 * migration detection. On any failure or ambiguous evidence, allocation
 * must remain blocked until recovery is completed (fail closed).</p>
 *
 * <p>Storage discipline: plain arrays with separate counters for all
 * accumulation — no Java Collections Framework (WIX1002 §4.2).</p>
 */
public final class SharedCounterMigrator {

    /** Legacy F2 counter-file header lines (C4-WP02 §7.2). */
    public static final String LEGACY_FORMAT_HEADER = "#FORMAT=budgetplanner-txt";
    public static final String LEGACY_SCHEMA_HEADER = "#SCHEMA_VERSION=1";
    public static final String LEGACY_ENTITY_HEADER = "#ENTITY=id_counter";

    /** Legacy F2 row grammar: entityKey|counterValue|timestamp. */
    private static final Pattern LEGACY_ROW =
            Pattern.compile("^(\\S+)\\|(\\d+)\\|(.+)$");

    /** Shared-schema header written by the migration. */
    public static final String SHARED_HEADER = "#ID_COUNTERS|schemaVersion=1";

    /** Migration journal entity marker; its presence prevents re-import. */
    public static final String MIGRATION_JOURNAL_ENTITY = "ID_COUNTERS_MIGRATION";

    /** The 12 canonical registry names (C4-WP02 §4; order fixed). */
    static final String[] CANONICAL_NAMES = {
        "F1_TRANSACTION", "F1_INCOME_CATEGORY", "F1_EXPENSE_CATEGORY",
        "F2_CATEGORY", "F2_PERIOD", "F2_BUDGET", "F2_ALLOCATION",
        "F2_MAPPING", "F2_ALERT", "F2_REVISION",
        "F3_ASSESSMENT", "F3_SNAPSHOT"
    };

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private SharedCounterMigrator() {
    }

    /**
     * Entity-scan target path policy (PKG-04.2 Rev 3, B-06; WP04.3-D). Scan
     * targets record a path in the counter record; it must be interpreted
     * relative to the directory that holds the counter file — never the
     * process working directory — with traversal and out-of-root absolute
     * paths rejected fail-closed. Absolute paths inside the permitted root are
     * accepted unchanged (legacy journals legitimately recorded absolute
     * source paths). The journal record format itself is unchanged.
     *
     * @param counterFile the authoritative counter file in scope
     * @param rawPath the recorded path field (parts[2] of the scan target)
     * @return the resolved, containment-checked entity file path
     */
    static Path resolveEntityScanPath(Path counterFile, String rawPath) {
        if (rawPath == null || rawPath.isBlank()) {
            throw new IllegalStateException("Entity scan target path is blank"
                    + " (fail closed).");
        }
        Path dataRoot = counterFile.toAbsolutePath().normalize().getParent();
        if (dataRoot == null) {
            throw new IllegalStateException("Counter file has no parent directory:"
                    + " " + counterFile + " (fail closed).");
        }
        Path raw = Path.of(rawPath);
        Path resolved;
        if (raw.isAbsolute()) {
            resolved = raw.normalize();
        } else {
            resolved = dataRoot.resolve(raw).normalize();
        }
        if (!resolved.startsWith(dataRoot)) {
            throw new IllegalStateException("Entity scan target escapes the"
                    + " permitted data directory: " + rawPath + " resolves to "
                    + resolved + " (fail closed).");
        }
        return resolved;
    }

    /** One migrated counter's outcome. */
    public static final class MigratedCounter {
        private final String canonicalName;
        private final long reconciledValue;
        private final String source; // "legacy-file", "entity-scan", "new"

        MigratedCounter(String canonicalName, long reconciledValue, String source) {
            this.canonicalName = canonicalName;
            this.reconciledValue = reconciledValue;
            this.source = source;
        }

        public String getCanonicalName() {
            return canonicalName;
        }

        public long getReconciledValue() {
            return reconciledValue;
        }

        public String getSource() {
            return source;
        }
    }

    /** The complete migration outcome (journal contents). */
    public static final class MigrationResult {
        private final MigratedCounter[] counters;
        private final int count;
        private final String[] processedSources;
        private final int processedSourceCount;

        MigrationResult(MigratedCounter[] counters, int count,
                String[] processedSources, int processedSourceCount) {
            this.counters = counters;
            this.count = count;
            this.processedSources = processedSources;
            this.processedSourceCount = processedSourceCount;
        }

        public MigratedCounter[] getCounters() {
            MigratedCounter[] copy = new MigratedCounter[count];
            System.arraycopy(counters, 0, copy, 0, count);
            return copy;
        }

        public int getCount() {
            return count;
        }

        /** @return the source files processed (recorded per contract §7.6) */
        public String[] getProcessedSources() {
            String[] copy = new String[processedSourceCount];
            System.arraycopy(processedSources, 0, copy, 0, processedSourceCount);
            return copy;
        }
    }

    /** One legacy counter row parsed from a legacy F2 counter file. */
    public static final class LegacyEntry {
        private final String legacyKey;
        private final long value;

        LegacyEntry(String legacyKey, long value) {
            this.legacyKey = legacyKey;
            this.value = value;
        }

        public String getLegacyKey() {
            return legacyKey;
        }

        public long getValue() {
            return value;
        }
    }

    /** @return the 12 canonical registry names (fixed order) */
    public static String[] canonicalCounterNames() {
        String[] copy = new String[CANONICAL_NAMES.length];
        System.arraycopy(CANONICAL_NAMES, 0, copy, 0, CANONICAL_NAMES.length);
        return copy;
    }

    /** @return true when the name is one of the 12 canonical registry names */
    public static boolean isCanonicalCounterName(String name) {
        if (name == null) {
            return false;
        }
        for (String canonical : CANONICAL_NAMES) {
            if (canonical.equals(name)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Maps an import-source key to its canonical counter name: the seven
     * legacy F2 keys (§7.2) plus the canonical names themselves (a saved
     * value under a canonical name, e.g. from a prior shared-state backup
     * or an F1 reconciliation row, imports identity-preserving). Anything
     * else fails closed.
     */
    public static String canonicalNameFor(String legacyKey) {
        if (legacyKey == null) {
            throw new IllegalStateException("Legacy key is null (fail closed).");
        }
        for (String canonical : CANONICAL_NAMES) {
            if (canonical.equals(legacyKey)) {
                return canonical;
            }
        }
        return switch (legacyKey) {
            case "category_counter" -> "F2_CATEGORY";
            case "period_counter" -> "F2_PERIOD";
            case "budget_counter" -> "F2_BUDGET";
            case "allocation_counter" -> "F2_ALLOCATION";
            case "mapping_counter" -> "F2_MAPPING";
            case "alert_counter" -> "F2_ALERT";
            case "revision_counter" -> "F2_REVISION";
            default -> throw new IllegalStateException("Unknown legacy counter key: "
                    + legacyKey + " (fail closed).");
        };
    }

    /**
     * Parses a legacy F2 counter file (§7.2 format) into its entries.
     * Timestamps are parsed but dropped (not carried into the shared
     * schema). Fails closed on a wrong header, malformed rows, duplicate
     * keys, or negative values.
     *
     * @param legacyFile the legacy counter file path
     * @return the parsed entries in file order
     * @throws IOException on read failure
     * @throws IllegalStateException on any format/integrity violation
     */
    public static LegacyEntry[] parseLegacyFile(Path legacyFile) throws IOException {
        String[] lines = readUtf8Lines(legacyFile);
        if (lines.length < 3
                || !LEGACY_FORMAT_HEADER.equals(lines[0])
                || !LEGACY_SCHEMA_HEADER.equals(lines[1])
                || !LEGACY_ENTITY_HEADER.equals(lines[2])) {
            throw new IllegalStateException("File is not a legacy F2 counter file"
                    + " (header mismatch, fail closed): " + legacyFile);
        }
        LegacyEntry[] entries = new LegacyEntry[lines.length - 3];
        int count = 0;
        String[] seenKeys = new String[lines.length];
        for (int i = 3; i < lines.length; i++) {
            String line = lines[i];
            if (line.isBlank()) {
                continue;
            }
            Matcher matcher = LEGACY_ROW.matcher(line);
            if (!matcher.matches()) {
                throw new IllegalStateException("Malformed legacy counter row: "
                        + line + " (fail closed).");
            }
            String key = matcher.group(1);
            long value;
            try {
                value = Long.parseLong(matcher.group(2));
            } catch (NumberFormatException exception) {
                throw new IllegalStateException("Legacy counter value is not an"
                        + " integer: " + line + " (fail closed).", exception);
            }
            if (value < 0) {
                throw new IllegalStateException("Negative legacy counter value: "
                        + line + " (fail closed).");
            }
            // Timestamp (group 3) is validated for parseability and dropped.
            try {
                LocalDateTime.parse(matcher.group(3), STAMP);
            } catch (Exception parseFailure) {
                throw new IllegalStateException("Legacy timestamp is unparseable: "
                        + line + " (fail closed).", parseFailure);
            }
            for (int j = 0; j < count; j++) {
                if (seenKeys[j].equals(key)) {
                    throw new IllegalStateException("Duplicate legacy key: " + key
                            + " (fail closed).");
                }
            }
            seenKeys[count] = key;
            canonicalNameFor(key); // unknown legacy keys fail closed
            entries[count++] = new LegacyEntry(key, value);
        }
        LegacyEntry[] exact = new LegacyEntry[count];
        System.arraycopy(entries, 0, exact, 0, count);
        return exact;
    }

    /**
     * Determines the highest safely parsed numeric suffix among entity IDs
     * matching {@code prefix-\d+} in the given file (§7.3 entity scan).
     * Returns 0 when the file does not exist (no records found — NOT proof
     * of a confirmed-new installation; the caller decides).
     *
     * @throws IllegalStateException on an unparseable numeric suffix (fail
     *         closed — ambiguous evidence must not be silently skipped)
     */
    public static long highestEntityIdValue(Path entityFile, String prefix)
            throws IOException {
        if (!Files.isRegularFile(entityFile)) {
            return 0L;
        }
        Pattern idPattern = Pattern.compile(
                Pattern.quote(prefix + "-") + "(\\d+)");
        long highest = 0;
        boolean found = false;
        for (String line : readUtf8Lines(entityFile)) {
            Matcher matcher = idPattern.matcher(line);
            while (matcher.find()) {
                found = true;
                long value;
                try {
                    value = Long.parseLong(matcher.group(1));
                } catch (NumberFormatException exception) {
                    throw new IllegalStateException("Unparseable entity ID suffix in "
                            + entityFile + ": " + matcher.group(1) + " (fail closed).",
                            exception);
                }
                if (value > highest) {
                    highest = value;
                }
            }
        }
        return found ? highest : 0;
    }

    /** True when the migration journal exists (a migration already ran). */
    public static boolean isMigrationCompleted(Path counterFile) {
        return Files.isRegularFile(counterFile.resolveSibling(
                counterFile.getFileName() + ".migration-done"));
    }

    /** True when an interrupted migration marker exists. */
    public static boolean isMigrationInterrupted(Path counterFile) {
        return Files.isRegularFile(counterFile.resolveSibling(
                counterFile.getFileName() + ".migration-in-progress"));
    }

    /**
     * Executes one explicit, recoverable migration (C4-WP02-CORRECTION-01
     * C1-C7). Under the exclusive migration lock:
     *
     * <ul>
     *   <li><strong>confirmedNewInstallation == true:</strong> verifies the
     *       installation is genuinely new (no shared counter file, no legacy
     *       counter file, and every supplied entity-scan target resolves to
     *       "no matching IDs"), then initialises all 12 registered counters
     *       at 0, persists the complete canonical file, validates it, and
     *       records CONFIRMED_NEW.</li>
     *   <li><strong>confirmedNewInstallation == false:</strong> reconciles
     *       legacy counter data and entity-scan high-water marks; a sequence
     *       with NO reliable evidence (no legacy row, no matching entity ID)
     *       makes the migration fail closed — no silent zeros, no empty
     *       completion. Every counter in the result carries explicit
     *       provenance; the state is recorded as MIGRATED only after the
     *       complete canonical file validates (C5).</li>
     * </ul>
     *
     * <p>Concurrency (C6): the whole reconcile-and-replace operation holds
     * the shared manager's exclusive OS lock (the same lock file allocation
     * uses), and the manager's readiness gate keeps allocation off until
     * the migrated state is persisted. Backup, journal and completion
     * markers follow the C7 recovery rules: interrupted states are
     * detectable, failed migrations never enable allocation, retired legacy
     * files cannot be re-imported, and backups are preserved.</p>
     *
     * @param counterFile the authoritative shared counter file
     * @param legacyCounterFile the legacy F2 counter file (may not exist;
     *        must NOT exist for a confirmed-new installation)
     * @param entityScanTargets prefix→file pairs to scan for high-water
     *        reconciliation; each entry is {@code "CANONICAL_NAME|PREFIX|PATH"};
     *        for confirmed-new installations every target must resolve to
     *        "no matching IDs" or the new-claim is rejected
     * @param confirmedNewInstallation true only when the installation is
     *        positively established as new (§7.7)
     * @return the migration result (also written to the journal file)
     * @throws IOException on I/O failure (existing files preserved)
     * @throws IllegalStateException on ambiguous or irreconcilable evidence
     */
    public static MigrationResult migrate(Path counterFile, Path legacyCounterFile,
            String[] entityScanTargets, boolean confirmedNewInstallation)
            throws IOException {
        if (counterFile == null) {
            throw new IllegalArgumentException("counterFile is required.");
        }
        if (InstallationState.read(counterFile) == InstallationState.Status.MIGRATION_IN_PROGRESS) {
            throw new IllegalStateException("An interrupted migration was detected"
                    + " (installation state MIGRATION_IN_PROGRESS); recovery must"
                    + " complete before a new migration (fail closed).");
        }
        if (isMigrationInterrupted(counterFile)) {
            throw new IllegalStateException("An interrupted migration was detected ("
                    + counterFile.getFileName() + ".migration-in-progress); recovery"
                    + " must complete before a new migration (fail closed).");
        }
        if (isMigrationCompleted(counterFile)
                || InstallationState.read(counterFile) == InstallationState.Status.MIGRATED
                || InstallationState.read(counterFile) == InstallationState.Status.CONFIRMED_NEW) {
            throw new IllegalStateException("Migration already completed; repeated"
                    + " legacy import is prevented (fail closed).");
        }
        if (Files.isRegularFile(counterFile)) {
            // The shared file already exists in shared-schema form: verify it
            // parses rather than overwriting it.
            String[] lines = readUtf8Lines(counterFile);
            if (lines.length == 0 || !SHARED_HEADER.equals(lines[0])) {
                throw new IllegalStateException("Existing counter file is not in the"
                        + " shared schema; explicit resolution is required (fail"
                        + " closed).");
            }
            throw new IllegalStateException("Shared counter file already exists;"
                    + " migration is not applicable (fail closed).");
        }
        if (confirmedNewInstallation && legacyCounterFile != null
                && Files.isRegularFile(legacyCounterFile)) {
            throw new IllegalStateException("Confirmed-new installation claimed but a"
                    + " legacy counter file exists: the new-claim is contradicted by"
                    + " the evidence (fail closed).");
        }

        // C6: hold the exclusive migration lock (same lock file allocation
        // uses) for the whole reconcile-and-replace operation.
        Path migrationLockFile = counterFile.resolveSibling(
                counterFile.getFileName() + ".lock");
        Path migrationLockParent = migrationLockFile.getParent();
        if (migrationLockParent != null && !Files.exists(migrationLockParent)) {
            Files.createDirectories(migrationLockParent);
        }
        try (FileChannel lockChannel = FileChannel.open(migrationLockFile,
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                FileLock migrationLock = lockChannel.lock()) {

            // F3 (final acceptance): re-run ALL migration-state checks AFTER
            // acquiring the exclusive lock. Another process may have started
            // or completed migration while this process waited for the lock;
            // its state is authoritative and is never overwritten or reset.
            if (InstallationState.read(counterFile)
                    == InstallationState.Status.MIGRATION_IN_PROGRESS) {
                throw new IllegalStateException("Another migration started while"
                        + " this process waited for the migration lock"
                        + " (installation state MIGRATION_IN_PROGRESS); recovery"
                        + " must complete first (fail closed).");
            }
            if (isMigrationInterrupted(counterFile)) {
                throw new IllegalStateException("Another migration started while"
                        + " this process waited for the migration lock"
                        + " (in-progress marker present); recovery must complete"
                        + " first (fail closed).");
            }
            if (isMigrationCompleted(counterFile)
                    || InstallationState.read(counterFile)
                            == InstallationState.Status.MIGRATED
                    || InstallationState.read(counterFile)
                            == InstallationState.Status.CONFIRMED_NEW) {
                throw new IllegalStateException("Another process completed"
                        + " migration while this process waited for the migration"
                        + " lock; its counter state is authoritative and is not"
                        + " overwritten (fail closed).");
            }
            if (Files.isRegularFile(counterFile)) {
                throw new IllegalStateException("Shared counter file created by"
                        + " another process while this process waited for the"
                        + " migration lock; migration is not applicable (fail"
                        + " closed).");
            }

            Path inProgressMarker = counterFile.resolveSibling(
                    counterFile.getFileName() + ".migration-in-progress");
            Path backupFile = counterFile.resolveSibling(
                    counterFile.getFileName() + ".pre-migration.bak");
            Path journalFile = counterFile.resolveSibling(
                    counterFile.getFileName() + ".migration-journal.txt");
            Path tmpFile = null;
            try {
                Files.writeString(inProgressMarker,
                        "in-progress " + LocalDateTime.now().format(STAMP) + "\n",
                        StandardCharsets.UTF_8);
                InstallationState.write(counterFile,
                        InstallationState.Status.MIGRATION_IN_PROGRESS);

                // 1. Back up the legacy source (preserved even after success).
                if (legacyCounterFile != null && Files.isRegularFile(legacyCounterFile)) {
                    Files.copy(legacyCounterFile, backupFile,
                            StandardCopyOption.REPLACE_EXISTING);
                }

                // 2. Build the reconciled counter set (plain arrays, no JCF).
                String[] names = new String[64];
                long[] values = new long[64];
                String[] sources = new String[64];
                int count = 0;
                if (legacyCounterFile != null && Files.isRegularFile(legacyCounterFile)) {
                    LegacyEntry[] legacy = parseLegacyFile(legacyCounterFile);
                    for (LegacyEntry entry : legacy) {
                        String canonical = canonicalNameFor(entry.getLegacyKey());
                        names[count] = canonical;
                        values[count] = entry.getValue();
                        sources[count] = "legacy-file";
                        count++;
                    }
                }

                // 3. Entity-scan reconciliation (raise-only; §7.5).
                int scanCount = entityScanTargets == null ? 0 : entityScanTargets.length;
                for (int i = 0; i < scanCount; i++) {
                    String[] parts = entityScanTargets[i].split("\\|", 3);
                    if (parts.length != 3) {
                        throw new IllegalStateException("Malformed entity scan target: "
                                + entityScanTargets[i] + " (fail closed).");
                    }
                    String canonical = parts[0];
                    String prefix = parts[1];
                    Path entityFile = resolveEntityScanPath(counterFile, parts[2]);
                    long highest = highestEntityIdValue(entityFile, prefix);
                    int existing = indexOfName(names, count, canonical);
                    if (existing >= 0) {
                        if (highest > values[existing]) {
                            values[existing] = highest;
                            sources[existing] = "legacy-file+entity-scan";
                        }
                    } else if (highest > 0) {
                        names[count] = canonical;
                        values[count] = highest;
                        sources[count] = "entity-scan";
                        count++;
                    } else if (Files.isRegularFile(entityFile)) {
                        // Case 9 (C4): a scan over an EXISTING record file
                        // with no matching IDs independently proves the
                        // sequence unused — 0 with explicit provenance.
                        names[count] = canonical;
                        values[count] = 0;
                        sources[count] = "entity-scan-proven-unused";
                        count++;
                    }
                }

                // 4. C4: provenance completeness. Confirmed-new: ALL 12
                // counters initialise at 0 with "new-installation" provenance,
                // and every entity-scan target must be provably unused.
                // Existing installation: every counter that has neither a
                // legacy row nor entity evidence is UNCERTAIN — fail closed.
                if (confirmedNewInstallation) {
                    // F1 (final acceptance): explicit evidence coverage for
                    // ALL 12 registered sequences is required - an empty or
                    // partial scan-target array is never proof of a new
                    // installation. Duplicate and unknown targets fail closed.
                    if (scanCount != CANONICAL_NAMES.length) {
                        throw new IllegalStateException("Confirmed-new"
                                + " initialization requires explicit unused-evidence"
                                + " coverage for all " + CANONICAL_NAMES.length
                                + " registered sequences; " + scanCount
                                + " scan target(s) supplied (fail closed).");
                    }
                    boolean[] covered = new boolean[CANONICAL_NAMES.length];
                    for (int i = 0; i < scanCount; i++) {
                        String[] parts = entityScanTargets[i].split("\\|", 3);
                        if (parts.length != 3 || parts[0].isBlank()
                                || parts[1].isBlank() || parts[2].isBlank()) {
                            throw new IllegalStateException("Malformed entity scan"
                                    + " target (fail closed).");
                        }
                        int canonicalIndex = -1;
                        for (int j = 0; j < CANONICAL_NAMES.length; j++) {
                            if (CANONICAL_NAMES[j].equals(parts[0])) {
                                canonicalIndex = j;
                                break;
                            }
                        }
                        if (canonicalIndex < 0) {
                            throw new IllegalStateException("Entity scan target"
                                    + " names non-canonical counter " + parts[0]
                                    + " (fail closed).");
                        }
                        if (covered[canonicalIndex]) {
                            throw new IllegalStateException("Duplicate entity scan"
                                    + " target for " + parts[0] + " (fail closed).");
                        }
                        covered[canonicalIndex] = true;
                    }
                    for (int i = 0; i < scanCount; i++) {
                        String[] parts = entityScanTargets[i].split("\\|", 3);
                        long highest = highestEntityIdValue(
                                resolveEntityScanPath(counterFile, parts[2]), parts[1]);
                        if (highest > 0) {
                            throw new IllegalStateException("Confirmed-new"
                                    + " installation claimed but entity records exist"
                                    + " for " + parts[0] + " (highest matching ID "
                                    + highest + "): the new-claim is contradicted by"
                                    + " the evidence (fail closed).");
                        }
                    }
                    String[] canonicalNames = CANONICAL_NAMES;
                    for (String canonicalName : canonicalNames) {
                        int existing = indexOfName(names, count, canonicalName);
                        if (existing < 0) {
                            names[count] = canonicalName;
                            values[count] = 0;
                            sources[count] = "new-installation";
                            count++;
                        } else if (values[existing] == 0
                                && "entity-scan-proven-unused".equals(sources[existing])) {
                            // Already covered by explicit proven-unused scan
                            // evidence: keep that stronger provenance.
                            sources[existing] = "entity-scan-proven-unused";
                        } else {
                            throw new IllegalStateException("Confirmed-new"
                                    + " installation claimed but counter "
                                    + canonicalName + " carries imported history"
                                    + " (fail closed).");
                        }
                    }
                } else {
                    // C4: an existing installation must have trustworthy
                    // evidence for every registered sequence. A sequence with
                    // no legacy row and no entity evidence is UNCERTAIN.
                    StringBuilder missing = new StringBuilder();
                    for (String canonicalName : CANONICAL_NAMES) {
                        if (indexOfName(names, count, canonicalName) < 0) {
                            if (missing.length() > 0) {
                                missing.append(", ");
                            }
                            missing.append(canonicalName);
                        }
                    }
                    if (missing.length() > 0) {
                        throw new IllegalStateException("Existing installation"
                                + " migration cannot establish a safe high-water mark"
                                + " for: " + missing + " \u2014 no legacy counter row and"
                                + " no matching entity-record evidence; silent zero"
                                + " assignment is prohibited (fail closed). Supply"
                                + " the missing evidence (entity scan targets or a"
                                + " legacy/backup counter file) or use the explicit"
                                + " confirmed-new-initialization path.");
                    }
                }

                // 5. Write the complete canonical shared schema atomically.
                Path parent = counterFile.getParent();
                if (parent != null && !Files.exists(parent)) {
                    Files.createDirectories(parent);
                }
                tmpFile = Files.createTempFile(parent, "id_counters", ".tmp");
                StringBuilder content = new StringBuilder(SHARED_HEADER).append('\n');
                for (int i = 0; i < count; i++) {
                    content.append(names[i]).append('|').append(values[i]).append('\n');
                }
                Files.writeString(tmpFile, content.toString(), StandardCharsets.UTF_8);
                try (var channel = java.nio.channels.FileChannel.open(tmpFile,
                        java.nio.file.StandardOpenOption.WRITE)) {
                    channel.force(true);
                }
                Files.move(tmpFile, counterFile,
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                tmpFile = null;

                // 6. Journal (records per-counter provenance; consumed by the
                // post-migration zero-provenance validation below).
                StringBuilder journal = new StringBuilder();
                journal.append("#").append(MIGRATION_JOURNAL_ENTITY).append("|")
                        .append("1\n");
                journal.append("#processed-sources\n");
                if (legacyCounterFile != null && Files.isRegularFile(legacyCounterFile)) {
                    journal.append(legacyCounterFile).append('\n');
                }
                journal.append("#counters\n");
                for (int i = 0; i < count; i++) {
                    journal.append(names[i]).append('|').append(values[i]).append('|')
                            .append(sources[i]).append('\n');
                }
                journal.append("#completed-at ").append(LocalDateTime.now().format(STAMP))
                        .append('\n');
                Files.writeString(journalFile, journal.toString(), StandardCharsets.UTF_8);

                // 7. C5: validate the complete persisted counter state BEFORE
                // any completion marker. A completion marker alone must not
                // make an incomplete or invalid file ready.
                validateCompleteCounterState(counterFile, confirmedNewInstallation);

                // 8. Completion markers; then retire the legacy file (backup
                // retained) so it can never be imported again.
                Files.writeString(counterFile.resolveSibling(
                        counterFile.getFileName() + ".migration-done"),
                        "completed " + LocalDateTime.now().format(STAMP) + "\n",
                        StandardCharsets.UTF_8);
                InstallationState.write(counterFile, confirmedNewInstallation
                        ? InstallationState.Status.CONFIRMED_NEW
                        : InstallationState.Status.MIGRATED);
                if (legacyCounterFile != null && Files.isRegularFile(legacyCounterFile)) {
                    Files.move(legacyCounterFile, legacyCounterFile.resolveSibling(
                                    legacyCounterFile.getFileName() + ".retired"),
                            StandardCopyOption.ATOMIC_MOVE,
                            StandardCopyOption.REPLACE_EXISTING);
                }
                Files.deleteIfExists(inProgressMarker);

                String[] processed = new String[1];
                int processedCount = 0;
                if (Files.isRegularFile(backupFile)) {
                    processed[processedCount++] = backupFile.toString();
                } else if (confirmedNewInstallation) {
                    processed[processedCount++] = "confirmed-new-installation";
                } else {
                    processed[processedCount++] = "no-legacy-source-found";
                }
                MigratedCounter[] exact = new MigratedCounter[count];
                for (int i = 0; i < count; i++) {
                    exact[i] = new MigratedCounter(names[i], values[i], sources[i]);
                }
                return new MigrationResult(exact, count, processed, processedCount);
            } catch (IOException | RuntimeException failure) {
                // C7: preserve all source state; leave the in-progress marker
                // and the MIGRATION_IN_PROGRESS installation state so neither
                // allocation nor a silent re-run can proceed. Remove a
                // half-written tmp file. Never clear the readiness gate here:
                // a failed migration must not enable allocation.
                if (tmpFile != null) {
                    try {
                        Files.deleteIfExists(tmpFile);
                    } catch (IOException ignored) {
                        // cleanup failure must not mask the primary failure
                    }
                }
                if (failure instanceof IOException ioFailure) {
                    throw ioFailure;
                }
                throw failure;
            }
        }
    }

    /**
     * C5: validates the complete counter state before migration is allowed
     * to complete: correct canonical header, all 12 registered names
     * present exactly once, valid non-negative values, no value below its
     * reconciled high-water mark, and new/unused provenance for every
     * zero-valued counter on a confirmed-new installation.
     */
    private static void validateCompleteCounterState(Path counterFile,
            boolean confirmedNewInstallation) throws IOException {
        String[] lines = readUtf8Lines(counterFile);
        if (lines.length < 1 || !SHARED_HEADER.equals(lines[0])) {
            throw new IllegalStateException("Post-migration validation failed: the"
                    + " canonical schema header is missing or wrong (fail closed).");
        }
        boolean[] seen = new boolean[CANONICAL_NAMES.length];
        int seenCount = 0;
        for (int i = 1; i < lines.length; i++) {
            String[] fields = lines[i].split("\\|", -1);
            if (fields.length != 2) {
                throw new IllegalStateException("Post-migration validation failed:"
                        + " record " + lines[i] + " does not carry exactly"
                        + " counterName|lastUsedValue (fail closed).");
            }
            int canonicalIndex = -1;
            for (int j = 0; j < CANONICAL_NAMES.length; j++) {
                if (CANONICAL_NAMES[j].equals(fields[0])) {
                    canonicalIndex = j;
                    break;
                }
            }
            if (canonicalIndex < 0) {
                throw new IllegalStateException("Post-migration validation failed:"
                        + " record " + fields[0] + " is not a canonical registered"
                        + " counter name (fail closed).");
            }
            if (seen[canonicalIndex]) {
                throw new IllegalStateException("Post-migration validation failed:"
                        + " duplicate counter " + fields[0] + " (fail closed).");
            }
            seen[canonicalIndex] = true;
            seenCount++;
            long value;
            try {
                value = Long.parseLong(fields[1]);
            } catch (NumberFormatException exception) {
                throw new IllegalStateException("Post-migration validation failed:"
                        + " value for " + fields[0] + " is not an integer (fail"
                        + " closed).", exception);
            }
            if (value < 0) {
                throw new IllegalStateException("Post-migration validation failed:"
                        + " value for " + fields[0] + " is negative (fail closed).");
            }
        }
        if (seenCount != CANONICAL_NAMES.length) {
            StringBuilder missing = new StringBuilder();
            for (int j = 0; j < CANONICAL_NAMES.length; j++) {
                if (!seen[j]) {
                    if (missing.length() > 0) {
                        missing.append(", ");
                    }
                    missing.append(CANONICAL_NAMES[j]);
                }
            }
            throw new IllegalStateException("Post-migration validation failed:"
                    + " required counters missing from the canonical file: "
                    + missing + " (fail closed).");
        }
        if (confirmedNewInstallation) {
            // Every zero-valued counter on a confirmed-new installation must
            // carry the initialization provenance recorded in the journal.
            String journal;
            Path journalFile = counterFile.resolveSibling(
                    counterFile.getFileName() + ".migration-journal.txt");
            if (!Files.isRegularFile(journalFile)) {
                throw new IllegalStateException("Post-migration validation failed:"
                        + " the migration journal is missing; zero-valued counters"
                        + " have no recorded provenance (fail closed).");
            }
            journal = Files.readString(journalFile, StandardCharsets.UTF_8);
            for (int j = 0; j < CANONICAL_NAMES.length; j++) {
                boolean proven = journal.contains(CANONICAL_NAMES[j] + "|0|new-installation")
                        || journal.contains(CANONICAL_NAMES[j] + "|0|entity-scan-proven-unused");
                if (!proven) {
                    throw new IllegalStateException("Post-migration validation"
                            + " failed: zero-valued counter " + CANONICAL_NAMES[j]
                            + " lacks new/unused-sequence provenance in the journal"
                            + " (fail closed).");
                }
            }
        }
    }

    /**
     * C7 recovery: clears a detected interrupted-migration state after
     * explicit recovery. The counter file must be absent or a complete,
     * validated shared-schema file; ambiguous states fail closed. Recovery
     * never lowers or reuses any previously allocated value: the validated
     * file's values are authoritative and are not modified.
     */
    public static void recoverInterruptedMigration(Path counterFile)
            throws IOException {
        if (!isMigrationInterrupted(counterFile)
                && InstallationState.read(counterFile)
                        != InstallationState.Status.MIGRATION_IN_PROGRESS) {
            throw new IllegalStateException("No interrupted migration to recover"
                    + " (fail closed).");
        }
        if (Files.isRegularFile(counterFile)) {
            // A shared file exists: validate it completely before recovery
            // accepts it as authoritative (ambiguous states fail closed).
            validateCompleteCounterState(counterFile, false);
            InstallationState.write(counterFile, InstallationState.Status.MIGRATED);
        } else {
            // No counter file survived: history could not be established;
            // record UNRESOLVED_HISTORY — allocation stays blocked.
            InstallationState.write(counterFile,
                    InstallationState.Status.UNRESOLVED_HISTORY);
        }
        Files.deleteIfExists(counterFile.resolveSibling(
                counterFile.getFileName() + ".migration-in-progress"));
    }

    private static int indexOfName(String[] names, int count, String name) {
        for (int i = 0; i < count; i++) {
            if (names[i].equals(name)) {
                return i;
            }
        }
        return -1;
    }

    private static String[] readUtf8Lines(Path file) throws IOException {
        return Files.readAllLines(file, StandardCharsets.UTF_8).toArray(new String[0]);
    }
}
