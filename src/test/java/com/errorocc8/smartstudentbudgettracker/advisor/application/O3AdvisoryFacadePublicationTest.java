package com.errorocc8.smartstudentbudgettracker.advisor.application;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Constructor;
import org.junit.jupiter.api.extension.ExtendWith;
import com.errorocc8.smartstudentbudgettracker.bootstrap.TestAppRootExtension;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.ai.AdvisoryGuidanceService;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.AdvisoryPromptBuilder;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.AdvisorySessionManager;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.ConversationHistoryStore;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.RejectedRequestLogger;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.RequestScopeClassifier;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.RetentionPurgeService;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentDomainResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.ContextualEvidence;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.IndicatorResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MetricResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MnriResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;
import com.errorocc8.smartstudentbudgettracker.advisor.exception.StateIntegrityException;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.F1EvidenceAdapter;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.F2EvidenceAdapter;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.IdCounterManager;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.AssessmentSnapshot;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.PersistedAssessmentRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.RelevantValues;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.model.DebtPaymentAllocation;
import com.errorocc8.smartstudentbudgettracker.model.FinancialAdjustment;
import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTarget;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTargetOpeningAllocation;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;
import com.errorocc8.smartstudentbudgettracker.service.AccountBookService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialAdjustmentService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialSummaryService;
import com.errorocc8.smartstudentbudgettracker.service.OpeningBalanceService;
import com.errorocc8.smartstudentbudgettracker.service.SavingsService;
import com.errorocc8.smartstudentbudgettracker.service.TransactionService;
import com.errorocc8.smartstudentbudgettracker.store.CategoryStore;
import com.errorocc8.smartstudentbudgettracker.store.FinancialAdjustmentFileStore;
import com.errorocc8.smartstudentbudgettracker.store.FinancialAdjustmentStore;
import com.errorocc8.smartstudentbudgettracker.store.OpeningBalanceFileStore;
import com.errorocc8.smartstudentbudgettracker.store.SavingsFileStore;
import com.errorocc8.smartstudentbudgettracker.store.SavingsStore;
import com.errorocc8.smartstudentbudgettracker.store.TransactionFileStore;
import com.errorocc8.smartstudentbudgettracker.store.TransactionStore;

/**
 * WP08-02-CORRECTION-02 Workstream B (owner decision O-3): focused verification
 * of {@link AdvisoryFacade#publishAssessment(FinancialAssessmentResult,
 * AssessmentSnapshot, String)}, production {@link Feature3ApplicationLifecycle}
 * delegation, lifecycle gating before startup and after shutdown, C-4
 * fail-closed behaviour, prepared C-4 integration seam verification, and
 * backward compatibility of existing constructors, reflection contracts,
 * assessment requests, and AI guidance operations.
 */
@ExtendWith(TestAppRootExtension.class)
class O3AdvisoryFacadePublicationTest {

    private static final Clock FIXED_CLOCK =
            Clock.fixed(Instant.parse("2026-12-08T04:00:00Z"), ZoneOffset.UTC);
    private static final YearMonth DECEMBER = YearMonth.of(2026, 12);
    private static final DataPeriod SINGLE_MONTH = new DataPeriod(DECEMBER, DECEMBER);
    private static final SourceReference[] ONE_SOURCE = {
            new SourceReference("SUM-001", "F1", "CURRENT")
    };

    @TempDir
    Path tempDir;

    private int seq;

    // ==================== 1. RUNNING Facade Surface & Encapsulation ====================

