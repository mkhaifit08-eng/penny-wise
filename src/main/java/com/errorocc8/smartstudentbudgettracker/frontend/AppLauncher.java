package com.errorocc8.smartstudentbudgettracker.frontend;

import java.io.IOException;

import javafx.application.Application;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryFacade;
import com.errorocc8.smartstudentbudgettracker.advisor.application.Feature3ApplicationLifecycle;
import com.errorocc8.smartstudentbudgettracker.advisor.application.Feature3CompositionRoot;
import com.errorocc8.smartstudentbudgettracker.advisor.goal.F1SavingsTargetAdapter;
import com.errorocc8.smartstudentbudgettracker.advisor.goal.GoalFileStore;
import com.errorocc8.smartstudentbudgettracker.advisor.goal.GoalManagementService;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.F1SharedCounterFactory;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.F2SharedCounterAdapter;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.IdCounterManager;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.SharedCounterRegistry;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.DefaultF2ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter;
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
import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
import com.errorocc8.smartstudentbudgettracker.model.QuickAddKeywordMapping;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTargetOpeningAllocation;
import com.errorocc8.smartstudentbudgettracker.service.AccountBookService;
import com.errorocc8.smartstudentbudgettracker.service.CategoryService;
import com.errorocc8.smartstudentbudgettracker.service.DebtAccountService;
import com.errorocc8.smartstudentbudgettracker.service.DebtCommitmentService;
import com.errorocc8.smartstudentbudgettracker.service.DebtPaymentAllocationService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialAdjustmentService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialSummaryService;
import com.errorocc8.smartstudentbudgettracker.service.OpeningBalanceService;
import com.errorocc8.smartstudentbudgettracker.service.PayLaterInstallmentService;
import com.errorocc8.smartstudentbudgettracker.service.QuickAddParser;
import com.errorocc8.smartstudentbudgettracker.service.QuickAddService;
import com.errorocc8.smartstudentbudgettracker.service.RefundService;
import com.errorocc8.smartstudentbudgettracker.service.SavingsService;
import com.errorocc8.smartstudentbudgettracker.service.SubscriptionService;
import com.errorocc8.smartstudentbudgettracker.service.TransactionService;
import com.errorocc8.smartstudentbudgettracker.store.CategoryFileStore;
import com.errorocc8.smartstudentbudgettracker.store.CategoryStore;
import com.errorocc8.smartstudentbudgettracker.store.DebtAccountFileStore;
import com.errorocc8.smartstudentbudgettracker.store.DebtAccountStore;
import com.errorocc8.smartstudentbudgettracker.store.DebtCommitmentFileStore;
import com.errorocc8.smartstudentbudgettracker.store.DebtCommitmentStore;
import com.errorocc8.smartstudentbudgettracker.store.DebtPaymentAllocationFileStore;
import com.errorocc8.smartstudentbudgettracker.store.DebtPaymentAllocationStore;
import com.errorocc8.smartstudentbudgettracker.store.FinancialAdjustmentFileStore;
import com.errorocc8.smartstudentbudgettracker.store.FinancialAdjustmentStore;
import com.errorocc8.smartstudentbudgettracker.store.OpeningBalanceFileStore;
import com.errorocc8.smartstudentbudgettracker.store.PayLaterInstallmentFileStore;
import com.errorocc8.smartstudentbudgettracker.store.PayLaterInstallmentStore;
import com.errorocc8.smartstudentbudgettracker.store.SavingsFileStore;
import com.errorocc8.smartstudentbudgettracker.store.SavingsStore;
import com.errorocc8.smartstudentbudgettracker.store.SubscriptionFileStore;
import com.errorocc8.smartstudentbudgettracker.store.SubscriptionStore;
import com.errorocc8.smartstudentbudgettracker.store.TransactionFileStore;
import com.errorocc8.smartstudentbudgettracker.store.TransactionStore;

