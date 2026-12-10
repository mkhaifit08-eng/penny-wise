package com.errorocc8.smartstudentbudgettracker.bootstrap;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Bounded, interruptible cross-process migration lock (PKG-04.2 Rev 3, B-07).
 *
 * <p>Acquires an exclusive OS {@link FileLock} on a fixed lock file using
 * {@link FileChannel#tryLock()} polled every 250 ms until a 30-second deadline
 * (both values approved in PKG-DEC-01 behaviour §2.3). The blocking
 * {@link FileChannel#lock()} is deliberately not used: the deadline must be
 * enforced in-process, and the poll loop must remain interruptible.</p>
 *
 * <ul>
 *   <li><strong>Interruption:</strong> each poll iteration checks
 *       {@link Thread#interrupted()}; an interrupted waiter closes its channel
 *       and throws {@link InterruptedException} without holding any lock.</li>
 *   <li><strong>Overlapping acquisition:</strong> a second acquire attempt
 *       from the same JVM polls like any other contender and expires with
 *       {@link AcquisitionFailed} (fail closed — a process must never grant
 *       itself a second migration lock). One instance per process by design.</li>
 *   <li><strong>Release:</strong> {@link #close()} releases the lock and closes
 *       the channel in that order. The lock file is <em>not</em> deleted
 *       (approved: avoids the delete-race between waiters; a stale empty file
 *       is harmless because the lock is advisory and content-free).</li>
 * </ul>
 */
public final class MigrationLock implements AutoCloseable {

    /** Approved poll interval between tryLock attempts (work order §2.3). */
    static final long POLL_INTERVAL_MILLIS = 250;
    /** Approved acquisition deadline (work order §2.3). */
    static final long DEFAULT_DEADLINE_MILLIS = 30_000;

    private final FileChannel channel;
    private final FileLock lock;
    private boolean closed;

    private MigrationLock(FileChannel channel, FileLock lock) {
        this.channel = channel;
        this.lock = lock;
    }

    /**
     * Acquisition outcome when the deadline expires before another holder
     * releases the lock.
     */
    public static final class AcquisitionFailed extends Exception {
        private static final long serialVersionUID = 1L;

        private AcquisitionFailed(Path lockFile, long waitedMillis) {
            super("Migration lock not acquired within the deadline: " + lockFile
                    + " (waited " + waitedMillis + " ms; another instance is"
                    + " performing first-run data migration).");
        }
    }

    /**
     * Attempts to acquire the exclusive migration lock, polling until the
     * deadline. The lock file is created if absent and is never deleted.
     *
     * @param lockFile fixed, base-rooted lock file every contender shares
     * @param deadlineMillis total wait budget before giving up
     * @return a held lock; must be closed by the caller
     * @throws InterruptedException when the waiting thread is interrupted
     *         (no lock is held in that case)
     * @throws AcquisitionFailed when the deadline expires
     * @throws IOException on channel creation or lock failure
     */
    public static MigrationLock acquire(Path lockFile, long deadlineMillis)
            throws InterruptedException, AcquisitionFailed, IOException {
        if (lockFile == null || deadlineMillis < 0) {
            throw new IllegalArgumentException("lockFile and non-negative deadline required.");
        }
        Path parent = lockFile.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        FileChannel channel = FileChannel.open(lockFile,
                StandardOpenOption.CREATE, StandardOpenOption.READ, StandardOpenOption.WRITE);
        long deadline = System.currentTimeMillis() + deadlineMillis;
        long waited = 0;
        while (true) {
            FileLock lock;
            try {
                lock = channel.tryLock();
            } catch (OverlappingFileLockException jvmHeld) {
                // The JVM already holds a lock on this file through another
                // channel (same-process contention — e.g. tests simulating a
                // second instance, or a re-entrant bootstrap). Treat it as
                // "held by someone else": keep polling until the deadline so
                // the bounded-wait contract still applies. A deliberately
                // re-entrant acquire therefore surfaces as AcquisitionFailed
                // (fail closed), never as a silently granted duplicate lock.
                lock = null;
            }
            if (lock != null) {
                return new MigrationLock(channel, lock);
            }
            if (System.currentTimeMillis() >= deadline) {
                channel.close();
                throw new AcquisitionFailed(lockFile,
                        Math.min(waited, deadlineMillis));
            }
            Thread.sleep(POLL_INTERVAL_MILLIS);
            waited += POLL_INTERVAL_MILLIS;
            if (Thread.interrupted()) {
                channel.close();
                throw new InterruptedException("Migration lock wait interrupted"
                        + " while polling " + lockFile + "; no lock is held.");
            }
        }
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            lock.release();
        } catch (IOException ignoredRelease) {
            // JVM/OS release the lock on channel close; still close below.
        }
        try {
            channel.close();
        } catch (IOException ignoredClose) {
            // Nothing actionable; the OS reclaims the descriptor.
        }
    }
}
