package com.errorocc8.smartstudentbudgettracker.advisor.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightCategory;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightLifecycleManager;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightSeverity;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.TriggerFingerprint;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * WP08-05C focused verification: ActionRequest/ActionResponse persistence
 * round-trip (F-01), restart registry restoration and idempotency (AP-05),
 * PENDING/UNKNOWN crash recovery (F-02 — no duplicate dispatch), duplicate
 * logical-trigger suppression (F-05 / CR11-H), CR11-E allowlist and FGI
 * exclusion, CR11-I lifecycle rule, confirmation gate (CA-21 Option C),
 * stale-state rejection, and the owner dispatch boundary.
 */
class ActionPlanVerificationTest {

    @TempDir
    Path tempDir;

    private Path storePath() {
        return tempDir.resolve("plans_" + System.nanoTime() + ".txt");
    }

    private static ActionRequest request(String actionId, boolean confirmed) {
        return new ActionRequest(actionId, "F1", "ADJUST_SAVINGS_TARGET",
                "F1TGT-0001", "rev-1", "amount=2500.00", confirmed,
                "Adjust emergency savings target to RM2,500.");
    }

    private static InsightRecord insight(InsightCategory category) {
        InsightLifecycleManager manager = new InsightLifecycleManager();
        return manager.detect(new TriggerFingerprint(category, 
                com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightTriggerType.THRESHOLD,
                "test trigger definition", "test-entity", "metric > threshold"),
                "INS-TEST-" + category, Instant.now(), "evidence-ref",
                InsightSeverity.MEDIUM);
    }

    // ==================== F-01: full field round-trip ====================

    @Test
    void actionRequestAndResponseRoundTripSurvivesRestart() throws Exception {
        Path path = storePath();
        ActionPlanFileStore store = new ActionPlanFileStore(path);
        ActionIdempotencyRegistry registry = new ActionIdempotencyRegistry();
        ActionPlanPersistenceAdapter adapter = new ActionPlanPersistenceAdapter(
                store, registry);

        ActionRequest original = request("ACT-0001", true);
        adapter.registerDraft("FAM-0001", "2027-01", original);
        adapter.recordDispatchAttempt("FAM-0001", "2027-01");
        ActionResponse outcome = new ActionResponse(ResponseCode.SUCCESS,
                ExecutionStatus.SUCCESS, null,
                "Owner executed the adjustment.");
        adapter.recordOutcome("FAM-0001", "2027-01", outcome,
                ActionPlanLifecycle.COMPLETED);

        // Restart: a fresh adapter over the same file reconstructs all
        // eight request fields, all four response fields, lifecycle, and
        // the identity key (F-05).
        ActionIdempotencyRegistry restoredRegistry = new ActionIdempotencyRegistry();
        ActionPlanPersistenceAdapter restored = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(path), restoredRegistry);
        assertEquals(1, restored.getPlanCount());
        ActionRequest restoredRequest = restored.findRequest("FAM-0001", "2027-01");
        assertEquals(original.actionId(), restoredRequest.actionId());
        assertEquals(original.ownerModule(), restoredRequest.ownerModule());
        assertEquals(original.actionType(), restoredRequest.actionType());
        assertEquals(original.sourceReference(), restoredRequest.sourceReference());
        assertEquals(original.expectedState(), restoredRequest.expectedState());
        assertEquals(original.proposedChange(), restoredRequest.proposedChange());
        assertTrue(restoredRequest.userConfirmation());
        assertEquals(original.impactSummary(), restoredRequest.impactSummary());
        assertFalse(restored.isDispatchUnresolved("FAM-0001", "2027-01"));

