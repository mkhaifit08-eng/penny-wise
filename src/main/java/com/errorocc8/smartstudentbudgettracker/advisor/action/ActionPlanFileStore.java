package com.errorocc8.smartstudentbudgettracker.advisor.action;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec;

/**
 * TXT persistence for Action Plans (WP08-05C AP-01).
 *
 * <p>Schema: {@code #F3_ACTION_PLANS|schemaVersion=1}. Three record kinds
 * per the approved R1 mapping (F-01): IDENTITY (the logical key, F-05),
 * REQUEST (all eight ActionRequest fields), and RESPONSE (all four
 * ActionResponse fields, append-only per dispatch attempt). After restart
 * the registry state (ActionIDs, fingerprints, completed responses,
 * in-flight markers) is fully reconstructable — see
 * {@link ActionPlanFileStore.Snapshot}. Dual locking plus single-channel
 * {@code force(true)}; fail-closed on malformed records (no fabricated
 * outcomes). Plain arrays and integer counters only (WIX1002 §4.2).</p>
 */
public final class ActionPlanFileStore {

    // PKG-04.3 WP04.3-B (B-01): lazy resolution (no eager AppPaths static).
    public static Path defaultActionPlansPath() {
        return com.errorocc8.smartstudentbudgettracker.service.AppPaths.data("f3_action_plans.txt");
    }
    public static final String ENTITY_NAME = "F3_ACTION_PLANS";
    public static final int SCHEMA_VERSION = 1;

    private static final String RECORD_KIND_IDENTITY = "IDENTITY";
    private static final String RECORD_KIND_REQUEST = "REQUEST";
    private static final String RECORD_KIND_RESPONSE = "RESPONSE";
    private static final String NULL_SENTINEL = "\\N";
    private static final Object JVM_MONITOR = new Object();

    private final Path actionPlansPath;
    private final Path lockPath;
    /** Record write-time source; injectable so R-05 expiry tests use fixed clocks. */
    private final java.time.Clock recordClock;

    public ActionPlanFileStore(Path actionPlansPath) {
        this(actionPlansPath, java.time.Clock.systemUTC());
    }

    public ActionPlanFileStore(Path actionPlansPath, java.time.Clock recordClock) {
        if (actionPlansPath == null || recordClock == null) {
            throw new IllegalArgumentException(
                    "actionPlansPath and recordClock must not be null.");
        }
        this.actionPlansPath = actionPlansPath;
        this.recordClock = recordClock;
        Path fileName = actionPlansPath.getFileName();
        this.lockPath = actionPlansPath.resolveSibling(
                (fileName != null ? fileName : "f3_action_plans.txt") + ".lock");
    }

    public Path getActionPlansPath() {
        return actionPlansPath;
    }

    /**
     * One persisted logical Action Plan: the identity key (F-05), the
     * original request (F-01), the lifecycle state, the latest response
     * (F-02), and whether the attempt was left unresolved (crash window).
     */
    public static final class Snapshot {
        public final String insightFamilyId;
        public final String assessmentPeriod;
        public final ActionRequest request;
        public final ActionPlanLifecycle lifecycle;
        public final ActionResponse latestResponse;   // null = never dispatched
        public final boolean dispatchUnresolved;      // F-02 crash-window marker
        // F-04 (corrective): ALL dispatch-attempt responses, append-only in
        // attempt order (the approved contract). Never truncated by rewrites.
        public final ActionResponse[] responseHistory;

        Snapshot(String insightFamilyId, String assessmentPeriod,
                ActionRequest request, ActionPlanLifecycle lifecycle,
                ActionResponse latestResponse, boolean dispatchUnresolved) {
            this(insightFamilyId, assessmentPeriod, request, lifecycle,
                    latestResponse, dispatchUnresolved,
                    latestResponse == null
                            ? new ActionResponse[0]
                            : new ActionResponse[] {latestResponse});
        }

        Snapshot(String insightFamilyId, String assessmentPeriod,
                ActionRequest request, ActionPlanLifecycle lifecycle,
                ActionResponse latestResponse, boolean dispatchUnresolved,
                ActionResponse[] responseHistory) {
            this.insightFamilyId = insightFamilyId;
            this.assessmentPeriod = assessmentPeriod;
            this.request = request;
            this.lifecycle = lifecycle;
            this.latestResponse = latestResponse;
            this.dispatchUnresolved = dispatchUnresolved;
            this.responseHistory = responseHistory;
        }
    }

