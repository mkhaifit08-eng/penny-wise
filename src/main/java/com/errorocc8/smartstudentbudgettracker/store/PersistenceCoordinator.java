package com.errorocc8.smartstudentbudgettracker.store;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Recovers and commits related TXT files as one operation.
 *
 * A PREPARED operation rolls back on restart. A COMMITTED operation rolls
 * forward. Call recover() before loading any stores under the data root.
 */
public final class PersistenceCoordinator {
    private static final int MANIFEST_VERSION = 1;
    private static final Map<Path, ReentrantLock> LOCAL_LOCKS = new ConcurrentHashMap<>();

    private final Path root;
    private final Path systemDirectory;
    private final Path operationsDirectory;
    private final Path lockFile;
    private final ReentrantLock localLock;
    private final FailureHook failureHook;

    public PersistenceCoordinator(Path dataRoot) {
        this(dataRoot, point -> {});
    }

    PersistenceCoordinator(Path dataRoot, FailureHook failureHook) {
        this.root = dataRoot.toAbsolutePath().normalize();
        this.systemDirectory = root.resolve(".persistence");
        this.operationsDirectory = systemDirectory.resolve("operations");
        this.lockFile = systemDirectory.resolve("coordinator.lock");
        this.localLock = LOCAL_LOCKS.computeIfAbsent(root, ignored -> new ReentrantLock());
        this.failureHook = failureHook;
    }

    /** Must complete successfully before stores load data from this root. */
    public void recover() throws IOException {
        withExclusiveLock(this::recoverUnlocked);
    }

    /**
     * Atomically replaces the supplied files as one recoverable operation.
     * Keys may be absolute paths below the data root or paths relative to it.
     */
    public void writeAtomically(Map<Path, byte[]> replacements) throws IOException {
        if (replacements == null || replacements.isEmpty()) {
            throw new IllegalArgumentException("At least one replacement file is required.");
        }
        Map<Path, byte[]> normalized = normalize(replacements);
        withExclusiveLock(() -> {
            recoverUnlocked();
            executeUnlocked(normalized);
        });
    }

    private Map<Path, byte[]> normalize(Map<Path, byte[]> replacements) {
        Map<Path, byte[]> normalized = new LinkedHashMap<>();
        for (Map.Entry<Path, byte[]> item : replacements.entrySet()) {
            if (item.getKey() == null || item.getValue() == null) {
                throw new IllegalArgumentException("Replacement paths and contents cannot be null.");
            }
            Path target = (item.getKey().isAbsolute() ? item.getKey() : root.resolve(item.getKey()))
                    .toAbsolutePath().normalize();
            if (!target.startsWith(root) || target.equals(root) || target.startsWith(systemDirectory)) {
                throw new IllegalArgumentException("Replacement path must be a data file below the data root.");
            }
            if (normalized.put(target, item.getValue().clone()) != null) {
                throw new IllegalArgumentException("Duplicate replacement path.");
            }
        }
        return normalized;
    }

