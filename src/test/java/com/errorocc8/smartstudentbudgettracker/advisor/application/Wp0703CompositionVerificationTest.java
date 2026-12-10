package com.errorocc8.smartstudentbudgettracker.advisor.application;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.extension.ExtendWith;
import com.errorocc8.smartstudentbudgettracker.bootstrap.TestAppRootExtension;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.exception.StateIntegrityException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.DefaultF2ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetPeriod;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.service.BudgetPlannerService;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.IdCounterRepository;
import com.errorocc8.smartstudentbudgettracker.model.FinancialAdjustment;
import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTarget;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTargetOpeningAllocation;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;
import com.errorocc8.smartstudentbudgettracker.service.AccountBookService;
import com.errorocc8.smartstudentbudgettracker.service.DebtAccountService;
import com.errorocc8.smartstudentbudgettracker.service.DebtCommitmentService;
import com.errorocc8.smartstudentbudgettracker.service.DebtPaymentAllocationService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialAdjustmentService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialSummaryService;
import com.errorocc8.smartstudentbudgettracker.service.OpeningBalanceService;
import com.errorocc8.smartstudentbudgettracker.service.PayLaterInstallmentService;
import com.errorocc8.smartstudentbudgettracker.service.SavingsService;
import com.errorocc8.smartstudentbudgettracker.service.SubscriptionService;
import com.errorocc8.smartstudentbudgettracker.service.TransactionService;
import com.errorocc8.smartstudentbudgettracker.store.CategoryStore;
import com.errorocc8.smartstudentbudgettracker.store.DebtAccountStore;
import com.errorocc8.smartstudentbudgettracker.store.SavingsStore;
import com.errorocc8.smartstudentbudgettracker.store.TransactionStore;

/**
 * WP07-03 — Composition Verification (TEST-ONLY package).
 *
 * <p>STUB-BACKED COMPOSITION VERIFICATION — explicitly NOT production
 * end-to-end verification, NOT a full production integration test, and NOT a
 * production-readiness claim. What is REAL here: the F1 service constructor
 * chain (real services, real initialization calls executed in TEST code per
 * the established F1 test conventions — test-local initialization does not
 * transfer F1 production lifecycle ownership to F3) and the F2 chain
 * {@code BudgetPlannerService → DefaultF2ReadAdapter → F2ReadAdapter}.
 * What is a TEST DOUBLE: the F2-side {@link F1ReadAdapter} (a recording
 * stub, identified below) — the production F2 {@code F1ReadAdapter}
 * implementation does not exist (C-2 outstanding).</p>
 *
 * <p>Counter isolation: {@code BudgetPlannerService}'s
 * {@link IdCounterRepository} is pointed at a dedicated file strictly under
 * the JUnit {@code @TempDir} — the project's shared
 * {@code data/id_counters.txt} is never accessed; no F3 counter
 * registration, initialization or migration occurs (C-4 untouched).</p>
 *
 * <p>D-3 Option B preserved: no scoring, no snapshot, no persistence, no AI.
 * The caller owns the month key: the request's {@code f2BudgetPeriodIds}
 * function is supplied by the test as the caller (C-5), never derived by
 * the composition root.</p>
 */
@ExtendWith(TestAppRootExtension.class)
class Wp0703CompositionVerificationTest {

    @TempDir
    Path tempDir;

    private static final LocalDate TODAY = LocalDate.now();
    // MONTH derives from the SAME date as TODAY — no midnight-boundary race
    private static final YearMonth MONTH = YearMonth.from(TODAY);

    // ==================== F1 real constructor chain ====================
    // Fixture pattern reused from Wp0603F1EvidenceAdapterTest (established
    // F1 test conventions; real constructors; @TempDir TXT paths; test-local
    // ID suppliers; test-code initialization).

    private record F1Stack(TransactionService tx, FinancialSummaryService summary,
            AccountBookService book, FinancialAdjustmentService adj,
            SavingsService savings, DebtAccountService debtAccounts,
            DebtCommitmentService commitments,
            DebtPaymentAllocationService allocations,
            PayLaterInstallmentService installments,
            SubscriptionService subs) {
    }

    private int stackCounter = 0;

