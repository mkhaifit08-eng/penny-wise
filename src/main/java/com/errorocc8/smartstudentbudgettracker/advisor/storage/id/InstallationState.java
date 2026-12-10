package com.errorocc8.smartstudentbudgettracker.advisor.storage.id;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * The persisted installation-state and migration-readiness record for the
 * shared C-4 counter system (C4-WP02-CORRECTION-01 C1): distinguishes
 * confirmed-new installations, migrated-and-reconciled installations,
 * interrupted migrations and unresolved/missing history, so that neither
 * the shared {@link IdCounterManager} nor any feature adapter can silently
 * assume an installation state.
 *
 * <p>State is persisted in a marker file beside the shared counter file
 * ({@code <counterFile>.installation-state}) whose single record is
 * {@code state|timestamp}. Constructors and ordinary allocation methods
 * never assume a state: {@link IdCounterManager} reads this record (fail
 * closed when it is absent or unreadable) before any allocation or lookup.</p>
 *
 * <p>States:</p>
 * <ul>
 *   <li>{@link #CONFIRMED_NEW} — the installation is positively established
 *       as new and unused; all 12 counters were initialised to 0 by the
 *       explicit initialization path.</li>
 *   <li>{@link #MIGRATED} — an existing installation whose counter history
 *       was reconciled (legacy import and/or entity-scan high-water marks)
 *       and validated complete.</li>
 *   <li>{@link #MIGRATION_IN_PROGRESS} — an interrupted migration; recovery
 *       must complete before allocation.</li>
 *   <li>{@link #UNRESOLVED_HISTORY} — an existing installation whose counter
 *       history is missing or unreliable; allocation stays blocked pending
 *       explicit recovery (fail closed).</li>
 * </ul>
 */
public final class InstallationState {

    /** The persisted installation states (C1). */
    public enum Status {
        CONFIRMED_NEW,
        MIGRATED,
        MIGRATION_IN_PROGRESS,
        UNRESOLVED_HISTORY
    }

    private static final DateTimeFormatter STAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private InstallationState() {
    }

    /** @return the marker file path for the given shared counter file */
    public static Path stateFileFor(Path counterFile) {
        return counterFile.resolveSibling(
                counterFile.getFileName() + ".installation-state");
    }

    /** @return true when a readable state marker exists for this counter file */
    public static boolean isEstablished(Path counterFile) {
        return Files.isRegularFile(stateFileFor(counterFile));
    }

    /** @return the persisted state, or null when no valid marker exists */
    public static Status read(Path counterFile) {
        Path stateFile = stateFileFor(counterFile);
        if (!Files.isRegularFile(stateFile)) {
            return null;
        }
        String content;
        try {
            content = Files.readString(stateFile, StandardCharsets.UTF_8).trim();
        } catch (IOException exception) {
            return null;
        }
        String[] parts = content.split("\\|", 2);
        if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            return null;
        }
        try {
            LocalDateTime.parse(parts[1], STAMP);
        } catch (Exception parseFailure) {
            return null;
        }
        try {
            return Status.valueOf(parts[0]);
        } catch (IllegalArgumentException unknownState) {
            return null;
        }
    }

    /**
     * Persists the given state atomically (unique tmp → forced durability →
     * ATOMIC_MOVE), so the state and the counter file can never disagree
     * about which one is authoritative.
     *
     * @throws IOException on write/move failure
     */
    public static void write(Path counterFile, Status status) throws IOException {
        Path stateFile = stateFileFor(counterFile);
        Path parent = stateFile.getParent();
        if (parent != null && !Files.exists(parent)) {
            Files.createDirectories(parent);
        }
        Path tmp = Files.createTempFile(parent, "installation_state", ".tmp");
        try {
            Files.writeString(tmp, status.name() + "|"
                            + LocalDateTime.now().format(STAMP) + "\n",
                    StandardCharsets.UTF_8);
            try (var channel = java.nio.channels.FileChannel.open(tmp,
                    java.nio.file.StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            Files.move(tmp, stateFile,
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** Removes the state marker (used only by recovery flows that reset it). */
    public static void clear(Path counterFile) throws IOException {
        Files.deleteIfExists(stateFileFor(counterFile));
    }
}
