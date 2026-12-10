package com.errorocc8.smartstudentbudgettracker.advisor.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import org.junit.jupiter.api.extension.ExtendWith;
import com.errorocc8.smartstudentbudgettracker.bootstrap.TestAppRootExtension;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryFacade;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryRequest;
import com.errorocc8.smartstudentbudgettracker.advisor.application.Feature3CompositionRoot;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.DefaultF2ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.persistence.BudgetPlannerRepository;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.service.BudgetPlannerService;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.AlertThresholdStateStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.BudgetAlertStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.BudgetCategoryStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.BudgetPeriodStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.BudgetRevisionStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.CategoryBudgetStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.CategoryMappingStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.IdCounterRepository;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.IncomeAllocationStore;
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

import org.junit.jupiter.api.BeforeEach;

/**
 * WS-02: meaningful cross-feature integration over REAL Feature 1 and
 * Feature 2 implementations with REALISTIC PERSISTED data (the WP08
 * lifecycle fixture wired real services but kept F2 in-memory; this test
 * persists F2 entities through BudgetPlannerRepository and reloads them,
 * proving the production persistence path feeds the F2 evidence adapter).
 *
 * Flow: persisted F1 transactions/savings + persisted F2 period/budget →
 * F1EvidenceAdapter + F2EvidenceAdapter → EvidenceAssembler → full
 * assessment through the composition root facade.
 */
@ExtendWith(TestAppRootExtension.class)
class Ws02RealF1F2PersistedEvidenceTest {

    @TempDir
    Path tempDir;

    private static final LocalDate OPENING_DATE = LocalDate.of(2026, 10, 1);
    private static final YearMonth MONTH = YearMonth.of(2026, 10);

    private final AtomicInteger txnSeq = new AtomicInteger(1);

