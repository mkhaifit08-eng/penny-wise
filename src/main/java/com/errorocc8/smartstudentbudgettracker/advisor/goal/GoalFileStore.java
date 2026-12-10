package com.errorocc8.smartstudentbudgettracker.advisor.goal;

import java.io.BufferedReader;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec;

/**
 * TXT persistence for Goal records, ACTUAL lifecycle transition history and
 * progress history (WP08-05B GM-01, corrective round F-01).
 *
 * <p>Schema: {@code #F3_GOALS|schemaVersion=1}. Record kinds: a GOAL record
 * carries the goal's identity fields; STATE records carry the ACTUAL
 * lifecycle transition history as recorded by {@code GoalManagementService}
 * at each accepted transition (never inferred or synthesised from the final
 * state — a real DRAFT → CANCELLED is persisted as exactly that, and
 * repeated transitions such as ACTIVE → PAUSED → ACTIVE are all preserved);
 * PROGRESS records are append-only history entries (spec §8.2: history is
 * never erased). On restart the transition history is replayed through the
 * model's own validated {@code transitionTo} — no reflection, no bypass.
 * All fields are encoded with {@link TxtRecordCodec}; load fails closed on
 * any malformed or inconsistent record. Dual locking plus single-channel
 * {@code force(true)} per the WP04/G-20 durability pattern. Plain arrays and
 * integer counters only (WIX1002 §4.2).</p>
 */
public final class GoalFileStore {

    // PKG-04.3 WP04.3-B (B-01): lazy resolution (no eager AppPaths static).
    public static Path defaultGoalsPath() {
        return com.errorocc8.smartstudentbudgettracker.service.AppPaths.data("f3_goals.txt");
    }
    public static final String ENTITY_NAME = "F3_GOALS";
    public static final int SCHEMA_VERSION = 1;

    private static final String RECORD_KIND_GOAL = "GOAL";
    private static final String RECORD_KIND_STATE = "STATE";
    private static final String RECORD_KIND_PROGRESS = "PROGRESS";
    private static final String NULL_SENTINEL = "\\N";
    private static final Object JVM_MONITOR = new Object();

    private final Path goalsPath;
    private final Path lockPath;

    public GoalFileStore(Path goalsPath) {
        if (goalsPath == null) {
            throw new IllegalArgumentException("goalsPath must not be null.");
        }
        this.goalsPath = goalsPath;
        Path fileName = goalsPath.getFileName();
        this.lockPath = goalsPath.resolveSibling(
                (fileName != null ? fileName : "f3_goals.txt") + ".lock");
    }

    public Path getGoalsPath() {
        return goalsPath;
    }

    /**
     * Loads all Goal records, replaying the persisted ACTUAL transition
     * history through the model's validated API. Creates nothing: an absent
     * file loads as an empty set. Fails closed on a malformed header,
     * record, or transition.
     *
     * @return all persisted goals, in file order; never null
     */
    public GoalRecord[] loadAll() throws IOException, PersistenceFormatException {
        if (!Files.exists(goalsPath)) {
            return new GoalRecord[0];
        }
        if (!Files.isRegularFile(goalsPath)) {
            throw new IOException("Goals path is not a regular file: " + goalsPath);
        }
        String[] lines = TxtRecordCodec.readLines(goalsPath);
        if (lines.length == 0) {
            throw new PersistenceFormatException("Goals file is empty (missing header).");
        }
        TxtRecordCodec.validateHeader(lines[0], ENTITY_NAME, SCHEMA_VERSION);

        String[] goalIds = new String[lines.length];
        GoalRecord[] goals = new GoalRecord[lines.length];
        String[][] pendingProgress = new String[lines.length][];
        int goalCount = 0;
        for (int i = 1; i < lines.length; i++) {
            String[] fields = TxtRecordCodec.decodeRecord(lines[i]);
            if (fields.length < 2) {
                throw new PersistenceFormatException("Malformed record at line " + (i + 1));
            }
            String kind = fields[1];
            if (RECORD_KIND_GOAL.equals(kind)) {
                goalIds[goalCount] = fields[2];
                goals[goalCount] = decodeGoal(fields, i + 1);
                pendingProgress[goalCount] = new String[0];
                goalCount++;
            } else if (RECORD_KIND_STATE.equals(kind)) {
                int owner = indexOfGoal(goalIds, goalCount, fields[2], i + 1);
                try {
                    // F-01: replay only the persisted ACTUAL transitions
                    // through the model's own validated API.
                    goals[owner] = goals[owner].transitionTo(
                            GoalLifecycleState.valueOf(fields[3]));
                } catch (IllegalArgumentException invalid) {
                    throw new PersistenceFormatException(
                            "Invalid persisted transition at line " + (i + 1)
                            + ": " + invalid.getMessage());
                }
            } else if (RECORD_KIND_PROGRESS.equals(kind)) {
                int owner = indexOfGoal(goalIds, goalCount, fields[2], i + 1);
                pendingProgress[owner] = appendProgress(pendingProgress[owner], fields);
            } else {
                throw new PersistenceFormatException(
                        "Unknown record kind \"" + kind + "\" at line " + (i + 1));
            }
        }
        // Attach progress history to each goal (parallel-array application
        // through the model's own API).
        for (int g = 0; g < goalCount; g++) {
            goals[g] = attachProgress(goals[g], goalIds[g], pendingProgress[g]);
        }
        GoalRecord[] exact = new GoalRecord[goalCount];
        System.arraycopy(goals, 0, exact, 0, goalCount);
        return exact;
    }

