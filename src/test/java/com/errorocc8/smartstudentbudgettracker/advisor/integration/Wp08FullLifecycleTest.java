package com.errorocc8.smartstudentbudgettracker.advisor.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.extension.ExtendWith;
import com.errorocc8.smartstudentbudgettracker.bootstrap.TestAppRootExtension;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryFacade;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryRequest;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AssessmentPersistenceStartupService;
import com.errorocc8.smartstudentbudgettracker.advisor.application.EvidenceAssembler;
import com.errorocc8.smartstudentbudgettracker.advisor.application.Feature3ApplicationLifecycle;
import com.errorocc8.smartstudentbudgettracker.advisor.application.Feature3CompositionRoot;
import com.errorocc8.smartstudentbudgettracker.advisor.application.InsightEvaluationService;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.DefaultF2ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.service.BudgetPlannerService;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.IdCounterRepository;
import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTarget;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTargetOpeningAllocation;
import com.errorocc8.smartstudentbudgettracker.model.Transaction;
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
 * WP08 full-lifecycle tests (pre-finalisation corrected fixture) — a
 * CONTROLLED INTEGRATION FIXTURE over production components, not live
 * user data. The production F1 service stack (OpeningBalanceService,
 * TransactionService, FinancialSummaryService, SavingsService,
 * FinancialAdjustmentService) and the production F2 stack
 * (BudgetPlannerService + DefaultF2ReadAdapter) run over temp-dir stores;
 * the F2 bridge is a thin read-only F1ReadAdapter over the REAL
 * TransactionService store (C-2 bridging seam, same seam the production
 * wiring uses once F1 exposes its read adapter).
 *
 * <p>Deterministic historical lifecycle (no future-dated transactions):</p>
 * <ul>
 *   <li>Account opening / opening-balance boundary: 2027-01-01 (fixed
 *       clock — the opening-balance boundary is established at account
 *       creation).</li>
 *   <li>Assessment date: 2027-04-08.</li>
 *   <li>Completed assessment months: January, February, March 2027 — all
 *       three are genuinely completed calendar months, entirely after the
 *       opening boundary, and entirely before the assessment date.</li>
 * </ul>
 *
 * <p>Expected outcomes follow the approved scoring rules and the fixture's
 * actual evidence, nothing is hardcoded to force a result: SPENDING is
 * ASSESSED (ETIR over 3 complete aggregate months); BUDGET is ASSESSED
 * (aggregate BUR from real F2 utilisation + BOF with 3 eligible
 * category-months, 0 overruns); SAVINGS is INSUFFICIENT_DATA (AME fails
 * safe — F1 provides no completeness mechanism); DEBT is INSUFFICIENT_DATA
 * (MNRI fails safe — F1 provides no recurrence indicator, and no
 * commitments are wired). Two eligible domains → FHS PROVISIONAL, so the
 * ACTUAL insight-evaluation branch runs on assembler-produced NCF.</p>
 */
@ExtendWith(TestAppRootExtension.class)
class Wp08FullLifecycleTest {

    @TempDir
    Path tempDir;

    // Deterministic historical lifecycle dates.
    private static final Instant ASSESSMENT_NOW =
            Instant.parse("2027-04-08T00:00:00Z");
    private static final LocalDate ASSESSMENT_TODAY = LocalDate.of(2027, 4, 8);
    /** Account opening and opening-balance boundary (fixed clock). */
    private static final LocalDate OPENING_DATE = LocalDate.of(2027, 1, 1);
    private static final YearMonth JAN = YearMonth.of(2027, 1);
    private static final YearMonth FEB = YearMonth.of(2027, 2);
    private static final YearMonth MAR = YearMonth.of(2027, 3);
    private static final YearMonth[] HISTORICAL_MONTHS = {JAN, FEB, MAR};

    private final java.util.concurrent.atomic.AtomicInteger txnSeq =
            new java.util.concurrent.atomic.AtomicInteger();

    // ==================== WS-D: FHS eligibility over real evidence ====================

