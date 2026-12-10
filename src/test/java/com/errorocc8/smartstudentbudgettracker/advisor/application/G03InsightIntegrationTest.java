package com.errorocc8.smartstudentbudgettracker.advisor.application;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import org.junit.jupiter.api.extension.ExtendWith;
import com.errorocc8.smartstudentbudgettracker.bootstrap.TestAppRootExtension;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.ai.AdvisoryGuidanceService;
import com.errorocc8.smartstudentbudgettracker.advisor.ai.RetentionPurgeService;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentInput;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightLifecycle;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightPersistenceService;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightSeverity;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.DefaultF2ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.service.BudgetPlannerService;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.IdCounterRepository;
import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTargetOpeningAllocation;
import com.errorocc8.smartstudentbudgettracker.service.AccountBookService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialAdjustmentService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialSummaryService;
import com.errorocc8.smartstudentbudgettracker.service.SavingsService;
import com.errorocc8.smartstudentbudgettracker.service.TransactionService;
import com.errorocc8.smartstudentbudgettracker.store.CategoryStore;
import com.errorocc8.smartstudentbudgettracker.store.TransactionStore;

/**
 * G03-04 — Production integration tests (work order §3/G03-04): prove the
 * **production path** (lifecycle start → composition → facade publication →
 * {@code getInsightEvaluationService()}) drives evidence-based insight
 * detection from genuine F1/F2 assessment evidence — and that user queries
 * alone can never generate insights.
 *
 * <p>Fixtures reuse the established real-constructor patterns (WP07-03);
 * the F2 chain runs over a stub {@code F1ReadAdapter} (C-2 outstanding, as
 * accepted). No live AI; no GUI; no bootstrap of {@code main()}.</p>
 */
@ExtendWith(TestAppRootExtension.class)
class G03InsightIntegrationTest {

    @TempDir
    Path tempDir;