    /**
     * F-01: the persisted ACTUAL transition history of one goal, in the
     * order the transitions were accepted (excluding the creation state).
     * Empty when the goal is still DRAFT.
     */
    public GoalLifecycleState[] loadTransitionHistory(String goalId)
            throws IOException, PersistenceFormatException {
        if (!Files.exists(goalsPath)) {
            return new GoalLifecycleState[0];
        }
        String[] lines = TxtRecordCodec.readLines(goalsPath);
        TxtRecordCodec.validateHeader(lines[0], ENTITY_NAME, SCHEMA_VERSION);
        GoalLifecycleState[] history = new GoalLifecycleState[lines.length];
        int count = 0;
        for (int i = 1; i < lines.length; i++) {
            String[] fields = TxtRecordCodec.decodeRecord(lines[i]);
            if (fields.length >= 4 && RECORD_KIND_STATE.equals(fields[1])
                    && fields[2].equals(goalId)) {
                try {
                    history[count++] = GoalLifecycleState.valueOf(fields[3]);
                } catch (IllegalArgumentException invalid) {
                    throw new PersistenceFormatException(
                            "Invalid persisted transition at line " + (i + 1)
                            + ": " + invalid.getMessage());
                }
            }
        }
        GoalLifecycleState[] exact = new GoalLifecycleState[count];
        System.arraycopy(history, 0, exact, 0, count);
        return exact;
    }