    /** Real, INITIALIZED (ready) F1 service stack. */
    private F1Stack readyStack() throws Exception {
        stackCounter++;
        String uid = String.valueOf(System.nanoTime()) + "-" + stackCounter;
        AtomicInteger next = new AtomicInteger(1);

        OpeningBalanceService openingSvc = new OpeningBalanceService(
                new com.errorocc8.smartstudentbudgettracker.store
                        .OpeningBalanceFileStore(
                        tempDir.resolve("opening-" + uid + ".txt")));
        openingSvc.initialize(new BigDecimal("500.00"),
                new BigDecimal("300.00"), new BigDecimal("100.00"),
                new BigDecimal("200.00"),
                new SavingsTargetOpeningAllocation[0]);
        AccountBookService book = openingSvc.accountBookService();

        SavingsService savings = new SavingsService(new SavingsStore(),
                new com.errorocc8.smartstudentbudgettracker.store
                        .SavingsFileStore(
                        tempDir.resolve("savings-" + uid + ".txt")),
                () -> String.format("STG-%04d", next.getAndIncrement()));
        savings.initialize(new OpeningBalance(TODAY, new BigDecimal("500.00"),
                new BigDecimal("300.00"), new BigDecimal("100.00"),
                new BigDecimal("200.00"),
                new SavingsTargetOpeningAllocation[0]),
                new SavingsTarget[0], true);

        FinancialSummaryService summary =
                new FinancialSummaryService(book, savings,
                        () -> new FinancialAdjustment[0]);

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
                book, adj::getAll, () -> new com.errorocc8.smartstudentbudgettracker
                        .model.DebtPaymentAllocation[0]);
        tx.initializeEmpty(true);

        DebtAccountStore sharedDebtAccounts = new DebtAccountStore();
        DebtAccountService debtAccounts = new DebtAccountService(
                sharedDebtAccounts,
                new com.errorocc8.smartstudentbudgettracker.store
                        .DebtAccountFileStore(
                        tempDir.resolve("debts-" + uid + ".txt")),
                () -> String.format("DEBT-%04d", next.getAndIncrement()));
        debtAccounts.initializeEmpty(true);

        DebtCommitmentService commitments = new DebtCommitmentService(
                new com.errorocc8.smartstudentbudgettracker.store
                        .DebtCommitmentStore(),
                new com.errorocc8.smartstudentbudgettracker.store
                        .DebtCommitmentFileStore(
                        tempDir.resolve("commitments-" + uid + ".txt")),
                sharedDebtAccounts,
                () -> String.format("CMIT-%04d", next.getAndIncrement()));
        commitments.initializeEmpty(true);

        DebtPaymentAllocationService allocations =
                new DebtPaymentAllocationService(
                        new com.errorocc8.smartstudentbudgettracker.store
                                .DebtPaymentAllocationStore(),
                        new com.errorocc8.smartstudentbudgettracker.store
                                .DebtPaymentAllocationFileStore(
                                tempDir.resolve("allocations-" + uid + ".txt")),
                        sharedDebtAccounts, new TransactionStore(),
                        () -> String.format("ALLOC-%04d", next.getAndIncrement()));
        allocations.initializeEmpty(true);

        PayLaterInstallmentService installments = new PayLaterInstallmentService(
                new com.errorocc8.smartstudentbudgettracker.store
                        .PayLaterInstallmentStore(),
                new com.errorocc8.smartstudentbudgettracker.store
                        .PayLaterInstallmentFileStore(
                        tempDir.resolve("installments-" + uid + ".txt")),
                sharedDebtAccounts,
                () -> String.format("INS-%04d", next.getAndIncrement()));
        installments.initializeEmpty(true);

        SubscriptionService subs = new SubscriptionService(
                new com.errorocc8.smartstudentbudgettracker.store
                        .SubscriptionStore(),
                new com.errorocc8.smartstudentbudgettracker.store
                        .SubscriptionFileStore(
                        tempDir.resolve("subs-" + uid + ".txt")),
                () -> String.format("SUB-%04d", next.getAndIncrement()));
        subs.initializeEmpty(true);

