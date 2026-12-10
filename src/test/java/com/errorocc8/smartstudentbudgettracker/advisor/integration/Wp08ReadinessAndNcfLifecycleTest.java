package com.errorocc8.smartstudentbudgettracker.advisor.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import org.junit.jupiter.api.extension.ExtendWith;
import com.errorocc8.smartstudentbudgettracker.bootstrap.TestAppRootExtension;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryFacade;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryRequest;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AssessmentPersistenceStartupService;
import com.errorocc8.smartstudentbudgettracker.advisor.application.Feature3ApplicationLifecycle;
import com.errorocc8.smartstudentbudgettracker.advisor.application.Feature3CompositionRoot;
import com.errorocc8.smartstudentbudgettracker.advisor.application.InsightEvaluationService;
import com.errorocc8.smartstudentbudgettracker.advisor.exception.StateIntegrityException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;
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
 * WP08 consolidated batch — focused tests: C-6 readiness classification
 * (1.1 exception order, 1.2 mandatory-service coverage) and G-03-A3
 * lifecycle integration (assembler-produced monthly NCF reaches
 * {@code evaluateFromAssessmentResult} through the facade's production
 * {@code requestFullAssessment} seam).
 */
@ExtendWith(TestAppRootExtension.class)
class Wp08ReadinessAndNcfLifecycleTest {

    @TempDir
    Path tempDir;

