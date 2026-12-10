package com.errorocc8.smartstudentbudgettracker.advisor.ai;

import java.util.UUID;

import com.errorocc8.smartstudentbudgettracker.advisor.exception.AdvisoryValidationException;

/**
 * Manages the single active AI guidance session per application instance and enforces
 * active-session context window bounds (PROP-SESSION Option A, SG-10-BOUND Option A).
 *
 * <p>Uses plain Java arrays and separate integer counters (WIX1002 §4.2). Zero shared
 * {@code id_counters.txt} dependency ({@code C-4}): session IDs are local UUID strings.</p>
 */
public final class AdvisorySessionManager {

    public static final int MAX_CONTEXT_EXCHANGES = 6;
    public static final int MAX_CONTEXT_CHARS = 6_000;
    public static final int MAX_LATEST_QUERY_CHARS = RequestScopeClassifier.MAX_INPUT_CHARS;
    private static final int INITIAL_CLOSED_CAPACITY = 16;

    private String activeSessionId;
    private final GuidanceTurn[] activeExchanges = new GuidanceTurn[MAX_CONTEXT_EXCHANGES];
    private int activeExchangeCount;

    private String[] closedSessionIds = new String[INITIAL_CLOSED_CAPACITY];
    private int closedSessionCount;
    private boolean shutDown;
    private String shutdownClosedSessionId;

    /**
     * Single-use, unforgeable per-request completion reservation minted at the
     * pre-persistence commit boundary so {@link AdvisoryGuidanceService} never
     * holds this monitor across file I/O while keeping transcript persistence and
     * in-memory session recording consistent.
     */
    static final class CompletionReservation {
        private final AdvisorySessionManager owner;
        private final String sessionId;
        private boolean consumed;

        private CompletionReservation(AdvisorySessionManager owner, String sessionId) {
            this.owner = owner;
            this.sessionId = sessionId;
            this.consumed = false;
        }
    }

    /**
     * Starts a new F3-owned guidance session with a generated UUID {@code sessionId}.
     * Any previously active session is closed and replaced immediately, clearing its
     * historical context buffer.
     *
     * @return the newly active UUID {@code sessionId}
     * @throws IllegalStateException if this session manager has been permanently shut down
     */
    public synchronized String startSession() {
        if (shutDown) {
            throw new IllegalStateException(
                    "Guidance session manager has been shut down and cannot start new sessions.");
        }
        if (activeSessionId != null) {
            closeActiveInternal();
        }
        activeSessionId = UUID.randomUUID().toString();
        clearExchangeBuffer();
        return activeSessionId;
    }

    /**
     * Explicitly closes the active session matching {@code sessionId}, clearing its context
     * buffer so it can never be reused.
     *
     * @param sessionId F3-issued active UUID session identifier
     * @throws AdvisoryValidationException if {@code sessionId} is null, blank, unknown,
     *         already closed, or superseded
     */
    public synchronized void endSession(String sessionId) {
        requireActiveSession(sessionId);
        closeActiveInternal();
    }

    /**
     * Permanently shuts down session management and closes any active session cleanly
     * (idempotent when none active or called repeatedly). Once shut down,
     * {@link #startSession()} permanently throws {@link IllegalStateException}.
     *
     * <p>Graceful shutdown limitation (Option A): closing the session does not cancel
     * an already-running {@code AIHelper} HTTP request that has already passed entry
     * validation; only the single session active at shutdown may complete gracefully
     * without mutating the cleared post-shutdown exchange buffer.</p>
     */
    public synchronized void closeOnShutdown() {
        shutDown = true;
        if (activeSessionId != null) {
            shutdownClosedSessionId = activeSessionId;
            closeActiveInternal();
        }
    }

    /** @return {@code true} once {@link #closeOnShutdown()} has been invoked */
    public synchronized boolean isShutDown() {
        return shutDown;
    }

