package com.errorocc8.smartstudentbudgettracker.advisor.storage.id;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;

/**
 * The shared ID counter manager (D-1, APPROVED): the sole component
 * permitted to allocate IDs and write {@code id_counters.txt}.
 *
 * <p>Contract: canonical API {@link #nextId(String)} / {@link #latestValue(String)};
 * complete formatted IDs (prefix + padding); dual locking (JVM class-level
 * monitor + OS exclusive lock on {@code id_counters.txt.lock}); reload from
 * disk inside the lock before each increment; atomic persist before an ID
 * is returned; persistence failure returns no ID; a durably reserved ID is
 * never reused; gaps permitted; duplicate keys, unknown counters, corrupt
 * and unsupported schemas fail closed; no silent reset or overwrite;
 * {@code latestValue} is read-only.</p>
 *
 * <p>File schema (WP04-03D.4, neutral shared header):
 * {@code #ID_COUNTERS|schemaVersion=1} then one record per counter
 * {@code counterName|lastUsedValue} where the value is the last issued
 * number (the next allocation is value+1).</p>
 *
 * <p>Registry: counter names, prefixes and minimum widths are registered
 * per owning feature and validated at construction and at load; duplicates
 * fail closed. Formatting is {@code PREFIX-value} zero-padded to the
 * minimum width (padding is never a maximum — values beyond the width grow
 * naturally). Names carry a {@code minwidth} registry entry for their
 * feature; the file itself stores only name and value.</p>
 */
public final class IdCounterManager {

    /** Approved entity name and schema version for the shared counter file. */
    public static final String ENTITY_NAME = "ID_COUNTERS";
    public static final int SCHEMA_VERSION = 1;

    private static final Object JVM_MONITOR = new Object();

    private final Path counterFile;
    private final Path lockFile;
    /**
     * Highest trusted value observed per registered counter during this
     * manager's runtime (C4-WP02 Ruling 3 counter-regression baseline).
     * Index aligns with the registry arrays. Limitation: this baseline
     * only detects regressions visible to the running manager; a manual
     * rollback made while the application is stopped requires external
     * (migration/backup) evidence to detect.
     */
    private final long[] trustedHighest = new long[64];
    private final String[] registryCounterNames = new String[64];
    private final String[] registryPrefixes = new String[64];
    private final int[] registryMinimumWidths = new int[64];
    private int registryCount = 0;

    /**
     * Creates the manager. Counter registrations must be supplied via
     * {@link #register(String, String, int)} before use; each registration
     * names a counter, its prefix and its minimum width, uniquely.
     *
     * @throws IllegalArgumentException on null paths or invalid registration
     */
    public IdCounterManager(Path counterFile, Path lockFile) {
        if (counterFile == null || lockFile == null) {
            throw new IllegalArgumentException("counterFile and lockFile are required.");
        }
        this.counterFile = counterFile;
        this.lockFile = lockFile;
    }

    /**
     * Registers one counter (name, prefix, minimum width). Names and
     * prefixes must be unique across all features; registration failures
     * fail closed at construction time.
     */
    public void register(String counterName, String prefix, int minimumWidth) {
        if (counterName == null || counterName.isBlank()
                || prefix == null || prefix.isBlank() || minimumWidth < 1) {
            throw new IllegalArgumentException(
                    "Invalid counter registration: " + counterName + ".");
        }
        synchronized (JVM_MONITOR) {
            for (int i = 0; i < registryCount; i++) {
                if (registryCounterNames[i].equals(counterName)) {
                    throw new IllegalArgumentException(
                            "Duplicate counter registration: " + counterName + ".");
                }
                if (registryPrefixes[i].equals(prefix)) {
                    throw new IllegalArgumentException("Prefix " + prefix
                            + " is already registered to " + registryCounterNames[i] + ".");
                }
            }
            registryCounterNames[registryCount] = counterName;
            registryPrefixes[registryCount] = prefix;
            registryMinimumWidths[registryCount] = minimumWidth;
            registryCount++;
        }
    }

