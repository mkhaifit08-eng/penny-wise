package com.errorocc8.smartstudentbudgettracker.advisor.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.exception.AdvisoryValidationException;

/**
 * Unit tests for {@link AdvisorySessionManager} (PROP-SESSION Option A, SG-10-BOUND Option A).
 */
class Wp0903AdvisorySessionManagerTest {

    @Test
    void enforcesSingleActiveUuidSessionReplaceAndClosedNonReuse() {
        AdvisorySessionManager manager = new AdvisorySessionManager();

        String s1 = manager.startSession();
        assertEquals(s1, UUID.fromString(s1).toString());
        assertEquals(s1, manager.getActiveSessionId());

        // Starting a new session closes and replaces the previous active session.
        String s2 = manager.startSession();
        assertNotEquals(s1, s2);
        assertEquals(s2, manager.getActiveSessionId());
        assertThrows(AdvisoryValidationException.class, () -> manager.requireActiveSession(s1));

        // Explicit close blocks future reuse.
        manager.endSession(s2);
        assertNull(manager.getActiveSessionId());
        assertThrows(AdvisoryValidationException.class, () -> manager.requireActiveSession(s2));
        assertThrows(AdvisoryValidationException.class, () -> manager.endSession(s2));

        // Arbitrary/null/blank session IDs fail closed.
        assertThrows(AdvisoryValidationException.class, () -> manager.requireActiveSession(null));
        assertThrows(AdvisoryValidationException.class, () -> manager.requireActiveSession("   "));
        assertThrows(AdvisoryValidationException.class, () -> manager.requireActiveSession("custom-caller-id"));

        // Shutdown cleanly closes any active session.
        String s3 = manager.startSession();
        manager.closeOnShutdown();
        assertNull(manager.getActiveSessionId());
        assertThrows(AdvisoryValidationException.class, () -> manager.requireActiveSession(s3));
    }

    @Test
    void dropsOldestCompleteExchangeWhenExceeding6ExchangesOr6000CharsWithoutTruncation() {
        AdvisorySessionManager manager = new AdvisorySessionManager();
        String sessionId = manager.startSession();

        // 7 exchanges of short messages -> max 6 retained, oldest removed first.
        for (int i = 1; i <= 7; i++) {
            manager.recordCompletedExchange(sessionId, "Question " + i, "Reply " + i);
        }
        GuidanceTurn[] afterSeven = manager.snapshotBoundedHistory(sessionId);
        assertEquals(6, afterSeven.length);
        assertEquals("Question 2", afterSeven[0].userQuery());
        assertEquals("Question 7", afterSeven[5].userQuery());

        // Fresh session: 4 exchanges of 2,000 chars each = 8,000 chars > 6,000 -> oldest complete drops.
        String session2 = manager.startSession();
        assertEquals(0, manager.snapshotBoundedHistory(session2).length);

        String q1 = "Q1-" + "a".repeat(997);
        String r1 = "R1-" + "b".repeat(997); // 2,000 chars total
        String q2 = "Q2-" + "c".repeat(997);
        String r2 = "R2-" + "d".repeat(997); // +2,000 = 4,000 chars total
        String q3 = "Q3-" + "e".repeat(997);
        String r3 = "R3-" + "f".repeat(997); // +2,000 = 6,000 chars total
        String q4 = "Q4-" + "g".repeat(997);
        String r4 = "R4-" + "h".repeat(997); // exceeds 6,000 -> Q1/R1 must drop completely

        manager.recordCompletedExchange(session2, q1, r1);
        manager.recordCompletedExchange(session2, q2, r2);
        manager.recordCompletedExchange(session2, q3, r3);
        manager.recordCompletedExchange(session2, q4, r4);

        GuidanceTurn[] bounded = manager.snapshotBoundedHistory(session2);
        assertEquals(3, bounded.length);
        assertEquals(q2, bounded[0].userQuery());
        assertEquals(r2, bounded[0].assistantReply()); // Not truncated!
        assertEquals(q4, bounded[2].userQuery());
        int totalChars = 0;
        for (GuidanceTurn t : bounded) {
            totalChars += t.charLength();
        }
        assertTrue(totalChars <= AdvisorySessionManager.MAX_CONTEXT_CHARS);
    }