    /**
     * Loads all persisted Action Plans. An absent file loads as empty.
     * Fails closed on malformed records.
     */
    public Snapshot[] loadAll() throws IOException, PersistenceFormatException {
        if (!Files.exists(actionPlansPath)) {
            return new Snapshot[0];
        }
        if (!Files.isRegularFile(actionPlansPath)) {
            throw new IOException("Action plans path is not a regular file: "
                    + actionPlansPath);
        }
        String[] lines = TxtRecordCodec.readLines(actionPlansPath);
        if (lines.length == 0) {
            throw new PersistenceFormatException(
                    "Action plans file is empty (missing header).");
        }
        TxtRecordCodec.validateHeader(lines[0], ENTITY_NAME, SCHEMA_VERSION);

        String[] familyIds = new String[lines.length];
        String[] periods = new String[lines.length];
        Snapshot[] plans = new Snapshot[lines.length];
        ActionRequest[] requests = new ActionRequest[lines.length];
        ActionResponse[] latest = new ActionResponse[lines.length];
        ActionResponse[][] histories = new ActionResponse[lines.length][];
        boolean[] unresolved = new boolean[lines.length];
        ActionPlanLifecycle[] lifecycles = new ActionPlanLifecycle[lines.length];
        int count = 0;
        for (int i = 1; i < lines.length; i++) {
            String[] f = TxtRecordCodec.decodeRecord(lines[i]);
            if (f.length < 2) {
                throw new PersistenceFormatException(
                        "Malformed record at line " + (i + 1));
            }
            String kind = f[1];
            if (RECORD_KIND_IDENTITY.equals(kind)) {
                familyIds[count] = f[2];
                periods[count] = f[3];
                lifecycles[count] = ActionPlanLifecycle.valueOf(f[4]);
                count++;
            } else if (RECORD_KIND_REQUEST.equals(kind)) {
                int owner = requireIdentity(familyIds, periods, count,
                        f[2], f[3], i + 1);
                requests[owner] = decodeRequest(f, i + 1);
            } else if (RECORD_KIND_RESPONSE.equals(kind)) {
                int owner = requireIdentity(familyIds, periods, count,
                        f[2], f[3], i + 1);
                ActionResponse response = decodeResponse(f, i + 1);
                // F-04: every dispatch attempt is retained, append-only in
                // file order.
                histories[owner] = appendResponse(histories[owner], response);
                latest[owner] = response;
                // F-02 crash window: the LATEST response determines the
                // unresolved state (an earlier attempt's UNKNOWN resolved
                // by a later successful attempt is not unresolved).
                unresolved[owner] = response.executionStatus()
                        == ExecutionStatus.PENDING
                        || response.executionStatus() == ExecutionStatus.UNKNOWN;
            } else {
                throw new PersistenceFormatException(
                        "Unknown record kind \"" + kind + "\" at line " + (i + 1));
            }
        }
        Snapshot[] exact = new Snapshot[count];
        for (int i = 0; i < count; i++) {
            if (requests[i] == null) {
                throw new PersistenceFormatException(
                        "Action plan for family " + familyIds[i]
                        + " has no persisted REQUEST record (fail-closed).");
            }
            if (histories[i] == null) {
                histories[i] = new ActionResponse[0];
            }
            exact[i] = new Snapshot(familyIds[i], periods[i], requests[i],
                    lifecycles[i], latest[i], unresolved[i], histories[i]);
        }
        return exact;
    }

    /**
     * R-05 support: the generation (write) timestamp of each plan's
     * IDENTITY record, positionally aligned with {@link #loadAll()} output.
     * A record whose timestamp cannot be parsed yields null for that plan —
     * an unparseable timestamp disables expiry for that plan only (never
     * fabricates an expiry), while the store itself still fails closed on
     * structurally malformed records.
     */
    public java.time.Instant[] loadAllGeneratedAt() throws IOException,
            PersistenceFormatException {
        if (!Files.exists(actionPlansPath)) {
            return new java.time.Instant[0];
        }
        String[] lines = TxtRecordCodec.readLines(actionPlansPath);
        java.time.Instant[] result = new java.time.Instant[Math.max(0, lines.length - 1)];
        int count = 0;
        for (int i = 1; i < lines.length; i++) {
            String[] f = TxtRecordCodec.decodeRecord(lines[i]);
            if (f.length >= 2 && RECORD_KIND_IDENTITY.equals(f[1])) {
                try {
                    result[count] = java.time.Instant.parse(f[0]);
                } catch (RuntimeException unparseable) {
                    result[count] = null;
                }
                count++;
            }
        }
        java.time.Instant[] exact = new java.time.Instant[count];
        System.arraycopy(result, 0, exact, 0, count);
        return exact;
    }

