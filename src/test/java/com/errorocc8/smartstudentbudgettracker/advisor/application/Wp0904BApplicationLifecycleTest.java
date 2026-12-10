package com.errorocc8.smartstudentbudgettracker.advisor.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.errorocc8.smartstudentbudgettracker.advisor.ai.AIHelperTransportAdapter;
import org.junit.jupiter.api.extension.ExtendWith;
import com.errorocc8.smartstudentbudgettracker.bootstrap.TestAppRootExtension;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.AdvisoryGuidanceService;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.AdvisoryPromptBuilder;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.AdvisorySessionManager;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.AiTransportPort;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.ConversationHistoryStore;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.RejectedRequestLogger;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.RequestScopeClassifier;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.RetentionPurgeService;
import com.errorocc8.smartstudentbudgettracker.advisor.application.Feature3ApplicationLifecycle.LifecycleState;
import com.errorocc8.smartstudentbudgettracker.advisor.application.Feature3ApplicationLifecycle.StartupResult;
import com.errorocc8.smartstudentbudgettracker.advisor.exception.AdvisoryValidationException;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.F1EvidenceAdapter;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.F2EvidenceAdapter;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
import com.errorocc8.smartstudentbudgettracker.service.AIHelper;
import com.errorocc8.smartstudentbudgettracker.service.AccountBookService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialAdjustmentService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialSummaryService;
import com.errorocc8.smartstudentbudgettracker.service.SavingsService;
import com.errorocc8.smartstudentbudgettracker.service.TransactionService;
import com.errorocc8.smartstudentbudgettracker.store.CategoryStore;
import com.errorocc8.smartstudentbudgettracker.store.FinancialAdjustmentFileStore;
import com.errorocc8.smartstudentbudgettracker.store.FinancialAdjustmentStore;
import com.errorocc8.smartstudentbudgettracker.store.SavingsFileStore;
import com.errorocc8.smartstudentbudgettracker.store.SavingsStore;
import com.errorocc8.smartstudentbudgettracker.store.TransactionStore;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Comprehensive verification suite for {@link Feature3ApplicationLifecycle} (WP09-04-B):
 * startup ordering, exactly-once execution, concurrency, failure precedence, non-fatal
 * purge summary reporting, facade publication, terminal session shutdown, and in-flight
 * guidance commit-boundary consistency.
 */
@ExtendWith(TestAppRootExtension.class)
class Wp0904BApplicationLifecycleTest {

    private static final Instant NOW = Instant.parse("2026-12-07T12:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    @TempDir
    Path tempDir;

    // ==================== 1. Startup Ordering & Real Purge ====================

    @Test
    void startupRunsPurgeStrictlyBeforeCompositionAndPublication() throws Exception {
        Path aiLog = tempDir.resolve("ai_log.txt");
        Path historyLog = tempDir.resolve("f3_conversation_history.txt");
        Path rejectedLog = tempDir.resolve("f3_rejected_requests.txt");

        Instant old31Days = NOW.minusSeconds(31L * 24 * 3600);
        Instant recent5Days = NOW.minusSeconds(5L * 24 * 3600);
        Instant old95Days = NOW.minusSeconds(95L * 24 * 3600);

        Files.writeString(aiLog,
                "[" + old31Days + "]\nExpired reply\n\n[" + recent5Days + "]\nFresh reply\n\n",
                StandardCharsets.UTF_8);
        TxtRecordCodec.writeLines(historyLog, new String[] {
                TxtRecordCodec.encodeHeader("F3_CONVERSATION_HISTORY", 1),
                TxtRecordCodec.encodeRecord(new String[] { old31Days.toString(), "old-s", "old-q", "old-r" }),
                TxtRecordCodec.encodeRecord(new String[] { recent5Days.toString(), "new-s", "new-q", "new-r" })
        });
        TxtRecordCodec.writeLines(rejectedLog, new String[] {
                TxtRecordCodec.encodeHeader("F3_REJECTED_REQUESTS", 1),
                TxtRecordCodec.encodeRecord(new String[] { old95Days.toString(), "REJECTED_NON_SCOPE_REQUEST", "NON_SSBT_TOPIC", "1.0" })
        });

        List<String> events = Collections.synchronizedList(new ArrayList<>());
        RetentionPurgeService realPurge = new RetentionPurgeService(
                aiLog,
                new ConversationHistoryStore(historyLog, FIXED_CLOCK),
                new RejectedRequestLogger(rejectedLog, FIXED_CLOCK),
                FIXED_CLOCK) {
            @Override
            public PurgeSummary runStartupPurge() {
                events.add("PURGE");
                return super.runStartupPurge();
            }
        };

        AtomicReference<Feature3ApplicationLifecycle> lifecycleRef = new AtomicReference<>();
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                realPurge,
                summary -> {
                    events.add("REPORT");
                    // Facade must still be unavailable during INITIALIZING.
                    assertEquals(LifecycleState.INITIALIZING, lifecycleRef.get().getState());
                    assertThrows(IllegalStateException.class, () -> lifecycleRef.get().getAdvisoryFacade());
                },
                (f1, f2) -> {
                    events.add("COMPOSE");
                    assertEquals(LifecycleState.INITIALIZING, lifecycleRef.get().getState());
                    return buildFacadeWithGuidance(f1, f2,
                            new AdvisoryGuidanceService(
                                    new RequestScopeClassifier(),
                                    new RejectedRequestLogger(rejectedLog, FIXED_CLOCK),
                                    new AdvisorySessionManager(),
                                    new AdvisoryPromptBuilder(),
                                    prompt -> "Stay within your monthly food budget.",
                                    new ConversationHistoryStore(historyLog, FIXED_CLOCK)));
                });
        lifecycleRef.set(lifecycle);

        assertEquals(LifecycleState.NOT_STARTED, lifecycle.getState());
        StartupResult result = lifecycle.start(validF1Bundle(), emptyF2Stub());

        assertEquals(List.of("PURGE", "REPORT", "COMPOSE"), events);
        assertEquals(LifecycleState.RUNNING, result.state());
        assertEquals(LifecycleState.RUNNING, lifecycle.getState());
        assertTrue(result.allPurgesSucceeded());
        assertEquals(1, result.purgeSummary().aiLogEntriesRemoved());
        assertEquals(1, result.purgeSummary().conversationEntriesRemoved());
        assertEquals(1, result.purgeSummary().rejectedEntriesRemoved());
        assertEquals(result.purgeSummary(), lifecycle.getLastPurgeSummary());

        // Expired entries are already purged before guidance runs.
        assertFalse(Files.readString(aiLog, StandardCharsets.UTF_8).contains("Expired reply"));
        assertTrue(Files.readString(aiLog, StandardCharsets.UTF_8).contains("Fresh reply"));
        assertFalse(Files.exists(rejectedLog));

        AdvisoryFacade facade = lifecycle.getAdvisoryFacade();
        assertNotNull(facade);
        String sessionId = facade.startGuidanceSession();
        AdvisoryGuidanceResult guidance = facade.requestGuidance(new AdvisoryGuidanceRequest(
                sessionId, "Why is my Budget Utilisation Ratio above 100%?", false, null, null));
        assertEquals(GuidanceOutcome.ANSWERED, guidance.outcome());
    }

    // ==================== 2. Exactly-Once Execution & Pre-Flight Validation ====================

    @Test
    void secondStartCallFailsWithoutRerunningPurge() {
        AtomicInteger purgeRuns = new AtomicInteger(0);
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                countingPurgeService(purgeRuns),
                summary -> { },
                (f1, f2) -> new Feature3CompositionRoot().createFacade(f1, f2));