/**
 * Application bootstrap. Constructs every backend service, loads or
 * initialises TXT persistence (the backend owns all file I/O; the GUI only
 * collects the user's first-time setup values and confirmation), wires
 * Feature 2 and Feature 3 through their approved composition boundaries,
 * and opens the Swing main window.
 *
 * <p>The frontend never performs financial calculations, validation or
 * persistence of its own (spec §15 / §6.2).</p>
 */
public final class AppLauncher {

    /**
     * Lazily resolves the runtime data directory (PKG-04.2 Rev 3, B-01). The
     * former {@code static final} initializer anchored a path at class-load
     * time — before root freeze — and was removed; accessors must only run
     * after {@code BootstrapRootSelector.electAndFreeze()} in the entry point.
     */
    private static Path dataDir() {
        return com.errorocc8.smartstudentbudgettracker.service.AppPaths.data();
    }

    /** Every ready backend service the GUI screens consume. */
    public static final class Backend {
        public final OpeningBalanceService openingBalance;
        public final AccountBookService accountBook;
        public final TransactionService transactions;
        public final CategoryService categories;
        public final com.errorocc8.smartstudentbudgettracker.store.CategoryStore categoryStore;
        public final RefundService refunds;
        public final SavingsService savings;
        public final FinancialAdjustmentService adjustments;
        public final DebtAccountService debtAccounts;
        public final DebtCommitmentService debtCommitments;
        public final DebtPaymentAllocationService debtAllocations;
        public final PayLaterInstallmentService payLater;
        public final SubscriptionService subscriptions;
        public final QuickAddParser quickAddParser;
        public final QuickAddService quickAdd;
        public final FinancialSummaryService summary;
        public final BudgetPlannerService budgetPlanner;
        public final Feature3ApplicationLifecycle f3Lifecycle;
        public final AdvisoryFacade advisoryFacade;
        public final GoalManagementService goals;
        public final String startupWarning;
        private final Runnable budgetPlannerSaver;

        /**
         * Writes the whole Feature 2 budget plan (categories, periods, limits,
         * links, alerts, revisions) to its TXT files. Each file is rewritten
         * atomically; see BudgetPlannerRepository.saveAll for the multi-file
         * caveat.
         */
        public void saveBudgetPlanner() {
            budgetPlannerSaver.run();
        }

        Backend(OpeningBalanceService ob, AccountBookService ab, TransactionService tx,
                CategoryService cat, com.errorocc8.smartstudentbudgettracker.store.CategoryStore catStore, RefundService ref, SavingsService sav,
                FinancialAdjustmentService adj, DebtAccountService da,
                DebtCommitmentService dc, DebtPaymentAllocationService dpa,
                PayLaterInstallmentService pl, SubscriptionService sub,
                QuickAddParser qap, QuickAddService qa, FinancialSummaryService fs,
                BudgetPlannerService bp, Feature3ApplicationLifecycle lc,
                AdvisoryFacade facade, GoalManagementService goalService,
                String warning, Runnable budgetPlannerSaver) {
            this.budgetPlannerSaver = budgetPlannerSaver;
            this.openingBalance = ob;
            this.accountBook = ab;
            this.transactions = tx;
            this.categories = cat;
            this.categoryStore = catStore;
            this.refunds = ref;
            this.savings = sav;
            this.adjustments = adj;
            this.debtAccounts = da;
            this.debtCommitments = dc;
            this.debtAllocations = dpa;
            this.payLater = pl;
            this.subscriptions = sub;
            this.quickAddParser = qap;
            this.quickAdd = qa;
            this.summary = fs;
            this.budgetPlanner = bp;
            this.f3Lifecycle = lc;
            this.advisoryFacade = facade;
            this.goals = goalService;
            this.startupWarning = warning;
        }
    }

    /**
     * Boot state: either a fully ready backend, or a pending first-time
     * setup that the JavaFX onboarding view must complete before the main
     * screens unlock.
     */
    public static final class BootResult {
        public final Backend backend;          // null when setupPending
        public final boolean setupPending;     // true → show onboarding first
        public final OpeningBalanceService openingBalanceService;