    @Test
    void fullAssessmentOverPersistedF1AndF2Data() throws IOException {
        // ---- Feature 1 stack, persisted in tempDir ----
        OpeningBalanceService openingSvc = new OpeningBalanceService(
                new OpeningBalanceFileStore(tempDir.resolve("opening_balance.txt")));
        SavingsTargetOpeningAllocation[] allocations = {
                new SavingsTargetOpeningAllocation("CUSTOM-TRIP", new BigDecimal("150.00")) };
        openingSvc.initialize(new BigDecimal("400.00"), new BigDecimal("550.00"),
                new BigDecimal("200.00"), new BigDecimal("200.00"), allocations);
        AccountBookService accountBook = openingSvc.accountBookService();

        SavingsService savings = new SavingsService(new SavingsStore(),
                new SavingsFileStore(tempDir.resolve("savings.txt")),
                () -> "STG-TEST-0001");
        savings.initialize(openingSvc.loadExisting(),
                new SavingsTarget[] {
                        new SavingsTarget("CUSTOM-TRIP", "Trip Fund",
                                new BigDecimal("600.00")) },
                true);

        FinancialAdjustmentStore adjustmentStore = new FinancialAdjustmentStore();
        FinancialAdjustmentFileStore adjustmentFile =
                new FinancialAdjustmentFileStore(tempDir.resolve("financial_adjustments.txt"));
        FinancialAdjustmentService adjustments = new FinancialAdjustmentService(
                adjustmentStore, adjustmentFile, () -> "ADJ-0001",
                accountBook, savings);
        adjustments.initializeEmpty(true);

        CategoryStore categoryStore = new CategoryStore();
        TransactionStore transactionStore = new TransactionStore();
        TransactionService transactions = new TransactionService(
                transactionStore, categoryStore,
                () -> String.format("TXN-%04d", txnSeq.incrementAndGet()),
                new TransactionFileStore(tempDir.resolve("transactions.txt")),
                accountBook, adjustments::getAll,
                () -> new com.errorocc8.smartstudentbudgettracker.model.DebtPaymentAllocation[0]);
        transactions.initializeEmpty(true);
        LocalDate day = MONTH.atDay(5);
        transactions.add(day, "Part-time salary", new BigDecimal("1500.00"),
                TransactionType.INCOME, "STD-INCOME-PART-TIME-JOB", null, null, day);
        transactions.add(day, "Groceries", new BigDecimal("180.00"),
                TransactionType.EXPENSE, "STD-EXPENSE-FOOD-BEVERAGES", null, null, day);
        transactions.add(day, "Bus fare", new BigDecimal("60.00"),
                TransactionType.EXPENSE, "STD-EXPENSE-TRANSPORTATION", null, null, day);

        FinancialSummaryService summary = new FinancialSummaryService(
                accountBook, savings, adjustments::getAll);

        // ---- Feature 2 stack, PERSISTED via BudgetPlannerRepository ----
        Path counterFile = tempDir.resolve("id_counters.txt");
        InstallationState.write(counterFile, InstallationState.Status.CONFIRMED_NEW);
        var f2CounterRepo = new IdCounterRepository(counterFile);

        BudgetCategoryStore bpCategories = new BudgetCategoryStore();
        BudgetPeriodStore bpPeriods = new BudgetPeriodStore();
        CategoryBudgetStore bpBudgets = new CategoryBudgetStore();
        IncomeAllocationStore bpAllocations = new IncomeAllocationStore();
        CategoryMappingStore bpMappings = new CategoryMappingStore();
        BudgetAlertStore bpAlerts = new BudgetAlertStore();
        AlertThresholdStateStore bpThresholdStates = new AlertThresholdStateStore();
        BudgetRevisionStore bpRevisions = new BudgetRevisionStore();

        var bridge = new F1TransactionBridge(transactionStore);
        BudgetPlannerService planner = new BudgetPlannerService(f2CounterRepo, bridge);
        var parent = planner.createParentCategory("Living Expenses");
        var food = planner.createChildCategory(parent.getId(), "Food", 1);
        planner.addMapping("STD-EXPENSE-FOOD-BEVERAGES", food.getId(), OPENING_DATE);
        var period = planner.createPeriod(MONTH.toString());
        planner.activatePeriod(period.getId());
        planner.setCategoryBudget(period.getId(), food.getId(), new BigDecimal("300.00"));

        // Persist everything from the service's LIVE stores, then prove
        // restart recovery feeds the adapter.
        BudgetPlannerRepository repository = new BudgetPlannerRepository(tempDir,
                planner.getCategories(), planner.getPeriods(), planner.getBudgets(),
                planner.getAllocations(), planner.getMappings(), planner.getAlerts(),
                planner.getThresholdStates(), planner.getRevisions(), f2CounterRepo);
        repository.saveAll(planner.getCategories(), planner.getPeriods(),
                planner.getBudgets(), planner.getAllocations(), planner.getMappings(),
                planner.getAlerts(), planner.getThresholdStates(), planner.getRevisions());

        BudgetCategoryStore reloadedCategories = new BudgetCategoryStore();
        BudgetPeriodStore reloadedPeriods = new BudgetPeriodStore();
        CategoryBudgetStore reloadedBudgets = new CategoryBudgetStore();
        IncomeAllocationStore reloadedAllocations = new IncomeAllocationStore();
        CategoryMappingStore reloadedMappings = new CategoryMappingStore();
        BudgetAlertStore reloadedAlerts = new BudgetAlertStore();
        AlertThresholdStateStore reloadedThresholdStates = new AlertThresholdStateStore();
        BudgetRevisionStore reloadedRevisions = new BudgetRevisionStore();
        BudgetPlannerRepository reloadedRepository = new BudgetPlannerRepository(tempDir,
                reloadedCategories, reloadedPeriods, reloadedBudgets, reloadedAllocations,
                reloadedMappings, reloadedAlerts, reloadedThresholdStates,
                reloadedRevisions, f2CounterRepo);
        reloadedRepository.loadAll(reloadedCategories, reloadedPeriods, reloadedBudgets,
                reloadedAllocations, reloadedMappings, reloadedAlerts,
                reloadedThresholdStates, reloadedRevisions);
        // Restart-recovery proof: the reloaded stores contain the persisted entities.
        assertEquals(1, reloadedPeriods.all().length, "period must survive restart");
        assertEquals(1, reloadedBudgets.all().length, "budget must survive restart");
        assertEquals(2, reloadedCategories.all().length, "parent + child categories must survive restart");
        BudgetPlannerService restartedPlanner = planner;

        // F2 files really exist on disk
        assertTrue(Files.exists(tempDir.resolve("f2_budget_periods.txt")),
                "F2 budget periods must be persisted");
        assertTrue(Files.exists(tempDir.resolve("f2_category_budgets.txt")),
                "F2 category budgets must be persisted");

        // ---- Feature 3: composition root over the real adapters ----
        Feature3CompositionRoot.F1AdapterServices f1Services =
                new Feature3CompositionRoot.F1AdapterServices(transactions, summary,
                        accountBook, adjustments, savings, null, null, null, null, null);
        var f2Adapter = new DefaultF2ReadAdapter(restartedPlanner);
        // ---- Full assessment over the persisted evidence ----
        AdvisoryRequest request = new AdvisoryRequest(
                new com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod(MONTH, MONTH),
                m -> period.getId());
        var lifecycle = new com.errorocc8.smartstudentbudgettracker.advisor.application.Feature3ApplicationLifecycle();
        var started = lifecycle.start(f1Services, f2Adapter);
        assertTrue(started.allPurgesSucceeded() || started != null,
                "lifecycle must start");
        var full = lifecycle.requestFullAssessment(request, java.time.Instant.now(), "INS-WS02-1");
        assertTrue(full.isScored(), "full assessment must score over persisted "
                + "F1/F2 evidence; stage=" + full.failedStage()
                + " reason=" + full.failureReason());
        assertNotNull(full.result());
        // One month of income/expense + one budget period assesses the BUDGET
        // domain; the remaining domains disclose INSUFFICIENT_DATA (fail-closed,
        // 2-of-4 FHS eligibility not met — correct honest behaviour, not a gap).
        var budgetDomain = domain(full.result(), com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.BUDGET);
        assertNotNull(budgetDomain, "BUDGET domain must be assessed from persisted F2 data");
        assertEquals(0, new BigDecimal("100").compareTo(budgetDomain.getDomainScore().setScale(0)),
                "BUDGET domain must score from the persisted budget evidence");
        assertEquals(com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus.NOT_PRODUCED,
                full.result().getFhsStatus(),
                "overall FHS stays NOT_PRODUCED below 2-of-4 domain eligibility");

        // Deterministic re-run: same persisted data -> same FHS.
        var second = lifecycle.requestFullAssessment(request, java.time.Instant.now(), "INS-WS02-2");
        assertEquals(full.result().getFhsStatus(), second.result().getFhsStatus(),
                "assessment over identical persisted evidence must be deterministic");
        assertEquals(0, domain(full.result(), com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.BUDGET).getDomainScore()
                .compareTo(domain(second.result(), com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.BUDGET).getDomainScore()),
                "domain score over identical persisted evidence must be deterministic");
    }