    @Test
    void runningProductionFacadeExposesPublishAssessmentAndHidesStorageInternals()
            throws Exception {
        Method publishMethod = AdvisoryFacade.class.getMethod(
                "publishAssessment",
                FinancialAssessmentResult.class,
                AssessmentSnapshot.class,
                String.class);
        assertTrue(Modifier.isPublic(publishMethod.getModifiers()));
        assertEquals(PersistedAssessmentRecord.class, publishMethod.getReturnType());

        // Public constructors and public methods on AdvisoryFacade must never expose
        // AssessmentTransactionCoordinator, repositories, WAL internals, IdCounterManager,
        // or AssessmentPersistenceStartupService directly to GUI callers (§3.6).
        for (Constructor<?> ctor : AdvisoryFacade.class.getConstructors()) {
            for (Class<?> param : ctor.getParameterTypes()) {
                assertNotForbiddenInternalType(param, "public constructor");
            }
        }
        for (Method method : AdvisoryFacade.class.getMethods()) {
            assertNotForbiddenInternalType(method.getReturnType(), method.getName());
            for (Class<?> param : method.getParameterTypes()) {
                assertNotForbiddenInternalType(param, method.getName());
            }
        }

        Path persistenceDir = nextSubDir("running_surface");
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                isolatedPurgeService("running_surface"),
                summary -> { },
                new AssessmentPersistenceStartupService(persistenceDir));
        lifecycle.start(validF1Bundle("running_surface"), emptyF2Stub());
        try {
            AdvisoryFacade facade = lifecycle.getAdvisoryFacade();
            assertNotNull(facade);
        } finally {
            lifecycle.shutdown();
        }
    }

    // ==================== 2. Exact Delegation to Lifecycle-Owned Startup Service ====================

    @Test
    void publicationDelegatesToExactLifecycleOwnedPersistenceStartupService() throws Exception {
        Path persistenceDir = nextSubDir("exact_delegation");
        AtomicInteger calls = new AtomicInteger();
        AtomicReference<FinancialAssessmentResult> capturedResult = new AtomicReference<>();
        AtomicReference<AssessmentSnapshot> capturedSnapshot = new AtomicReference<>();
        AtomicReference<String> capturedPurpose = new AtomicReference<>();
        FinancialAssessmentResult expectedResult = completeResult();
        AssessmentSnapshot expectedCandidate = candidateSnapshot();
        PersistedAssessmentRecord stubReturnedRecord = new PersistedAssessmentRecord(
                "F3ASM-000001", "F3SNP-000001", expectedResult);

        AssessmentPersistenceStartupService spyPersistenceService =
                new AssessmentPersistenceStartupService(persistenceDir) {
                    @Override
                    public PersistedAssessmentRecord publishAssessment(
                            FinancialAssessmentResult result,
                            AssessmentSnapshot candidateSnapshot,
                            String snapshotPurpose) {
                        assertTrue(isRecovered(),
                                "Lifecycle-owned persistence service must have completed startup recovery");
                        calls.incrementAndGet();
                        capturedResult.set(result);
                        capturedSnapshot.set(candidateSnapshot);
                        capturedPurpose.set(snapshotPurpose);
                        return stubReturnedRecord;
                    }
                };

        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                isolatedPurgeService("exact_delegation"),
                summary -> { },
                spyPersistenceService);
        lifecycle.start(validF1Bundle("exact_delegation"), emptyF2Stub());
        try {
            AdvisoryFacade facade = lifecycle.getAdvisoryFacade();
            PersistedAssessmentRecord actual = facade.publishAssessment(
                    expectedResult, expectedCandidate, "POST_ASSESSMENT");

            assertEquals(1, calls.get(),
                    "Facade must delegate exactly once to the lifecycle-owned persistence service");
            assertSame(expectedResult, capturedResult.get());
            assertSame(expectedCandidate, capturedSnapshot.get());
            assertEquals("POST_ASSESSMENT", capturedPurpose.get());
            assertSame(stubReturnedRecord, actual);
        } finally {
            lifecycle.shutdown();
        }
    }

    @Test
    void preparedC4IntegrationSeamPersistsAndReloadsThroughFacadeAndLifecycleInTempDir()
            throws Exception {
        Path persistenceDir = nextSubDir("prepared_c4_seam");
        IdCounterManager tempIdManager = new IdCounterManager(
                persistenceDir.resolve("id_counters.txt"),
                persistenceDir.resolve("id_counters.txt.lock"));
        tempIdManager.register("F3_ASSESSMENT", "F3ASM", 6);
        tempIdManager.register("F3_SNAPSHOT", "F3SNP", 6);
        try {
            InstallationState.write(persistenceDir.resolve("id_counters.txt"),
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }

        AssessmentPersistenceStartupService c4WiredService =
                new AssessmentPersistenceStartupService(
                        persistenceDir.resolve("f3_assessments.txt"),
                        persistenceDir.resolve("f3_assessment_snapshots.txt"),
                        persistenceDir.resolve("f3_assessment_journal.txt"),
                        persistenceDir.resolve("f3_assessment_journal.txt.lock"),
                        tempIdManager);

        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                isolatedPurgeService("prepared_c4_seam"),
                summary -> { },
                c4WiredService);
        lifecycle.start(validF1Bundle("prepared_c4_seam"), emptyF2Stub());
        String allocatedAssessmentId;
        String allocatedSnapshotId;
        try {
            AdvisoryFacade facade = lifecycle.getAdvisoryFacade();
            PersistedAssessmentRecord published = facade.publishAssessment(
                    completeResult(), candidateSnapshot(), "POST_ASSESSMENT");
            assertNotNull(published);
            allocatedAssessmentId = published.getAssessmentId();
            allocatedSnapshotId = published.getSnapshotId();
            assertTrue(allocatedAssessmentId.startsWith("F3ASM-"));
            assertTrue(allocatedSnapshotId.startsWith("F3SNP-"));

            PersistedAssessmentRecord[] visible = lifecycle.getPublishedAssessments();
            assertEquals(1, visible.length);
            assertEquals(allocatedAssessmentId, visible[0].getAssessmentId());
        } finally {
            lifecycle.shutdown();
        }

        // Fresh production lifecycle (read-only C-4-free recovery) recovers and publishes the record.
        Feature3ApplicationLifecycle restarted = new Feature3ApplicationLifecycle(
                isolatedPurgeService("prepared_c4_restart"),
                summary -> { },
                new AssessmentPersistenceStartupService(persistenceDir));
        restarted.start(validF1Bundle("prepared_c4_restart"), emptyF2Stub());
        try {
            PersistedAssessmentRecord reloaded =
                    restarted.findPublishedAssessmentById(allocatedAssessmentId);
            assertNotNull(reloaded);
            assertEquals(allocatedSnapshotId, reloaded.getSnapshotId());
            assertEquals(FhsStatus.ASSESSED, reloaded.getResult().getFhsStatus());
        } finally {
            restarted.shutdown();
        }
    }

    // ==================== 3. Null and Incomplete Assessment Rejection ====================

    @Test
    void nullAndIncompleteAssessmentResultsAreRejectedWithZeroDiskWrites() throws Exception {
        Path persistenceDir = nextSubDir("validation_rejection");
        AssessmentPersistenceStartupService persistenceService =
                new AssessmentPersistenceStartupService(persistenceDir);
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                isolatedPurgeService("validation_rejection"),
                summary -> { },
                persistenceService);
        lifecycle.start(validF1Bundle("validation_rejection"), emptyF2Stub());
        try {
            AdvisoryFacade facade = lifecycle.getAdvisoryFacade();

            assertThrows(IllegalArgumentException.class,
                    () -> facade.publishAssessment(null, candidateSnapshot(), "POST_ASSESSMENT"));
            assertThrows(IllegalArgumentException.class,
                    () -> facade.publishAssessment(completeResult(), null, "POST_ASSESSMENT"));
            assertThrows(IllegalArgumentException.class,
                    () -> facade.publishAssessment(
                            incompleteNotProducedResult(), candidateSnapshot(), "POST_ASSESSMENT"));

            assertEquals(0, lifecycle.getPublishedAssessments().length);
            assertFalse(Files.exists(persistenceService.getHistoryFile()));
            assertFalse(Files.exists(persistenceService.getSnapshotFile()));
            assertFalse(Files.exists(persistenceService.getJournalFile()));
        } finally {
            lifecycle.shutdown();
        }
    }

    // ==================== 4. Lifecycle Gating Before Startup and After Shutdown ====================

    @Test
    void callsBeforeStartupOrAfterShutdownOrOutsideLifecycleCannotBypassLifecycleGating()
            throws Exception {
        Path persistenceDir = nextSubDir("lifecycle_gating");
        AtomicInteger delegateInvocations = new AtomicInteger();
        AssessmentPersistenceStartupService trackingService =
                new AssessmentPersistenceStartupService(persistenceDir) {
                    @Override
                    public PersistedAssessmentRecord publishAssessment(
                            FinancialAssessmentResult result,
                            AssessmentSnapshot candidateSnapshot,
                            String snapshotPurpose) {
                        delegateInvocations.incrementAndGet();
                        return super.publishAssessment(result, candidateSnapshot, snapshotPurpose);
                    }
                };

        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                isolatedPurgeService("lifecycle_gating"),
                summary -> { },
                trackingService);

        // 1. Before startup: facade cannot be obtained.
        assertThrows(IllegalStateException.class, lifecycle::getAdvisoryFacade);

        // 2. Standalone composition root or public AdvisoryFacade constructors without
        //    Feature3ApplicationLifecycle startup recovery fail closed on publishAssessment.
        AdvisoryFacade standaloneComposed = new Feature3CompositionRoot()
                .createFacade(validF1Bundle("standalone_root"), emptyF2Stub());
        assertThrows(IllegalStateException.class,
                () -> standaloneComposed.publishAssessment(
                        completeResult(), candidateSnapshot(), "POST_ASSESSMENT"));

        // 3. Package-private facade wired directly to an unrecovered startup service
        //    fails closed with StateIntegrityException (cannot bypass startup recovery).
        AssessmentPersistenceStartupService unrecovered =
                new AssessmentPersistenceStartupService(nextSubDir("unrecovered"));
        AdvisoryFacade unrecoveredFacade = new AdvisoryFacade(
                buildAssembler("unrecovered"),
                new AdvisoryGuidanceService(),
                unrecovered);
        assertThrows(StateIntegrityException.class,
                () -> unrecoveredFacade.publishAssessment(
                        completeResult(), candidateSnapshot(), "POST_ASSESSMENT"));

        // 4. Start lifecycle -> retain facade reference -> shutdown lifecycle ->
        //    post-shutdown publishAssessment on retained reference MUST fail closed
        //    at the lifecycle gate without reaching persistenceStartupService.
        lifecycle.start(validF1Bundle("lifecycle_gating"), emptyF2Stub());
        AdvisoryFacade retainedFacade = lifecycle.getAdvisoryFacade();
        lifecycle.shutdown();

        assertThrows(IllegalStateException.class, lifecycle::getAdvisoryFacade);
        IllegalStateException postShutdownEx = assertThrows(
                IllegalStateException.class,
                () -> retainedFacade.publishAssessment(
                        completeResult(), candidateSnapshot(), "POST_ASSESSMENT"));
        assertTrue(postShutdownEx.getMessage().contains("SHUT_DOWN"),
                "Retained facade must report SHUT_DOWN lifecycle state");
        assertEquals(0, delegateInvocations.get(),
                "Post-shutdown retained facade call must not reach AssessmentPersistenceStartupService");
    }

    // ==================== 5. C-4 Fail-Closed Production Behaviour ====================

    @Test
    void c4UnresolvedPublicationFailsClosedThroughProductionFacadeWithNoPartialState()
            throws Exception {
        Path persistenceDir = nextSubDir("c4_fail_closed");
        AssessmentPersistenceStartupService persistenceService =
                new AssessmentPersistenceStartupService(persistenceDir);
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                isolatedPurgeService("c4_fail_closed"),
                summary -> { },
                persistenceService);
        lifecycle.start(validF1Bundle("c4_fail_closed"), emptyF2Stub());
        try {
            AdvisoryFacade facade = lifecycle.getAdvisoryFacade();
            IllegalStateException c4Blocked = assertThrows(
                    IllegalStateException.class,
                    () -> facade.publishAssessment(
                            completeResult(), candidateSnapshot(), "POST_ASSESSMENT"));
            assertTrue(c4Blocked.getMessage().contains("C-4"),
                    "C-4 dependency gate must be disclosed clearly through AdvisoryFacade");

            assertEquals(0, lifecycle.getPublishedAssessments().length);
            assertEquals(0, persistenceService.getPublishedAssessmentCount());
            assertEquals(0, persistenceService.getPublishedSnapshotCount());
            assertFalse(Files.exists(persistenceService.getHistoryFile()),
                    "No assessment history file may be created on C-4 rejection");
            assertFalse(Files.exists(persistenceService.getSnapshotFile()),
                    "No snapshot file may be created on C-4 rejection");
            assertFalse(Files.exists(persistenceService.getJournalFile()),
                    "No WAL journal file may be created on C-4 rejection");
            assertFalse(Files.exists(persistenceDir.resolve("id_counters.txt")),
                    "No id_counters.txt file may be touched or created");
        } finally {
            lifecycle.shutdown();
        }
    }

    // ==================== 6 & 7. Existing Operations & Constructor Compatibility ====================

    @Test
    void existingAssessmentGuidanceOperationsAndConstructorsRemainUnaffected()
            throws Exception {
        Path persistenceDir = nextSubDir("regression_ops");
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                isolatedPurgeService("regression_ops"),
                summary -> { },
                new AssessmentPersistenceStartupService(persistenceDir));
        lifecycle.start(validF1Bundle("regression_ops"), emptyF2Stub());
        try {
            AdvisoryFacade productionFacade = lifecycle.getAdvisoryFacade();

            // 1. Existing requestAssessment(...) works unchanged before and after a C-4-blocked publish.
            AdvisoryRequest assessmentRequest = new AdvisoryRequest(
                    SINGLE_MONTH, month -> "BPR-0001");
            AdvisoryResult beforePublish = productionFacade.requestAssessment(assessmentRequest);
            assertTrue(beforePublish.successful());
            assertNotNull(beforePublish.input());

            assertThrows(IllegalStateException.class,
                    () -> productionFacade.publishAssessment(
                            completeResult(), candidateSnapshot(), "POST_ASSESSMENT"));

            AdvisoryResult afterBlockedPublish = productionFacade.requestAssessment(assessmentRequest);
            assertTrue(afterBlockedPublish.successful());

            // 2. Guidance session start/end lifecycle works unchanged on production facade.
            String sessionId = productionFacade.startGuidanceSession();
            assertNotNull(sessionId);
            productionFacade.endGuidanceSession(sessionId);
        } finally {
            lifecycle.shutdown();
        }

        // 3. Existing 1-arg and 2-arg AdvisoryFacade constructors and stubbed AI guidance transport
        //    continue working identically.
        EvidenceAssembler assembler = buildAssembler("legacy_ctors");
        AdvisoryFacade oneArgFacade = new AdvisoryFacade(assembler);
        AdvisoryResult oneArgResult = oneArgFacade.requestAssessment(
                new AdvisoryRequest(SINGLE_MONTH, month -> "BPR-0001"));
        assertTrue(oneArgResult.successful());

        AdvisoryGuidanceService offlineGuidance = new AdvisoryGuidanceService(
                new RequestScopeClassifier(),
                new RejectedRequestLogger(tempDir.resolve("rej_legacy.txt"), FIXED_CLOCK),
                new AdvisorySessionManager(),
                new AdvisoryPromptBuilder(),
                prompt -> "Grounded explanation from stub transport.",
                new ConversationHistoryStore(tempDir.resolve("hist_legacy.txt"), FIXED_CLOCK));
        AdvisoryFacade twoArgFacade = new AdvisoryFacade(assembler, offlineGuidance);
        String activeSession = twoArgFacade.startGuidanceSession();
        AdvisoryGuidanceResult guidanceResult = twoArgFacade.requestGuidance(
                new AdvisoryGuidanceRequest(
                        activeSession,
                        "How does my emergency savings coverage affect my savings score?",
                        false,
                        null,
                        oneArgResult));
        assertEquals(GuidanceOutcome.ANSWERED, guidanceResult.outcome());
        twoArgFacade.endGuidanceSession(activeSession);
    }

    // ==================== Fixtures & Helpers ====================

    private static void assertNotForbiddenInternalType(Class<?> type, String location) {
        String name = type.getName();
        assertFalse(name.contains("AssessmentTransactionCoordinator"),
                "AdvisoryFacade must not expose AssessmentTransactionCoordinator via " + location);
        assertFalse(name.contains(".advisor.storage.repository."),
                "AdvisoryFacade must not expose storage repositories via " + location);
        assertFalse(name.contains(".advisor.storage.wal."),
                "AdvisoryFacade must not expose WAL internals via " + location);
        assertFalse(name.contains("IdCounterManager"),
                "AdvisoryFacade must not expose IdCounterManager via " + location);
        assertFalse(name.contains("AssessmentPersistenceStartupService"),
                "AdvisoryFacade public surface must not expose AssessmentPersistenceStartupService via "
                        + location);
    }

    private Path nextSubDir(String label) throws Exception {
        seq++;
        Path dir = tempDir.resolve(label + "_" + seq);
        Files.createDirectories(dir);
        return dir;
    }

    private RetentionPurgeService isolatedPurgeService(String label) {
        seq++;
        String tag = label + "_" + seq;
        return new RetentionPurgeService(
                tempDir.resolve("ai_" + tag + ".txt"),
                new ConversationHistoryStore(tempDir.resolve("hist_" + tag + ".txt"), FIXED_CLOCK),
                new RejectedRequestLogger(tempDir.resolve("rej_" + tag + ".txt"), FIXED_CLOCK),
                FIXED_CLOCK);
    }

    private EvidenceAssembler buildAssembler(String label) throws Exception {
        Feature3CompositionRoot.F1AdapterServices f1 = validF1Bundle(label);
        F1EvidenceAdapter f1Adapter = new F1EvidenceAdapter(
                f1.transactions(), f1.summaryService(), f1.accountBook(),
                f1.adjustments(), f1.savings(), f1.debtAccounts(),
                f1.debtCommitments(), f1.debtAllocations(),
                f1.payLaterInstallments(), f1.subscriptions());
        return new EvidenceAssembler(f1Adapter, new F2EvidenceAdapter(emptyF2Stub()));
    }

    private Feature3CompositionRoot.F1AdapterServices validF1Bundle(String label) throws Exception {
        seq++;
        String tag = label + "_" + seq;
        LocalDate today = LocalDate.of(2026, 12, 8);
        OpeningBalanceService openingSvc = new OpeningBalanceService(
                new OpeningBalanceFileStore(tempDir.resolve("opening_" + tag + ".txt")));
        openingSvc.initialize(
                new BigDecimal("500.00"),
                new BigDecimal("300.00"),
                new BigDecimal("100.00"),
                new BigDecimal("200.00"),
                new SavingsTargetOpeningAllocation[0]);
        AccountBookService accountBook = openingSvc.accountBookService();
        OpeningBalance opening = new OpeningBalance(
                today,
                new BigDecimal("500.00"),
                new BigDecimal("300.00"),
                new BigDecimal("100.00"),
                new BigDecimal("200.00"),
                new SavingsTargetOpeningAllocation[0]);
        SavingsService savings = new SavingsService(
                new SavingsStore(),
                new SavingsFileStore(tempDir.resolve("savings_" + tag + ".txt")),
                () -> "STG-0001");
        savings.initialize(opening, new SavingsTarget[0], true);
        FinancialAdjustmentService adjustments = new FinancialAdjustmentService(
                new FinancialAdjustmentStore(),
                new FinancialAdjustmentFileStore(tempDir.resolve("adj_" + tag + ".txt")),
                () -> "ADJ-0001",
                accountBook,
                savings);
        adjustments.initializeEmpty(true);
        FinancialSummaryService summary = new FinancialSummaryService(
                accountBook, savings, () -> new FinancialAdjustment[0]);
        TransactionService transactions = new TransactionService(
                new TransactionStore(),
                new CategoryStore(),
                () -> "TXN-0001",
                new TransactionFileStore(tempDir.resolve("txn_" + tag + ".txt")),
                accountBook,
                adjustments::getAll,
                () -> new DebtPaymentAllocation[0]);
        transactions.initializeEmpty(true);
        transactions.add(today, "Salary", new BigDecimal("1200.00"),
                TransactionType.INCOME, "STD-INCOME-PART-TIME-JOB",
                null, null, today);
        return new Feature3CompositionRoot.F1AdapterServices(
                transactions, summary, accountBook, adjustments, savings,
                null, null, null, null, null);
    }

    private static F2ReadAdapter emptyF2Stub() {
        return new F2ReadAdapter() {
            @Override
            public MonthlyBudgetInfo[] getMonthlyBudgets(String budgetPeriodId) {
                return new MonthlyBudgetInfo[0];
            }

            @Override
            public MonthlyBudgetInfo getMonthlyBudget(String budgetPeriodId, String categoryId) {
                return new MonthlyBudgetInfo(null, budgetPeriodId, categoryId, null, false,
                        SourceStatus.UNAVAILABLE);
            }

            @Override
            public IncomeAllocationInfo[] getIncomeAllocations(String budgetPeriodId) {
                return new IncomeAllocationInfo[0];
            }

            @Override
            public IncomeAllocationInfo getIncomeAllocation(
                    String budgetPeriodId, String categoryId) {
                return new IncomeAllocationInfo(null, budgetPeriodId, categoryId, null, null, null,
                        SourceStatus.MISSING);
            }

            @Override
            public UtilisationInfo getUtilisation(String budgetPeriodId, String categoryId) {
                return new UtilisationInfo(budgetPeriodId, categoryId, null, null, null, null,
                        null, null, false, false, SourceStatus.UNAVAILABLE);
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
            public String resolveBudgetCategory(
                    String transactionCategoryId, LocalDate transactionDate) {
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
            public void addChangeListener(
                    java.util.function.Consumer<ChangeNotification> listener) {
            }
        };
    }

    private static FinancialAssessmentResult completeResult() {
        AssessmentDomainResult[] domains = {
                domain(DomainCode.SPENDING, "37.04",
                        IndicatorResult.ofCalibrated(metric(IndicatorCode.ETIR, "63.50"),
                                new BigDecimal("37.04"), null),
                        IndicatorResult.ofContext(context(IndicatorCode.SPENDING_TREND))),
                domain(DomainCode.BUDGET, "90.00",
                        IndicatorResult.ofCalibrated(metric(IndicatorCode.BUR, "95.00"),
                                new BigDecimal("90.00"), null),
                        IndicatorResult.ofCalibrated(metric(IndicatorCode.BOF, "20.00"),
                                new BigDecimal("85.00"), null)),
                domain(DomainCode.SAVINGS, "100",
                        IndicatorResult.ofCalibrated(metric(IndicatorCode.ESC, "6.0"),
                                new BigDecimal("100"), null),
                        IndicatorResult.ofContext(context(IndicatorCode.ESA))),
                domain(DomainCode.DEBT, "90.00",
                        IndicatorResult.ofCalibrated(metric(IndicatorCode.DCRI, "15"),
                                new BigDecimal("100"), null),
                        IndicatorResult.ofCalibrated(metric(IndicatorCode.PAS, "80"),
                                new BigDecimal("80"), null),
                        IndicatorResult.ofCalibrated(metric(IndicatorCode.ODTI, "10.00"),
                                new BigDecimal("90.00"), null))
        };
        return new FinancialAssessmentResult(
                domains,
                new ContextualEvidence[] {
                        new ContextualEvidence(IndicatorCode.NCF, new BigDecimal("150.00"),
                                "Positive net cash flow.", AvailabilityStatus.AVAILABLE, ONE_SOURCE)
                },
                new BigDecimal("79.26"),
                FhsStatus.ASSESSED,
                "MRV-1.0",
                "SRV-1.0",
                "2026-12-08T04:00:00",
                ONE_SOURCE);
    }

    private static FinancialAssessmentResult incompleteNotProducedResult() {
        AssessmentDomainResult[] domains = {
                new AssessmentDomainResult(DomainCode.SPENDING,
                        new IndicatorResult[] {
                                IndicatorResult.ofCalibrated(metric(IndicatorCode.ETIR, "63.50"),
                                        null, "Required evidence missing."),
                                IndicatorResult.ofContext(context(IndicatorCode.SPENDING_TREND))
                        },
                        null, DomainStatus.INSUFFICIENT_DATA, "insufficient", null),
                new AssessmentDomainResult(DomainCode.BUDGET,
                        new IndicatorResult[] {
                                IndicatorResult.ofCalibrated(metric(IndicatorCode.BUR, "95.00"),
                                        null, "Required evidence missing."),
                                IndicatorResult.ofCalibrated(metric(IndicatorCode.BOF, "20.00"),
                                        null, "Required evidence missing.")
                        },
                        null, DomainStatus.INSUFFICIENT_DATA, "insufficient", null),
                new AssessmentDomainResult(DomainCode.SAVINGS,
                        new IndicatorResult[] {
                                IndicatorResult.ofCalibrated(metric(IndicatorCode.ESC, "6.0"),
                                        null, "Required evidence missing."),
                                IndicatorResult.ofContext(context(IndicatorCode.ESA))
                        },
                        null, DomainStatus.INSUFFICIENT_DATA, "insufficient", null),
                new AssessmentDomainResult(DomainCode.DEBT,
                        new IndicatorResult[] {
                                IndicatorResult.ofCalibrated(metric(IndicatorCode.DCRI, "15"),
                                        null, "Required evidence missing."),
                                IndicatorResult.ofCalibrated(metric(IndicatorCode.PAS, "80"),
                                        null, "Required evidence missing."),
                                IndicatorResult.ofCalibrated(metric(IndicatorCode.ODTI, "10.00"),
                                        null, "Required evidence missing.")
                        },
                        null, DomainStatus.INSUFFICIENT_DATA, "insufficient", null)
        };
        return new FinancialAssessmentResult(
                domains,
                new ContextualEvidence[] {
                        new ContextualEvidence(IndicatorCode.NCF, null,
                                "Insufficient cash-flow evidence.", AvailabilityStatus.INSUFFICIENT,
                                ONE_SOURCE)
                },
                null,
                FhsStatus.NOT_PRODUCED,
                "MRV-1.0",
                "SRV-1.0",
                "2026-12-08T04:00:00",
                ONE_SOURCE);
    }

    private static MetricResult metric(IndicatorCode indicator, String value) {
        return new MetricResult(indicator, new BigDecimal(value),
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
    }

    private static ContextualEvidence context(IndicatorCode indicator) {
        return new ContextualEvidence(indicator, null, "Context description.",
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
    }

    private static AssessmentDomainResult domain(
            DomainCode code, String score, IndicatorResult... indicators) {
        return new AssessmentDomainResult(code, indicators, new BigDecimal(score),
                DomainStatus.ASSESSED, "coverage", null);
    }

    private static AssessmentSnapshot candidateSnapshot() {
        RelevantValues.SpendingEvidence spending = new RelevantValues.SpendingEvidence(
                metric(IndicatorCode.ETIR, "63.50"),
                context(IndicatorCode.SPENDING_TREND));
        RelevantValues.BudgetEvidence budget = new RelevantValues.BudgetEvidence(
                metric(IndicatorCode.BUR, "95.00"),
                metric(IndicatorCode.BOF, "20.00"));
        RelevantValues.SavingsEvidence savings = new RelevantValues.SavingsEvidence(
                metric(IndicatorCode.ESC, "6.0"),
                new ContextualEvidence(IndicatorCode.ESA, new BigDecimal("80.00"),
                        "Savings at 80%.", AvailabilityStatus.AVAILABLE, ONE_SOURCE),
                new BigDecimal("800.00"),
                AvailabilityStatus.AVAILABLE);
        RelevantValues.DebtEvidence debt = new RelevantValues.DebtEvidence(
                metric(IndicatorCode.DCRI, "15.00"),
                metric(IndicatorCode.PAS, "80"),
                metric(IndicatorCode.ODTI, "10.00"),
                new MnriResult(new BigDecimal("1500.00"),
                        AvailabilityStatus.AVAILABLE, 4, "none", ONE_SOURCE));
        RelevantValues.StabilityEvidence stability = new RelevantValues.StabilityEvidence(
                new ContextualEvidence(IndicatorCode.NCF, new BigDecimal("150.00"),
                        "Positive.", AvailabilityStatus.AVAILABLE, ONE_SOURCE),
                new ContextualEvidence(IndicatorCode.ABC, new BigDecimal("3.0"),
                        "Three months.", AvailabilityStatus.AVAILABLE, ONE_SOURCE));
        RelevantValues relevantValues =
                new RelevantValues(spending, budget, savings, debt, stability);
        return new AssessmentSnapshot(
                "CANDIDATE-PENDING",
                AssessmentSnapshot.RECORD_TYPE_ASSESSMENT,
                new String[] { "SUM-001" },
                "2026-12-08T04:00:00",
                relevantValues,
                SINGLE_MONTH,
                "MRV-1.0",
                "CURRENT",
                ONE_SOURCE,
                "Post-scoring publication candidate",
                "PLACEHOLDER-ASSESSMENT");
    }
}