        BootResult(Backend backend, boolean setupPending,
                OpeningBalanceService openingBalanceService) {
            this.backend = backend;
            this.setupPending = setupPending;
            this.openingBalanceService = openingBalanceService;
        }
    }

    /**
     * Two-phase boot. Phase 1 validates persistence and prepares services;
     * when the opening balance file is missing it reports setupPending so
     * the GUI can collect the values through the styled onboarding view.
     */
    public static BootResult prepare() throws IOException {
        Files.createDirectories(dataDir());
        OpeningBalanceFileStore openingFile =
                new OpeningBalanceFileStore(dataDir().resolve("opening_balance.txt"));
        OpeningBalanceService openingBalance = new OpeningBalanceService(openingFile);
        if (!openingFile.exists()) {
            // Build services that need no opening balance; the rest completes
            // in finishSetup once the user submits the onboarding form.
            return new BootResult(null, true, openingBalance);
        }
        return new BootResult(boot(), false, openingBalance);
    }

    /**
     * Completes boot after the onboarding view collected opening values.
     *
     * <p>Feature 1 semantics (model/SavingsTarget vs model/SavingsTargetOpeningAllocation):
     * the custom target's <em>goal amount</em> is the achievement target of the
     * {@code SavingsTarget} record, while the <em>opening allocation</em> is actual
     * money moved into that target and must sum into Initial Actual Savings. The
     * two are entered separately; the goal never inflates the opening balance.</p>
     */
    public static Backend finishSetup(BootResult pending,
            BigDecimal availableBalance, BigDecimal emergencySavings,
            BigDecimal unallocatedSavings, String customTargetName,
            BigDecimal customTargetGoal, BigDecimal customTargetAllocation) throws IOException {
        return finishSetup(pending, availableBalance, emergencySavings,
                unallocatedSavings, customTargetName, customTargetGoal,
                customTargetAllocation, dataDir());
    }

    /** Testable variant: same semantics over an explicit data directory. */
    static Backend finishSetup(BootResult pending,
            BigDecimal availableBalance, BigDecimal emergencySavings,
            BigDecimal unallocatedSavings, String customTargetName,
            BigDecimal customTargetGoal, BigDecimal customTargetAllocation,
            java.nio.file.Path dataDir) throws IOException {
        boolean hasTarget = customTargetGoal.signum() > 0;
        SavingsTargetOpeningAllocation[] allocations = hasTarget && customTargetAllocation.signum() > 0
                ? new SavingsTargetOpeningAllocation[] {
                        new SavingsTargetOpeningAllocation(
                                "CUSTOM-" + customTargetName.toUpperCase().replace(' ', '-'),
                                customTargetAllocation) }
                : new SavingsTargetOpeningAllocation[0];
        OpeningBalance opening = pending.openingBalanceService.initialize(
                availableBalance,
                emergencySavings.add(unallocatedSavings).add(customTargetAllocation),
                emergencySavings, unallocatedSavings, allocations);
        String customTargetId = hasTarget ? allocations.length > 0
                ? allocations[0].targetId() : targetIdFor(customTargetName) : null;
        return boot(opening, customTargetId, customTargetName, customTargetGoal, dataDir);
    }

    private static String targetIdFor(String customTargetName) {
        return "CUSTOM-" + customTargetName.toUpperCase().replace(' ', '-');
    }

    /** Launches the JavaFX GUI. */
    public static void main(String[] args) {
        Application.launch(BudgetTrackerApp.class, args);
    }

    // ------------------------------------------------------------------
    // Backend construction, in dependency order
    // ------------------------------------------------------------------

    /** Full boot from an existing opening balance (no pending custom target). */
    static Backend boot() throws IOException {
        return boot(dataDir());
    }