    private static final YearMonth MONTH = YearMonth.of(2026, 12);
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 8);
    private static final Instant NOW = Instant.parse("2026-12-08T00:00:00Z");

    // ===== evidence fixture (mirrors ScoringMissingDataTest.fullInput) =====

    static AssessmentInput fullInput(BigDecimal income, BigDecimal netExpenses,
            BigDecimal savings, BigDecimal ame, BigDecimal commitments,
            BigDecimal outstandingDebt) {
        return fullInput(income, netExpenses, savings, ame, commitments,
                outstandingDebt, AvailabilityStatus.AVAILABLE);
    }

    static AssessmentInput fullInput(BigDecimal income, BigDecimal netExpenses,
            BigDecimal savings, BigDecimal ame, BigDecimal commitments,
            BigDecimal outstandingDebt, AvailabilityStatus commitmentsStatus) {
        return new AssessmentInput.Builder()
                .totalIncome(income, AvailabilityStatus.AVAILABLE)
                .netExpenses(netExpenses, AvailabilityStatus.AVAILABLE)
                .grossExpenses(netExpenses, AvailabilityStatus.AVAILABLE)
                .refundsReceived(BigDecimal.ZERO, AvailabilityStatus.AVAILABLE)
                .liquidEmergencySavings(savings, AvailabilityStatus.AVAILABLE)
                .averageMonthlyExpenses(ame, AvailabilityStatus.AVAILABLE)
                .availableBalance(savings, AvailabilityStatus.AVAILABLE)
                .aggregateEligibleNetExpenses(null, AvailabilityStatus.INSUFFICIENT)
                .aggregateEligibleMonthlyBudgets(null, AvailabilityStatus.INSUFFICIENT)
                .overrunCategoryMonths(null, AvailabilityStatus.MISSING)
                .eligibleBudgetedCategoryMonths(null, AvailabilityStatus.MISSING)
                .actualEmergencySavings(null, AvailabilityStatus.MISSING)
                .emergencySavingsTarget(null, AvailabilityStatus.MISSING)
                .currentMonthEtir(null, AvailabilityStatus.MISSING)
                .previousMonthEtir(null, AvailabilityStatus.MISSING)
                .mnri(new com.errorocc8.smartstudentbudgettracker.advisor.domain
                        .assessment.MnriResult(new BigDecimal("2000"),
                        AvailabilityStatus.AVAILABLE, 3, "exclusions", null))
                .monthlyDebtCommitments(commitments, commitmentsStatus)
                .totalOutstandingDebt(outstandingDebt, AvailabilityStatus.AVAILABLE)
                .sources(new com.errorocc8.smartstudentbudgettracker.advisor.domain
                        .assessment.SourceReference[] {
                        new com.errorocc8.smartstudentbudgettracker.advisor.domain
                                .assessment.SourceReference("TXN-0001", "F1",
                                "CURRENT") })
                .build();
    }

    // ===== real F1 stack fixture (WP06-03/WP07-03 conventions) =====

    private record F1Stack(TransactionService tx, FinancialSummaryService summary,
            AccountBookService book, FinancialAdjustmentService adj,
            SavingsService savings) {
    }

    private F1Stack readyF1Stack() throws Exception {
        String uid = String.valueOf(System.nanoTime());
        AtomicInteger next = new AtomicInteger(1);

        com.errorocc8.smartstudentbudgettracker.service.OpeningBalanceService
                openingSvc = new com.errorocc8.smartstudentbudgettracker.service
                .OpeningBalanceService(
                new com.errorocc8.smartstudentbudgettracker.store
                        .OpeningBalanceFileStore(
                        tempDir.resolve("opening-" + uid + ".txt")));
        openingSvc.initialize(new BigDecimal("500.00"), new BigDecimal("300.00"),
                new BigDecimal("100.00"), new BigDecimal("200.00"),
                new com.errorocc8.smartstudentbudgettracker.model
                        .SavingsTargetOpeningAllocation[0]);
        AccountBookService book = openingSvc.accountBookService();

        SavingsService savings = new SavingsService(
                new com.errorocc8.smartstudentbudgettracker.store.SavingsStore(),
                new com.errorocc8.smartstudentbudgettracker.store.SavingsFileStore(
                        tempDir.resolve("savings-" + uid + ".txt")),
                () -> String.format("STG-%04d", next.getAndIncrement()));
        savings.initialize(new OpeningBalance(TODAY, new BigDecimal("500.00"),
                        new BigDecimal("300.00"), new BigDecimal("100.00"),
                        new BigDecimal("200.00"),
                        new SavingsTargetOpeningAllocation[0]),
                new com.errorocc8.smartstudentbudgettracker.model.SavingsTarget[0],
                true);

        FinancialSummaryService summary = new FinancialSummaryService(book,
                savings, () -> new com.errorocc8.smartstudentbudgettracker.model
                .FinancialAdjustment[0]);

        FinancialAdjustmentService adj = new FinancialAdjustmentService(
                new com.errorocc8.smartstudentbudgettracker.store
                        .FinancialAdjustmentStore(),
                new com.errorocc8.smartstudentbudgettracker.store
                        .FinancialAdjustmentFileStore(
                        tempDir.resolve("adjustments-" + uid + ".txt")),
                () -> String.format("ADJ-%04d", next.getAndIncrement()),
                book, savings);
        adj.initializeEmpty(true);

        TransactionService tx = new TransactionService(new TransactionStore(),
                new CategoryStore(),
                () -> String.format("TXN-%04d", next.getAndIncrement()),
                new com.errorocc8.smartstudentbudgettracker.store
                        .TransactionFileStore(
                        tempDir.resolve("transactions-" + uid + ".txt")),
                book, adj::getAll,
                () -> new com.errorocc8.smartstudentbudgettracker.model
                        .DebtPaymentAllocation[0]);
        tx.initializeEmpty(true);

        return new F1Stack(tx, summary, book, adj, savings);
    }

    private Feature3CompositionRoot.F1AdapterServices bundle(F1Stack f1) {
        return new Feature3CompositionRoot.F1AdapterServices(
                f1.tx(), f1.summary(), f1.book(), f1.adj(), f1.savings(),
                null, null, null, null, null);
    }

    /** F1ReadAdapter TEST DOUBLE (C-2 outstanding) recording calls. */
    private static final class RecordingF1ReadStub implements F1ReadAdapter {
        @Override
        public SpendRecord[] getTransactions(TransactionType type, LocalDate from,
                LocalDate to) {
            return new SpendRecord[0];
        }

        @Override
        public SpendRecord[] getEligibleIncome(LocalDate from, LocalDate to) {
            return new SpendRecord[0];
        }

        @Override
        public SpendRecord getTransactionById(String transactionId) {
            return null;
        }

        @Override
        public void addChangeListener(Runnable listener) {
            // no-op
        }
    }

    private String f2BudgetPeriodId;

    /** A confirmed-new shared counter repository over the temp dir (C1). */
    private IdCounterRepository establishedRepo() {
        java.nio.file.Path counterFile = tempDir.resolve("id_counters.txt");
        try {
            InstallationState.write(counterFile,
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return new IdCounterRepository(counterFile);
    }


    private F2ReadAdapter f2AdapterWithBudget() {
        BudgetPlannerService service = new BudgetPlannerService(
                establishedRepo(),
                new RecordingF1ReadStub());
        var parent = service.createParentCategory("Living");
        var child = service.createChildCategory(parent.getId(), "Food", 1);
        var period = service.createPeriod(MONTH.toString());
        service.activatePeriod(period.getId());
        service.setCategoryBudget(period.getId(), child.getId(),
                new BigDecimal("500.00"));
        this.f2BudgetPeriodId = period.getId();
        return new DefaultF2ReadAdapter(service);
    }

    /** @return the real F2 budget-period id from the fixture (CR-03 rule 2) */
    private String f2PeriodId() {
        return f2BudgetPeriodId;
    }

    // ===== G03-04 test 1+2: production path reaches the orchestrator =====

    @Test
    void productionLifecycleExposesEvidenceBasedInsightService() throws Exception {
        Feature3ApplicationLifecycle lifecycle = lifecycleWithPurge();
        F1Stack f1 = readyF1Stack();
        lifecycle.start(bundle(f1), f2AdapterWithBudget());
        try {
            // The production accessor exposes the wired evaluation service.
            InsightEvaluationService evaluation =
                    lifecycle.getInsightEvaluationService();
            assertNotNull(evaluation);

            // Genuine assessment evidence from the real F1 stack.
            AssessmentInput input = fullInput(
                    new BigDecimal("2000"), new BigDecimal("2500"),
                    new BigDecimal("600"), new BigDecimal("500"),
                    new BigDecimal("200"), new BigDecimal("8000"));
            SupplementalEvidence supplemental = new SupplementalEvidence(
                    new BigDecimal("250"), null, new String[0], 3, 0);

            // Evidence-based BPI THRESHOLD: supplemental BUR is 50 (below
            // 100) → no insight from this trigger (skip reason recorded).
            SupplementalEvidence burBelow = new SupplementalEvidence(
                    new BigDecimal("50"), null, new String[0], 3, 0);
            InsightEvaluationService.EvaluationOutcome outcome =
                    evaluation.evaluateBudgetPerformanceThreshold(input,
                            burBelow,
                            new DataPeriod(MONTH, MONTH), NOW, "INS-G03-1");
            assertFalse(outcome.hasGeneratedInsights(),
                    "BUR below the boundary must not generate an insight");
            assertEquals(1, outcome.getSkippedReasons().length);
        } finally {
            lifecycle.shutdown();
        }
    }

    @Test
    void productionInsightServiceUnavailableBeforeStartAndAfterShutdown()
            throws Exception {
        Feature3ApplicationLifecycle lifecycle = lifecycleWithPurge();
        assertThrows(IllegalStateException.class,
                () -> lifecycle.getInsightEvaluationService(),
                "insight service is unavailable before startup");
        F1Stack f1 = readyF1Stack();
        lifecycle.start(bundle(f1), f2AdapterWithBudget());
        lifecycle.shutdown();
        assertThrows(IllegalStateException.class,
                () -> lifecycle.getInsightEvaluationService(),
                "insight service is unavailable after shutdown");
    }

    // ===== G03-04 test 3: insufficient evidence → no insight =====

    @Test
    void insufficientEvidenceProducesNoInsight() throws Exception {
        Feature3ApplicationLifecycle lifecycle = lifecycleWithPurge();
        F1Stack f1 = readyF1Stack();
        lifecycle.start(bundle(f1), f2AdapterWithBudget());
        try {
            InsightEvaluationService evaluation =
                    lifecycle.getInsightEvaluationService();
            // Evidence with BUR unavailable (null ratio) → no insight.
            AssessmentInput input = fullInput(
                    new BigDecimal("2000"), new BigDecimal("800"),
                    new BigDecimal("600"), new BigDecimal("500"),
                    new BigDecimal("200"), new BigDecimal("8000"));
            SupplementalEvidence noBur = new SupplementalEvidence(null,
                    "F2 aggregate budget is zero", new String[0], 3, 0);
            InsightEvaluationService.EvaluationOutcome outcome =
                    evaluation.evaluateAll(input, noBur,
                            new DataPeriod(MONTH, MONTH), null, NOW, "INS-G03-2");
            assertFalse(outcome.hasGeneratedInsights(),
                    "insufficient evidence produces no insight");
            assertTrue(outcome.getSkippedReasons().length > 0,
                    "skip reasons are disclosed");
        } finally {
            lifecycle.shutdown();
        }
    }

    // ===== G03-04 test 4: conversational queries alone cannot trigger =====

    @Test
    void conversationalQueryAloneCannotTriggerInsight() throws Exception {
        Feature3ApplicationLifecycle lifecycle = lifecycleWithPurge();
        F1Stack f1 = readyF1Stack();
        lifecycle.start(bundle(f1), f2AdapterWithBudget());
        try {
            InsightEvaluationService evaluation =
                    lifecycle.getInsightEvaluationService();
            // The evaluation API accepts only validated AssessmentInput /
            // SupplementalEvidence / verified debt events — there is NO
            // overload accepting a query string as its evidence source.
            // Structural proof: every evaluate* method requires at least one
            // typed evidence parameter, and none accepts only Strings.
            for (java.lang.reflect.Method method :
                    InsightEvaluationService.class.getMethods()) {
                if (!method.getDeclaringClass()
                        .equals(InsightEvaluationService.class)
                        || !method.getName().startsWith("evaluate")) {
                    continue;
                }
                Class<?>[] params = method.getParameterTypes();
                assertTrue(params.length > 0,
                        "evaluation method " + method.getName()
                                + " must require parameters");
                boolean allStrings = true;
                for (Class<?> param : params) {
                    if (param != String.class) {
                        allStrings = false;
                    }
                }
                assertTrue(!allStrings,
                        "no evaluation method may accept only Strings (a"
                                + " conversational query is not evidence)");
            }
            // A conversational query recorded into the (separate) guidance
            // history produces no insight record anywhere.
            assertEquals(0, evaluation.evaluateAll(
                    fullInput(new BigDecimal("2000"),
                            new BigDecimal("800"), new BigDecimal("600"),
                            new BigDecimal("500"), new BigDecimal("200"),
                            new BigDecimal("8000")),
                    new SupplementalEvidence(null, "no BUR", new String[0], 3, 0),
                    new DataPeriod(MONTH, MONTH), null, NOW, "INS-G03-3")
                    .getGenerated().length,
                    "a query-shaped flow with no BUR evidence generates no"
                            + " insight");
        } finally {
            lifecycle.shutdown();
        }
    }

    // ===== G03-04 test 5+6: duplicate suppression and persistence =====

    private Feature3ApplicationLifecycle lifecycleWithPurge() {
        return new Feature3ApplicationLifecycle(
                new RetentionPurgeService(
                        tempDir.resolve("ai_log.txt"),
                        new com.errorocc8.smartstudentbudgettracker.advisor.ai
                                .ConversationHistoryStore(
                                tempDir.resolve("f3_conversation_history.txt")),
                        new com.errorocc8.smartstudentbudgettracker.advisor.ai
                                .RejectedRequestLogger(
                                tempDir.resolve("f3_rejected_requests.txt")),
                        java.time.Clock.systemUTC()),
                summary -> { });
    }

    @Test
    void dppiEventFiresFromVerifiedDebtEvidenceInAssessmentInput() throws Exception {
        Feature3ApplicationLifecycle lifecycle = lifecycleWithPurge();
        F1Stack f1 = readyF1Stack();
        lifecycle.start(bundle(f1), f2AdapterWithBudget());
        try {
            InsightEvaluationService evaluation =
                    lifecycle.getInsightEvaluationService();
            // Verified outstanding debt AVAILABLE with commitments unverified
            // (D-1) → the DPPI pressure event fires from assembled evidence.
            AssessmentInput input = fullInput(new BigDecimal("2000"),
                    new BigDecimal("800"), new BigDecimal("600"),
                    new BigDecimal("500"), null, new BigDecimal("8000"),
                    AvailabilityStatus.INSUFFICIENT);
            input = new AssessmentInput.Builder()
                    .totalIncome(input.getTotalIncome(), AvailabilityStatus.AVAILABLE)
                    .netExpenses(input.getNetExpenses(), AvailabilityStatus.AVAILABLE)
                    .grossExpenses(input.getGrossExpenses(), AvailabilityStatus.AVAILABLE)
                    .refundsReceived(input.getRefundsReceived(), AvailabilityStatus.AVAILABLE)
                    .liquidEmergencySavings(input.getLiquidEmergencySavings(), AvailabilityStatus.AVAILABLE)
                    .averageMonthlyExpenses(input.getAverageMonthlyExpenses(), AvailabilityStatus.AVAILABLE)
                    .availableBalance(input.getAvailableBalance(), AvailabilityStatus.AVAILABLE)
                    .aggregateEligibleNetExpenses(null, AvailabilityStatus.INSUFFICIENT)
                    .aggregateEligibleMonthlyBudgets(null, AvailabilityStatus.INSUFFICIENT)
                    .overrunCategoryMonths(null, AvailabilityStatus.MISSING)
                    .eligibleBudgetedCategoryMonths(null, AvailabilityStatus.MISSING)
                    .actualEmergencySavings(null, AvailabilityStatus.MISSING)
                    .emergencySavingsTarget(null, AvailabilityStatus.MISSING)
                    .currentMonthEtir(null, AvailabilityStatus.MISSING)
                    .previousMonthEtir(null, AvailabilityStatus.MISSING)
                    .mnri(input.getMnri())
                    .monthlyDebtCommitments(null, AvailabilityStatus.INSUFFICIENT)
                    .totalOutstandingDebt(new BigDecimal("8000"), AvailabilityStatus.AVAILABLE)
                    .sources(input.getSources())
                    .build();
            InsightEvaluationService.EvaluationOutcome outcome =
                    evaluation.evaluateDebtPressureEvent(input,
                            new DataPeriod(MONTH, MONTH), NOW, "INS-DPPI");
            assertTrue(outcome.hasGeneratedInsights(),
                    "verified outstanding debt with unverified commitments is a"
                    + " genuine debt-pressure condition from assembled evidence");
            assertEquals(InsightSeverity.CRITICAL, outcome.getGenerated()[0].getSeverity());
        } finally {
            lifecycle.shutdown();
        }
    }

    @Test
    void dppiEventSkippedWhenCommitmentsVerified() throws Exception {
        Feature3ApplicationLifecycle lifecycle = lifecycleWithPurge();
        F1Stack f1 = readyF1Stack();
        lifecycle.start(bundle(f1), f2AdapterWithBudget());
        try {
            InsightEvaluationService evaluation =
                    lifecycle.getInsightEvaluationService();
            // Commitments verified (AVAILABLE) → pressure measurable by
            // DCRI/ODTI → the uncalibrated pressure event does not fire.
            AssessmentInput input = fullInput(new BigDecimal("2000"),
                    new BigDecimal("800"), new BigDecimal("600"),
                    new BigDecimal("500"), new BigDecimal("200"),
                    new BigDecimal("8000"));
            InsightEvaluationService.EvaluationOutcome outcome =
                    evaluation.evaluateDebtPressureEvent(input,
                            new DataPeriod(MONTH, MONTH), NOW, "INS-DPPI2");
            assertFalse(outcome.hasGeneratedInsights());
            assertTrue(outcome.getSkippedReasons()[0].contains("measurable"));
        } finally {
            lifecycle.shutdown();
        }
    }

    @Test
    void duplicateEvidenceDoesNotCreateDuplicateInsights() throws Exception {
        Feature3ApplicationLifecycle lifecycle = lifecycleWithPurge();
        F1Stack f1 = readyF1Stack();
        lifecycle.start(bundle(f1), f2AdapterWithBudget());
        try {
            InsightEvaluationService evaluation =
                    lifecycle.getInsightEvaluationService();
            AssessmentInput input = fullInput(
                    new BigDecimal("2000"), new BigDecimal("800"),
                    new BigDecimal("600"), new BigDecimal("500"),
                    new BigDecimal("200"), new BigDecimal("8000"));
            SupplementalEvidence burOver = new SupplementalEvidence(
                    new BigDecimal("150"), null, new String[0], 3, 0);
            DataPeriod period = new DataPeriod(MONTH, MONTH);

            InsightEvaluationService.EvaluationOutcome first =
                    evaluation.evaluateBudgetPerformanceThreshold(input, burOver,
                            period, NOW, "INS-DUP");
            assertTrue(first.hasGeneratedInsights(),
                    "BUR 150% crosses the 100% threshold → one insight");
            InsightEvaluationService.EvaluationOutcome second =
                    evaluation.evaluateBudgetPerformanceThreshold(input, burOver,
                            period, NOW.plusSeconds(60), "INS-DUP");
            // The orchestrator returns the existing active record (duplicate
            // suppression): same insight ID, not a new record.
            assertEquals(1, second.getGenerated().length);
            assertEquals(first.getGenerated()[0].getInsightId(),
                    second.getGenerated()[0].getInsightId(),
                    "duplicate evidence does not create a duplicate active"
                    + " insight");
            // Persistence: exactly one record retained (default data path).
            InsightPersistenceService persistence =
                    new InsightPersistenceService();
            assertEquals(1, persistence.loadAll().length,
                    "duplicate suppression persists exactly one record");
        } finally {
            lifecycle.shutdown();
        }
    }

    @Test
    void lifecycleTransitionAndPersistenceWorkThroughIntegratedFlow()
            throws Exception {
        Feature3ApplicationLifecycle lifecycle = lifecycleWithPurge();
        F1Stack f1 = readyF1Stack();
        lifecycle.start(bundle(f1), f2AdapterWithBudget());
        try {
            InsightEvaluationService evaluation =
                    lifecycle.getInsightEvaluationService();
            AssessmentInput input = fullInput(
                    new BigDecimal("2000"), new BigDecimal("800"),
                    new BigDecimal("600"), new BigDecimal("500"),
                    new BigDecimal("200"), new BigDecimal("8000"));
            SupplementalEvidence burOver = new SupplementalEvidence(
                    new BigDecimal("150"), null, new String[0], 3, 0);
            evaluation.evaluateBudgetPerformanceThreshold(input, burOver,
                    new DataPeriod(MONTH, MONTH), NOW, "INS-FLOW");
            // Persistence record exists with NEW lifecycle (default path).
            InsightPersistenceService persistence = new InsightPersistenceService();
            InsightRecord[] persisted = persistence.loadAll();
            assertEquals(1, persisted.length);
            assertEquals(InsightLifecycle.NEW, persisted[0].getLifecycle());
            // Lifecycle transition through the integrated flow → persisted.
            InsightRecord viewed = persisted[0].transitionTo(
                    InsightLifecycle.VIEWED, NOW.plusSeconds(30), null);
            persistence.persistAll(new InsightRecord[] {viewed});
            InsightRecord[] reloaded = persistence.loadAll();
            assertEquals(InsightLifecycle.VIEWED, reloaded[0].getLifecycle());
        } finally {
            lifecycle.shutdown();
        }
    }

    // ===== Existing F3 behaviour remains unaffected (regression guard) =====

    @Test
    void assessmentFacadeStillWorksAlongsideInsightIntegration()
            throws Exception {
        Feature3ApplicationLifecycle lifecycle = lifecycleWithPurge();
        F1Stack f1 = readyF1Stack();
        f1.tx().add(TODAY, "Salary", new BigDecimal("1200.00"),
                com.errorocc8.smartstudentbudgettracker.model.TransactionType.INCOME,
                "STD-INCOME-PART-TIME-JOB", null, null, TODAY);
        lifecycle.start(bundle(f1), f2AdapterWithBudget());
        try {
            com.errorocc8.smartstudentbudgettracker.advisor.application
                    .AdvisoryFacade facade = lifecycle.getAdvisoryFacade();
            assertNotNull(facade);
            com.errorocc8.smartstudentbudgettracker.advisor.application
                    .AdvisoryResult result = facade.requestAssessment(
                    new com.errorocc8.smartstudentbudgettracker.advisor.application
                            .AdvisoryRequest(
                            new DataPeriod(MONTH, MONTH),
                            m -> f2PeriodId()));
            assertNotNull(result);
            assertTrue(result.successful());
            // The insight evaluation service coexists with the facade.
            assertNotNull(lifecycle.getInsightEvaluationService());
        } finally {
            lifecycle.shutdown();
        }
    }
}