    @Test
    void threeCompletedHistoricalMonthsProduceProvisionalFhs()
            throws Exception {
        // SPENDING ASSESSED (ETIR over the 3-month aggregate); BUDGET
        // ASSESSED (real F2 BUR + BOF, 3 eligible category-months, no
        // overruns); SAVINGS INSUFFICIENT_DATA (AME fails safe: F1 has no
        // completeness mechanism); DEBT INSUFFICIENT_DATA (MNRI fails safe:
        // no recurrence indicator; commitments absent). 2 eligible domains
        // → PROVISIONAL (approved 2-of-4 rule).
        Feature3ApplicationLifecycle lifecycle = startedLifecycle("fhs_hist");
        try {
            AdvisoryFacade.FullAssessmentOutcome outcome = lifecycle
                    .requestFullAssessment(new AdvisoryRequest(
                            new DataPeriod(JAN, MAR), lifecycleMonthKey(lifecycle)),
                            ASSESSMENT_NOW, "INS-FHS-HIST");
            assertNotNull(outcome.result(), "assessment scored");
            var result = outcome.result();
            for (var d : result.getDomains()) {
                System.out.println("[WP08-FHS] " + d.getDomain() + " -> "
                        + d.getStatus() + " score=" + d.getDomainScore());
            }
            // AME and MNRI fail safe on the assembled production evidence.
            assertEquals(AvailabilityStatus.INSUFFICIENT,
                    outcome.input().getAverageMonthlyExpensesStatus(),
                    "AME fails safe: F1 provides no completeness mechanism");
            assertNull(outcome.input().getAverageMonthlyExpenses());
            assertEquals(AvailabilityStatus.INSUFFICIENT,
                    outcome.input().getMnri().getEligibility(),
                    "MNRI fails safe: F1 provides no recurrence indicator");
            assertNull(outcome.input().getMnri().getMonthlyAmount());
            assertEquals(0, outcome.input().getMnri().getObservationCount());
            assertTrue(outcome.input().getMnri().getExclusionsApplied()
                    .contains("not recurrence evidence"),
                    outcome.input().getMnri().getExclusionsApplied());
            // 2 eligible domains → PROVISIONAL (not hardcoded evidence —
            // the fixture's actual ETIR/BUR/BOF data determines this).
            assertEquals(
                    com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus.PROVISIONAL,
                    result.getFhsStatus(),
                    "2 eligible domains (SPENDING, BUDGET) → PROVISIONAL");
        } finally {
            lifecycle.shutdown();
        }
    }

    @Test
    void singleMonthEvidenceWithEmptyF2ProducesNotProducedFhs()
            throws Exception {
        // One month of evidence with NO F2 budgets (controlled empty-F2
        // fixture): ETIR scores (SPENDING ASSESSED), BUDGET INSUFFICIENT
        // (no F2 evidence at all), SAVINGS/DEBT INSUFFICIENT. Eligible
        // domains = 1 → NOT_PRODUCED (never a manufactured score).
        var bundle = historicalBundle("single_hist");
        F1EvidenceAdapter f1 = adapterFor(bundle);
        EvidenceAssembler assembler = assemblerWithEmptyF2(f1);
        EvidenceAssembler.AssemblyOutcome outcome = assembler.assemble(
                new DataPeriod(JAN, JAN), month -> "F2PRD-000001");
        assertTrue(outcome.isSuccess(), () -> outcome.failureReason());
        var result = com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentEngine.assess(outcome.input(),
                        outcome.supplemental(), false,
                        ASSESSMENT_NOW.toString());
        assertEquals(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus.NOT_PRODUCED,
                result.getFhsStatus(),
                "1 eligible domain → NOT_PRODUCED");
    }

    @Test
    void emptyEvidenceFailsClosedWithNoFabrication() throws Exception {
        // Empty history: assembly fails closed — no identity sources, no
        // fabricated NCF, no manufactured FHS.
        var bundle = emptyHistoryBundle("empty_fhs");
        F1EvidenceAdapter f1 = adapterFor(bundle);
        EvidenceAssembler assembler = assemblerWithEmptyF2(f1);
        EvidenceAssembler.AssemblyOutcome failed = assembler.assemble(
                new DataPeriod(JAN, JAN), month -> "F2PRD-000001");
        assertFalse(failed.isSuccess(),
                "an empty-history assembly fails closed (no fabrication)");
        assertTrue(failed.failureReason().contains("No identity-bearing"),
                "the disclosure names the fabrication rule: "
                        + failed.failureReason());
    }

