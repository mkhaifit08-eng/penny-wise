package com.errorocc8.smartstudentbudgettracker.advisor.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.extension.ExtendWith;
import com.errorocc8.smartstudentbudgettracker.bootstrap.TestAppRootExtension;
import java.time.Instant;
import java.time.YearMonth;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.action.ActionIdempotencyRegistry;
import com.errorocc8.smartstudentbudgettracker.advisor.action.ActionPlanFileStore;
import com.errorocc8.smartstudentbudgettracker.advisor.action.ActionPlanPersistenceAdapter;
import com.errorocc8.smartstudentbudgettracker.advisor.action.ActionPlanTriggerIntegration;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.ConversationHistoryStore;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.RejectedRequestLogger;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.RetentionPurgeService;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryFacade;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryRequest;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AssessmentPersistenceStartupService;
import com.errorocc8.smartstudentbudgettracker.advisor.application.Feature3ApplicationLifecycle;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;

/**
 * WP08-05 corrective round F-02 verification: the CR01-11 trigger
 * integration is invoked by the PRODUCTION full-assessment flow (lifecycle
 * start → composition → facade → requestFullAssessment) AFTER the insight
 * evaluation returns persisted records — verified through an observable
 * spy — while automatic Draft generation remains DISABLED (R-01 mappings
 * empty: zero Action Plans generated).
 */
@ExtendWith(TestAppRootExtension.class)
class Wp0805TriggerInvocationTest {

    @TempDir
    Path tempDir;

    private static final Instant NOW = Instant.parse("2027-04-08T00:00:00Z");
    private static final YearMonth JAN = YearMonth.of(2027, 1);

    /** Spy recording every trigger invocation and its insight payload. */
    private static final class RecordingTriggerIntegration
            extends ActionPlanTriggerIntegration {
        final AtomicInteger invocationCount = new AtomicInteger();
        final AtomicReference<InsightRecord[]> lastInsights = new AtomicReference<>();
        final AtomicReference<String> lastPeriod = new AtomicReference<>();
        final AtomicReference<RuntimeException> failureToThrow =
                new AtomicReference<>();

        RecordingTriggerIntegration(ActionPlanPersistenceAdapter adapter) {
            super(new com.errorocc8.smartstudentbudgettracker.advisor.action
                    .TriggerPolicyEvaluator(), adapter);
        }

        @Override
        public String[] evaluateTriggers(InsightRecord[] generated,
                String assessmentPeriod)
                throws java.io.IOException, com.errorocc8.smartstudentbudgettracker
                        .advisor.storage.codec.PersistenceFormatException {
            invocationCount.incrementAndGet();
            lastInsights.set(generated);
            lastPeriod.set(assessmentPeriod);
            if (failureToThrow.get() != null) {
                throw failureToThrow.get();
            }
            return super.evaluateTriggers(generated, assessmentPeriod);
        }
    }

    private java.util.function.Function<YearMonth, String> monthKey;

    private Feature3ApplicationLifecycle startedLifecycle(
            RecordingTriggerIntegration spy) throws Exception {
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                new RetentionPurgeService(
                        tempDir.resolve("ai_" + System.nanoTime() + ".txt"),
                        new ConversationHistoryStore(
                                tempDir.resolve("hist_" + System.nanoTime() + ".txt")),
                        new RejectedRequestLogger(
                                tempDir.resolve("rej_" + System.nanoTime() + ".txt")),
                        java.time.Clock.fixed(NOW, java.time.ZoneOffset.UTC)),
                summary -> { },
                new AssessmentPersistenceStartupService(
                        tempDir.resolve("p_" + System.nanoTime())));
        Wp08FullLifecycleTest.Wp08TriggerFixture fixture =
                new Wp08FullLifecycleTest().triggerFixtureForWiring(tempDir);
        lifecycle.start(fixture.bundle(), fixture.f2Adapter(), spy);
        monthKey = fixture.monthKey();
        return lifecycle;
    }

    @Test
    void fullAssessmentFlowInvokesTriggerAfterPersistedInsightEvaluation()
            throws Exception {
        RecordingTriggerIntegration spy = new RecordingTriggerIntegration(
                new ActionPlanPersistenceAdapter(
                        new ActionPlanFileStore(tempDir.resolve("spy_"
                                + System.nanoTime() + ".txt")),
                        new ActionIdempotencyRegistry()));
        Feature3ApplicationLifecycle lifecycle = startedLifecycle(spy);
        try {
            AdvisoryFacade.FullAssessmentOutcome outcome = lifecycle
                    .requestFullAssessment(new AdvisoryRequest(
                            new DataPeriod(JAN, YearMonth.of(2027, 3)), monthKey),
                            NOW, "INS-TRIGGER-1");
            assertNotNull(outcome.result(), "assessment scored");
            // F-02: the PRODUCTION flow invoked the trigger exactly once.
            assertEquals(1, spy.invocationCount.get(),
                    "the trigger was invoked by the full assessment flow");
            assertEquals("2027-01", spy.lastPeriod.get());
            // The payload is the evaluation's persisted InsightRecord[]
            // (the empty-F2 fixture yields no eligible insight) — never
            // query/AI content (CR11-A structural: InsightRecord[] only).
            assertNotNull(spy.lastInsights.get());
            // R-01: zero Action Plans generated under empty mappings.
            assertEquals(0, lifecycle.getActionPlanPersistenceAdapter()
                            .getPlanCount(),
                    "automatic generation remains disabled (R-01)");
        } finally {
            lifecycle.shutdown();
        }
    }

    @Test
    void emptyInsightResultIsHandledSafelyAndTriggerFailureSurfaced()
            throws Exception {
        RecordingTriggerIntegration spy = new RecordingTriggerIntegration(
                new ActionPlanPersistenceAdapter(
                        new ActionPlanFileStore(tempDir.resolve("spy2_"
                                + System.nanoTime() + ".txt")),
                        new ActionIdempotencyRegistry()));
        spy.failureToThrow.set(new RuntimeException("simulated trigger failure"));
        Feature3ApplicationLifecycle lifecycle = startedLifecycle(spy);
        try {
            AdvisoryFacade.FullAssessmentOutcome outcome = lifecycle
                    .requestFullAssessment(new AdvisoryRequest(
                            new DataPeriod(JAN, YearMonth.of(2027, 3)), monthKey),
                            NOW, "INS-TRIGGER-2");
            assertNotNull(outcome.result(),
                    "the assessment itself is not invalidated");
            assertEquals(1, spy.invocationCount.get());
            // F-02: trigger failures are surfaced, never silently swallowed.
            // The trigger failure surfaces through the insightFailure
            // disclosure channel (insightOutcome is non-null, so
            // failureReason stays null by the facade's disclosure mapping).
            assertTrue(outcome.insightFailure() != null
                    && outcome.insightFailure()
                            .contains("action plan trigger evaluation failed"),
                    String.valueOf(outcome.insightFailure()));
        } finally {
            lifecycle.shutdown();
        }
    }
}