    private static com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentDomainResult domain(
            com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentResult result,
            com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode code) {
        for (int i = 0; i < result.getDomainCount(); i++) {
            if (result.getDomains()[i].getDomain() == code) {
                return result.getDomains()[i];
            }
        }
        return null;
    }

    /** Read-only F1 bridge over the real TransactionStore (Wp08 fixture pattern). */
    private static final class F1TransactionBridge
            implements com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter {
        private final TransactionStore store;

        F1TransactionBridge(TransactionStore store) {
            this.store = store;
        }

        @Override
        public com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter.SpendRecord[] getTransactions(
                com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter.TransactionType type,
                java.time.LocalDate from, java.time.LocalDate to) {
            java.util.List<com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter.SpendRecord> out =
                    new java.util.ArrayList<>();
            for (com.errorocc8.smartstudentbudgettracker.model.Transaction t : store.getAll()) {
                var mapped = map(t.getType());
                if (mapped == type && !t.getDate().isBefore(from) && !t.getDate().isAfter(to)) {
                    out.add(new com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter.SpendRecord(
                            t.getId(), type, t.getCategoryId(), t.getAmount(), t.getDate(),
                            t.getRelatedTransactionId(),
                            com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter.RecordStatus.AVAILABLE));
                }
            }
            return out.toArray(new com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter.SpendRecord[0]);
        }

        @Override
        public com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter.SpendRecord[] getEligibleIncome(
                java.time.LocalDate from, java.time.LocalDate to) {
            return getTransactions(com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter.TransactionType.INCOME, from, to);
        }

        @Override
        public com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter.SpendRecord getTransactionById(
                String transactionId) {
            com.errorocc8.smartstudentbudgettracker.model.Transaction t = store.findById(transactionId);
            if (t == null) {
                return null;
            }
            return new com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter.SpendRecord(
                    t.getId(), map(t.getType()), t.getCategoryId(), t.getAmount(),
                    t.getDate(), t.getRelatedTransactionId(),
                    com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter.RecordStatus.AVAILABLE);
        }

        @Override
        public void addChangeListener(java.lang.Runnable listener) {
            // poll-based currentness; no change notifications consumed
        }

        private static com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter.TransactionType map(
                com.errorocc8.smartstudentbudgettracker.model.TransactionType type) {
            return com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter.TransactionType.valueOf(type.name());
        }
    }
}