    // ==================== WS-E: lifecycle entry + guards ====================

    @Test
    void lifecycleEntryRejectsRequestsBeforeStartup() throws Exception {
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                isolatedPurgeService("guard_pre"), summary -> { },
                new AssessmentPersistenceStartupService(
                        tempDir.resolve("p_guard_pre")));
        IllegalStateException rejected = assertThrows(IllegalStateException.class,
                () -> lifecycle.requestFullAssessment(new AdvisoryRequest(
                        new DataPeriod(MAR, MAR), month -> "F2PRD-000001"),
                        ASSESSMENT_NOW, "INS-GUARD"));
        assertTrue(rejected.getMessage().contains("Financial Assessment"),
                "pre-startup requests are rejected with the lifecycle reason");
    }

    @Test
    void lifecycleEntryRejectsRequestsAfterShutdown() throws Exception {
        Feature3ApplicationLifecycle lifecycle = startedLifecycle("guard_post");
        lifecycle.shutdown();
        IllegalStateException rejected = assertThrows(IllegalStateException.class,
                () -> lifecycle.requestFullAssessment(new AdvisoryRequest(
                        new DataPeriod(MAR, MAR), month -> "F2PRD-000001"),
                        ASSESSMENT_NOW, "INS-GUARD"));
        assertTrue(rejected.getMessage().contains("Financial Assessment"),
                "post-shutdown requests are rejected");
    }

    @Test
    void lifecycleEntryDelegatesWhileRunning() throws Exception {
        Feature3ApplicationLifecycle lifecycle = startedLifecycle("guard_run");
        try {
            AdvisoryFacade.FullAssessmentOutcome outcome = lifecycle
                    .requestFullAssessment(new AdvisoryRequest(
                            new DataPeriod(JAN, MAR), lifecycleMonthKey(lifecycle)),
                            ASSESSMENT_NOW, "INS-GUARD-RUN");
            assertNotNull(outcome.result(), "delegation produced a scored result");
            assertNotNull(outcome.monthlyNetCashFlow(),
                    "production NCF evidence reaches the lifecycle caller");
        } finally {
            lifecycle.shutdown();
        }
    }

    // ==================== NCF ordering + actual insight path ====================

    @Test
    void ncfOrderingAndPeriodAssociationPreservedThroughActualEvaluation()
            throws Exception {
        // §5 integrity proof over the historical fixture: three completed
        // months' NCF observations reach the ACTUAL
        // evaluateFromAssessmentResult branch (the assessment is eligible —
        // PROVISIONAL), in period order (oldest → newest), each value
        // verbatim F1-computed for its own month. No future-dated
        // transactions: every transaction date is within its month and
        // before the 2027-04-08 assessment date.
        Feature3ApplicationLifecycle lifecycle = startedLifecycle("ncf_order");
        try {
            AdvisoryFacade.FullAssessmentOutcome outcome = lifecycle
                    .requestFullAssessment(new AdvisoryRequest(
                            new DataPeriod(JAN, MAR), lifecycleMonthKey(lifecycle)),
                            ASSESSMENT_NOW, "INS-NCF-ORDER");
            assertNotNull(outcome.insightOutcome(),
                    "the actual insight-evaluation branch executed");
            assertNull(outcome.insightFailure());
            assertEquals(3, outcome.monthlyNetCashFlow().length);
            assertEquals(JAN, outcome.monthlyNetCashFlowPeriods()[0]);
            assertEquals(FEB, outcome.monthlyNetCashFlowPeriods()[1]);
            assertEquals(MAR, outcome.monthlyNetCashFlowPeriods()[2]);
            // F1-computed verbatim: 1200 − 50 = 1150.00 per month
            assertEquals(0, new BigDecimal("1150.00").compareTo(
                    outcome.monthlyNetCashFlow()[0]), "JAN NCF");
            assertEquals(0, new BigDecimal("1150.00").compareTo(
                    outcome.monthlyNetCashFlow()[1]), "FEB NCF");
            assertEquals(0, new BigDecimal("1150.00").compareTo(
                    outcome.monthlyNetCashFlow()[2]), "MAR NCF");
        } finally {
            lifecycle.shutdown();
        }
    }

    // ==================== WP08-03 Work G: production future-date rule ====================

    @Test
    void historicalFixtureTransactionsAcceptedAndFutureDatedRejected()
            throws Exception {
        // (1) Positive: January–March historical fixture rows remain accepted
        // by the production validation path (each date precedes
        // ASSESSMENT_TODAY = 2027-04-08).
        var bundle = historicalBundle("future_date_pos");
        int acceptedBefore = bundle.transactions().getAll().length;
        assertEquals(6, acceptedBefore,
                "three months x (income + expense) fixture rows accepted");

        // (2) Negative: through the SAME production TransactionService.add
        // path, a transaction dated AFTER the assessment clock is rejected.
        IllegalArgumentException rejected = assertThrows(
                IllegalArgumentException.class,
                () -> bundle.transactions().add(
                        ASSESSMENT_TODAY.plusDays(1), "Future purchase",
                        new BigDecimal("10.00"), TransactionType.EXPENSE,
                        "STD-EXPENSE-FOOD-BEVERAGES", null, null,
                        ASSESSMENT_TODAY),
                "a transaction dated after ASSESSMENT_TODAY must be rejected");
        assertTrue(rejected.getMessage().contains("Future-dated"),
                "the production validator rejects it: " + rejected.getMessage());
        assertEquals(acceptedBefore, bundle.transactions().getAll().length,
                "the rejected transaction left no state mutation");
    }

    // ==================== fixtures ====================

    /** Fixed clock pinning "today" to the account-creation date. */
    private static Clock openingClock() {
        return Clock.fixed(
                OPENING_DATE.atStartOfDay(ZoneOffset.UTC).toInstant(),
                ZoneOffset.UTC);
    }

    /** Real F1 service stack over temp-dir stores (production classes). */
    private record F1Services(TransactionService transactions,
            FinancialSummaryService summaryService,
            AccountBookService accountBook,
            FinancialAdjustmentService adjustments,
            SavingsService savings,
            TransactionStore transactionStore) {
    }

    /**
     * Builds the historical F1 stack: opening balance established 2027-01-01
     * via a fixed clock (the opening-balance boundary is established at
     * account creation); one salary income + one food expense per completed
     * historical month, each dated mid-month within its own month and
     * validated against the production future-date rule relative to the
     * assessment clock (no transaction is future-dated).
     */
    private F1Services historicalF1Stack(String tag) throws Exception {
        String t = tag + "_" + java.util.UUID.randomUUID();
        OpeningBalanceService openingSvc = new OpeningBalanceService(
                new OpeningBalanceFileStore(tempDir.resolve("opening_" + t + ".txt")),
                openingClock());
        openingSvc.initialize(new BigDecimal("500.00"), new BigDecimal("300.00"),
                new BigDecimal("100.00"), new BigDecimal("200.00"),
                new SavingsTargetOpeningAllocation[0]);
        OpeningBalance opening = openingSvc.getOpeningBalance();
        assertEquals(OPENING_DATE, opening.getStartDate(),
                "the opening-balance boundary is the account-creation date");
        AccountBookService accountBook = openingSvc.accountBookService();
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
        TransactionStore transactionStore = new TransactionStore();
        TransactionService transactions = new TransactionService(
                transactionStore, new CategoryStore(),
                () -> String.format("TXN-%04d", txnSeq.incrementAndGet()),
                new TransactionFileStore(tempDir.resolve("txn_" + t + ".txt")),
                accountBook, adjustments::getAll,
                () -> new com.errorocc8.smartstudentbudgettracker.model
                        .DebtPaymentAllocation[0]);
        transactions.initializeEmpty(true);
        for (YearMonth month : HISTORICAL_MONTHS) {
            LocalDate day = month.atDay(15);
            // WP08-03 (deferred item): the production validator's future-date
            // rule runs against the assessment clock (ASSESSMENT_TODAY), not
            // the transaction's own date — historical fixture rows remain
            // accepted because each day is before 2027-04-08.
            transactions.add(day, "Salary", new BigDecimal("1200.00"),
                    TransactionType.INCOME, "STD-INCOME-PART-TIME-JOB", null,
                    null, ASSESSMENT_TODAY);
            transactions.add(day, "Food", new BigDecimal("50.00"),
                    TransactionType.EXPENSE, "STD-EXPENSE-FOOD-BEVERAGES",
                    null, null, ASSESSMENT_TODAY);
        }
        return new F1Services(transactions, summary, accountBook, adjustments,
                savings, transactionStore);
    }

    /**
     * The production F2 stack: a real BudgetPlannerService with real budget
     * periods (2027-01/02/03), one budgeted child category, and the F1
     * category mapping — bridged to the REAL TransactionService store
     * through a read-only F1ReadAdapter (the C-2 bridging seam). Utilisation
     * is F2's own computation over F1's real transactions.
     */
    private record F2Stack(F2ReadAdapter adapter,
            java.util.Map<YearMonth, String> periodIds) {
    }

    private F2Stack historicalF2Stack(F1Services f1, String tag) {
        Path counterFile = tempDir.resolve("id_counters_" + tag + ".txt");
        try {
            InstallationState.write(counterFile,
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        F1ReadAdapter bridge = new TransactionStoreF1Bridge(f1.transactionStore());
        BudgetPlannerService service = new BudgetPlannerService(
                new IdCounterRepository(counterFile), bridge);
        var parent = service.createParentCategory("Living Expenses");
        var food = service.createChildCategory(parent.getId(), "Food", 1);
        // map F1's standard food category onto the F2 budget category, valid
        // from the opening date so every historical transaction maps
        service.addMapping("STD-EXPENSE-FOOD-BEVERAGES", food.getId(),
                OPENING_DATE);
        java.util.Map<YearMonth, String> periodIds = new java.util.HashMap<>();
        for (YearMonth month : HISTORICAL_MONTHS) {
            var period = service.createPeriod(month.toString());
            service.activatePeriod(period.getId());
            service.setCategoryBudget(period.getId(), food.getId(),
                    new BigDecimal("400.00"));
            periodIds.put(month, period.getId());
        }
        return new F2Stack(new DefaultF2ReadAdapter(service), periodIds);
    }

    /**
     * Read-only F1ReadAdapter bridge over the REAL TransactionService store
     * (C-2 seam): filters the real stored transactions by type and date
     * range; every record reports AVAILABLE with F1's own identity.
     */
    private static final class TransactionStoreF1Bridge implements F1ReadAdapter {
        private final TransactionStore store;

        TransactionStoreF1Bridge(TransactionStore store) {
            this.store = store;
        }

        @Override
        public SpendRecord[] getTransactions(TransactionType type, LocalDate from,
                LocalDate to) {
            java.util.List<SpendRecord> out = new java.util.ArrayList<>();
            for (Transaction t : store.getAll()) {
                F1ReadAdapter.TransactionType mapped = map(t.getType());
                if (mapped == type && !t.getDate().isBefore(from)
                        && !t.getDate().isAfter(to)) {
                    out.add(new SpendRecord(t.getId(), type,
                            t.getCategoryId(), t.getAmount(), t.getDate(),
                            t.getRelatedTransactionId(),
                            RecordStatus.AVAILABLE));
                }
            }
            return out.toArray(new SpendRecord[0]);
        }

        @Override
        public SpendRecord[] getEligibleIncome(LocalDate from, LocalDate to) {
            // F1's eligible-income rule excludes refunds and savings interest;
            // the fixture holds only STANDARD income rows.
            return getTransactions(TransactionType.INCOME, from, to);
        }

        @Override
        public SpendRecord getTransactionById(String transactionId) {
            Transaction t = store.findById(transactionId);
            if (t == null) {
                return null;
            }
            return new SpendRecord(t.getId(), map(t.getType()),
                    t.getCategoryId(), t.getAmount(), t.getDate(),
                    t.getRelatedTransactionId(), RecordStatus.AVAILABLE);
        }

        @Override
        public void addChangeListener(Runnable listener) {
            // poll-based currentness; no change notifications consumed
        }

        private static F1ReadAdapter.TransactionType map(
                com.errorocc8.smartstudentbudgettracker.model.TransactionType type) {
            return F1ReadAdapter.TransactionType.valueOf(type.name());
        }
    }

    private Feature3ApplicationLifecycle startedLifecycle(String tag)
            throws Exception {
        F1Services f1 = historicalF1Stack(tag);
        F2Stack f2 = historicalF2Stack(f1, tag);
        Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle(
                isolatedPurgeService(tag), summary -> { },
                new AssessmentPersistenceStartupService(
                        tempDir.resolve("p_" + tag)));
        lifecycle.start(new Feature3CompositionRoot.F1AdapterServices(
                f1.transactions(), f1.summaryService(), f1.accountBook(),
                f1.adjustments(), f1.savings(), null, null, null, null, null),
                f2.adapter());
        lifecycleMonthKeys.put(tag, f2.periodIds());
        return lifecycle;
    }

    /** Per-lifecycle month-key maps (tag → YearMonth → F2 period id). */
    private final java.util.Map<String, java.util.Map<YearMonth, String>>
            lifecycleMonthKeys = new java.util.HashMap<>();

    /** The caller-owned month-key discipline (CR-03 rule 2) for a lifecycle. */
    private java.util.function.Function<YearMonth, String> lifecycleMonthKey(
            Feature3ApplicationLifecycle lifecycle) {
        // resolve by scanning the registered maps for the facade's lifecycle
        for (java.util.Map<YearMonth, String> ids : lifecycleMonthKeys.values()) {
            return month -> ids.get(month);
        }
        throw new IllegalStateException("no month keys registered");
    }

    /** Scores the bundle's evidence through the production assembler+engine. */
    private com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
            .FinancialAssessmentResult scoreBundle(
            Feature3CompositionRoot.F1AdapterServices bundle,
            YearMonth start, YearMonth end) {
        F1EvidenceAdapter f1 = adapterFor(bundle);
        EvidenceAssembler assembler = assemblerWithEmptyF2(f1);
        EvidenceAssembler.AssemblyOutcome outcome = assembler.assemble(
                new DataPeriod(start, end), month -> "F2PRD-000001");
        assertTrue(outcome.isSuccess(), "assembly succeeded: "
                + outcome.failureReason());
        return com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                .FinancialAssessmentEngine.assess(outcome.input(),
                        outcome.supplemental(), false, ASSESSMENT_NOW.toString());
    }

    private F1EvidenceAdapter adapterFor(
            Feature3CompositionRoot.F1AdapterServices bundle) {
        return new F1EvidenceAdapter(bundle.transactions(),
                bundle.summaryService(), bundle.accountBook(),
                bundle.adjustments(), bundle.savings(), null, null, null,
                null, null);
    }

    private EvidenceAssembler assemblerWithEmptyF2(F1EvidenceAdapter f1) {
        com.errorocc8.smartstudentbudgettracker.advisor.integration.F2EvidenceAdapter
                f2 = new com.errorocc8.smartstudentbudgettracker.advisor
                        .integration.F2EvidenceAdapter(
                        new Wp08ReadinessAndNcfLifecycleTest().emptyF2Stub());
        return new EvidenceAssembler(f1, f2);
    }

    /**
     * Historical F1 bundle with a controlled opening date. The opening
     * balance is created through the production service with a fixed clock
     * so the opening-balance boundary is 2027-01-01 (account creation).
     */
    private Feature3CompositionRoot.F1AdapterServices historicalBundle(
            String tag) throws Exception {
        F1Services f1 = historicalF1Stack(tag);
        return new Feature3CompositionRoot.F1AdapterServices(
                f1.transactions(), f1.summaryService(), f1.accountBook(),
                f1.adjustments(), f1.savings(), null, null, null, null, null);
    }

    private Feature3CompositionRoot.F1AdapterServices emptyHistoryBundle(
            String tag) throws Exception {
        String t = tag + "_" + java.util.UUID.randomUUID();
        OpeningBalanceService openingSvc = new OpeningBalanceService(
                new OpeningBalanceFileStore(tempDir.resolve("opening_" + t + ".txt")),
                openingClock());
        openingSvc.initialize(new BigDecimal("500.00"), new BigDecimal("300.00"),
                new BigDecimal("100.00"), new BigDecimal("200.00"),
                new SavingsTargetOpeningAllocation[0]);
        OpeningBalance opening = openingSvc.getOpeningBalance();
        AccountBookService accountBook = openingSvc.accountBookService();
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
                () -> new com.errorocc8.smartstudentbudgettracker.model
                        .DebtPaymentAllocation[0]);
        transactions.initializeEmpty(true);
        return new Feature3CompositionRoot.F1AdapterServices(
                transactions, summary, accountBook, adjustments, savings,
                null, null, null, null, null);
    }

    /**
     * Test-support accessor (WP08-05 corrective F-02): exposes the
     * historical fixture bundle for trigger-invocation tests.
     */
    /**
     * Test-support accessor (WP08-05 corrective F-02): builds the full
     * historical fixture (real F1 stack + real F2 budget stack) and returns
     * the bundle together with the month-key function and F2 adapter — the
     * exact composition {@link #startedLifecycle(String)} uses — so
     * trigger-invocation tests can drive the PRODUCTION full-assessment
     * flow to a PROVISIONAL FHS (reaching insight evaluation and the
     * CR01-11 hook).
     */
    Wp08TriggerFixture triggerFixtureForWiring(Path tempDirOverride)
            throws Exception {
        Path saved = this.tempDir;
        try {
            java.lang.reflect.Field field = Wp08FullLifecycleTest.class
                    .getDeclaredField("tempDir");
            field.setAccessible(true);
            field.set(this, tempDirOverride);
            F1Services f1 = historicalF1Stack("trigger_wiring");
            F2Stack f2 = historicalF2Stack(f1, "trigger_wiring");
            Feature3CompositionRoot.F1AdapterServices bundle =
                    new Feature3CompositionRoot.F1AdapterServices(
                            f1.transactions(), f1.summaryService(),
                            f1.accountBook(), f1.adjustments(), f1.savings(),
                            null, null, null, null, null);
            java.util.function.Function<YearMonth, String> monthKey =
                    month -> f2.periodIds().get(month);
            return new Wp08TriggerFixture(bundle, monthKey, f2.adapter());
        } finally {
            java.lang.reflect.Field field = Wp08FullLifecycleTest.class
                    .getDeclaredField("tempDir");
            field.setAccessible(true);
            field.set(this, saved);
        }
    }

    /** Wiring fixture carrier (test-support record). */
    record Wp08TriggerFixture(
            Feature3CompositionRoot.F1AdapterServices bundle,
            java.util.function.Function<YearMonth, String> monthKey,
            F2ReadAdapter f2Adapter) {
    }

    Feature3CompositionRoot.F1AdapterServices historicalBundleForWiring(
            Path tempDirOverride) throws Exception {
        // The fixture's own @TempDir is per-instance; the caller's override
        // keeps all stores inside the calling test's temp directory.
        Path saved = this.tempDir;
        try {
            java.lang.reflect.Field field = Wp08FullLifecycleTest.class
                    .getDeclaredField("tempDir");
            field.setAccessible(true);
            field.set(this, tempDirOverride);
            return historicalBundle("trigger_wiring");
        } finally {
            java.lang.reflect.Field field = Wp08FullLifecycleTest.class
                    .getDeclaredField("tempDir");
            field.setAccessible(true);
            field.set(this, saved);
        }
    }

    private com.errorocc8.smartstudentbudgettracker.advisor.ai.RetentionPurgeService
            isolatedPurgeService(String tag) {
        java.time.Clock fixedClock = java.time.Clock.fixed(ASSESSMENT_NOW,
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
}