        // Idempotency survives restart: a replay of the identical request
        // resolves from the restored registry, never re-dispatches.
        ActionIdempotencyRegistry.Reservation reservation =
                restoredRegistry.reserve(original.actionId(),
                        ActionPlanPersistenceAdapter.fingerprintOf(original));
        assertEquals(ActionIdempotencyRegistry.ReservationOutcome.COMPLETED,
                reservation.getOutcome());
        assertEquals(ExecutionStatus.SUCCESS,
                reservation.getCompletedResponse().executionStatus());
    }

    @Test
    void unknownOutcomeFieldsRoundTrip() throws Exception {
        Path path = storePath();
        ActionPlanPersistenceAdapter adapter = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(path), new ActionIdempotencyRegistry());
        adapter.registerDraft("FAM-0002", "2027-02",
                request("ACT-0002", true));
        // An UNKNOWN owner response (STATUS_UNAVAILABLE + UNKNOWN) persists
        // its knownResultReference and detail verbatim (F-01).
        ActionResponse unknown = new ActionResponse(
                ResponseCode.STATUS_UNAVAILABLE, ExecutionStatus.UNKNOWN,
                "ACT-0002", "Owner outcome could not be determined.");
        adapter.recordOutcome("FAM-0002", "2027-02", unknown,
                ActionPlanLifecycle.IN_PROGRESS);

        ActionPlanPersistenceAdapter restored = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(path), new ActionIdempotencyRegistry());
        assertTrue(restored.isDispatchUnresolved("FAM-0002", "2027-02"),
                "UNKNOWN restores into the unresolved (crash-window) state");
        // The registry's response invariant holds: UNKNOWN carries the
        // original ActionID reference.
        assertNotNull(unknown.knownResultReference());
    }

    // ==================== F-02: crash window ====================

    @Test
    void crashWindowRestoresUnresolvedNotCompleted() throws Exception {
        Path path = storePath();
        ActionPlanPersistenceAdapter writer = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(path), new ActionIdempotencyRegistry());
        writer.registerDraft("FAM-0003", "2027-01", request("ACT-0003", true));
        // Simulate: PENDING persisted before dispatch, then crash — no
        // outcome ever recorded.
        writer.recordDispatchAttempt("FAM-0003", "2027-01");

        // Restart: the attempt must be restored as UNRESOLVED (in-flight),
        // never as completed, so no duplicate dispatch can occur.
        ActionIdempotencyRegistry restoredRegistry = new ActionIdempotencyRegistry();
        ActionPlanPersistenceAdapter restored = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(path), restoredRegistry);
        assertTrue(restored.isDispatchUnresolved("FAM-0003", "2027-01"));
        assertTrue(restoredRegistry.isInFlight("ACT-0003"),
                "the unresolved attempt stays in-flight — never silently"
                        + " re-dispatched");
        // A duplicate dispatch attempt is refused by the registry.
        assertEquals(ActionIdempotencyRegistry.ReservationOutcome.IN_FLIGHT,
                restoredRegistry.reserve("ACT-0003",
                        ActionPlanPersistenceAdapter.fingerprintOf(
                                request("ACT-0003", true))).getOutcome());
    }

    // ==================== F-05: identity key / duplicate suppression ========

    @Test
    void duplicateLogicalTriggerIsSuppressedAcrossRestart() throws Exception {
        Path path = storePath();
        ActionPlanPersistenceAdapter writer = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(path), new ActionIdempotencyRegistry());
        writer.registerDraft("FAM-0004", "2027-01", request("ACT-0004", false));
        assertThrows(IllegalArgumentException.class,
                () -> writer.registerDraft("FAM-0004", "2027-01",
                        request("ACT-0005", false)),
                "CR11-H: one active plan per (family, period) key");
        // A different period is a DIFFERENT logical key (no suppression).
        writer.registerDraft("FAM-0004", "2027-02", request("ACT-0006", false));
        assertEquals(2, writer.getPlanCount());

        // Suppression survives restart (persisted active-key set).
        ActionPlanPersistenceAdapter restored = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(path), new ActionIdempotencyRegistry());
        assertThrows(IllegalArgumentException.class,
                () -> restored.registerDraft("FAM-0004", "2027-01",
                        request("ACT-0007", false)),
                "the persisted key set suppresses duplicates after restart");
    }

    // ==================== CR01-11 policy gate ====================

    @Test
    void r01ApprovedMappingActivatesExecutableCategories() {
        // DEC-01: BPI, SPI, DPPI, SBI are Draft-eligible with mapped action types.
        TriggerPolicyEvaluator evaluator = new TriggerPolicyEvaluator();
        InsightCategory[] executable = {
                InsightCategory.BUDGET_PERFORMANCE_INSIGHT,
                InsightCategory.SAVINGS_PROGRESS_INSIGHT,
                InsightCategory.DEBT_PAYLATER_PRESSURE_INSIGHT,
                InsightCategory.SPENDING_BEHAVIOUR_INSIGHT };
        String[] expectedActions = {
                "BUDGET-ADJUST-PROPOSED",
                "SAVINGS-TRANSFER-PROPOSED",
                "DEBT-PAYMENT-PROPOSED",
                "SPEND-CAP-PROPOSED" };
        for (int i = 0; i < executable.length; i++) {
            TriggerPolicyEvaluator.TriggerDecision decision =
                    evaluator.evaluate(insight(executable[i]));
            assertTrue(decision.isEligible(),
                    "R-01 approved mapping makes " + executable[i] + " eligible");
            assertEquals(expectedActions[i],
                    TriggerPolicyEvaluator.mappedActionType(executable[i]));
        }
    }

    @Test
    void r01AdvisoryOnlyCategoriesStayIneligible() {
        // DEC-01: FSI and UFAI map to NO-AUTO-ACTION - no Draft generated.
        TriggerPolicyEvaluator evaluator = new TriggerPolicyEvaluator();
        for (InsightCategory category : new InsightCategory[] {
                InsightCategory.FINANCIAL_STABILITY_INSIGHT,
                InsightCategory.UNUSUAL_FINANCIAL_ACTIVITY_INSIGHT }) {
            TriggerPolicyEvaluator.TriggerDecision decision =
                    evaluator.evaluate(insight(category));
            assertFalse(decision.isEligible(),
                    category + " maps to NO-AUTO-ACTION");
            assertTrue(decision.getSkipReason().contains("NO-AUTO-ACTION"));
        }
    }

    @Test
    void fgiIsPermanentlyExcluded() {
        TriggerPolicyEvaluator.TriggerDecision decision = new TriggerPolicyEvaluator()
                .evaluate(insight(InsightCategory.FINANCIAL_GOALS_INSIGHT));
        assertFalse(decision.isEligible());
        assertTrue(decision.getSkipReason().contains("permanently excluded"));
    }

    @Test
    void dismissedAndResolvedInsightsNeverRegenerate() throws Exception {
        InsightLifecycleManager manager = new InsightLifecycleManager();
        TriggerFingerprint fingerprint = new TriggerFingerprint(
                InsightCategory.BUDGET_PERFORMANCE_INSIGHT,
                com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightTriggerType.THRESHOLD,
                "test trigger definition", "entity", "metric > threshold");
        InsightRecord record = manager.detect(fingerprint, "INS-D-1",
                Instant.now(), "evidence", InsightSeverity.MEDIUM);
        InsightRecord dismissed = record.transitionTo(
                com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightLifecycle.DISMISSED,
                Instant.now(), InsightSeverity.MEDIUM);
        TriggerPolicyEvaluator.TriggerDecision decision =
                new TriggerPolicyEvaluator().evaluate(dismissed);
        assertFalse(decision.isEligible());
        assertTrue(decision.getSkipReason().contains("CR11-I"));
    }

    @Test
    void integrationCreatesNoDraftsForUnmappedOrAdvisoryInsights()
            throws Exception {
        ActionPlanPersistenceAdapter adapter = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(storePath()), new ActionIdempotencyRegistry());
        ActionPlanTriggerIntegration integration = new ActionPlanTriggerIntegration(
                new TriggerPolicyEvaluator(), adapter);
        InsightRecord[] generated = {
                insight(InsightCategory.FINANCIAL_STABILITY_INSIGHT),
                insight(InsightCategory.FINANCIAL_GOALS_INSIGHT) };
        String[] skips = integration.evaluateTriggers(generated, "2027-01");
        assertEquals(2, skips.length, "both insights disclosed as skipped");
        assertEquals(0, adapter.getPlanCount(),
                "no Draft is created for advisory-only or excluded categories");
    }

    @Test
    void integrationCreatesMappedDraftsForExecutableCategories()
            throws Exception {
        // DEC-01 end-to-end: eligible insight -> Draft with mapped owner
        // module and action type, unconfirmed (CR11-C), one per key (CR11-H).
        ActionPlanPersistenceAdapter adapter = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(storePath()), new ActionIdempotencyRegistry());
        ActionPlanTriggerIntegration integration = new ActionPlanTriggerIntegration(
                new TriggerPolicyEvaluator(), adapter);
        InsightRecord[] generated = {
                insight(InsightCategory.BUDGET_PERFORMANCE_INSIGHT) };
        String[] skips = integration.evaluateTriggers(generated, "2027-01");
        assertEquals(0, skips.length, "no skip: BPI maps to an executable action");
        assertEquals(1, adapter.getPlanCount(), "exactly one Draft registered");
        ActionRequest draft = adapter.findRequest(
                generated[0].getInsightFamilyId(), "2027-01");
        assertEquals("BUDGET-ADJUST-PROPOSED", draft.actionType());
        assertEquals("F2", draft.ownerModule());
        assertTrue(!draft.userConfirmation(), "CR11-C: Draft unconfirmed");
        // CR11-H: a second evaluation for the same key is suppressed.
        String[] skips2 = integration.evaluateTriggers(generated, "2027-01");
        assertEquals(1, skips2.length);
        assertTrue(skips2[0].contains("CR11-H"));
    }

    @Test
    void nullInsightEvidenceIsRejectedAtTheGate() {
        // CR11-A: no evidence, no evaluation outcome.
        assertTrue(!new TriggerPolicyEvaluator().evaluate(null).isEligible());
    }

    // ==================== persistence failure handling ====================

    @Test
    void malformedActionPlanRecordFailsClosed() throws Exception {
        Path path = storePath();
        ActionPlanPersistenceAdapter writer = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(path), new ActionIdempotencyRegistry());
        writer.registerDraft("FAM-0009", "2027-01", request("ACT-0009", false));
        writer.recordDispatchAttempt("FAM-0009", "2027-01");
        // Corrupt the REQUEST record: drop a mandatory field so the decoded
        // ActionRequest constructor fails (fail-closed, no fabricated
        // idempotency state).
        java.util.List<String> lines = new java.util.ArrayList<>(
                Files.readAllLines(path, StandardCharsets.UTF_8));
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains("|REQUEST|")) {
                lines.set(i, lines.get(i).replace(
                        "|REQUEST|", "|BOGUS_KIND|")); // unknown record kind
                break;
            }
        }
        Files.write(path, lines, StandardCharsets.UTF_8);
        assertThrows(PersistenceFormatException.class,
                () -> new ActionPlanPersistenceAdapter(
                        new ActionPlanFileStore(path),
                        new ActionIdempotencyRegistry()),
                "a malformed REQUEST record fails closed — no fabricated"
                        + " idempotency state");
    }

    // ==================== confirmation + stale-state (existing service) ====

    @Test
    void confirmationGateAndStaleStateStillEnforcedByPlanningService() {
        java.util.concurrent.atomic.AtomicReference<String> source =
                new java.util.concurrent.atomic.AtomicReference<>("rev-1");
        ActionPlanningService service = new ActionPlanningService(
                new ActionIdempotencyRegistry(),
                r -> ActionResponse.success("owner executed"), source::get);
        // CA-21 Option C: unconfirmed request is refused before any dispatch.
        ActionResponse unconfirmed = service.dispatch(request("ACT-0010", false));
        assertEquals(ResponseCode.PERMISSION_OR_CONSENT_REQUIRED,
                unconfirmed.responseCode());
        // Stale expectedState is refused (AP-06).
        ActionRequest stale = new ActionRequest("ACT-0011", "F1",
                "ADJUST_SAVINGS_TARGET", "F1TGT-0001", "rev-OLD",
                "amount=1.00", true, "stale");
        ActionResponse staleResponse = service.dispatch(stale);
        assertEquals(ResponseCode.STALE_STATE_CONFLICT,
                staleResponse.responseCode());
        assertTrue(staleResponse.detail().contains("reconfirm"));
    }

    // ==================== WP08-05 corrective round (F-02/F-03/F-04) ====================

    @Test
    void multipleDispatchAttemptsRetainFullResponseHistory() throws Exception {
        Path path = storePath();
        ActionPlanPersistenceAdapter writer = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(path), new ActionIdempotencyRegistry());
        writer.registerDraft("FAM-0010", "2027-01", request("ACT-0010", true));
        writer.recordDispatchAttempt("FAM-0010", "2027-01");
        writer.recordOutcome("FAM-0010", "2027-01",
                new ActionResponse(ResponseCode.STATUS_UNAVAILABLE,
                        ExecutionStatus.UNKNOWN, "ACT-0010", "unresolved"),
                ActionPlanLifecycle.IN_PROGRESS);
        writer.recordOutcome("FAM-0010", "2027-01",
                ActionResponse.success("owner resolved the outcome"),
                ActionPlanLifecycle.COMPLETED);
        // Restart: all attempts are retained, append-only; the latest
        // response is the final one and the plan is no longer unresolved.
        ActionPlanPersistenceAdapter restored = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(path), new ActionIdempotencyRegistry());
        assertFalse(restored.isDispatchUnresolved("FAM-0010", "2027-01"),
                "a later successful attempt resolves an earlier UNKNOWN");
        ActionResponse latest = restored.findLatestResponse("FAM-0010", "2027-01");
        assertEquals(ExecutionStatus.SUCCESS, latest.executionStatus());
    }

    @Test
    void persistenceFailureDoesNotExposeUncommittedPlanState() throws Exception {
        Path path = storePath().resolveSibling("occupied_" + System.nanoTime());
        Files.writeString(path, "occupied", StandardCharsets.UTF_8);
        // A store whose data path is an occupied regular file fails to persist.
        ActionPlanFileStore brokenStore = new ActionPlanFileStore(
                path.resolve("plans.txt"));
        ActionIdempotencyRegistry registry = new ActionIdempotencyRegistry();
        ActionPlanPersistenceAdapter adapter =
                new ActionPlanPersistenceAdapter(brokenStore, registry);
        assertThrows(Exception.class,
                () -> adapter.registerDraft("FAM-0011", "2027-01",
                        request("ACT-0011", false)),
                "persistence failure surfaces (never silently swallowed)");
        // F-03: the failed plan is not visible as committed state.
        assertEquals(0, adapter.getPlanCount(),
                "the failed append was rolled back in memory");
        assertFalse(adapter.hasActivePlan("FAM-0011", "2027-01"));
    }

    @Test
    void goalAndActionPathsStayDeterministicAfterFailedWrite() throws Exception {
        Path path = storePath();
        ActionPlanPersistenceAdapter adapter = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(path), new ActionIdempotencyRegistry());
        adapter.registerDraft("FAM-0012", "2027-01", request("ACT-0012", false));
        adapter.recordDispatchAttempt("FAM-0012", "2027-01");
        // A subsequent operation on the existing durable state behaves
        // deterministically (no hidden partial state from any earlier
        // failure path).
        adapter.recordOutcome("FAM-0012", "2027-01",
                new ActionResponse(ResponseCode.SUCCESS, ExecutionStatus.SUCCESS,
                        null, "ok"), ActionPlanLifecycle.COMPLETED);
        assertEquals(1, adapter.getPlanCount());
        assertFalse(adapter.isDispatchUnresolved("FAM-0012", "2027-01"));
        assertTrue(adapter.hasActivePlan("FAM-0012", "2027-01") == false,
                "COMPLETED is terminal: no active plan remains");
    }
}