    @Test
    void closeOnShutdownPermanentlyBlocksNewSessionsAndIsIdempotent() {
        AdvisorySessionManager manager = new AdvisorySessionManager();
        assertFalse(manager.isShutDown());

        String s1 = manager.startSession();
        manager.recordCompletedExchange(s1, "Budget question", "Budget reply");
        assertEquals(1, manager.snapshotBoundedHistory(s1).length);

        manager.closeOnShutdown();
        assertTrue(manager.isShutDown());
        assertNull(manager.getActiveSessionId());
        assertThrows(AdvisoryValidationException.class, () -> manager.requireActiveSession(s1));
        assertThrows(AdvisoryValidationException.class, () -> manager.endSession(s1));
        assertThrows(AdvisoryValidationException.class,
                () -> manager.recordCompletedExchange(s1, "Later question", "Later reply"));
        assertThrows(IllegalStateException.class, manager::startSession);

        // Repeated closeOnShutdown is idempotent.
        manager.closeOnShutdown();
        assertTrue(manager.isShutDown());
        assertNull(manager.getActiveSessionId());
        assertThrows(IllegalStateException.class, manager::startSession);

        // Shutdown with no active session also permanently blocks startSession.
        AdvisorySessionManager idleManager = new AdvisorySessionManager();
        idleManager.closeOnShutdown();
        assertTrue(idleManager.isShutDown());
        assertThrows(IllegalStateException.class, idleManager::startSession);
    }

    @Test
    void completionReservationEnforcesCommitBoundaryAndSingleUseInvariants() {
        // 1. Active session reservation succeeds and enforces single-use + owner check.
        AdvisorySessionManager manager = new AdvisorySessionManager();
        String s1 = manager.startSession();
        AdvisorySessionManager.CompletionReservation activeRes = manager.beginExchangeCompletion(s1);
        assertTrue(manager.completeExchange(activeRes, "Q1", "R1"));
        assertEquals(1, manager.snapshotBoundedHistory(s1).length);
        assertThrows(IllegalStateException.class, () -> manager.completeExchange(activeRes, "Q2", "R2"));
        assertThrows(IllegalArgumentException.class, () -> manager.completeExchange(null, "Q2", "R2"));

        AdvisorySessionManager otherManager = new AdvisorySessionManager();
        String otherSession = otherManager.startSession();
        AdvisorySessionManager.CompletionReservation foreignRes =
                otherManager.beginExchangeCompletion(otherSession);
        assertThrows(IllegalArgumentException.class, () -> manager.completeExchange(foreignRes, "Q", "R"));

        // 2. Reservation minted BEFORE endSession skips mutating closed session without throwing.
        AdvisorySessionManager.CompletionReservation beforeEnd = manager.beginExchangeCompletion(s1);
        manager.endSession(s1);
        assertFalse(manager.completeExchange(beforeEnd, "Q-after-end", "R-after-end"));
        assertNull(manager.getActiveSessionId());
        // After endSession, beginExchangeCompletion rejects s1 fail-closed.
        assertThrows(AdvisoryValidationException.class, () -> manager.beginExchangeCompletion(s1));

        // 3. Reservation minted BEFORE replacement skips contaminating the new active session.
        String s2 = manager.startSession();
        AdvisorySessionManager.CompletionReservation beforeReplace = manager.beginExchangeCompletion(s2);
        String s3 = manager.startSession();
        assertFalse(manager.completeExchange(beforeReplace, "Q-from-s2", "R-from-s2"));
        assertEquals(s3, manager.getActiveSessionId());
        assertEquals(0, manager.snapshotBoundedHistory(s3).length);
        // After replacement, beginExchangeCompletion rejects superseded s2 fail-closed.
        assertThrows(AdvisoryValidationException.class, () -> manager.beginExchangeCompletion(s2));

        // 4. After closeOnShutdown: ONLY shutdownClosedSessionId (s3) is authorized to complete;
        //    previously ended (s1) or replaced (s2) sessions remain rejected even after shutdown.
        manager.closeOnShutdown();
        assertThrows(AdvisoryValidationException.class, () -> manager.beginExchangeCompletion(s1));
        assertThrows(AdvisoryValidationException.class, () -> manager.beginExchangeCompletion(s2));
        assertThrows(AdvisoryValidationException.class, () -> manager.beginExchangeCompletion("unknown-id"));
        assertThrows(AdvisoryValidationException.class, () -> manager.beginExchangeCompletion(null));
        assertThrows(AdvisoryValidationException.class, () -> manager.beginExchangeCompletion("   "));

        AdvisorySessionManager.CompletionReservation shutdownRes = manager.beginExchangeCompletion(s3);
        assertFalse(manager.completeExchange(shutdownRes, "Q-shutdown", "R-shutdown"));
        assertNull(manager.getActiveSessionId());
        assertTrue(manager.isShutDown());
        assertThrows(IllegalStateException.class, () -> manager.completeExchange(shutdownRes, "Q", "R"));

        // 5. Public strict recordCompletedExchange remains fail-closed even for shutdownClosedSessionId.
        assertThrows(AdvisoryValidationException.class,
                () -> manager.recordCompletedExchange(s3, "Q-strict", "R-strict"));
    }
}