    /**
     * Persists the complete goal set: header (always written on full-file
     * rewrite), one GOAL record per goal, one STATE record per ACTUAL
     * accepted transition from the service-recorded history, and one
     * PROGRESS record per history entry. Full-file rewrite under the dual
     * lock; durability forced before returning.
     */
    public void persistAll(GoalRecord[] goals,
            GoalLifecycleState[][] transitionHistories) throws IOException,
            PersistenceFormatException {
        if (goals == null || transitionHistories == null
                || goals.length != transitionHistories.length) {
            throw new IllegalArgumentException(
                    "goals and transitionHistories must be aligned, non-null arrays.");
        }
        synchronized (JVM_MONITOR) {
            Path parent = goalsPath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (FileChannel lockChannel = FileChannel.open(lockPath,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    FileLock ignoredLock = lockChannel.lock()) {
                StringBuilder payload = new StringBuilder();
                if (Files.exists(goalsPath)) {
                    try (BufferedReader reader = Files.newBufferedReader(
                            goalsPath, StandardCharsets.UTF_8)) {
                        TxtRecordCodec.validateHeader(reader.readLine(),
                                ENTITY_NAME, SCHEMA_VERSION);
                    }
                }
                // The header is always (re)written: the full-file rewrite
                // replaces the entire content (WP04 convention).
                payload.append(TxtRecordCodec.encodeHeader(ENTITY_NAME,
                        SCHEMA_VERSION)).append('\n');
                for (int g = 0; g < goals.length; g++) {
                    GoalRecord goal = goals[g];
                    if (goal == null) {
                        continue;
                    }
                    payload.append(encodeGoal(goal)).append('\n');
                    GoalLifecycleState[] history = transitionHistories[g];
                    if (history == null) {
                        throw new PersistenceFormatException(
                                "Missing transition history for goal "
                                + goal.getGoalId() + " (fail-closed).");
                    }
                    for (GoalLifecycleState state : history) {
                        payload.append(TxtRecordCodec.encodeRecord(new String[] {
                                Instant.now().toString(),
                                RECORD_KIND_STATE,
                                goal.getGoalId(),
                                state.name()
                        })).append('\n');
                    }
                    appendProgressRecords(payload, goal);
                }
                byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
                ByteBuffer buffer = ByteBuffer.wrap(bytes);
                try (FileChannel channel = FileChannel.open(goalsPath,
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                        StandardOpenOption.TRUNCATE_EXISTING)) {
                    while (buffer.hasRemaining()) {
                        channel.write(buffer);
                    }
                    channel.force(true);
                }
            }
        }
    }

    // ==================== encoding ====================

    /**
     * GOAL record columns (F-04 mapping): ts | GOAL | goalId | type | title |
     * createdAt | linkedId|N | targetAmount | baseline|N (the current state
     * is NOT stored here — it is reconstructed by replaying the persisted
     * STATE records, per F-01).
     */
    private String encodeGoal(GoalRecord goal) {
        String linked = goal.getLinkedF1TargetId();
        return TxtRecordCodec.encodeRecord(new String[] {
                Instant.now().toString(),
                RECORD_KIND_GOAL,
                goal.getGoalId(),
                goal.getType().name(),
                goal.getTitle(),
                goal.getCreatedAt().toString(),
                linked != null ? linked : NULL_SENTINEL,
                goal.getTargetAmount().toPlainString(),
                NULL_SENTINEL // reserved baseline column (R1 F-04): always null at Level 1
        });
    }

    /**
     * PROGRESS record columns: ts | PROGRESS | goalId | value | recordedAt | note|N
     */
    private void appendProgressRecords(StringBuilder payload, GoalRecord goal) {
        Instant[] stamps = goal.getProgressTimestamps();
        BigDecimal[] values = goal.getProgressValues();
        String[] notes = goal.getProgressNotes();
        for (int i = 0; i < stamps.length; i++) {
            payload.append(TxtRecordCodec.encodeRecord(new String[] {
                    Instant.now().toString(),
                    RECORD_KIND_PROGRESS,
                    goal.getGoalId(),
                    values[i].toPlainString(),
                    stamps[i].toString(),
                    notes[i] != null && !notes[i].isEmpty() ? notes[i] : NULL_SENTINEL
            })).append('\n');
        }
    }

    // ==================== decoding ====================

    /**
     * Decodes one GOAL record into a GoalRecord via the model's own DRAFT
     * factory. The lifecycle state is NOT in this record: it is replayed
     * from the persisted STATE records (F-01).
     */
    private GoalRecord decodeGoal(String[] f, int line) throws PersistenceFormatException {
        if (f.length != 9) {
            throw new PersistenceFormatException(
                    "GOAL record at line " + line + " has " + f.length
                    + " fields; expected 9");
        }
        try {
            GoalRecord.GoalType type = GoalRecord.GoalType.valueOf(f[3]);
            BigDecimal target = new BigDecimal(f[7]);
            return GoalRecord.draft(f[2], type, f[4], target,
                    NULL_SENTINEL.equals(f[6]) ? null : f[6],
                    Instant.parse(f[5]));
        } catch (IllegalArgumentException invalid) {
            throw new PersistenceFormatException(
                    "Invalid GOAL record at line " + line + ": "
                    + invalid.getMessage());
        }
    }

    /**
     * Attaches decoded progress history to the goal through the model's own
     * {@code withProgress} so the model's invariants hold.
     */
    private GoalRecord attachProgress(GoalRecord goal, String goalId,
            String[] entries) throws PersistenceFormatException {
        for (int i = 0; i + 2 < entries.length; i += 3) {
            try {
                goal = goal.withProgress(new BigDecimal(entries[i]),
                        Instant.parse(entries[i + 1]),
                        NULL_SENTINEL.equals(entries[i + 2]) ? null : entries[i + 2]);
            } catch (IllegalArgumentException invalid) {
                throw new PersistenceFormatException(
                        "Invalid PROGRESS entry for goal " + goalId + ": "
                        + invalid.getMessage());
            }
        }
        return goal;
    }

    // ==================== small helpers ====================

    private static int indexOfGoal(String[] goalIds, int count, String goalId,
            int line) throws PersistenceFormatException {
        for (int i = 0; i < count; i++) {
            if (goalIds[i].equals(goalId)) {
                return i;
            }
        }
        throw new PersistenceFormatException(
                "Record at line " + line + " references unknown goal " + goalId);
    }

    private static String[] appendProgress(String[] base, String[] fields) {
        // fields: ts | PROGRESS | goalId | value | recordedAt | note
        String[] extended = new String[base.length + 3];
        System.arraycopy(base, 0, extended, 0, base.length);
        extended[base.length] = fields[3];
        extended[base.length + 1] = fields[4];
        extended[base.length + 2] = fields[5];
        return extended;
    }
}
