package com.errorocc8.smartstudentbudgettracker.service;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Shared two-layer exclusive lock utility for coordinating access to {@code ai_log.txt}
 * between {@link AIHelper} reply appends and Feature 3's {@code RetentionPurgeService}
 * retention purges (WP09-04-A).
 *
 * <p>Two-layer coordination:</p>
 * <ol>
 *   <li><b>JVM-level coordination:</b> a single shared static monitor serialises all
 *       same-JVM threads before opening the lock channel, preventing
 *       {@link java.nio.channels.OverlappingFileLockException}.</li>
 *   <li><b>OS-level coordination:</b> an exclusive {@link FileChannel#lock()} on the
 *       normalised sibling lock file ({@code <ai_log_filename>.lock}, e.g.
 *       {@code ai_log.txt.lock}) serialises concurrent JVM processes.</li>
 * </ol>
 *
 * <p>Non-reentrant: callers must not invoke {@code withExclusiveLock} nested inside an
 * active lock callback on the same thread. Uses no Java Collections, no generics, and
 * spawns no background threads.</p>
 */
public final class AILogFileLock {

    private static final Object JVM_MONITOR = new Object();

    private AILogFileLock() {
    }

    /** Void I/O operation executed while holding the exclusive AI log lock. */
    @FunctionalInterface
    public interface LockedIoAction {
        void execute() throws IOException;
    }

    /**
     * Resolves the canonical sibling lock-file path for the given AI log path.
     *
     * <p>Normalises the path via {@code toAbsolutePath().normalize()} so equivalent
     * relative and absolute references to the same log file always resolve to the
     * exact same {@code <filename>.lock} path.</p>
     *
     * @param aiLogPath path to the AI log file (e.g. {@code ai_log.txt})
     * @return normalised sibling lock-file path (e.g. {@code .../ai_log.txt.lock})
     * @throws IllegalArgumentException if {@code aiLogPath} is null or has no file name
     */
    public static Path resolveLockPath(Path aiLogPath) {
        if (aiLogPath == null) {
            throw new IllegalArgumentException("aiLogPath is required.");
        }
        Path normalized = aiLogPath.toAbsolutePath().normalize();
        Path fileName = normalized.getFileName();
        if (fileName == null) {
            throw new IllegalArgumentException("aiLogPath must refer to a file: " + aiLogPath);
        }
        return normalized.resolveSibling(fileName + ".lock");
    }

    /**
     * Executes a void I/O {@code action} while holding both the JVM-level monitor and
     * the OS-level exclusive file lock for {@code aiLogPath}.
     *
     * <p>Parent directories of the lock file are created prior to opening the lock
     * channel. Both the file lock and channel are always closed via try-with-resources,
     * even when {@code action} throws an exception. Exceptions are never swallowed.</p>
     *
     * @param aiLogPath target AI log file path
     * @param action I/O action to execute under the exclusive lock
     * @throws IOException if directory creation, lock acquisition, or {@code action} fails
     */
    public static void withExclusiveLock(Path aiLogPath, LockedIoAction action) throws IOException {
        if (action == null) {
            throw new IllegalArgumentException("action is required.");
        }
        Path lockPath = resolveLockPath(aiLogPath);
        synchronized (JVM_MONITOR) {
            Path parent = lockPath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (FileChannel channel = FileChannel.open(lockPath,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    FileLock ignoredLock = channel.lock()) {
                action.execute();
            }
        }
    }
}