    private void executeUnlocked(Map<Path, byte[]> replacements) throws IOException {
        Files.createDirectories(operationsDirectory);
        String id = UUID.randomUUID().toString();
        Path operation = operationsDirectory.resolve(id);
        Path stagedDirectory = operation.resolve("staged");
        Path backupDirectory = operation.resolve("backup");
        Files.createDirectories(stagedDirectory);
        Files.createDirectories(backupDirectory);

        List<Entry> entries = new ArrayList<>();
        int index = 0;
        for (Map.Entry<Path, byte[]> replacement : replacements.entrySet()) {
            Path target = replacement.getKey();
            Path staged = stagedDirectory.resolve(Integer.toString(index));
            writeAndSync(staged, replacement.getValue());
            boolean existed = Files.exists(target);
            String oldDigest = "";
            if (existed) {
                Path backup = backupDirectory.resolve(Integer.toString(index));
                Files.copy(target, backup, StandardCopyOption.REPLACE_EXISTING);
                sync(backup);
                oldDigest = digest(Files.readAllBytes(backup));
            }
            entries.add(new Entry(root.relativize(target).toString(), existed, oldDigest,
                    digest(replacement.getValue()), index));
            index++;
        }

        writeManifest(operation.resolve("manifest.bin"), entries);
        writeState(operation, "PREPARED");
        failureHook.reached("AFTER_PREPARED");
        try {
            for (Entry entry : entries) {
                applyStaged(operation, entry);
                failureHook.reached("AFTER_REPLACEMENT");
            }
            writeState(operation, "COMMITTED");
            failureHook.reached("AFTER_COMMITTED");
        } catch (IOException | RuntimeException failure) {
            try {
                rollback(operation, entries);
                deleteTree(operation);
            } catch (IOException recoveryFailure) {
                failure.addSuppressed(recoveryFailure);
            }
            if (failure instanceof IOException io) throw io;
            throw failure;
        }

        // A committed journal is safe to clean on the next startup if cleanup fails.
        try {
            deleteTree(operation);
        } catch (IOException ignored) {
            // The committed state and staged copies remain recoverable.
        }
    }

    private void recoverUnlocked() throws IOException {
        if (!Files.exists(operationsDirectory)) return;
        List<Path> operations;
        try (var stream = Files.list(operationsDirectory)) {
            operations = stream.filter(Files::isDirectory).sorted().toList();
        }
        for (Path operation : operations) {
            Path stateFile = operation.resolve("state");
            if (!Files.exists(stateFile)) {
                deleteTree(operation); // No target is changed before PREPARED is durable.
                continue;
            }
            String state = Files.readString(stateFile, StandardCharsets.UTF_8).trim();
            List<Entry> entries = readManifest(operation.resolve("manifest.bin"));
            if ("PREPARED".equals(state)) {
                rollback(operation, entries);
            } else if ("COMMITTED".equals(state)) {
                for (Entry entry : entries) applyStaged(operation, entry);
            } else {
                throw new IOException("Unknown persistence journal state; refusing to load data: " + state);
            }
            deleteTree(operation);
        }
    }

    private void applyStaged(Path operation, Entry entry) throws IOException {
        Path target = safeTarget(entry.relativePath());
        if (Files.exists(target) && entry.newDigest().equals(digest(Files.readAllBytes(target)))) {
            return; // Idempotent if a crash interrupted post-commit cleanup.
        }
        Path staged = operation.resolve("staged").resolve(Integer.toString(entry.index()));
        if (!Files.exists(staged) || !entry.newDigest().equals(digest(Files.readAllBytes(staged)))) {
            throw new IOException("Staged data is missing or corrupt; refusing to continue: " + entry.relativePath());
        }
        replaceFrom(staged, target);
        if (!entry.newDigest().equals(digest(Files.readAllBytes(target)))) {
            throw new IOException("Replacement verification failed: " + entry.relativePath());
        }
    }

    private void rollback(Path operation, List<Entry> entries) throws IOException {
        for (int i = entries.size() - 1; i >= 0; i--) {
            Entry entry = entries.get(i);
            Path target = safeTarget(entry.relativePath());
            if (!entry.existed()) {
                Files.deleteIfExists(target);
                continue;
            }
            if (Files.exists(target) && entry.oldDigest().equals(digest(Files.readAllBytes(target)))) {
                continue; // Idempotent if a crash interrupted post-rollback cleanup.
            }
            Path backup = operation.resolve("backup").resolve(Integer.toString(entry.index()));
            if (!Files.exists(backup) || !entry.oldDigest().equals(digest(Files.readAllBytes(backup)))) {
                throw new IOException("Recovery backup is missing or corrupt; refusing to load data: " + entry.relativePath());
            }
            replaceFrom(backup, target);
            if (!entry.oldDigest().equals(digest(Files.readAllBytes(target)))) {
                throw new IOException("Rollback verification failed: " + entry.relativePath());
            }
        }
    }
    private Path safeTarget(String relative) throws IOException {
        Path target = root.resolve(relative).normalize();
        if (!target.startsWith(root) || target.equals(root) || target.startsWith(systemDirectory)) {
            throw new IOException("Unsafe path in persistence journal; refusing to load data.");
        }
        return target;
    }