    /** Testable boot over an explicit data directory. */
    static Backend boot(java.nio.file.Path dataDir) throws IOException {
        OpeningBalanceFileStore openingFile =
                new OpeningBalanceFileStore(dataDir.resolve("opening_balance.txt"));
        OpeningBalanceService openingBalance = new OpeningBalanceService(openingFile);
        OpeningBalance opening = openingBalance.loadExisting();
        return boot(opening, null, null, null, dataDir);
    }

    private static Backend boot(OpeningBalance opening, String customTargetId,
            String customTargetName, java.nio.file.Path dataDir) throws IOException {
        return boot(opening, customTargetId, customTargetName, null, dataDir);
    }

    private static Backend boot(OpeningBalance opening, String customTargetId,
            String customTargetName, BigDecimal customTargetGoal,
            java.nio.file.Path dataDir) throws IOException {
        Files.createDirectories(dataDir);
        LocalDate today = LocalDate.now();
        StringBuilder warning = new StringBuilder();

        // Shared ID counter manager (C-4): one manager, all features register.
        // A fresh installation has no installation-state record; the counter
        // manager fails closed until CONFIRMED_NEW is recorded (C4-WP02), so
        // record it once before any allocation.
        java.nio.file.Path counterFile = dataDir.resolve("id_counters.txt");
        if (!com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState
                .isEstablished(counterFile)) {
            com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState
                    .write(counterFile,
                            com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState.Status.CONFIRMED_NEW);
        }
        IdCounterManager sharedCounters = new IdCounterManager(
                counterFile, dataDir.resolve("id_counters.lock"));
        SharedCounterRegistry.registerAll(sharedCounters);
        F1SharedCounterFactory f1Counters = new F1SharedCounterFactory(sharedCounters);

        // ---- Feature 1: opening balance service (re-load persisted state so
        // the account book supplier holds the current value) ----
        OpeningBalanceFileStore openingFile =
                new OpeningBalanceFileStore(dataDir.resolve("opening_balance.txt"));
        OpeningBalanceService openingBalance = new OpeningBalanceService(openingFile);
        openingBalance.loadExisting();
        AccountBookService accountBook = openingBalance.accountBookService();

        // ---- Feature 1: categories ----
        CategoryStore categoryStore = new CategoryStore();
        CategoryFileStore categoryFile = new CategoryFileStore(dataDir.resolve("categories.txt"));
        CategoryService categories = new CategoryService(categoryStore, categoryFile,
                f1Counters.categoryIdFunction());
        loadOrInit("categories", categoryFile.exists(),
                () -> categories.loadExisting(), () -> categories.initializeEmpty(true), warning);

        // ---- Feature 1: savings (before adjustments, which depend on it) ----
        SavingsStore savingsStore = new SavingsStore();
        SavingsFileStore savingsFile = new SavingsFileStore(dataDir.resolve("savings.txt"));
        SavingsService savings = new SavingsService(savingsStore, savingsFile,
                localCounter("SAV"));
        if (!savingsFile.exists()) {
            // The opening allocation references a custom target, so the
            // matching target must exist before initialize() validates it.
            // The goal amount is the user's achievement goal; the money
            // actually placed in the target is the opening allocation.
            com.errorocc8.smartstudentbudgettracker.model.SavingsTarget[] initialTargets =
                    customTargetId == null
                            ? new com.errorocc8.smartstudentbudgettracker.model.SavingsTarget[0]
                            : new com.errorocc8.smartstudentbudgettracker.model.SavingsTarget[] {
                                    new com.errorocc8.smartstudentbudgettracker.model.SavingsTarget(
                                            customTargetId, customTargetName, customTargetGoal) };
            savings.initialize(opening, initialTargets, true);
        } else {
            savings.loadExisting(opening);
        }

        // ---- Feature 1: financial adjustments ----
        FinancialAdjustmentStore adjustmentStore = new FinancialAdjustmentStore();
        FinancialAdjustmentFileStore adjustmentFile =
                new FinancialAdjustmentFileStore(dataDir.resolve("financial_adjustments.txt"));
        FinancialAdjustmentService adjustments = new FinancialAdjustmentService(
                adjustmentStore, adjustmentFile,
                localCounter("ADJ"),
                accountBook, savings);
        if (!adjustmentFile.exists()) {
            adjustments.initializeEmpty(true);
        } else {
            adjustments.loadExisting();
        }

        // ---- Feature 1: debt ----
        DebtAccountStore debtAccountStore = new DebtAccountStore();
        DebtAccountFileStore debtAccountFile = new DebtAccountFileStore(dataDir.resolve("debt_accounts.txt"));
        DebtAccountService debtAccounts = new DebtAccountService(debtAccountStore, debtAccountFile,
                localCounter("DBT"));
        loadOrInit("debt accounts", debtAccountFile.exists(),
                () -> debtAccounts.loadExisting(), () -> debtAccounts.initializeEmpty(true), warning);

        DebtCommitmentStore commitmentStore = new DebtCommitmentStore();
        DebtCommitmentFileStore commitmentFile = new DebtCommitmentFileStore(dataDir.resolve("debt_commitments.txt"));
        DebtCommitmentService debtCommitments = new DebtCommitmentService(commitmentStore, commitmentFile,
                debtAccountStore,
                localCounter("CMT"));
        loadOrInit("debt commitments", commitmentFile.exists(),
                () -> debtCommitments.loadExisting(), () -> debtCommitments.initializeEmpty(true), warning);

        DebtPaymentAllocationStore allocationStore = new DebtPaymentAllocationStore();
        DebtPaymentAllocationFileStore allocationFile =
                new DebtPaymentAllocationFileStore(dataDir.resolve("debt_payment_allocations.txt"));

        PayLaterInstallmentStore installmentStore = new PayLaterInstallmentStore();
        PayLaterInstallmentFileStore installmentFile =
                new PayLaterInstallmentFileStore(dataDir.resolve("paylater_installments.txt"));

        // ---- Feature 1: transactions (needs debt allocation supplier) ----
        TransactionStore transactionStore = new TransactionStore();
        TransactionFileStore transactionFile = new TransactionFileStore(dataDir.resolve("transactions.txt"));
        TransactionService transactions = new TransactionService(transactionStore, categoryStore,
                f1Counters.transactionIdSupplier(), transactionFile, accountBook,
                adjustments::getAll, allocationStore::getAll);
        loadOrInit("transactions", transactionFile.exists(),
                () -> transactions.loadExisting(today), () -> transactions.initializeEmpty(true), warning);

        // Debt payment allocations reference expenses; construct after transactions load.
        DebtPaymentAllocationService debtAllocations = new DebtPaymentAllocationService(
                allocationStore, allocationFile, debtAccountStore, transactionStore, null,
                localCounter("ALC"));
        loadOrInit("debt payment allocations", allocationFile.exists(),
                () -> debtAllocations.loadExisting(), () -> debtAllocations.initializeEmpty(true), warning);

        PayLaterInstallmentService payLater = new PayLaterInstallmentService(
                installmentStore, installmentFile, debtAccountStore,
                localCounter("PLI"));
        loadOrInit("PayLater installments", installmentFile.exists(),
                () -> payLater.loadExisting(), () -> payLater.initializeEmpty(true), warning);

        // ---- Feature 1: refunds, quick-add, subscriptions ----
        RefundService refunds = new RefundService(transactionStore, categoryStore, transactionFile,
                f1Counters.transactionIdSupplier());
        SubscriptionStore subscriptionStore = new SubscriptionStore();
        SubscriptionFileStore subscriptionFile = new SubscriptionFileStore(dataDir.resolve("subscriptions.txt"));
        SubscriptionService subscriptions = new SubscriptionService(subscriptionStore, subscriptionFile,
                localCounter("SUB"));
        loadOrInit("subscriptions", subscriptionFile.exists(),
                () -> subscriptions.loadExisting(), () -> subscriptions.initializeEmpty(true), warning);

        QuickAddParser quickAddParser = new QuickAddParser(categoryStore, defaultQuickAddMappings());
        QuickAddService quickAdd = new QuickAddService();

        // ---- Feature 1: financial summary ----
        FinancialSummaryService summary = new FinancialSummaryService(accountBook, savings, adjustments::getAll);

        // ---- Feature 2: budget planner ----
        // The service owns its stores; load the persisted TXT files directly
        // into those same stores so the service sees the saved plan, and
        // keep the repository so the plan can be written back (see
        // Backend.saveBudgetPlanner). Previously the files were loaded into
        // separate stores the service never used, and nothing was saved.
        F2SharedCounterAdapter f2CounterAdapter = new F2SharedCounterAdapter(sharedCounters);
        IdCounterRepository f2Counters = new IdCounterRepository(f2CounterAdapter);
        F1TransactionReadAdapter f1ReadAdapter = new F1TransactionReadAdapter(transactions, categories);
        BudgetPlannerService budgetPlanner = new BudgetPlannerService(f2Counters, f1ReadAdapter);
        BudgetCategoryStore bpCategories = budgetPlanner.getCategories();
        BudgetPeriodStore bpPeriods = budgetPlanner.getPeriods();
        CategoryBudgetStore bpBudgets = budgetPlanner.getBudgets();
        IncomeAllocationStore bpAllocations = budgetPlanner.getAllocations();
        CategoryMappingStore bpMappings = budgetPlanner.getMappings();
        BudgetAlertStore bpAlerts = budgetPlanner.getAlerts();
        AlertThresholdStateStore bpThresholdStates = budgetPlanner.getThresholdStates();
        BudgetRevisionStore bpRevisions = budgetPlanner.getRevisions();
        BudgetPlannerRepository bpRepository = new BudgetPlannerRepository(dataDir,
                bpCategories, bpPeriods, bpBudgets, bpAllocations, bpMappings,
                bpAlerts, bpThresholdStates, bpRevisions, f2Counters);
        try {
            bpRepository.loadAll(bpCategories, bpPeriods, bpBudgets, bpAllocations,
                    bpMappings, bpAlerts, bpThresholdStates, bpRevisions);
        } catch (RuntimeException corruptedBudget) {
            // The repository quarantines the bad file before rethrowing.
            throw new IOException("Budget plan data could not be loaded: "
                    + corruptedBudget.getMessage(), corruptedBudget);
        }
        Runnable budgetPlannerSaver = () -> bpRepository.saveAll(bpCategories, bpPeriods, bpBudgets,
                bpAllocations, bpMappings, bpAlerts, bpThresholdStates, bpRevisions);

        // ---- Feature 3: advisor lifecycle (composition root wiring) ----
        Feature3ApplicationLifecycle f3Lifecycle = new Feature3ApplicationLifecycle();
        Feature3CompositionRoot.F1AdapterServices f1Services =
                new Feature3CompositionRoot.F1AdapterServices(transactions, summary,
                        accountBook, adjustments, savings, debtAccounts, debtCommitments,
                        debtAllocations, payLater, subscriptions);
        F2ReadAdapter f2ReadAdapter = new DefaultF2ReadAdapter(budgetPlanner);
        // Final production readiness programme: bind the production F1/F2
        // action executors to the real owner services (approved technical
        // settings). The owner services remain the sole mutation authorities.
        f3Lifecycle.setProductionExecutorFactories(
                new com.errorocc8.smartstudentbudgettracker.advisor.action.F1ExecutorFactory() {
                    @Override
                    public com.errorocc8.smartstudentbudgettracker.advisor.action
                            .F1ActionExecutorPort create() {
                        return new com.errorocc8.smartstudentbudgettracker.advisor.action.F1SavingsActionExecutor(savings);
                    }
                },
                new com.errorocc8.smartstudentbudgettracker.advisor.action.F2ExecutorFactory() {
                    @Override
                    public com.errorocc8.smartstudentbudgettracker.advisor.action
                            .F2ActionExecutorPort create() {
                        return new com.errorocc8.smartstudentbudgettracker.advisor.action.F2BudgetActionExecutor(budgetPlanner);
                    }
                });
        f3Lifecycle.start(f1Services, f2ReadAdapter);
        AdvisoryFacade advisoryFacade = f3Lifecycle.getAdvisoryFacade();

        GoalManagementService goals;
        try {
            goals = new GoalManagementService(
                    new GoalFileStore(dataDir.resolve("f3_goals.txt")),
                    new F1SavingsTargetAdapter());
        } catch (com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException corruptedGoals) {
            throw new IOException("Goal data is corrupted: " + corruptedGoals.getMessage(), corruptedGoals);
        }

        return new Backend(openingBalance, accountBook, transactions, categories, categoryStore, refunds,
                savings, adjustments, debtAccounts, debtCommitments, debtAllocations,
                payLater, subscriptions, quickAddParser, quickAdd, summary,
                budgetPlanner, f3Lifecycle, advisoryFacade, goals,
                warning.length() == 0 ? null : warning.toString().trim(), budgetPlannerSaver);
    }