    /** Validates that {@code sessionId} belongs to the single currently active session. */
    public synchronized void requireActiveSession(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            throw new AdvisoryValidationException("sessionId must not be null or blank.");
        }
        if (isClosedSession(sessionId)) {
            throw new AdvisoryValidationException("sessionId is closed and cannot be reused.");
        }
        if (activeSessionId == null || !activeSessionId.equals(sessionId)) {
            throw new AdvisoryValidationException("Unknown or inactive sessionId.");
        }
    }

    /** @return the current active UUID {@code sessionId}, or {@code null} if none is open */
    public synchronized String getActiveSessionId() {
        return activeSessionId;
    }

    /**
     * Returns a copy of bounded completed exchanges for {@code sessionId}, guaranteed
     * to satisfy {@code <= MAX_CONTEXT_EXCHANGES} (6) and {@code <= MAX_CONTEXT_CHARS} (6,000),
     * dropping oldest complete exchanges first without arbitrary message truncation.
     */
    public synchronized GuidanceTurn[] snapshotBoundedHistory(String sessionId) {
        requireActiveSession(sessionId);
        trimToBounds();
        GuidanceTurn[] copy = new GuidanceTurn[activeExchangeCount];
        System.arraycopy(activeExchanges, 0, copy, 0, activeExchangeCount);
        return copy;
    }

    /**
     * Appends one completed exchange to {@code sessionId} and enforces
     * {@code MAX_CONTEXT_EXCHANGES = 6} and {@code MAX_CONTEXT_CHARS = 6,000} by removing
     * the oldest complete exchange first without truncating individual messages.
     */
    public synchronized void recordCompletedExchange(String sessionId, String userQuery, String assistantReply) {
        requireActiveSession(sessionId);
        appendExchangeInternal(userQuery, assistantReply);
    }

    /**
     * Linearization/commit boundary invoked immediately before persisting a completed
     * guidance exchange. Authorizes completion only when {@code sessionId} is currently
     * active or was the single session closed by {@link #closeOnShutdown()}.
     *
     * <p>Explicitly ended ({@link #endSession(String)}) and replaced sessions fail
     * closed with {@link AdvisoryValidationException} before any transcript write.</p>
     */
    synchronized CompletionReservation beginExchangeCompletion(String sessionId) {
        if (isCurrentlyActive(sessionId) || isClosedSpecificallyByShutdown(sessionId)) {
            return new CompletionReservation(this, sessionId);
        }
        requireActiveSession(sessionId);
        throw new AdvisoryValidationException("Unknown or inactive sessionId.");
    }

    /**
     * Finalizes a previously authorized {@link CompletionReservation} after persistent
     * transcript storage succeeds. Records the turn in memory only if the reserved
     * session is still active; otherwise skips buffer mutation without throwing so
     * closed, shut-down, or replacement sessions are never mutated or contaminated.
     *
     * @return {@code true} if recorded in the active session buffer, {@code false} if
     *         the session closed after authorization
     */
    synchronized boolean completeExchange(
            CompletionReservation reservation, String userQuery, String assistantReply) {
        if (reservation == null || reservation.owner != this) {
            throw new IllegalArgumentException("Invalid exchange completion reservation.");
        }
        if (reservation.consumed) {
            throw new IllegalStateException("Exchange completion reservation has already been consumed.");
        }
        reservation.consumed = true;
        if (isCurrentlyActive(reservation.sessionId)) {
            appendExchangeInternal(userQuery, assistantReply);
            return true;
        }
        return false;
    }

    private void appendExchangeInternal(String userQuery, String assistantReply) {
        GuidanceTurn turn = new GuidanceTurn(userQuery, assistantReply);
        if (activeExchangeCount == MAX_CONTEXT_EXCHANGES) {
            dropOldestExchange();
        }
        activeExchanges[activeExchangeCount++] = turn;
        trimToBounds();
    }

    private boolean isCurrentlyActive(String sessionId) {
        return !shutDown && sessionId != null && activeSessionId != null && activeSessionId.equals(sessionId);
    }

    private boolean isClosedSpecificallyByShutdown(String sessionId) {
        return shutDown && sessionId != null && shutdownClosedSessionId != null
                && shutdownClosedSessionId.equals(sessionId);
    }

    private void trimToBounds() {
        while (activeExchangeCount > MAX_CONTEXT_EXCHANGES
                || (activeExchangeCount > 0 && totalContextChars() > MAX_CONTEXT_CHARS)) {
            dropOldestExchange();
        }
    }

    private int totalContextChars() {
        int sum = 0;
        for (int i = 0; i < activeExchangeCount; i++) {
            sum += activeExchanges[i].charLength();
        }
        return sum;
    }

    private void dropOldestExchange() {
        if (activeExchangeCount <= 0) {
            return;
        }
        for (int i = 1; i < activeExchangeCount; i++) {
            activeExchanges[i - 1] = activeExchanges[i];
        }
        activeExchanges[--activeExchangeCount] = null;
    }

    private void closeActiveInternal() {
        recordClosedId(activeSessionId);
        activeSessionId = null;
        clearExchangeBuffer();
    }

    private void clearExchangeBuffer() {
        for (int i = 0; i < activeExchanges.length; i++) {
            activeExchanges[i] = null;
        }
        activeExchangeCount = 0;
    }

    private void recordClosedId(String sessionId) {
        if (closedSessionCount == closedSessionIds.length) {
            String[] expanded = new String[closedSessionIds.length * 2];
            System.arraycopy(closedSessionIds, 0, expanded, 0, closedSessionCount);
            closedSessionIds = expanded;
        }
        closedSessionIds[closedSessionCount++] = sessionId;
    }

    private boolean isClosedSession(String sessionId) {
        for (int i = 0; i < closedSessionCount; i++) {
            if (closedSessionIds[i].equals(sessionId)) {
                return true;
            }
        }
        return false;
    }
}