    private void replaceFrom(Path source, Path target) throws IOException {
        Path parent = target.getParent();
        if (parent != null) Files.createDirectories(parent);
        Path temporary = target.resolveSibling(target.getFileName() + ".pwc-tmp");
        Files.copy(source, temporary, StandardCopyOption.REPLACE_EXISTING);
        sync(temporary);
        try {
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private void writeManifest(Path file, List<Entry> entries) throws IOException {
        try (var channel = FileChannel.open(file, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
             var out = new DataOutputStream(java.nio.channels.Channels.newOutputStream(channel))) {
            out.writeInt(MANIFEST_VERSION);
            out.writeInt(entries.size());
            for (Entry entry : entries) {
                out.writeUTF(entry.relativePath());
                out.writeBoolean(entry.existed());
                out.writeUTF(entry.oldDigest());
                out.writeUTF(entry.newDigest());
                out.writeInt(entry.index());
            }
            out.flush();
            channel.force(true);
        }
    }

    private List<Entry> readManifest(Path file) throws IOException {
        if (!Files.exists(file)) throw new IOException("Persistence journal is missing its manifest.");
        try (DataInputStream in = new DataInputStream(Files.newInputStream(file))) {
            if (in.readInt() != MANIFEST_VERSION) throw new IOException("Unsupported persistence journal version.");
            int count = in.readInt();
            if (count < 1 || count > 1000) throw new IOException("Invalid persistence journal entry count.");
            List<Entry> entries = new ArrayList<>(count);
            for (int i = 0; i < count; i++) {
                entries.add(new Entry(in.readUTF(), in.readBoolean(), in.readUTF(), in.readUTF(), in.readInt()));
            }
            if (in.read() != -1) throw new IOException("Unexpected data in persistence journal.");
            return entries;
        } catch (RuntimeException malformed) {
            throw new IOException("Malformed persistence journal; refusing to load data.", malformed);
        }
    }

    private void writeState(Path operation, String state) throws IOException {
        Path temporary = operation.resolve("state.tmp");
        writeAndSync(temporary, (state + System.lineSeparator()).getBytes(StandardCharsets.UTF_8));
        try {
            Files.move(temporary, operation.resolve("state"),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException unsupported) {
            Files.move(temporary, operation.resolve("state"), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void writeAndSync(Path path, byte[] bytes) throws IOException {
        Files.write(path, bytes, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        sync(path);
    }

    private static void sync(Path path) throws IOException {
        try (FileChannel channel = FileChannel.open(path, StandardOpenOption.WRITE)) {
            channel.force(true);
        }
    }

    private static String digest(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable.", impossible);
        }
    }

    private void withExclusiveLock(IoAction action) throws IOException {
        Files.createDirectories(systemDirectory);
        localLock.lock();
        try (FileChannel channel = FileChannel.open(lockFile, StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
            FileLock fileLock;
            try {
                fileLock = channel.lock();
            } catch (OverlappingFileLockException locked) {
                throw new IOException("Another persistence operation is active for this data root.", locked);
            }
            try (fileLock) {
                action.run();
            }
        } finally {
            localLock.unlock();
        }
    }

    private static void deleteTree(Path directory) throws IOException {
        if (!Files.exists(directory)) return;
        try (var stream = Files.walk(directory)) {
            for (Path path : stream.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
        }
    }

    @FunctionalInterface
    interface FailureHook { void reached(String point); }

    @FunctionalInterface
    private interface IoAction { void run() throws IOException; }

    private record Entry(String relativePath, boolean existed, String oldDigest, String newDigest, int index) {}
}