    /**
     * Persists the complete plan set (full-file rewrite under the dual
     * lock, force(true) before returning). Records are written in
     * IDENTITY → REQUEST → latest RESPONSE order per plan so a reload
     * reconstructs exactly the recorded state.
     */
    public void persistAll(Snapshot[] plans) throws IOException,
            PersistenceFormatException {
        if (plans == null) {
            throw new IllegalArgumentException("plans must not be null.");
        }
        synchronized (JVM_MONITOR) {
            Path parent = actionPlansPath.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (FileChannel lockChannel = FileChannel.open(lockPath,
                    StandardOpenOption.CREATE, StandardOpenOption.WRITE);
                    FileLock ignoredLock = lockChannel.lock()) {
                StringBuilder payload = new StringBuilder();
                if (Files.exists(actionPlansPath)) {
                    try (BufferedReader reader = Files.newBufferedReader(
                            actionPlansPath, StandardCharsets.UTF_8)) {
                        TxtRecordCodec.validateHeader(reader.readLine(),
                                ENTITY_NAME, SCHEMA_VERSION);
                    }
                }
                // The header is always (re)written: the full-file rewrite
                // replaces the entire content, so the header must be part
                // of every payload (WP04 convention).
                payload.append(TxtRecordCodec.encodeHeader(ENTITY_NAME,
                        SCHEMA_VERSION)).append('\n');
                for (Snapshot plan : plans) {
                    if (plan == null) {
                        continue;
                    }
                    payload.append(TxtRecordCodec.encodeRecord(new String[] {
                            recordClock.instant().toString(),
                            RECORD_KIND_IDENTITY,
                            plan.insightFamilyId,
                            plan.assessmentPeriod,
                            plan.lifecycle.name()
                    })).append('\n');
                    payload.append(encodeRequest(plan.request,
                            plan.insightFamilyId,
                            plan.assessmentPeriod)).append('\n');
                    // F-04: every dispatch attempt is written, in attempt
                    // order (append-only history across rewrites).
                    for (ActionResponse attempt : plan.responseHistory) {
                        payload.append(encodeResponse(attempt,
                                plan.insightFamilyId, plan.assessmentPeriod,
                                false)).append('\n');
                    }
                }
                byte[] bytes = payload.toString().getBytes(StandardCharsets.UTF_8);
                ByteBuffer buffer = ByteBuffer.wrap(bytes);
                try (FileChannel channel = FileChannel.open(actionPlansPath,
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

    // ==================== record codecs (F-01 field mapping) ====================

    /**
     * REQUEST record — all eight ActionRequest fields, in spec §17.1 order:
     * ts | REQUEST | actionId | ownerModule | actionType | sourceReference |
     * expectedState | proposedChange | userConfirmation | impactSummary
     */
    private String encodeRequest(ActionRequest request, String familyId,
            String assessmentPeriod) {
        return TxtRecordCodec.encodeRecord(new String[] {
                recordClock.instant().toString(),
                RECORD_KIND_REQUEST,
                familyId,
                assessmentPeriod,
                request.actionId(),
                request.ownerModule(),
                request.actionType(),
                request.sourceReference(),
                request.expectedState(),
                request.proposedChange(),
                request.userConfirmation() ? "true" : "false",
                request.impactSummary()
        });
    }

    private static ActionRequest decodeRequest(String[] f, int line)
            throws PersistenceFormatException {
        if (f.length != 12) {
            throw new PersistenceFormatException(
                    "REQUEST record at line " + line + " has " + f.length
                    + " fields; expected 12");
        }
        try {
            return new ActionRequest(f[4], f[5], f[6], f[7], f[8], f[9],
                    Boolean.parseBoolean(f[10]), f[11]);
        } catch (IllegalArgumentException invalid) {
            throw new PersistenceFormatException(
                    "Invalid REQUEST record at line " + line + ": "
                    + invalid.getMessage());
        }
    }

    /**
     * RESPONSE record — all four ActionResponse fields (spec §17.2):
     * ts | RESPONSE | actionId(family) | knownActionId|N | responseCode |
     * executionStatus | knownResultRef|N | detail|N | unresolvedMarker|N
     */
    private String encodeResponse(ActionResponse response, String familyId,
            String assessmentPeriod, boolean unresolved) {
        return TxtRecordCodec.encodeRecord(new String[] {
                recordClock.instant().toString(),
                RECORD_KIND_RESPONSE,
                familyId,
                assessmentPeriod,
                response.responseCode().name(),
                response.executionStatus().name(),
                response.knownResultReference() != null
                        ? response.knownResultReference() : NULL_SENTINEL,
                response.detail() != null ? response.detail() : NULL_SENTINEL
        });
    }

    private static ActionResponse decodeResponse(String[] f, int line)
            throws PersistenceFormatException {
        if (f.length != 8) {
            throw new PersistenceFormatException(
                    "RESPONSE record at line " + line + " has " + f.length
                    + " fields; expected 8");
        }
        try {
            return new ActionResponse(
                    ResponseCode.valueOf(f[4]),
                    ExecutionStatus.valueOf(f[5]),
                    NULL_SENTINEL.equals(f[6]) ? null : f[6],
                    NULL_SENTINEL.equals(f[7]) ? null : f[7]);
        } catch (IllegalArgumentException invalid) {
            throw new PersistenceFormatException(
                    "Invalid RESPONSE record at line " + line + ": "
                    + invalid.getMessage());
        }
    }

    private static ActionResponse[] appendResponse(ActionResponse[] base,
            ActionResponse response) {
        ActionResponse[] extended =
                new ActionResponse[(base == null ? 0 : base.length) + 1];
        if (base != null) {
            System.arraycopy(base, 0, extended, 0, base.length);
        }
        extended[extended.length - 1] = response;
        return extended;
    }

    private static int requireIdentity(String[] familyIds, String[] periods,
            int count, String familyId, String period, int line)
            throws PersistenceFormatException {
        for (int i = 0; i < count; i++) {
            if (familyIds[i].equals(familyId) && periods[i].equals(period)) {
                return i;
            }
        }
        throw new PersistenceFormatException(
                "Record at line " + line + " references unknown identity "
                + familyId);
    }
}