        return new F1Stack(tx, summary, book, adj, savings, debtAccounts,
                commitments, allocations, installments, subs);
    }

    /** Real F1 stack, constructed but deliberately NEVER initialized. */
    private F1Stack unreadyStack() {
        AccountBookService book = new AccountBookService(
                new OpeningBalance(TODAY, new BigDecimal("500.00"),
                        new BigDecimal("300.00"), new BigDecimal("100.00"),
                        new BigDecimal("200.00"),
                        new SavingsTargetOpeningAllocation[0]));
        SavingsService savings = new SavingsService(new SavingsStore(),
                new com.errorocc8.smartstudentbudgettracker.store
                        .SavingsFileStore(tempDir.resolve("unready-savings.txt")),
                () -> "STG-0001");
        FinancialSummaryService summary =
                new FinancialSummaryService(book, savings,
                        () -> new FinancialAdjustment[0]);
        FinancialAdjustmentService adj = new FinancialAdjustmentService(
                new com.errorocc8.smartstudentbudgettracker.store
                        .FinancialAdjustmentStore(),
                new com.errorocc8.smartstudentbudgettracker.store
                        .FinancialAdjustmentFileStore(
                        tempDir.resolve("unready-adjustments.txt")),
                () -> "ADJ-0001", book, savings);
        TransactionService tx = new TransactionService(new TransactionStore(),
                new CategoryStore(), () -> "TXN-0001",
                new com.errorocc8.smartstudentbudgettracker.store
                        .TransactionFileStore(
                        tempDir.resolve("unready-transactions.txt")),
                book, adj::getAll,
                () -> new com.errorocc8.smartstudentbudgettracker.model
                        .DebtPaymentAllocation[0]);
        return new F1Stack(tx, summary, book, adj, savings, null, null, null,
                null, null);
    }

    private Feature3CompositionRoot.F1AdapterServices bundle(F1Stack f1) {
        return new Feature3CompositionRoot.F1AdapterServices(
                f1.tx(), f1.summary(), f1.book(), f1.adj(), f1.savings(),
                f1.debtAccounts(), f1.commitments(), f1.allocations(),
                f1.installments(), f1.subs());
    }

    // ==================== F2 chain with recording stub ====================

    /**
     * TEST DOUBLE — the F1ReadAdapter implementation is a recording STUB,
     * NOT a production F1 integration. It records every
     * {@code getTransactions} call so the test can prove that
     * BudgetPlannerService actually queried its F1ReadAdapter dependency
     * through the DefaultF2ReadAdapter read path.
     */
    private static final class RecordingF1ReadStub implements F1ReadAdapter {
        final List<String> getTransactionsCalls = new ArrayList<>();

        @Override
        public SpendRecord[] getTransactions(TransactionType type,
                LocalDate from, LocalDate to) {
            getTransactionsCalls.add(type + ":" + from + ".." + to);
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
            // no notifications from the stub
        }
    }

    private record F2Chain(BudgetPlannerService service,
            DefaultF2ReadAdapter adapter, RecordingF1ReadStub f1Stub,
            BudgetPeriod period) {
    }

    /** Real F2 constructor chain with a test-local isolated counter file. */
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


    private F2Chain f2Chain() {
        // TEST-LOCAL counter isolation: dedicated file under @TempDir — the
        // shared data/id_counters.txt is never touched (C-4 untouched).
        RecordingF1ReadStub f1Stub = new RecordingF1ReadStub();
        BudgetPlannerService service = new BudgetPlannerService(
                establishedRepo(),
                f1Stub);
        DefaultF2ReadAdapter adapter = new DefaultF2ReadAdapter(service);
        BudgetPeriod period = service.createPeriod(MONTH.toString());
        service.activatePeriod(period.getId());
        return new F2Chain(service, adapter, f1Stub, period);
    }

    /** Seeds F2 data: parent/child category + a category budget. */
    private String seedF2CategoryBudget(F2Chain f2) {
        var parent = f2.service().createParentCategory("Living Expenses");
        var child = f2.service().createChildCategory(parent.getId(), "Food", 1);
        f2.service().setCategoryBudget(f2.period().getId(), child.getId(),
                new BigDecimal("300.00"));
        return child.getId();
    }

    /** Caller-owned month key (C-5): the TEST, as caller, supplies it. */
    private AdvisoryRequest request(F2Chain f2) {
        return new AdvisoryRequest(new DataPeriod(MONTH, MONTH),
                m -> f2.period().getId());
    }

    // ==================== Test A: successful root-built composition ====================

    @Test
    void testA_successfulRootBuiltComposition() throws Exception {
        // Real F1 stack, initialized, with one genuine identity-bearing
        // transaction (real F1 service API).
        F1Stack f1 = readyStack();
        f1.tx().add(TODAY, "Salary", new BigDecimal("1200.00"),
                TransactionType.INCOME, "STD-INCOME-PART-TIME-JOB",
                null, null, TODAY);

        // Real F2 chain (stub F1ReadAdapter) with seeded budget data.
        F2Chain f2 = f2Chain();
        seedF2CategoryBudget(f2);

        // The approved composition root builds the facade.
        AdvisoryFacade facade = new Feature3CompositionRoot()
                .createFacade(bundle(f1), f2.adapter());
        assertNotNull(facade);

        // Caller submits the request (caller-owned month key).
        AdvisoryResult result = facade.requestAssessment(request(f2));

        // WP06 AdvisoryResult success contract.
        assertNotNull(result);
        assertTrue(result.successful());
        assertNotNull(result.input());
        assertNotNull(result.supplemental());
        assertNull(result.failedStage());
        assertNull(result.failureReason());

        // No fabrication: the input carries the real F1 aggregate values.
        assertEquals(0, result.input().getTotalIncome().compareTo(
                new BigDecimal("1200.00")));
        assertEquals(AvailabilityStatus.AVAILABLE,
                result.input().getTotalIncomeStatus());

        // The F2 read path was exercised through DefaultF2ReadAdapter:
        // BudgetPlannerService queried its (stub) F1ReadAdapter dependency
        // when computing the requested aggregate BUR from the seeded
        // category budget.
        assertTrue(!f2.f1Stub().getTransactionsCalls.isEmpty(),
                "BudgetPlannerService must have queried its F1ReadAdapter "
                + "dependency through the DefaultF2ReadAdapter path");
    }

    // ==================== Test B: failed AdvisoryResult contract ====================

    @Test
    void testB_failedAdvisoryResultContract() throws Exception {
        // Same real chains, but the initialized F1 stack carries NO
        // transactions and no other identity-bearing evidence (all F1
        // collections empty). The genuine D-6 assembly rule must fail the
        // request: zero identity sources, never synthetic.
        F1Stack f1 = readyStack(); // initialized and empty
        F2Chain f2 = f2Chain();
        seedF2CategoryBudget(f2); // F2 items carry identityless provenance
        // (CR-04) and cannot satisfy the D-6 source requirement

        AdvisoryFacade facade = new Feature3CompositionRoot()
                .createFacade(bundle(f1), f2.adapter());
        AdvisoryResult result = facade.requestAssessment(request(f2));

        // WP06 AdvisoryResult failure contract.
        assertNotNull(result);
        assertEquals(false, result.successful());
        assertNull(result.input());
        assertNull(result.supplemental());
        // D-6 specifics, verified against current EvidenceAssembler source
        // (the zero-identity-sources abort, never synthetic):
        assertEquals("source-validation", result.failedStage());
        assertTrue(result.failureReason().contains(
                        "No identity-bearing source evidence"),
                "actual reason: " + result.failureReason());
        assertNotNull(result.failureReason());
    }

    // ==================== Test C: unready F1 fail-closed ====================

    @Test
    void testC_unreadyF1FailsClosedAtRequestTime() throws Exception {
        // Real constructors, deliberately never initialized — no readiness
        // probe is performed by the composition root (C-6: F1 exposes no
        // public readiness accessor).
        F1Stack unready = unreadyStack();
        F2Chain f2 = f2Chain();
        seedF2CategoryBudget(f2);

        // Construction SUCCEEDS — no readiness verification attempted.
        AdvisoryFacade facade = new Feature3CompositionRoot()
                .createFacade(bundle(unready), f2.adapter());
        assertNotNull(facade);

        // The first request fails closed: StateIntegrityException
        // propagates unchanged — never swallowed into a fabricated result.
        StateIntegrityException ex = assertThrows(
                StateIntegrityException.class,
                () -> facade.requestAssessment(request(f2)));
        assertTrue(ex.getMessage().contains("ready"),
                "guard message preserved: " + ex.getMessage());
    }
}