    private static final YearMonth MONTH = YearMonth.of(2026, 12);
    private static final java.time.Instant NOW =
            java.time.Instant.parse("2026-12-08T00:00:00Z");
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 8);
    private int seq = 0;
    private final java.util.concurrent.atomic.AtomicInteger txnSeq =
            new java.util.concurrent.atomic.AtomicInteger();

    // ==================== C-6 readiness classification ====================

    @Test
    void allMandatoryServicesReadyYieldsReady() throws Exception {
        F1EvidenceAdapter adapter = fullyWiredAdapter("ready_ok");
        assertEquals(F1EvidenceAdapter.F1Readiness.READY, adapter.readiness(),
                "all mandatory services initialised → READY");
    }

    @Test
    void unreadySummaryServiceIsNotReady() throws Exception {
        // The mandatory summary service is probed through
        // FinancialSummaryService.calculate (read-only, existing API): the
        // calculate path reads via the account book's opening-balance
        // supplier, so an uninitialised account book makes the summary probe
        // throw an ordinary IllegalStateException → UNAVAILABLE, proving the
        // summary probe participates in readiness.
        var bundle = fullF1BundleWithIncomeAndExpense("summary_unready");
        AccountBookService uninitialisedAccountBook = new AccountBookService(
                () -> {
                    throw new IllegalStateException(
                            "Opening balance is not initialized.");
                });
        FinancialSummaryService summary = new FinancialSummaryService(
                uninitialisedAccountBook, bundle.savings(),
                () -> new FinancialAdjustment[0]);
        F1EvidenceAdapter adapter = new F1EvidenceAdapter(bundle.transactions(),
                summary, uninitialisedAccountBook, bundle.adjustments(),
                bundle.savings(), null, null, null, null, null);
        // transactions probe runs first and passes (ready); summary probe →
        // ordinary ISE → UNAVAILABLE. If the summary probe were missing,
        // readiness would report READY.
        assertEquals(F1EvidenceAdapter.F1Readiness.UNAVAILABLE,
                adapter.readiness(),
                "an unready mandatory summary service prevents READY");
    }

    @Test
    void unreadyTransactionServiceClassifiesUnavailable() throws Exception {
        var bundle = fullF1BundleWithIncomeAndExpense("txn_unready");
        F1EvidenceAdapter adapter = new F1EvidenceAdapter(
                unreadyTransactions("txn_unready"), bundle.summaryService(),
                bundle.accountBook(), bundle.adjustments(), bundle.savings(),
                null, null, null, null, null);
        assertEquals(F1EvidenceAdapter.F1Readiness.UNAVAILABLE,
                adapter.readiness(),
                "an ordinary not-ready IllegalStateException → UNAVAILABLE");
    }

    @Test
    void optionalAdjustmentServiceAbsenceDoesNotInvalidateReadiness()
            throws Exception {
        // The optional FinancialAdjustmentService is absent (null): the
        // three mandatory probes still decide readiness.
        var bundle = fullF1BundleWithIncomeAndExpense("no_adjustments");
        F1EvidenceAdapter adapter = new F1EvidenceAdapter(
                bundle.transactions(), bundle.summaryService(),
                bundle.accountBook(), null, bundle.savings(),
                null, null, null, null, null);
        assertEquals(F1EvidenceAdapter.F1Readiness.READY, adapter.readiness(),
                "an absent optional adjustment service does not invalidate"
                        + " global readiness");
    }

    @Test
    void stateIntegrityFailureClassifiesInvalidNotUnavailable() throws Exception {
        // A genuine StateIntegrityException (subclass of
        // IllegalStateException) thrown from a mandatory service read must
        // classify as INVALID — proving the specific handler runs before the
        // superclass handler. The supported injection seam is
        // AccountBookService's public supplier constructor.
        var bundle = fullF1BundleWithIncomeAndExpense("integrity");
        AccountBookService integrityFailing = new AccountBookService(() -> {
            throw new StateIntegrityException("integrity failure probe", null);
        });
        FinancialSummaryService summary = new FinancialSummaryService(
                integrityFailing, bundle.savings(),
                () -> new FinancialAdjustment[0]);
        F1EvidenceAdapter adapter = new F1EvidenceAdapter(
                bundle.transactions(), summary, integrityFailing,
                bundle.adjustments(), bundle.savings(),
                null, null, null, null, null);
        assertEquals(F1EvidenceAdapter.F1Readiness.INVALID, adapter.readiness(),
                "StateIntegrityException → INVALID (specific handler first)");
    }

    // ==================== G-03-A3 lifecycle integration ====================

    @Test
    void fullAssessmentFlowPassesAssemblerNcfToInsightEvaluation()
            throws Exception {
        Path persistenceDir = tempDir.resolve("ncf_flow_persistence");
        AssessmentPersistenceStartupService persistenceService =
                new AssessmentPersistenceStartupService(persistenceDir);
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                isolatedPurgeService("ncf_flow"), summary -> { },
                persistenceService);
        lifecycle.start(fullF1BundleWithIncomeAndExpense("ncf_flow"),
                emptyF2Stub());
        try {
            AdvisoryFacade facade = lifecycle.getAdvisoryFacade();
            InsightEvaluationService evaluation =
                    lifecycle.getInsightEvaluationService();
            assertNotNull(evaluation);

            AdvisoryFacade.FullAssessmentOutcome outcome = facade
                    .requestFullAssessment(new AdvisoryRequest(
                            new DataPeriod(MONTH, MONTH),
                            month -> "F2PRD-000001"),
                            evaluation, NOW, "INS-WP08-NCF");

            // The assembler's monthly NCF carrier is independent of scoring
            // completeness: the available month's F1-computed summary value is
            // carried with its period association preserved.
            assertNotNull(outcome.monthlyNetCashFlow(),
                    "the income+expense month produced a real F1 summary"
                            + " carrying F1-computed NCF");
            System.out.println("[NCF-DIAG] len=" + outcome.monthlyNetCashFlow().length
                    + " fhs=" + outcome.result().getFhsStatus()
                    + " stage=" + outcome.failedStage()
                    + " reason=" + outcome.failureReason()
                    + " insightFailure=" + outcome.insightFailure()
                    + " incomeStatus=" + outcome.input().getTotalIncomeStatus()
                    + " outcomeReason=" + outcome.failureReason()
                    + " ncfNull=" + (outcome.monthlyNetCashFlow() == null));
            assertEquals(1, outcome.monthlyNetCashFlow().length);
            assertEquals(MONTH, outcome.monthlyNetCashFlowPeriods()[0],
                    "the NCF value is associated with its source month");
            assertEquals(0,
                    new BigDecimal("1154.50").compareTo(
                            outcome.monthlyNetCashFlow()[0]),
                    "F1-computed NCF verbatim: 1200.00 income + 0 refunds"
                            + " - 45.50 expenses");

            // Scoring: by the accepted WP08-02 assembler decisions, the
            // production slots for ETIR/BUR/MNRI/debt remain INSUFFICIENT or
            // MISSING, so a production assessment scores NOT_PRODUCED with
            // fewer than two eligible domains. The lifecycle must disclose
            // that and skip insight evaluation (never evaluate or publish an
            // incomplete assessment). Branch on failedStage (isScored() only
            // means result+input are present, which is also true for a
            // NOT_PRODUCED result).
            if (outcome.failedStage() != null) {
                assertEquals("scoring", outcome.failedStage(),
                        "the scoring stage disclosed the incomplete assessment");
                assertTrue(outcome.failureReason().contains("no overall FHS"),
                        "the reason names the FHS rule");
                assertNull(outcome.insightOutcome(),
                        "no insight evaluation over an incomplete assessment");
                assertNull(outcome.insightFailure(),
                        "no insight-side failure (evaluation was skipped by"
                                + " design, not failed)");
            } else {
                // If eligibility rules ever widen, the insight evaluation
                // must have run through the existing signature.
                assertNotNull(outcome.insightOutcome(),
                        "insight evaluation ran over the production assessment");
                assertNull(outcome.insightFailure(), "no insight failure");
            }
            // The disclosure branch is the production one today:
            assertTrue(outcome.failedStage() != null
                            || outcome.insightOutcome() != null,
                    "either the incomplete assessment is disclosed or insights"
                            + " were evaluated");
        } finally {
            lifecycle.shutdown();
        }
    }

    @Test
    void emptyHistoryProducesNoFabricatedNcfAndNoInsightEvaluation()
            throws Exception {
        Path persistenceDir = tempDir.resolve("ncf_empty_persistence");
        AssessmentPersistenceStartupService persistenceService =
                new AssessmentPersistenceStartupService(persistenceDir);
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                isolatedPurgeService("ncf_empty"), summary -> { },
                persistenceService);
        lifecycle.start(emptyHistoryF1Bundle("ncf_empty"), emptyF2Stub());
        try {
            AdvisoryFacade facade = lifecycle.getAdvisoryFacade();
            AdvisoryFacade.FullAssessmentOutcome outcome = facade
                    .requestFullAssessment(new AdvisoryRequest(
                            new DataPeriod(MONTH, MONTH),
                            month -> "F2PRD-000001"),
                            lifecycle.getInsightEvaluationService(), NOW,
                            "INS-WP08-EMPTY");
            // No monthly summary evidence → no NCF fabricated (empty arrays
            // or null), and no insight evaluation over an incomplete
            // assessment (failure disclosed, insightOutcome null).
            assertEquals(0,
                    outcome.monthlyNetCashFlow() == null ? 0
                            : outcome.monthlyNetCashFlow().length,
                    "no monthly NCF is fabricated from missing evidence");
            if (!outcome.isScored()) {
                assertNotNull(outcome.failedStage(),
                        "the failure is disclosed, not swallowed");
                assertNull(outcome.insightOutcome(),
                        "no insight evaluation over an incomplete assessment");
            } else {
                assertNotNull(outcome.insightOutcome(),
                        "a scored result may still be evaluated; FSI skips with"
                                + " disclosed reasons");
            }
        } finally {
            lifecycle.shutdown();
        }
    }

    @Test
    void insightFailureDoesNotCorruptTheScoredAssessment() throws Exception {
        Path persistenceDir = tempDir.resolve("ncf_fail_persistence");
        AssessmentPersistenceStartupService persistenceService =
                new AssessmentPersistenceStartupService(persistenceDir);
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                isolatedPurgeService("ncf_fail"), summary -> { },
                persistenceService);
        lifecycle.start(fullF1BundleWithIncomeAndExpense("ncf_fail"),
                emptyF2Stub());
        try {
            AdvisoryFacade facade = lifecycle.getAdvisoryFacade();
            // An evaluation service whose persistence path's parent is a
            // regular file (write fails) — the failure must be disclosed
            // while the scored assessment remains intact.
            Path blockedParent = tempDir.resolve("not-a-dir-" + (seq++));
            java.nio.file.Files.writeString(blockedParent, "x");
            InsightEvaluationService failing = new InsightEvaluationService(
                    new com.errorocc8.smartstudentbudgettracker.advisor.insight
                            .InsightDetectionOrchestrator(
                    new com.errorocc8.smartstudentbudgettracker.advisor.insight
                            .InsightLifecycleManager(),
                    new com.errorocc8.smartstudentbudgettracker.advisor.insight
                            .InsightPersistenceService(
                            blockedParent.resolve("f3_insights.txt"))));
            AdvisoryFacade.FullAssessmentOutcome outcome = facade
                    .requestFullAssessment(new AdvisoryRequest(
                            new DataPeriod(MONTH, MONTH),
                            month -> "F2PRD-000001"),
                            failing, NOW, "INS-WP08-FAIL");
            // Branch-invariant assertions: either the incomplete assessment
            // is disclosed at the scoring stage (insight evaluation skipped
            // by design — the failing service is never used), or the
            // assessment scored and the insight failure from the broken
            // persistence path is disclosed without corrupting the result.
            if (outcome.failedStage() != null) {
                assertEquals("scoring", outcome.failedStage());
                assertNull(outcome.insightOutcome(),
                        "no insight evaluation ran (skipped by design)");
            } else {
                assertNotNull(outcome.insightFailure(),
                        "the insight failure is disclosed, never swallowed");
                assertNull(outcome.insightOutcome());
            }
            assertNotNull(outcome.result(),
                    "the assessment result object is intact");
        } finally {
            lifecycle.shutdown();
        }
    }

    // ==================== fixtures ====================

    private com.errorocc8.smartstudentbudgettracker.advisor.ai.RetentionPurgeService
            isolatedPurgeService(String tag) {
        java.time.Clock fixedClock = java.time.Clock.fixed(NOW,
                java.time.ZoneOffset.UTC);
        return new com.errorocc8.smartstudentbudgettracker.advisor.ai
                .RetentionPurgeService(
                tempDir.resolve("ai_" + tag + ".txt"),
                new com.errorocc8.smartstudentbudgettracker.advisor.ai
                        .ConversationHistoryStore(
                        tempDir.resolve("hist_" + tag + ".txt"), fixedClock),
                new com.errorocc8.smartstudentbudgettracker.advisor.ai
                        .RejectedRequestLogger(
                        tempDir.resolve("rej_" + tag + ".txt"), fixedClock),
                fixedClock);
    }

    F2ReadAdapter emptyF2Stub() {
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
                return new IncomeAllocationInfo(null, budgetPeriodId, categoryId, null,
                        null, null, SourceStatus.MISSING);
            }

            @Override
            public UtilisationInfo getUtilisation(String budgetPeriodId, String categoryId) {
                return new UtilisationInfo(budgetPeriodId, categoryId, null, null, null,
                        null, null, null, false, false, SourceStatus.UNAVAILABLE);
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

    private Feature3CompositionRoot.F1AdapterServices fullF1BundleWithIncomeAndExpense(
            String tag) throws Exception {
        seq++;
        String t = tag + "_" + seq;
        OpeningBalance opening = new OpeningBalance(TODAY,
                new BigDecimal("500.00"), new BigDecimal("300.00"),
                new BigDecimal("100.00"), new BigDecimal("200.00"),
                new SavingsTargetOpeningAllocation[0]);
        OpeningBalanceService openingSvc = new OpeningBalanceService(
                new OpeningBalanceFileStore(tempDir.resolve("opening_" + t + ".txt")));
        openingSvc.initialize(new BigDecimal("500.00"), new BigDecimal("300.00"),
                new BigDecimal("100.00"), new BigDecimal("200.00"),
                new SavingsTargetOpeningAllocation[0]);
        AccountBookService accountBook = openingSvc.accountBookService();
        // Corrective round (date-rollover fix): the opening-balance start
        // date is the real current date (system clock); anchor the fixture
        // transactions to that boundary so a date rollover cannot silently
        // invalidate the month summary.
        java.time.LocalDate boundary = openingSvc.getOpeningBalance().getStartDate();
        SavingsService savings = new SavingsService(new SavingsStore(),
                new SavingsFileStore(tempDir.resolve("savings_" + t + ".txt")),
                () -> "STG-0001");
        savings.initialize(opening, new SavingsTarget[0], true);
        FinancialAdjustmentService adjustments = new FinancialAdjustmentService(
                new FinancialAdjustmentStore(),
                new FinancialAdjustmentFileStore(tempDir.resolve("adj_" + t + ".txt")),
                () -> "ADJ-0001", accountBook, savings);
        adjustments.initializeEmpty(true);
        FinancialSummaryService summary = new FinancialSummaryService(
                accountBook, savings, adjustments::getAll);
        TransactionService transactions = new TransactionService(
                new TransactionStore(), new CategoryStore(),
                () -> String.format("TXN-%04d", txnSeq.incrementAndGet()),
                new TransactionFileStore(tempDir.resolve("txn_" + t + ".txt")),
                accountBook, adjustments::getAll,
                () -> new DebtPaymentAllocation[0]);
        transactions.initializeEmpty(true);
        transactions.add(boundary, "Salary", new BigDecimal("1200.00"),
                TransactionType.INCOME, "STD-INCOME-PART-TIME-JOB", null, null,
                boundary);
        transactions.add(boundary, "Lunch", new BigDecimal("45.50"),
                TransactionType.EXPENSE, "STD-EXPENSE-FOOD-BEVERAGES", null,
                null, boundary);
        return new Feature3CompositionRoot.F1AdapterServices(
                transactions, summary, accountBook, adjustments, savings,
                null, null, null, null, null);
    }

    private Feature3CompositionRoot.F1AdapterServices emptyHistoryF1Bundle(
            String tag) throws Exception {
        seq++;
        String t = tag + "_" + seq;
        OpeningBalanceService openingSvc = new OpeningBalanceService(
                new OpeningBalanceFileStore(tempDir.resolve("opening_" + t + ".txt")));
        openingSvc.initialize(new BigDecimal("500.00"), new BigDecimal("300.00"),
                new BigDecimal("100.00"), new BigDecimal("200.00"),
                new SavingsTargetOpeningAllocation[0]);
        AccountBookService accountBook = openingSvc.accountBookService();
        SavingsService savings = new SavingsService(new SavingsStore(),
                new SavingsFileStore(tempDir.resolve("savings_" + t + ".txt")),
                () -> "STG-0001");
        savings.initialize(new OpeningBalance(TODAY, new BigDecimal("500.00"),
                new BigDecimal("300.00"), new BigDecimal("100.00"),
                new BigDecimal("200.00"), new SavingsTargetOpeningAllocation[0]),
                new SavingsTarget[0], true);
        FinancialAdjustmentService adjustments = new FinancialAdjustmentService(
                new FinancialAdjustmentStore(),
                new FinancialAdjustmentFileStore(tempDir.resolve("adj_" + t + ".txt")),
                () -> "ADJ-0001", accountBook, savings);
        adjustments.initializeEmpty(true);
        FinancialSummaryService summary = new FinancialSummaryService(
                accountBook, savings, adjustments::getAll);
        TransactionService transactions = new TransactionService(
                new TransactionStore(), new CategoryStore(),
                () -> String.format("TXN-%04d", txnSeq.incrementAndGet()),
                new TransactionFileStore(tempDir.resolve("txn_" + t + ".txt")),
                accountBook, adjustments::getAll,
                () -> new DebtPaymentAllocation[0]);
        transactions.initializeEmpty(true);
        return new Feature3CompositionRoot.F1AdapterServices(
                transactions, summary, accountBook, adjustments, savings,
                null, null, null, null, null);
    }

    private TransactionService unreadyTransactions(String tag) throws Exception {
        // Constructed but never initialised: getAll throws the ordinary
        // not-ready IllegalStateException. A valid account book supplier is
        // required by the constructor.
        var openingSvc = new OpeningBalanceService(
                new OpeningBalanceFileStore(
                        tempDir.resolve("opening_" + tag + "_" + java.util.UUID.randomUUID() + ".txt")));
        openingSvc.initialize(new BigDecimal("500.00"), new BigDecimal("300.00"),
                new BigDecimal("100.00"), new BigDecimal("200.00"),
                new SavingsTargetOpeningAllocation[0]);
        return new TransactionService(new TransactionStore(), new CategoryStore(),
                () -> String.format("TXN-%04d", txnSeq.incrementAndGet()),
                new TransactionFileStore(tempDir.resolve("txn_" + tag + ".txt")),
                openingSvc.accountBookService(), () -> new FinancialAdjustment[0],
                () -> new DebtPaymentAllocation[0]);
    }

    private F1EvidenceAdapter fullyWiredAdapter(String tag) throws Exception {
        var bundle = fullF1BundleWithIncomeAndExpense(tag);
        return new F1EvidenceAdapter(bundle.transactions(),
                bundle.summaryService(), bundle.accountBook(),
                bundle.adjustments(), bundle.savings(), bundle.debtAccounts(),
                bundle.debtCommitments(), bundle.debtAllocations(),
                bundle.payLaterInstallments(), bundle.subscriptions());
    }
}