        StartupResult first = lifecycle.start(validF1Bundle(), emptyF2Stub());
        assertEquals(LifecycleState.RUNNING, first.state());
        assertEquals(1, purgeRuns.get());

        assertThrows(IllegalStateException.class, () -> lifecycle.start(validF1Bundle(), emptyF2Stub()));
        assertEquals(1, purgeRuns.get());
        assertEquals(LifecycleState.RUNNING, lifecycle.getState());
    }

    @Test
    void nullDependenciesFailFastWithoutConsumingStartupSlot() {
        AtomicInteger purgeRuns = new AtomicInteger(0);
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                countingPurgeService(purgeRuns),
                summary -> { },
                (f1, f2) -> new Feature3CompositionRoot().createFacade(f1, f2));

        assertThrows(IllegalArgumentException.class, () -> lifecycle.start(null, emptyF2Stub()));
        assertThrows(IllegalArgumentException.class, () -> lifecycle.start(validF1Bundle(), null));
        assertEquals(LifecycleState.NOT_STARTED, lifecycle.getState());
        assertEquals(0, purgeRuns.get());

        // Valid start still succeeds because failed argument checks did not consume the slot.
        StartupResult result = lifecycle.start(validF1Bundle(), emptyF2Stub());
        assertEquals(LifecycleState.RUNNING, result.state());
        assertEquals(1, purgeRuns.get());
    }

    // ==================== 3. Concurrent Startup (No Lock Held Across I/O) ====================

    @Test
    void concurrentStartCallsExecutePurgeExactlyOnceWithoutBlockingLosersOnIo() throws Exception {
        CountDownLatch purgeEntered = new CountDownLatch(1);
        CountDownLatch allowPurgeFinish = new CountDownLatch(1);
        AtomicInteger purgeRuns = new AtomicInteger(0);

        RetentionPurgeService blockingPurge = new RetentionPurgeService(
                tempDir.resolve("ai_log.txt"),
                new ConversationHistoryStore(tempDir.resolve("history.txt"), FIXED_CLOCK),
                new RejectedRequestLogger(tempDir.resolve("rejected.txt"), FIXED_CLOCK),
                FIXED_CLOCK) {
            @Override
            public PurgeSummary runStartupPurge() {
                purgeRuns.incrementAndGet();
                purgeEntered.countDown();
                awaitLatch(allowPurgeFinish);
                return super.runStartupPurge();
            }
        };

        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                blockingPurge,
                summary -> { },
                (f1, f2) -> new Feature3CompositionRoot().createFacade(f1, f2));

        ExecutorService pool = Executors.newFixedThreadPool(3);
        try {
            Future<StartupResult> winner = pool.submit(() -> lifecycle.start(validF1Bundle(), emptyF2Stub()));
            assertTrue(purgeEntered.await(5, TimeUnit.SECONDS));

            // Concurrent losers must fail fast immediately while winner is still paused in I/O.
            Future<Throwable> loser1 = pool.submit(() -> assertThrows(
                    IllegalStateException.class, () -> lifecycle.start(validF1Bundle(), emptyF2Stub())));
            Future<Throwable> loser2 = pool.submit(() -> assertThrows(
                    IllegalStateException.class, () -> lifecycle.start(validF1Bundle(), emptyF2Stub())));

            assertNotNull(loser1.get(2, TimeUnit.SECONDS));
            assertNotNull(loser2.get(2, TimeUnit.SECONDS));
            assertEquals(LifecycleState.INITIALIZING, lifecycle.getState());
            assertThrows(IllegalStateException.class, lifecycle::getAdvisoryFacade);

            allowPurgeFinish.countDown();
            StartupResult result = winner.get(5, TimeUnit.SECONDS);
            assertEquals(LifecycleState.RUNNING, result.state());
            assertEquals(1, purgeRuns.get());
            assertNotNull(lifecycle.getAdvisoryFacade());
        } finally {
            allowPurgeFinish.countDown();
            pool.shutdownNow();
        }
    }

    // ==================== 4. Shutdown During Initialization ====================

    @Test
    void concurrentShutdownDuringPurgeAbortsStartupIntoShutDownWithoutPublishingFacade() throws Exception {
        CountDownLatch purgeEntered = new CountDownLatch(1);
        CountDownLatch allowPurgeFinish = new CountDownLatch(1);
        AtomicInteger composeCalls = new AtomicInteger(0);

        RetentionPurgeService blockingPurge = new RetentionPurgeService(
                tempDir.resolve("ai_log.txt"),
                new ConversationHistoryStore(tempDir.resolve("history.txt"), FIXED_CLOCK),
                new RejectedRequestLogger(tempDir.resolve("rejected.txt"), FIXED_CLOCK),
                FIXED_CLOCK) {
            @Override
            public PurgeSummary runStartupPurge() {
                purgeEntered.countDown();
                awaitLatch(allowPurgeFinish);
                return super.runStartupPurge();
            }
        };

        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                blockingPurge,
                summary -> { },
                (f1, f2) -> {
                    composeCalls.incrementAndGet();
                    return new Feature3CompositionRoot().createFacade(f1, f2);
                });

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<Throwable> startupFuture = pool.submit(() -> assertThrows(
                    IllegalStateException.class, () -> lifecycle.start(validF1Bundle(), emptyF2Stub())));
            assertTrue(purgeEntered.await(5, TimeUnit.SECONDS));

            // Non-blocking shutdown while purge is paused.
            lifecycle.shutdown();
            allowPurgeFinish.countDown();

            Throwable thrown = startupFuture.get(5, TimeUnit.SECONDS);
            assertTrue(thrown.getMessage().contains("shutdown"));
            assertEquals(0, composeCalls.get());
            assertEquals(LifecycleState.SHUT_DOWN, lifecycle.getState());
            assertThrows(IllegalStateException.class, lifecycle::getAdvisoryFacade);
        } finally {
            allowPurgeFinish.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void reentrantShutdownFromReporterCallbackDoesNotDeadlockAndAbortsStartup() {
        AtomicInteger composeCalls = new AtomicInteger(0);
        AtomicReference<Feature3ApplicationLifecycle> lifecycleRef = new AtomicReference<>();

        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                countingPurgeService(new AtomicInteger()),
                summary -> lifecycleRef.get().shutdown(),
                (f1, f2) -> {
                    composeCalls.incrementAndGet();
                    return new Feature3CompositionRoot().createFacade(f1, f2);
                });
        lifecycleRef.set(lifecycle);

        assertThrows(IllegalStateException.class, () -> lifecycle.start(validF1Bundle(), emptyF2Stub()));
        assertEquals(0, composeCalls.get());
        assertEquals(LifecycleState.SHUT_DOWN, lifecycle.getState());
        assertThrows(IllegalStateException.class, lifecycle::getAdvisoryFacade);
    }

    @Test
    void concurrentShutdownDuringCompositionClosesDiscardedFacadeAndNeverPublishes() throws Exception {
        CountDownLatch composeEntered = new CountDownLatch(1);
        CountDownLatch allowComposeFinish = new CountDownLatch(1);
        AtomicReference<AdvisoryFacade> discardedFacadeRef = new AtomicReference<>();

        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                countingPurgeService(new AtomicInteger()),
                summary -> { },
                (f1, f2) -> {
                    composeEntered.countDown();
                    awaitLatch(allowComposeFinish);
                    AdvisoryFacade created = new Feature3CompositionRoot().createFacade(f1, f2);
                    discardedFacadeRef.set(created);
                    return created;
                });

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<Throwable> startupFuture = pool.submit(() -> assertThrows(
                    IllegalStateException.class, () -> lifecycle.start(validF1Bundle(), emptyF2Stub())));
            assertTrue(composeEntered.await(5, TimeUnit.SECONDS));

            lifecycle.shutdown();
            allowComposeFinish.countDown();

            assertNotNull(startupFuture.get(5, TimeUnit.SECONDS));
            assertEquals(LifecycleState.SHUT_DOWN, lifecycle.getState());
            assertThrows(IllegalStateException.class, lifecycle::getAdvisoryFacade);
            // Discarded facade must have been permanently shut down.
            assertNotNull(discardedFacadeRef.get());
            assertThrows(IllegalStateException.class, () -> discardedFacadeRef.get().startGuidanceSession());
        } finally {
            allowComposeFinish.countDown();
            pool.shutdownNow();
        }
    }

    // ==================== 5. Failed Startup & Precedence ====================

    @Test
    void unexpectedRuntimeExceptionFromPurgePropagatesAndEntersTerminalFailedState() {
        RuntimeException boom = new IllegalStateException("Unexpected purge bug");
        RetentionPurgeService failingPurge = new RetentionPurgeService(
                tempDir.resolve("ai_log.txt"),
                new ConversationHistoryStore(tempDir.resolve("history.txt"), FIXED_CLOCK),
                new RejectedRequestLogger(tempDir.resolve("rejected.txt"), FIXED_CLOCK),
                FIXED_CLOCK) {
            @Override
            public PurgeSummary runStartupPurge() {
                throw boom;
            }
        };

        AtomicInteger reporterCalls = new AtomicInteger(0);
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                failingPurge,
                summary -> reporterCalls.incrementAndGet(),
                (f1, f2) -> new Feature3CompositionRoot().createFacade(f1, f2));

        RuntimeException thrown = assertThrows(
                RuntimeException.class, () -> lifecycle.start(validF1Bundle(), emptyF2Stub()));
        assertSame(boom, thrown);
        assertEquals(0, reporterCalls.get());
        assertEquals(LifecycleState.FAILED, lifecycle.getState());
        assertNull(lifecycle.getLastPurgeSummary());
        assertThrows(IllegalStateException.class, lifecycle::getAdvisoryFacade);
        assertThrows(IllegalStateException.class, () -> lifecycle.start(validF1Bundle(), emptyF2Stub()));

        // shutdown() on terminal FAILED is a safe no-op keeping FAILED.
        lifecycle.shutdown();
        assertEquals(LifecycleState.FAILED, lifecycle.getState());
    }

    @Test
    void nullPurgeSummaryEntersTerminalFailedState() {
        RetentionPurgeService nullPurge = new RetentionPurgeService(
                tempDir.resolve("ai_log.txt"),
                new ConversationHistoryStore(tempDir.resolve("history.txt"), FIXED_CLOCK),
                new RejectedRequestLogger(tempDir.resolve("rejected.txt"), FIXED_CLOCK),
                FIXED_CLOCK) {
            @Override
            public PurgeSummary runStartupPurge() {
                return null;
            }
        };

        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                nullPurge,
                summary -> { },
                (f1, f2) -> new Feature3CompositionRoot().createFacade(f1, f2));

        assertThrows(IllegalStateException.class, () -> lifecycle.start(validF1Bundle(), emptyF2Stub()));
        assertEquals(LifecycleState.FAILED, lifecycle.getState());
        assertNull(lifecycle.getLastPurgeSummary());
        assertThrows(IllegalStateException.class, lifecycle::getAdvisoryFacade);
    }

    @Test
    void compositionFailureAndNullFacadeEnterTerminalFailedState() {
        RuntimeException wireBoom = new IllegalStateException("Composition failure");
        Feature3ApplicationLifecycle throwingLifecycle = new Feature3ApplicationLifecycle(
                countingPurgeService(new AtomicInteger()),
                summary -> { },
                (f1, f2) -> {
                    throw wireBoom;
                });

        RuntimeException thrown = assertThrows(
                RuntimeException.class, () -> throwingLifecycle.start(validF1Bundle(), emptyF2Stub()));
        assertSame(wireBoom, thrown);
        assertEquals(LifecycleState.FAILED, throwingLifecycle.getState());
        assertThrows(IllegalStateException.class, throwingLifecycle::getAdvisoryFacade);
        assertThrows(IllegalStateException.class, () -> throwingLifecycle.start(validF1Bundle(), emptyF2Stub()));
        throwingLifecycle.shutdown();
        assertEquals(LifecycleState.FAILED, throwingLifecycle.getState());

        Feature3ApplicationLifecycle nullFacadeLifecycle = new Feature3ApplicationLifecycle(
                countingPurgeService(new AtomicInteger()),
                summary -> { },
                (f1, f2) -> null);

        assertThrows(IllegalStateException.class, () -> nullFacadeLifecycle.start(validF1Bundle(), emptyF2Stub()));
        assertEquals(LifecycleState.FAILED, nullFacadeLifecycle.getState());
        assertThrows(IllegalStateException.class, nullFacadeLifecycle::getAdvisoryFacade);
    }

    @Test
    void unexpectedStartupFailureTakesPrecedenceOverConcurrentShutdown() throws Exception {
        // Case A: purge throws unexpected RuntimeException after concurrent shutdown() was requested.
        CountDownLatch purgeEntered = new CountDownLatch(1);
        CountDownLatch allowPurgeThrow = new CountDownLatch(1);
        RuntimeException purgeBoom = new IllegalStateException("Purge crash during shutdown");

        RetentionPurgeService crashingPurge = new RetentionPurgeService(
                tempDir.resolve("ai_log_a.txt"),
                new ConversationHistoryStore(tempDir.resolve("history_a.txt"), FIXED_CLOCK),
                new RejectedRequestLogger(tempDir.resolve("rejected_a.txt"), FIXED_CLOCK),
                FIXED_CLOCK) {
            @Override
            public PurgeSummary runStartupPurge() {
                purgeEntered.countDown();
                awaitLatch(allowPurgeThrow);
                throw purgeBoom;
            }
        };

        Feature3ApplicationLifecycle purgeLifecycle = new Feature3ApplicationLifecycle(
                crashingPurge,
                summary -> { },
                (f1, f2) -> new Feature3CompositionRoot().createFacade(f1, f2));

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<Throwable> fA = pool.submit(() -> assertThrows(
                    RuntimeException.class, () -> purgeLifecycle.start(validF1Bundle(), emptyF2Stub())));
            assertTrue(purgeEntered.await(5, TimeUnit.SECONDS));
            purgeLifecycle.shutdown();
            allowPurgeThrow.countDown();
            assertSame(purgeBoom, fA.get(5, TimeUnit.SECONDS));
            assertEquals(LifecycleState.FAILED, purgeLifecycle.getState());
            purgeLifecycle.shutdown();
            assertEquals(LifecycleState.FAILED, purgeLifecycle.getState());

            // Case B: composition throws unexpected RuntimeException after concurrent shutdown() was requested.
            CountDownLatch composeEntered = new CountDownLatch(1);
            CountDownLatch allowComposeThrow = new CountDownLatch(1);
            RuntimeException composeBoom = new IllegalStateException("Compose crash during shutdown");

            Feature3ApplicationLifecycle composeLifecycle = new Feature3ApplicationLifecycle(
                    countingPurgeService(new AtomicInteger()),
                    summary -> { },
                    (f1, f2) -> {
                        composeEntered.countDown();
                        awaitLatch(allowComposeThrow);
                        throw composeBoom;
                    });

            Future<Throwable> fB = pool.submit(() -> assertThrows(
                    RuntimeException.class, () -> composeLifecycle.start(validF1Bundle(), emptyF2Stub())));
            assertTrue(composeEntered.await(5, TimeUnit.SECONDS));
            composeLifecycle.shutdown();
            allowComposeThrow.countDown();
            assertSame(composeBoom, fB.get(5, TimeUnit.SECONDS));
            assertEquals(LifecycleState.FAILED, composeLifecycle.getState());
            composeLifecycle.shutdown();
            assertEquals(LifecycleState.FAILED, composeLifecycle.getState());
        } finally {
            allowPurgeThrow.countDown();
            pool.shutdownNow();
        }
    }

    // ==================== 6. Non-Fatal Purge Summary Outcomes (CF-10) ====================

    @Test
    void perFilePurgeFailuresReportedInSummaryWithoutAbortingStartup() throws Exception {
        Path aiLog = tempDir.resolve("corrupt_ai_log.txt");
        Files.writeString(aiLog, "corrupt leading line without timestamp\n", StandardCharsets.UTF_8);

        Path historyLog = tempDir.resolve("valid_history.txt");
        Instant old31Days = NOW.minusSeconds(31L * 24 * 3600);
        TxtRecordCodec.writeLines(historyLog, new String[] {
                TxtRecordCodec.encodeHeader("F3_CONVERSATION_HISTORY", 1),
                TxtRecordCodec.encodeRecord(new String[] { old31Days.toString(), "s1", "q", "r" })
        });

        Path rejectedLog = tempDir.resolve("valid_rejected.txt");
        TxtRecordCodec.writeLines(rejectedLog, new String[] {
                TxtRecordCodec.encodeHeader("F3_REJECTED_REQUESTS", 1),
                TxtRecordCodec.encodeRecord(new String[] { NOW.toString(), "REJECTED_NON_SCOPE_REQUEST", "NON_SSBT_TOPIC", "1.0" })
        });

        RetentionPurgeService purge = new RetentionPurgeService(
                aiLog,
                new ConversationHistoryStore(historyLog, FIXED_CLOCK),
                new RejectedRequestLogger(rejectedLog, FIXED_CLOCK),
                FIXED_CLOCK);

        AtomicReference<RetentionPurgeService.PurgeSummary> reported = new AtomicReference<>();
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                purge,
                reported::set,
                (f1, f2) -> new Feature3CompositionRoot().createFacade(f1, f2));

        StartupResult result = lifecycle.start(validF1Bundle(), emptyF2Stub());
        assertEquals(LifecycleState.RUNNING, result.state());
        assertFalse(result.allPurgesSucceeded());
        assertFalse(result.purgeSummary().aiLogSucceeded());
        assertNotNull(result.purgeSummary().aiLogError());
        assertTrue(result.purgeSummary().conversationHistorySucceeded());
        assertEquals(1, result.purgeSummary().conversationEntriesRemoved());
        assertTrue(result.purgeSummary().rejectedRequestsSucceeded());
        assertEquals(result.purgeSummary(), reported.get());
        assertFalse(Files.exists(historyLog));
        assertNotNull(lifecycle.getAdvisoryFacade());

        // Reporter RuntimeException must be isolated without aborting core startup (CF-10).
        Feature3ApplicationLifecycle badReporterLifecycle = new Feature3ApplicationLifecycle(
                countingPurgeService(new AtomicInteger()),
                summary -> {
                    throw new RuntimeException("Reporter failed");
                },
                (f1, f2) -> new Feature3CompositionRoot().createFacade(f1, f2));
        StartupResult recovered = badReporterLifecycle.start(validF1Bundle(), emptyF2Stub());
        assertEquals(LifecycleState.RUNNING, recovered.state());
        assertNotNull(badReporterLifecycle.getAdvisoryFacade());
    }

    // ==================== 7. Facade Publication & Idempotent Shutdown ====================

    @Test
    void startupResultOmitsFacadeAndLifecycleIsSolePublicationPoint() {
        for (RecordComponent component : StartupResult.class.getRecordComponents()) {
            assertFalse(AdvisoryFacade.class.isAssignableFrom(component.getType()),
                    "StartupResult must not carry AdvisoryFacade directly");
        }
        for (Method method : StartupResult.class.getMethods()) {
            assertFalse(AdvisoryFacade.class.isAssignableFrom(method.getReturnType()),
                    "StartupResult must not return AdvisoryFacade via " + method.getName());
        }

        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                countingPurgeService(new AtomicInteger()),
                summary -> { },
                (f1, f2) -> new Feature3CompositionRoot().createFacade(f1, f2));

        assertThrows(IllegalStateException.class, lifecycle::getAdvisoryFacade);
        lifecycle.start(validF1Bundle(), emptyF2Stub());
        assertNotNull(lifecycle.getAdvisoryFacade());

        lifecycle.shutdown();
        assertEquals(LifecycleState.SHUT_DOWN, lifecycle.getState());
        assertThrows(IllegalStateException.class, lifecycle::getAdvisoryFacade);
    }

    @Test
    void shutdownBeforeStartAndRepeatedShutdownAreIdempotent() {
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                countingPurgeService(new AtomicInteger()),
                summary -> { },
                (f1, f2) -> new Feature3CompositionRoot().createFacade(f1, f2));

        lifecycle.shutdown();
        assertEquals(LifecycleState.SHUT_DOWN, lifecycle.getState());
        lifecycle.shutdown();
        assertEquals(LifecycleState.SHUT_DOWN, lifecycle.getState());
        assertThrows(IllegalStateException.class, () -> lifecycle.start(validF1Bundle(), emptyF2Stub()));
        assertThrows(IllegalStateException.class, lifecycle::getAdvisoryFacade);
    }

    // ==================== 8. Terminal Session Shutdown & Retained Facade Reference ====================

    @Test
    void lifecycleShutdownClosesActiveSessionAndPreventsNewSessionsOnRetainedFacadeReference() {
        Path historyLog = tempDir.resolve("retained_history.txt");
        Path rejectedLog = tempDir.resolve("retained_rejected.txt");
        AtomicInteger aiCalls = new AtomicInteger(0);
        AdvisorySessionManager sessionManager = new AdvisorySessionManager();

        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                countingPurgeService(new AtomicInteger()),
                summary -> { },
                (f1, f2) -> buildFacadeWithGuidance(f1, f2,
                        new AdvisoryGuidanceService(
                                new RequestScopeClassifier(),
                                new RejectedRequestLogger(rejectedLog, FIXED_CLOCK),
                                sessionManager,
                                new AdvisoryPromptBuilder(),
                                prompt -> {
                                    aiCalls.incrementAndGet();
                                    return "Keep food spending under your monthly allocation.";
                                },
                                new ConversationHistoryStore(historyLog, FIXED_CLOCK))));

        lifecycle.start(validF1Bundle(), emptyF2Stub());
        AdvisoryFacade retainedFacade = lifecycle.getAdvisoryFacade();

        String s1 = retainedFacade.startGuidanceSession();
        AdvisoryGuidanceResult first = retainedFacade.requestGuidance(new AdvisoryGuidanceRequest(
                s1, "Why is my Budget Utilisation Ratio above 100%?", false, null, null));
        assertEquals(GuidanceOutcome.ANSWERED, first.outcome());
        assertEquals(1, aiCalls.get());

        lifecycle.shutdown();
        assertEquals(LifecycleState.SHUT_DOWN, lifecycle.getState());
        assertTrue(sessionManager.isShutDown());
        assertNull(sessionManager.getActiveSessionId());
        assertThrows(IllegalStateException.class, lifecycle::getAdvisoryFacade);

        // Retained reference fails closed for both old session and new session creation.
        assertThrows(AdvisoryValidationException.class, () -> retainedFacade.requestGuidance(
                new AdvisoryGuidanceRequest(s1, "Explain my Emergency Savings Coverage.", false, null, null)));
        assertThrows(IllegalStateException.class, retainedFacade::startGuidanceSession);
        assertEquals(1, aiCalls.get());

        // Repeated shutdown is idempotent.
        lifecycle.shutdown();
        assertEquals(LifecycleState.SHUT_DOWN, lifecycle.getState());
    }

    @Test
    void concurrentRetainedFacadeStartSessionDuringShutdownLinearizesCleanly() throws Exception {
        Path historyLog = tempDir.resolve("race_history.txt");
        Path rejectedLog = tempDir.resolve("race_rejected.txt");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int iteration = 0; iteration < 50; iteration++) {
                AdvisorySessionManager sessionManager = new AdvisorySessionManager();
                Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                        countingPurgeService(new AtomicInteger()),
                        summary -> { },
                        (f1, f2) -> buildFacadeWithGuidance(f1, f2,
                                new AdvisoryGuidanceService(
                                        new RequestScopeClassifier(),
                                        new RejectedRequestLogger(rejectedLog, FIXED_CLOCK),
                                        sessionManager,
                                        new AdvisoryPromptBuilder(),
                                        prompt -> "Unused reply",
                                        new ConversationHistoryStore(historyLog, FIXED_CLOCK))));

                lifecycle.start(validF1Bundle(), emptyF2Stub());
                AdvisoryFacade retainedFacade = lifecycle.getAdvisoryFacade();

                CountDownLatch ready = new CountDownLatch(2);
                CountDownLatch go = new CountDownLatch(1);

                Future<?> shutdownTask = pool.submit(() -> {
                    ready.countDown();
                    awaitLatch(go);
                    lifecycle.shutdown();
                });

                Future<String> startSessionTask = pool.submit(() -> {
                    ready.countDown();
                    awaitLatch(go);
                    try {
                        return retainedFacade.startGuidanceSession();
                    } catch (IllegalStateException expectedAfterShutdown) {
                        return null;
                    }
                });

                assertTrue(ready.await(5, TimeUnit.SECONDS));
                go.countDown();

                shutdownTask.get(5, TimeUnit.SECONDS);
                String racedSessionId = startSessionTask.get(5, TimeUnit.SECONDS);

                // Post-return invariants must hold regardless of which thread won the monitor.
                assertEquals(LifecycleState.SHUT_DOWN, lifecycle.getState());
                assertThrows(IllegalStateException.class, lifecycle::getAdvisoryFacade);
                assertTrue(sessionManager.isShutDown());
                assertNull(sessionManager.getActiveSessionId());
                assertThrows(IllegalStateException.class, retainedFacade::startGuidanceSession);

                if (racedSessionId != null) {
                    // Session created before closeOnShutdown() must already be closed once shutdown() returns.
                    assertThrows(AdvisoryValidationException.class,
                            () -> sessionManager.requireActiveSession(racedSessionId));
                    assertThrows(AdvisoryValidationException.class,
                            () -> retainedFacade.requestGuidance(new AdvisoryGuidanceRequest(
                                    racedSessionId, "Explain my Budget Utilisation Ratio.", false, null, null)));
                }
            }
        } finally {
            pool.shutdownNow();
        }
    }

    // ==================== 9. In-Flight Guidance Commit-Boundary Tests ====================

    @Test
    void shutdownDuringInFlightAiTransportCompletesGracefullyWithConsistentHistoryAndClosedSession() throws Exception {
        Path configPath = tempDir.resolve("config.txt");
        Path aiLogPath = tempDir.resolve("inflight_ai_log.txt");
        Path historyPath = tempDir.resolve("inflight_history.txt");
        Path rejectedPath = tempDir.resolve("inflight_rejected.txt");
        Files.writeString(configPath, "ILMU_API_KEY=test-key\n", StandardCharsets.UTF_8);

        CountDownLatch httpEntered = new CountDownLatch(1);
        CountDownLatch allowHttpReply = new CountDownLatch(1);
        AtomicInteger httpCalls = new AtomicInteger(0);

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            httpCalls.incrementAndGet();
            httpEntered.countDown();
            awaitLatch(allowHttpReply);
            sendJson(exchange, 200,
                    "{\"choices\":[{\"message\":{\"content\":\"Review your food spending against your target budget.\"}}]}");
        });
        server.start();
        String endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions";

        AdvisorySessionManager sessionManager = new AdvisorySessionManager();
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            AIHelper helper = createHelper(endpoint, configPath, aiLogPath);
            Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                    new RetentionPurgeService(
                            aiLogPath,
                            new ConversationHistoryStore(historyPath, FIXED_CLOCK),
                            new RejectedRequestLogger(rejectedPath, FIXED_CLOCK),
                            FIXED_CLOCK),
                    summary -> { },
                    (f1, f2) -> buildFacadeWithGuidance(f1, f2,
                            new AdvisoryGuidanceService(
                                    new RequestScopeClassifier(),
                                    new RejectedRequestLogger(rejectedPath, FIXED_CLOCK),
                                    sessionManager,
                                    new AdvisoryPromptBuilder(),
                                    new AIHelperTransportAdapter(helper),
                                    new ConversationHistoryStore(historyPath, FIXED_CLOCK))));

            lifecycle.start(validF1Bundle(), emptyF2Stub());
            AdvisoryFacade facade = lifecycle.getAdvisoryFacade();
            String sessionId = facade.startGuidanceSession();

            Future<AdvisoryGuidanceResult> inFlight = pool.submit(() -> facade.requestGuidance(
                    new AdvisoryGuidanceRequest(
                            sessionId, "Why is my Budget Utilisation Ratio above 100%?", false, null, null)));

            assertTrue(httpEntered.await(5, TimeUnit.SECONDS));

            // Shutdown runs while AIHelper HTTP call is actively in flight.
            lifecycle.shutdown();
            assertEquals(LifecycleState.SHUT_DOWN, lifecycle.getState());
            assertTrue(sessionManager.isShutDown());
            assertNull(sessionManager.getActiveSessionId());
            assertThrows(IllegalStateException.class, lifecycle::getAdvisoryFacade);
            assertThrows(IllegalStateException.class, facade::startGuidanceSession);

            // Allow in-flight HTTP reply to complete.
            allowHttpReply.countDown();
            AdvisoryGuidanceResult result = inFlight.get(5, TimeUnit.SECONDS);

            assertEquals(GuidanceOutcome.ANSWERED, result.outcome());
            assertTrue(result.message().contains("food spending"));

            // Both ai_log.txt and f3_conversation_history.txt match the delivered answer.
            assertTrue(Files.readString(aiLogPath, StandardCharsets.UTF_8).contains("food spending"));
            String[] historyLines = TxtRecordCodec.readLines(historyPath);
            assertEquals(2, historyLines.length);
            assertTrue(historyLines[1].contains(sessionId));

            // Session remains permanently closed and empty; follow-up request fails closed with 0 AI/history writes.
            assertTrue(sessionManager.isShutDown());
            assertNull(sessionManager.getActiveSessionId());
            assertThrows(AdvisoryValidationException.class, () -> facade.requestGuidance(
                    new AdvisoryGuidanceRequest(
                            sessionId, "Explain my Emergency Savings Coverage.", false, null, null)));
            assertEquals(1, httpCalls.get());
            assertEquals(2, TxtRecordCodec.readLines(historyPath).length);
        } finally {
            allowHttpReply.countDown();
            pool.shutdownNow();
            server.stop(0);
        }
    }

    @Test
    void shutdownDuringAppendExchangeAfterCommitBoundaryCompletesGracefully() throws Exception {
        Path historyPath = tempDir.resolve("shutdown_append_history.txt");
        Path rejectedPath = tempDir.resolve("shutdown_append_rejected.txt");
        CountDownLatch appendEntered = new CountDownLatch(1);
        CountDownLatch allowAppendFinish = new CountDownLatch(1);

        ConversationHistoryStore pausingStore = new ConversationHistoryStore(historyPath, FIXED_CLOCK) {
            @Override
            public void appendExchange(String sessionId, String userQuery, String assistantReply)
                    throws IOException, PersistenceFormatException {
                appendEntered.countDown();
                awaitLatch(allowAppendFinish);
                super.appendExchange(sessionId, userQuery, assistantReply);
            }
        };

        AdvisorySessionManager sessionManager = new AdvisorySessionManager();
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                countingPurgeService(new AtomicInteger()),
                summary -> { },
                (f1, f2) -> buildFacadeWithGuidance(f1, f2,
                        new AdvisoryGuidanceService(
                                new RequestScopeClassifier(),
                                new RejectedRequestLogger(rejectedPath, FIXED_CLOCK),
                                sessionManager,
                                new AdvisoryPromptBuilder(),
                                prompt -> "Trim discretionary expenses.",
                                pausingStore)));

        lifecycle.start(validF1Bundle(), emptyF2Stub());
        AdvisoryFacade facade = lifecycle.getAdvisoryFacade();
        String s1 = facade.startGuidanceSession();

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<AdvisoryGuidanceResult> inFlight = pool.submit(() -> facade.requestGuidance(
                    new AdvisoryGuidanceRequest(s1, "How can I lower my Budget Utilisation Ratio?", false, null, null)));
            assertTrue(appendEntered.await(5, TimeUnit.SECONDS));

            lifecycle.shutdown();
            allowAppendFinish.countDown();

            AdvisoryGuidanceResult result = inFlight.get(5, TimeUnit.SECONDS);
            assertEquals(GuidanceOutcome.ANSWERED, result.outcome());
            assertEquals(2, TxtRecordCodec.readLines(historyPath).length);
            assertTrue(sessionManager.isShutDown());
            assertNull(sessionManager.getActiveSessionId());
        } finally {
            allowAppendFinish.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void shutdownBeforeInFlightRequestReachesTransportFailsClosedWithZeroHistoryOrAiWrite() {
        Path historyPath = tempDir.resolve("pre_shutdown_history.txt");
        Path rejectedPath = tempDir.resolve("pre_shutdown_rejected.txt");
        AtomicInteger transportCalls = new AtomicInteger(0);

        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                countingPurgeService(new AtomicInteger()),
                summary -> { },
                (f1, f2) -> buildFacadeWithGuidance(f1, f2,
                        new AdvisoryGuidanceService(
                                new RequestScopeClassifier(),
                                new RejectedRequestLogger(rejectedPath, FIXED_CLOCK),
                                new AdvisorySessionManager(),
                                new AdvisoryPromptBuilder(),
                                prompt -> {
                                    transportCalls.incrementAndGet();
                                    return "Should never run";
                                },
                                new ConversationHistoryStore(historyPath, FIXED_CLOCK))));

        lifecycle.start(validF1Bundle(), emptyF2Stub());
        AdvisoryFacade facade = lifecycle.getAdvisoryFacade();
        String s1 = facade.startGuidanceSession();

        lifecycle.shutdown();
        assertThrows(AdvisoryValidationException.class, () -> facade.requestGuidance(
                new AdvisoryGuidanceRequest(s1, "Why is my Budget Utilisation Ratio high?", false, null, null)));
        assertEquals(0, transportCalls.get());
        assertFalse(Files.exists(historyPath));
    }

    @Test
    void explicitEndSessionBeforeCommitBoundaryFailsClosedWithoutPersistingHistory() throws Exception {
        Path historyPath = tempDir.resolve("end_before_commit_history.txt");
        Path rejectedPath = tempDir.resolve("end_before_commit_rejected.txt");
        CountDownLatch transportEntered = new CountDownLatch(1);
        CountDownLatch allowReply = new CountDownLatch(1);

        AdvisorySessionManager sessionManager = new AdvisorySessionManager();
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                countingPurgeService(new AtomicInteger()),
                summary -> { },
                (f1, f2) -> buildFacadeWithGuidance(f1, f2,
                        new AdvisoryGuidanceService(
                                new RequestScopeClassifier(),
                                new RejectedRequestLogger(rejectedPath, FIXED_CLOCK),
                                sessionManager,
                                new AdvisoryPromptBuilder(),
                                prompt -> {
                                    transportEntered.countDown();
                                    awaitLatch(allowReply);
                                    return "Reply arriving after explicit session end.";
                                },
                                new ConversationHistoryStore(historyPath, FIXED_CLOCK))));

        lifecycle.start(validF1Bundle(), emptyF2Stub());
        AdvisoryFacade facade = lifecycle.getAdvisoryFacade();
        String s1 = facade.startGuidanceSession();

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<Throwable> inFlight = pool.submit(() -> assertThrows(
                    AdvisoryValidationException.class,
                    () -> facade.requestGuidance(new AdvisoryGuidanceRequest(
                            s1, "How does Emergency Savings Coverage work?", false, null, null))));
            assertTrue(transportEntered.await(5, TimeUnit.SECONDS));

            // User explicitly ends s1 before commit boundary.
            facade.endGuidanceSession(s1);
            allowReply.countDown();

            assertNotNull(inFlight.get(5, TimeUnit.SECONDS));
            assertFalse(Files.exists(historyPath));
            assertNull(sessionManager.getActiveSessionId());
            assertFalse(sessionManager.isShutDown());
        } finally {
            allowReply.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void sessionReplacementBeforeCommitBoundaryFailsClosedWithoutPersistingHistoryOrContaminatingNewSession()
            throws Exception {
        Path historyPath = tempDir.resolve("replace_before_commit_history.txt");
        Path rejectedPath = tempDir.resolve("replace_before_commit_rejected.txt");
        CountDownLatch transportEntered = new CountDownLatch(1);
        CountDownLatch allowReply = new CountDownLatch(1);
        AtomicReference<String> secondSessionPrompt = new AtomicReference<>();

        AdvisorySessionManager sessionManager = new AdvisorySessionManager();
        AiTransportPort transport = prompt -> {
            if (prompt.contains("UNIQUE_S1_MARKER")) {
                transportEntered.countDown();
                awaitLatch(allowReply);
                return "UNIQUE_S1_REPLY";
            }
            secondSessionPrompt.set(prompt);
            return "Fresh answer for s2.";
        };

        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                countingPurgeService(new AtomicInteger()),
                summary -> { },
                (f1, f2) -> buildFacadeWithGuidance(f1, f2,
                        new AdvisoryGuidanceService(
                                new RequestScopeClassifier(),
                                new RejectedRequestLogger(rejectedPath, FIXED_CLOCK),
                                sessionManager,
                                new AdvisoryPromptBuilder(),
                                transport,
                                new ConversationHistoryStore(historyPath, FIXED_CLOCK))));

        lifecycle.start(validF1Bundle(), emptyF2Stub());
        AdvisoryFacade facade = lifecycle.getAdvisoryFacade();
        String s1 = facade.startGuidanceSession();

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<Throwable> inFlight = pool.submit(() -> assertThrows(
                    AdvisoryValidationException.class,
                    () -> facade.requestGuidance(new AdvisoryGuidanceRequest(
                            s1, "Explain my Budget Utilisation Ratio UNIQUE_S1_MARKER.", false, null, null))));
            assertTrue(transportEntered.await(5, TimeUnit.SECONDS));

            String s2 = facade.startGuidanceSession();
            allowReply.countDown();

            assertNotNull(inFlight.get(5, TimeUnit.SECONDS));
            assertFalse(Files.exists(historyPath));
            assertEquals(s2, sessionManager.getActiveSessionId());
            assertEquals(0, sessionManager.snapshotBoundedHistory(s2).length);

            AdvisoryGuidanceResult s2Result = facade.requestGuidance(new AdvisoryGuidanceRequest(
                    s2, "Explain how Emergency Savings Coverage is calculated.", false, null, null));
            assertEquals(GuidanceOutcome.ANSWERED, s2Result.outcome());
            assertFalse(secondSessionPrompt.get().contains("UNIQUE_S1_MARKER"));
            assertFalse(secondSessionPrompt.get().contains("UNIQUE_S1_REPLY"));
        } finally {
            allowReply.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void explicitEndSessionAfterCommitBoundaryReturnsAnsweredWithoutMutatingClosedSession() throws Exception {
        Path historyPath = tempDir.resolve("end_after_commit_history.txt");
        Path rejectedPath = tempDir.resolve("end_after_commit_rejected.txt");
        CountDownLatch appendEntered = new CountDownLatch(1);
        CountDownLatch allowAppendFinish = new CountDownLatch(1);

        ConversationHistoryStore pausingStore = new ConversationHistoryStore(historyPath, FIXED_CLOCK) {
            @Override
            public void appendExchange(String sessionId, String userQuery, String assistantReply)
                    throws IOException, PersistenceFormatException {
                appendEntered.countDown();
                awaitLatch(allowAppendFinish);
                super.appendExchange(sessionId, userQuery, assistantReply);
            }
        };

        AdvisorySessionManager sessionManager = new AdvisorySessionManager();
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                countingPurgeService(new AtomicInteger()),
                summary -> { },
                (f1, f2) -> buildFacadeWithGuidance(f1, f2,
                        new AdvisoryGuidanceService(
                                new RequestScopeClassifier(),
                                new RejectedRequestLogger(rejectedPath, FIXED_CLOCK),
                                sessionManager,
                                new AdvisoryPromptBuilder(),
                                prompt -> "Committed answer before explicit session end.",
                                pausingStore)));

        lifecycle.start(validF1Bundle(), emptyF2Stub());
        AdvisoryFacade facade = lifecycle.getAdvisoryFacade();
        String s1 = facade.startGuidanceSession();

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<AdvisoryGuidanceResult> inFlight = pool.submit(() -> facade.requestGuidance(
                    new AdvisoryGuidanceRequest(s1, "Why is my Budget Utilisation Ratio high?", false, null, null)));
            assertTrue(appendEntered.await(5, TimeUnit.SECONDS));

            // User explicitly ends s1 AFTER commit boundary (during appendExchange).
            facade.endGuidanceSession(s1);
            allowAppendFinish.countDown();

            AdvisoryGuidanceResult result = inFlight.get(5, TimeUnit.SECONDS);
            assertEquals(GuidanceOutcome.ANSWERED, result.outcome());
            assertEquals(2, TxtRecordCodec.readLines(historyPath).length);
            assertNull(sessionManager.getActiveSessionId());
            assertThrows(AdvisoryValidationException.class, () -> facade.requestGuidance(
                    new AdvisoryGuidanceRequest(s1, "Follow-up on closed session.", false, null, null)));
        } finally {
            allowAppendFinish.countDown();
            pool.shutdownNow();
        }
    }

    @Test
    void sessionReplacementAfterCommitBoundaryReturnsAnsweredWithoutContaminatingReplacementSession()
            throws Exception {
        Path historyPath = tempDir.resolve("replace_after_commit_history.txt");
        Path rejectedPath = tempDir.resolve("replace_after_commit_rejected.txt");
        CountDownLatch appendEntered = new CountDownLatch(1);
        CountDownLatch allowAppendFinish = new CountDownLatch(1);
        AtomicReference<String> s2Prompt = new AtomicReference<>();

        ConversationHistoryStore pausingStore = new ConversationHistoryStore(historyPath, FIXED_CLOCK) {
            @Override
            public void appendExchange(String sessionId, String userQuery, String assistantReply)
                    throws IOException, PersistenceFormatException {
                if (userQuery.contains("COMMITTED_S1_MARKER")) {
                    appendEntered.countDown();
                    awaitLatch(allowAppendFinish);
                }
                super.appendExchange(sessionId, userQuery, assistantReply);
            }
        };

        AdvisorySessionManager sessionManager = new AdvisorySessionManager();
        AiTransportPort transport = prompt -> {
            if (prompt.contains("COMMITTED_S1_MARKER")) {
                return "COMMITTED_S1_REPLY";
            }
            s2Prompt.set(prompt);
            return "Isolated reply for s2.";
        };

        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                countingPurgeService(new AtomicInteger()),
                summary -> { },
                (f1, f2) -> buildFacadeWithGuidance(f1, f2,
                        new AdvisoryGuidanceService(
                                new RequestScopeClassifier(),
                                new RejectedRequestLogger(rejectedPath, FIXED_CLOCK),
                                sessionManager,
                                new AdvisoryPromptBuilder(),
                                transport,
                                pausingStore)));

        lifecycle.start(validF1Bundle(), emptyF2Stub());
        AdvisoryFacade facade = lifecycle.getAdvisoryFacade();
        String s1 = facade.startGuidanceSession();

        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<AdvisoryGuidanceResult> inFlight = pool.submit(() -> facade.requestGuidance(
                    new AdvisoryGuidanceRequest(
                            s1, "Explain my Budget Utilisation Ratio COMMITTED_S1_MARKER.", false, null, null)));
            assertTrue(appendEntered.await(5, TimeUnit.SECONDS));

            // Replacement session s2 starts AFTER s1 passed commit boundary.
            String s2 = facade.startGuidanceSession();
            allowAppendFinish.countDown();

            AdvisoryGuidanceResult s1Result = inFlight.get(5, TimeUnit.SECONDS);
            assertEquals(GuidanceOutcome.ANSWERED, s1Result.outcome());
            assertEquals(2, TxtRecordCodec.readLines(historyPath).length);
            assertEquals(s2, sessionManager.getActiveSessionId());
            assertEquals(0, sessionManager.snapshotBoundedHistory(s2).length);

            AdvisoryGuidanceResult s2Result = facade.requestGuidance(new AdvisoryGuidanceRequest(
                    s2, "Explain how Emergency Savings Coverage works.", false, null, null));
            assertEquals(GuidanceOutcome.ANSWERED, s2Result.outcome());
            assertFalse(s2Prompt.get().contains("COMMITTED_S1_MARKER"));
            assertFalse(s2Prompt.get().contains("COMMITTED_S1_REPLY"));
        } finally {
            allowAppendFinish.countDown();
            pool.shutdownNow();
        }
    }

    // ==================== 10. Structural Compliance ====================

    @Test
    void productionSourcesEnforceZeroJcfZeroGenericsZeroBackgroundThreadsAndNoShutdownHook() throws IOException {
        Path lifecycleSource = Path.of("src", "main", "java", "com", "errorocc8",
                "smartstudentbudgettracker", "advisor", "application",
                "Feature3ApplicationLifecycle.java");
        Path sessionManagerSource = Path.of("src", "main", "java", "com", "errorocc8",
                "smartstudentbudgettracker", "advisor", "ai",
                "AdvisorySessionManager.java");
        Path guidanceServiceSource = Path.of("src", "main", "java", "com", "errorocc8",
                "smartstudentbudgettracker", "advisor", "ai",
                "AdvisoryGuidanceService.java");

        Path[] sources = { lifecycleSource, sessionManagerSource, guidanceServiceSource };
        for (Path path : sources) {
            String src = Files.readString(path, StandardCharsets.UTF_8);
            assertFalse(src.contains("java.util.List"), path + " must not use java.util.List");
            assertFalse(src.contains("java.util.ArrayList"), path + " must not use ArrayList");
            assertFalse(src.contains("java.util.Map"), path + " must not use java.util.Map");
            assertFalse(src.contains("java.util.HashMap"), path + " must not use HashMap");
            assertFalse(src.contains("java.util.Set"), path + " must not use java.util.Set");
            assertFalse(src.contains("java.util.Collections"), path + " must not use Collections");
            assertFalse(src.contains("addShutdownHook"), path + " must not register JVM shutdown hooks");
            assertFalse(src.contains("ScheduledExecutorService"), path + " must not schedule background tasks");
            assertFalse(src.contains("java.util.Timer"), path + " must not use Timer");
            assertFalse(src.contains("new Thread"), path + " must not spawn background threads");
        }

        // Verify zero generics declarations/usages in Feature3ApplicationLifecycle.java
        String lifecycleText = Files.readString(lifecycleSource, StandardCharsets.UTF_8);
        String codeWithoutComments = stripComments(lifecycleText);
        assertFalse(codeWithoutComments.contains("<"), "Feature3ApplicationLifecycle.java must not use generics");
    }

    // ==================== Helpers ====================

    private RetentionPurgeService countingPurgeService(AtomicInteger counter) {
        return new RetentionPurgeService(
                tempDir.resolve("ai_" + System.nanoTime() + ".txt"),
                new ConversationHistoryStore(tempDir.resolve("hist_" + System.nanoTime() + ".txt"), FIXED_CLOCK),
                new RejectedRequestLogger(tempDir.resolve("rej_" + System.nanoTime() + ".txt"), FIXED_CLOCK),
                FIXED_CLOCK) {
            @Override
            public PurgeSummary runStartupPurge() {
                counter.incrementAndGet();
                return super.runStartupPurge();
            }
        };
    }

    private static AdvisoryFacade buildFacadeWithGuidance(
            Feature3CompositionRoot.F1AdapterServices f1Services,
            F2ReadAdapter f2Adapter,
            AdvisoryGuidanceService guidanceService) {
        F1EvidenceAdapter f1 = new F1EvidenceAdapter(
                f1Services.transactions(), f1Services.summaryService(),
                f1Services.accountBook(), f1Services.adjustments(),
                f1Services.savings(), f1Services.debtAccounts(),
                f1Services.debtCommitments(), f1Services.debtAllocations(),
                f1Services.payLaterInstallments(), f1Services.subscriptions());
        F2EvidenceAdapter f2 = new F2EvidenceAdapter(f2Adapter);
        return new AdvisoryFacade(new EvidenceAssembler(f1, f2), guidanceService);
    }

    private Feature3CompositionRoot.F1AdapterServices validF1Bundle() {
        OpeningBalance opening = new OpeningBalance(LocalDate.of(2026, 1, 1),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, new com.errorocc8.smartstudentbudgettracker
                        .model.SavingsTargetOpeningAllocation[0]);
        AccountBookService accountBook = new AccountBookService(opening);
        SavingsService savings = new SavingsService(new SavingsStore(),
                new SavingsFileStore(tempDir.resolve("savings.txt")),
                () -> "TEST-000001");
        FinancialAdjustmentService adjustments = new FinancialAdjustmentService(
                new FinancialAdjustmentStore(),
                new FinancialAdjustmentFileStore(tempDir.resolve("adjustments.txt")),
                () -> "TEST-000001", accountBook, savings);
        FinancialSummaryService summary = new FinancialSummaryService(accountBook, savings,
                () -> new com.errorocc8.smartstudentbudgettracker.model.FinancialAdjustment[0]);
        TransactionService transactions = new TransactionService(new TransactionStore(),
                new CategoryStore(), () -> "TEST-000001",
                new com.errorocc8.smartstudentbudgettracker.store.TransactionFileStore(
                        tempDir.resolve("transactions.txt")),
                accountBook,
                () -> new com.errorocc8.smartstudentbudgettracker.model.FinancialAdjustment[0],
                () -> new com.errorocc8.smartstudentbudgettracker.model.DebtPaymentAllocation[0]);
        return new Feature3CompositionRoot.F1AdapterServices(
                transactions, summary, accountBook, adjustments,
                null, null, null, null, null, null);
    }

    private static F2ReadAdapter emptyF2Stub() {
        return new F2ReadAdapter() {
            @Override
            public MonthlyBudgetInfo[] getMonthlyBudgets(String budgetPeriodId) {
                return new MonthlyBudgetInfo[0];
            }

            @Override
            public MonthlyBudgetInfo getMonthlyBudget(String budgetPeriodId, String categoryId) {
                return new MonthlyBudgetInfo(null, budgetPeriodId, categoryId, null, false, SourceStatus.UNAVAILABLE);
            }

            @Override
            public IncomeAllocationInfo[] getIncomeAllocations(String budgetPeriodId) {
                return new IncomeAllocationInfo[0];
            }

            @Override
            public IncomeAllocationInfo getIncomeAllocation(String budgetPeriodId, String categoryId) {
                return new IncomeAllocationInfo(null, budgetPeriodId, categoryId, null, null, null, SourceStatus.MISSING);
            }

            @Override
            public UtilisationInfo getUtilisation(String budgetPeriodId, String categoryId) {
                return new UtilisationInfo(budgetPeriodId, categoryId, null, null, null, null, null, null, false, false,
                        SourceStatus.UNAVAILABLE);
            }

            @Override
            public AggregateBURInfo getAggregateBUR(String budgetPeriodId) {
                return new AggregateBURInfo(budgetPeriodId, null, SourceStatus.INSUFFICIENT);
            }

            @Override
            public CategoryInfo[] getActiveBudgetCategories() {
                return new CategoryInfo[0];
            }

            @Override
            public String resolveBudgetCategory(String transactionCategoryId, LocalDate transactionDate) {
                return null;
            }

            @Override
            public String[] getTriggeredAlertIds(String budgetPeriodId) {
                return new String[0];
            }

            @Override
            public String getLatestRevisionId(String entityType, String entityId) {
                return null;
            }

            @Override
            public void addChangeListener(java.util.function.Consumer<ChangeNotification> listener) {
            }
        };
    }

    private static AIHelper createHelper(String endpoint, Path cfgPath, Path targetAiLogPath) throws Exception {
        Constructor<AIHelper> ctor = AIHelper.class.getDeclaredConstructor(
                String.class, String.class, Path.class, Path.class, int.class, int.class);
        ctor.setAccessible(true);
        return ctor.newInstance(endpoint, "ilmu-glm-5.3", cfgPath, targetAiLogPath, 2_000, 2_000);
    }

    private static void sendJson(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }

    private static void awaitLatch(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("Timed out waiting on test synchronization latch.");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrupted while waiting on test synchronization latch.", interrupted);
        }
    }

    private static String stripComments(String source) {
        String withoutBlockComments = source.replaceAll("/\\*.*?\\*/", "");
        return withoutBlockComments.replaceAll("(?s)/\\*.*?\\*/", "").replaceAll("//.*", "");
    }
}