    /**
     * Allocates the next numeric value for the counter: reload → regression
     * check → increment → atomic persist, all inside the dual lock. No value
     * is returned if persistence fails. The caller formats the returned
     * numeric value into a feature-specific ID (C-4 contract §3.1: the
     * shared manager never formats).
     *
     * @throws IllegalStateException on unknown counter, corrupt file,
     *         unsupported schema, duplicate keys, counter regression, or
     *         persistence failure
     */
    public long nextValue(String counterName) {
        synchronized (JVM_MONITOR) {
            requireMigrationReadiness("nextValue", counterName);
            registrationIndexFor(counterName);
            try {
                ensureParentDirectories();
            } catch (IOException exception) {
                throw new IllegalStateException("ID allocation failed for " + counterName
                        + "; no value was reserved.", exception);
            }
            try (FileChannel lockChannel = FileChannel.open(lockFile,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    FileLock osLock = lockChannel.lock()) {
                long lastUsed = loadLastUsed(counterName);
                checkRegression(counterName, lastUsed);
                long next = lastUsed + 1;
                persistAtomically(counterName, next);
                trustedHighest[registrationIndexFor(counterName)] = next;
                return next;
            } catch (IOException exception) {
                // Fail closed: no value is returned when persistence cannot be
                // guaranteed (baseline point 8).
                throw new IllegalStateException("ID allocation failed for " + counterName
                        + "; no value was reserved.", exception);
            }
        }
    }

    /**
     * Read-only lookup of the counter's last issued value (0 when the
     * counter is not yet in the file). Makes no stability promise.
     *
     * @throws IllegalStateException on unknown counter or corrupt file
     */
    public long latestValue(String counterName) {
        synchronized (JVM_MONITOR) {
            requireMigrationReadiness("latestValue", counterName);
            registrationIndexFor(counterName);
            try {
                ensureParentDirectories();
            } catch (IOException exception) {
                throw new IllegalStateException(
                        "Counter read failed for " + counterName + ".", exception);
            }
            try (FileChannel lockChannel = FileChannel.open(lockFile,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    FileLock osLock = lockChannel.lock()) {
                long lastUsed = loadLastUsed(counterName);
                checkRegression(counterName, lastUsed);
                return lastUsed;
            } catch (IOException exception) {
                throw new IllegalStateException(
                        "Counter read failed for " + counterName + ".", exception);
            }
        }
    }

    private int registrationIndexFor(String counterName) {
        if (counterName != null) {
            for (int i = 0; i < registryCount; i++) {
                if (registryCounterNames[i].equals(counterName)) {
                    return i;
                }
            }
        }
        throw new IllegalStateException(
                "Unknown counter name: " + counterName + " (fail closed).");
    }

    /**
     * Reloads the counter file from disk inside the lock and returns the
     * counter's last issued value (0 when absent). Corrupt files, duplicate
     * keys and unsupported schemas fail closed without reset.
     */
    private long loadLastUsed(String counterName) throws IOException {
        if (!Files.isRegularFile(counterFile)) {
            // C3: a missing counter file defaults to 0 ONLY for a positively
            // confirmed-new installation (C1). Any other installation fails
            // closed: previously allocated IDs may exist without counter
            // history, and return-0 fallback would enable ID reuse.
            InstallationState.Status state = InstallationState.read(counterFile);
            if (state == InstallationState.Status.CONFIRMED_NEW) {
                return 0L;
            }
            throw new IllegalStateException("Shared counter file is missing"
                    + (state == null ? " and no installation state is established"
                                    : " for an existing installation (" + state + ")")
                    + "; allocation is blocked pending migration/initialization"
                            + " (fail closed): " + counterFile);
        }
        String[] lines = com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec
                .readLines(counterFile);
        if (lines.length == 0) {
            throw new IllegalStateException("Shared counter file is empty; only a"
                    + " positively confirmed-new installation may start empty, and"
                    + " initialization writes the full canonical file (fail closed).");
        }
        validateHeaderFailClosed(lines[0]);
        long found = -1L;
        String[] seenNames = new String[lines.length];
        int seenCount = 0;
        for (int i = 1; i < lines.length; i++) {
            String[] fields = decodeFailClosed(lines[i]);
            if (fields.length != 2) {
                throw new IllegalStateException("Counter record has " + fields.length
                        + " fields; expected 2 (fail closed).");
            }
            String name = fields[0];
            if (containsName(seenNames, seenCount, name)) {
                throw new IllegalStateException("Duplicate counter key: " + name
                        + " (fail closed).");
            }
            // F2 (final acceptance): rows for unknown/non-registered names are
            // rejected at runtime — the shared file carries exactly the
            // canonical registry, nothing else.
            if (!SharedCounterMigrator.isCanonicalCounterName(name)) {
                throw new IllegalStateException("Counter record names unknown/"
                        + "non-canonical counter " + name + " (fail closed).");
            }
            seenNames[seenCount++] = name;
            long value;
            try {
                value = Long.parseLong(fields[1]);
            } catch (NumberFormatException exception) {
                throw new IllegalStateException("Counter value for " + name
                        + " is not a valid integer (fail closed).", exception);
            }
            if (value < 0) {
                throw new IllegalStateException("Counter value for " + name
                        + " is negative (fail closed).");
            }
            if (name.equals(counterName)) {
                found = value;
            }
        }
        // F2 (final acceptance): complete 12-counter state is enforced at
        // runtime before any value is returned or allocated — a valid row
        // cannot remain usable while another registered row is missing.
        StringBuilder missingRows = new StringBuilder();
        for (String canonical : SharedCounterMigrator.canonicalCounterNames()) {
            if (!containsName(seenNames, seenCount, canonical)) {
                if (missingRows.length() > 0) {
                    missingRows.append(", ");
                }
                missingRows.append(canonical);
            }
        }
        if (missingRows.length() > 0) {
            throw new IllegalStateException("Shared counter file is incomplete;"
                    + " required registered counters missing: " + missingRows
                    + " (fail closed).");
        }
        if (found < 0) {
            // C3: a missing registered row defaults to 0 ONLY for a
            // positively confirmed-new installation; otherwise fail closed.
            InstallationState.Status state = InstallationState.read(counterFile);
            if (state == InstallationState.Status.CONFIRMED_NEW) {
                return 0L;
            }
            throw new IllegalStateException("Registered counter " + counterName
                    + " has no row in the shared counter file"
                    + (state == null ? " and no installation state is established"
                                    : " for an existing installation (" + state + ")")
                    + "; a missing row is not proof of an unused sequence"
                            + " (fail closed).");
        }
        return found;
    }

    /**
     * Atomically persists the counter file with the named counter updated
     * to {@code newLastUsed}: write-unique-temp → validate → force →
     * atomic rename. The original file is preserved on any failure.
     */
    private void persistAtomically(String counterName, long newLastUsed) throws IOException {
        // Re-read the current state inside the lock (reload-before-increment).
        // Counter state as parallel plain arrays (no Collections).
        String[] counterNames = new String[64];
        String[] counterValues = new String[64];
        int counterCount = 0;
        if (Files.isRegularFile(counterFile)) {
            String[] lines = com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec
                    .readLines(counterFile);
            if (lines.length == 0) {
                throw new IllegalStateException("Counter file has no schema header (fail closed).");
            }
            validateHeaderFailClosed(lines[0]);
            for (int i = 1; i < lines.length; i++) {
                String[] fields = decodeFailClosed(lines[i]);
                if (fields.length != 2) {
                    throw new IllegalStateException(
                            "Counter record field mismatch (fail closed).");
                }
                boolean duplicate = false;
                for (int j = 0; j < counterCount; j++) {
                    if (counterNames[j].equals(fields[0])) {
                        duplicate = true;
                        break;
                    }
                }
                if (duplicate) {
                    throw new IllegalStateException("Duplicate counter key (fail closed).");
                }
                counterNames[counterCount] = fields[0];
                counterValues[counterCount] = fields[1];
                counterCount++;
            }
        }
        // F2 (final acceptance): a CONFIRMED_NEW installation's persist
        // seeds any missing canonical rows at 0 — allocation must never
        // write or leave a partial counter file. Existing rows (values
        // already allocated) are preserved untouched.
        if (InstallationState.read(counterFile)
                == InstallationState.Status.CONFIRMED_NEW) {
            for (String canonical : SharedCounterMigrator.canonicalCounterNames()) {
                boolean present = false;
                for (int j = 0; j < counterCount; j++) {
                    if (counterNames[j].equals(canonical)) {
                        present = true;
                        break;
                    }
                }
                if (!present) {
                    counterNames[counterCount] = canonical;
                    counterValues[counterCount] = "0";
                    counterCount++;
                }
            }
        }
        boolean knownCounter = false;
        for (int j = 0; j < counterCount; j++) {
            if (counterNames[j].equals(counterName)) {
                knownCounter = true;
                counterValues[j] = Long.toString(newLastUsed);
                break;
            }
        }
        if (!knownCounter) {
            if (counterCount == counterNames.length) {
                String[] grownNames = new String[counterNames.length
                        + (counterNames.length >> 1) + 1];
                String[] grownValues = new String[counterValues.length
                        + (counterValues.length >> 1) + 1];
                System.arraycopy(counterNames, 0, grownNames, 0, counterCount);
                System.arraycopy(counterValues, 0, grownValues, 0, counterCount);
                counterNames = grownNames;
                counterValues = grownValues;
            }
            if (registrationIndexFor(counterName) < 0) {
                throw new IllegalStateException("Unknown counter (fail closed).");
            }
            counterNames[counterCount] = counterName;
            counterValues[counterCount] = Long.toString(newLastUsed);
            counterCount++;
        }

        Path tempParent = counterFile.toAbsolutePath().getParent();
        if (tempParent != null && !Files.exists(tempParent)) {
            Files.createDirectories(tempParent);
        }
        Path temp = Files.createTempFile(tempParent, "id_counters", ".tmp");
        try {
            String[] lines = new String[counterCount + 1];
            lines[0] = com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec
                    .encodeHeader(ENTITY_NAME, SCHEMA_VERSION);
            for (int i = 0; i < counterCount; i++) {
                lines[i + 1] = com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec
                        .encodeRecord(new String[] {counterNames[i], counterValues[i]});
            }
            // Validate the candidate before activation: parse it back.
            validateCandidate(lines);
            Files.write(temp, joinWithLf(lines).getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
            try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            try {
                Files.move(temp, counterFile,
                        StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException atomicFailure) {
                Files.move(temp, counterFile, StandardCopyOption.REPLACE_EXISTING);
                try (FileChannel channel = FileChannel.open(counterFile,
                        StandardOpenOption.WRITE)) {
                    channel.force(true);
                }
            }
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private void validateCandidate(String[] lines) throws IOException {
        // A candidate that cannot round-trip through the strict loader is
        // never activated: parse the header and every record exactly as
        // loadLastUsed would.
        if (lines.length == 0) {
            throw new IllegalStateException("Candidate counter file has no header.");
        }
        validateHeaderFailClosed(lines[0]);
        String[] seenNames = new String[lines.length];
        int seenCount = 0;
        for (int i = 1; i < lines.length; i++) {
            String[] fields = decodeFailClosed(lines[i]);
            if (fields.length != 2) {
                throw new IllegalStateException("Candidate counter record has "
                        + fields.length + " fields; expected 2.");
            }
            if (containsName(seenNames, seenCount, fields[0])) {
                throw new IllegalStateException("Candidate file has duplicate counter key "
                        + fields[0] + ".");
            }
            seenNames[seenCount++] = fields[0];
            try {
                if (Long.parseLong(fields[1]) < 0) {
                    throw new IllegalStateException(
                            "Candidate counter value for " + fields[0] + " is negative.");
                }
            } catch (NumberFormatException exception) {
                throw new IllegalStateException("Candidate counter value for " + fields[0]
                        + " is not a valid integer.", exception);
            }
        }
    }

    private String joinWithLf(String[] lines) {
        StringBuilder content = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
                content.append('\n');
            }
            content.append(lines[i]);
        }
        return content.toString();
    }

    /** Linear-search duplicate check over a plain String array. */
    private static boolean containsName(String[] names, int count, String name) {
        for (int i = 0; i < count; i++) {
            if (names[i] != null && names[i].equals(name)) {
                return true;
            }
        }
        return false;
    }

    /** Validates the counter file header, converting problems to fail-closed. */
    private void validateHeaderFailClosed(String header) {
        try {
            com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec
                    .validateHeader(header, ENTITY_NAME, SCHEMA_VERSION);
        } catch (PersistenceFormatException exception) {
            throw new IllegalStateException(
                    "Counter file header is missing or unsupported (fail closed).", exception);
        }
    }

    /** Decodes a counter record, converting malformed input to fail-closed. */
    private String[] decodeFailClosed(String line) {
        try {
            return com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec
                    .decodeRecord(line);
        } catch (PersistenceFormatException exception) {
            throw new IllegalStateException(
                    "Counter file record is malformed (fail closed).", exception);
        }
    }

    /**
     * C4-WP02-CORRECTION-01 C2: both public operations enforce explicit
     * migration readiness before touching counter state. Permitted states
     * are CONFIRMED_NEW and MIGRATED only; missing state, MIGRATION_IN_PROGRESS
     * and UNRESOLVED_HISTORY all fail closed. Constructors and ordinary
     * allocation never assume a state.
     */
    private void requireMigrationReadiness(String operation, String counterName) {
        InstallationState.Status state = InstallationState.read(counterFile);
        if (state == InstallationState.Status.CONFIRMED_NEW
                || state == InstallationState.Status.MIGRATED) {
            return;
        }
        throw new IllegalStateException("Counter allocation/" + operation + " for "
                + counterName + " is blocked: migration readiness is not established ("
                + (state == null ? "no installation state recorded"
                                 : state.name())
                + "). Run the explicit migration/initialization flow first"
                        + " (fail closed).");
    }

    /**
     * C6: acquires the exclusive OS lock for the migration flow, so
     * migration and allocation can never race. The lock is held by the
     * caller for the whole reconcile-and-replace operation; allocation
     * (nextValue/latestValue) blocks on the same lock file, and the
     * readiness gate keeps allocation off until the migrated state is
     * persisted.
     */
    public FileLock acquireMigrationLock() throws IOException {
        return newMigrationLockChannel().lock();
    }

    private FileChannel newMigrationLockChannel() throws IOException {
        ensureParentDirectories();
        return FileChannel.open(lockFile,
                StandardOpenOption.CREATE, StandardOpenOption.WRITE);
    }

    /**
     * C4-WP02 Ruling 3: fails closed when a reloaded value is below the
     * highest trusted value this manager has observed for the counter
     * (counter regression). Runtime-only baseline; rollbacks made while
     * the application is stopped need migration/backup evidence.
     */
    private void checkRegression(String counterName, long reloadedValue) {
        int index = registrationIndexFor(counterName);
        if (reloadedValue < trustedHighest[index]) {
            throw new IllegalStateException("Counter regression detected for "
                    + counterName + ": reloaded value " + reloadedValue
                    + " is below the trusted runtime baseline "
                    + trustedHighest[index] + " (fail closed).");
        }
    }

    /**
     * First-run support (contract §6.4): creates the parent directories of
     * the lock and counter files before any channel is opened.
     */
    private void ensureParentDirectories() throws IOException {
        Path lockParent = lockFile.getParent();
        if (lockParent != null && !Files.exists(lockParent)) {
            Files.createDirectories(lockParent);
        }
        Path counterParent = counterFile.getParent();
        if (counterParent != null && !Files.exists(counterParent)) {
            Files.createDirectories(counterParent);
        }
    }

    private String format(String prefix, int minimumWidth, long value) {
        String digits = Long.toString(value);
        StringBuilder padded = new StringBuilder();
        for (int i = digits.length(); i < minimumWidth; i++) {
            padded.append('0');
        }
        padded.append(digits);
        return prefix + "-" + padded;
    }
}