    /**
     * ID supplier for F1 entities outside the shared 12-counter registry
     * (C4-WP02 Ruling 6: subscription, debt, adjustment, pay-later and
     * savings-movement IDs). Simple in-process counter with a padded
     * prefix; the spec requires unique, non-reused IDs per session.
     */
    private static java.util.function.Supplier<String> localCounter(String prefix) {
        final int[] next = { 1 };
        return () -> prefix + "-" + String.format("%04d", next[0]++);
    }

    /** Functional-interface carrier for load-or-initialise calls. */
    private interface StorageAction {
        void run() throws IOException;
    }

    /**
     * Loads existing TXT data, or creates a fresh file for a first-time
     * installation. Failures are surfaced to the user at startup instead of
     * being silently swallowed (spec §12.3).
     */
    private static void loadOrInit(String label, boolean fileExists,
            StorageAction load, StorageAction init, StringBuilder warning) throws IOException {
        try {
            if (fileExists) {
                load.run();
            } else {
                init.run();
            }
        } catch (IOException failure) {
            warning.append("Feature data could not be loaded for ").append(label)
                    .append(": ").append(failure.getMessage()).append('\n');
        }
    }

    /**
     * Default Quick-Add keyword mappings, seeded from the standard expense
     * categories (spec §3.11; arrays only — no Collections).
     */
    private static QuickAddKeywordMapping[] defaultQuickAddMappings() {
        return new QuickAddKeywordMapping[] {
                new QuickAddKeywordMapping("lunch", "STD-EXPENSE-FOOD-BEVERAGES"),
                new QuickAddKeywordMapping("dinner", "STD-EXPENSE-FOOD-BEVERAGES"),
                new QuickAddKeywordMapping("breakfast", "STD-EXPENSE-FOOD-BEVERAGES"),
                new QuickAddKeywordMapping("food", "STD-EXPENSE-FOOD-BEVERAGES"),
                new QuickAddKeywordMapping("grab", "STD-EXPENSE-TRANSPORTATION"),
                new QuickAddKeywordMapping("bus", "STD-EXPENSE-TRANSPORTATION"),
                new QuickAddKeywordMapping("train", "STD-EXPENSE-TRANSPORTATION"),
                new QuickAddKeywordMapping("petrol", "STD-EXPENSE-TRANSPORTATION"),
                new QuickAddKeywordMapping("salary", "STD-INCOME-PART-TIME-JOB"),
                new QuickAddKeywordMapping("allowance", "STD-INCOME-ALLOWANCE"),
                new QuickAddKeywordMapping("scholarship", "STD-INCOME-SCHOLARSHIP")
        };
    }
}
