package com.errorocc8.smartstudentbudgettracker.advisor.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import org.junit.jupiter.api.extension.ExtendWith;
import com.errorocc8.smartstudentbudgettracker.bootstrap.TestAppRootExtension;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.function.Function;

import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.exception.AdvisoryValidationException;
import com.errorocc8.smartstudentbudgettracker.advisor.exception.StateIntegrityException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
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

/**
 * Focused unit tests for the Feature 3 composition root (WP09-02).
 *
 * <p>STUB-BASED TESTS — NOT full integration tests, and NOT production
 * end-to-end verification (C-2 outstanding: F2's production F1ReadAdapter
 * implementation does not exist). The F1 dependencies are REAL service
 * instances built with the lightest legal in-memory wiring and deliberately
 * NEVER loaded or initialised — their private ready flags stay false, which
 * is exactly the fail-closed path the composition root must preserve (it
 * performs no readiness verification of its own, per the WP09-01 §6.1
 * contract). The F2 dependency is a minimal anonymous stub of the frozen
 * {@link F2ReadAdapter} interface.</p>
 *
 * <p>Scope: construction wiring and boundary validation only. Scoring,
 * snapshots, persistence and AI are absent by design (D-3 Option B).</p>
 */
@ExtendWith(TestAppRootExtension.class)
class Wp0702CompositionRootTest {

    private static final java.nio.file.Path TEST_DIR = java.nio.file.Path.of(
            System.getProperty("java.io.tmpdir"), "wp0902-tests");

    // ==================== F1 fixtures (real services, never loaded) ====================

    private static OpeningBalance openingBalance() {
        return new OpeningBalance(LocalDate.of(2026, 1, 1),
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, new com.errorocc8.smartstudentbudgettracker
                        .model.SavingsTargetOpeningAllocation[0]);
    }

    private static AccountBookService accountBook() {
        return new AccountBookService(openingBalance());
    }

    private static SavingsService savings() {
        return new SavingsService(new SavingsStore(),
                new SavingsFileStore(TEST_DIR.resolve("savings.txt")),
                () -> "TEST-000001");
    }

    private static FinancialAdjustmentService adjustments() {
        return new FinancialAdjustmentService(
                new FinancialAdjustmentStore(),
                new FinancialAdjustmentFileStore(
                        TEST_DIR.resolve("adjustments.txt")),
                () -> "TEST-000001", accountBook(), savings());
    }

    private static FinancialSummaryService summaryService() {
        return new FinancialSummaryService(accountBook(), savings(),
                () -> new com.errorocc8.smartstudentbudgettracker.model
                        .FinancialAdjustment[0]);
    }

    /** Real TransactionService, never loaded — ready flag stays false. */
    private static TransactionService neverLoadedTransactions() {
        return new TransactionService(new TransactionStore(),
                new CategoryStore(), () -> "TEST-000001",
                new com.errorocc8.smartstudentbudgettracker.store
                        .TransactionFileStore(
                        TEST_DIR.resolve("transactions.txt")),
                accountBook(), () -> new com.errorocc8.smartstudentbudgettracker
                        .model.FinancialAdjustment[0],
                () -> new com.errorocc8.smartstudentbudgettracker.model
                        .DebtPaymentAllocation[0]);
    }

    /** Valid bundle: all four required services non-null, six optional null. */
    private static Feature3CompositionRoot.F1AdapterServices validBundle() {
        return new Feature3CompositionRoot.F1AdapterServices(
                neverLoadedTransactions(), summaryService(), accountBook(),
                adjustments(), null, null, null, null, null, null);
    }

    // ==================== F2 stub (anonymous, frozen interface) ====================

    private static F2ReadAdapter emptyF2Stub() {
        return new F2ReadAdapter() {
            @Override
            public MonthlyBudgetInfo[] getMonthlyBudgets(String budgetPeriodId) {
                return new MonthlyBudgetInfo[0];
            }

            @Override
            public MonthlyBudgetInfo getMonthlyBudget(String budgetPeriodId,
                    String categoryId) {
                return new MonthlyBudgetInfo(null, budgetPeriodId, categoryId,
                        null, false, SourceStatus.UNAVAILABLE);
            }

            @Override
            public IncomeAllocationInfo[] getIncomeAllocations(
                    String budgetPeriodId) {
                return new IncomeAllocationInfo[0];
            }

            @Override
            public IncomeAllocationInfo getIncomeAllocation(
                    String budgetPeriodId, String categoryId) {
                return new IncomeAllocationInfo(null, budgetPeriodId,
                        categoryId, null, null, null, SourceStatus.MISSING);
            }

            @Override
            public UtilisationInfo getUtilisation(String budgetPeriodId,
                    String categoryId) {
                return new UtilisationInfo(budgetPeriodId, categoryId, null,
                        null, null, null, null, null, false, false,
                        SourceStatus.UNAVAILABLE);
            }

            @Override
            public AggregateBURInfo getAggregateBUR(String budgetPeriodId) {
                return new AggregateBURInfo(budgetPeriodId, null,
                        SourceStatus.INSUFFICIENT);
            }

            @Override
            public CategoryInfo[] getActiveBudgetCategories() {
                return new CategoryInfo[0];
            }

            @Override
            public String resolveBudgetCategory(String transactionCategoryId,
                    LocalDate transactionDate) {
                return null;
            }

            @Override
            public String[] getTriggeredAlertIds(String budgetPeriodId) {
                return new String[0];
            }

            @Override
            public String getLatestRevisionId(String entityType,
                    String entityId) {
                return null;
            }

            @Override
            public void addChangeListener(
                    java.util.function.Consumer<ChangeNotification> listener) {
                // no notifications from the stub
            }
        };
    }

    // ==================== 7.1 record validation ====================

    @Test
    void requiredSlotTransactionsRejectsNull() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new Feature3CompositionRoot.F1AdapterServices(
                        null, summaryService(), accountBook(), adjustments(),
                        null, null, null, null, null, null));
        assertTrue(ex.getMessage().contains("transactions"));
    }

    @Test
    void requiredSlotSummaryServiceRejectsNull() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new Feature3CompositionRoot.F1AdapterServices(
                        neverLoadedTransactions(), null, accountBook(),
                        adjustments(), null, null, null, null, null, null));
        assertTrue(ex.getMessage().contains("summaryService"));
    }

    @Test
    void requiredSlotAccountBookRejectsNull() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new Feature3CompositionRoot.F1AdapterServices(
                        neverLoadedTransactions(), summaryService(), null,
                        adjustments(), null, null, null, null, null, null));
        assertTrue(ex.getMessage().contains("accountBook"));
    }

    @Test
    void requiredSlotAdjustmentsRejectsNull() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new Feature3CompositionRoot.F1AdapterServices(
                        neverLoadedTransactions(), summaryService(),
                        accountBook(), null,
                        null, null, null, null, null, null));
        assertTrue(ex.getMessage().contains("adjustments"));
    }

    @Test
    void allSixOptionalComponentsAcceptNull() {
        Feature3CompositionRoot.F1AdapterServices bundle = validBundle();
        assertNull(bundle.savings());
        assertNull(bundle.debtAccounts());
        assertNull(bundle.debtCommitments());
        assertNull(bundle.debtAllocations());
        assertNull(bundle.payLaterInstallments());
        assertNull(bundle.subscriptions());
    }

    @Test
    void recordHasExactlyTenComponents() {
        java.lang.reflect.RecordComponent[] components =
                Feature3CompositionRoot.F1AdapterServices.class
                        .getRecordComponents();
        // exactly ten components, in the approved order
        assertEquals(10, components.length);
        // exact component names, types and ordering (approved contract)
        String[] expectedNames = { "transactions", "summaryService",
                "accountBook", "adjustments", "savings", "debtAccounts",
                "debtCommitments", "debtAllocations", "payLaterInstallments",
                "subscriptions" };
        Class<?>[] expectedTypes = {
                TransactionService.class,
                FinancialSummaryService.class,
                AccountBookService.class,
                FinancialAdjustmentService.class,
                com.errorocc8.smartstudentbudgettracker.service.SavingsService.class,
                com.errorocc8.smartstudentbudgettracker.service.DebtAccountService.class,
                com.errorocc8.smartstudentbudgettracker.service.DebtCommitmentService.class,
                com.errorocc8.smartstudentbudgettracker.service.DebtPaymentAllocationService.class,
                com.errorocc8.smartstudentbudgettracker.service.PayLaterInstallmentService.class,
                com.errorocc8.smartstudentbudgettracker.service.SubscriptionService.class };
        for (int i = 0; i < components.length; i++) {
            assertEquals(expectedNames[i], components[i].getName(),
                    "component " + i + " name");
            assertEquals(expectedTypes[i], components[i].getType(),
                    "component " + i + " type");
        }
    }

    // ==================== 7.2 createFacade validation ====================

    @Test
    void createFacadeRejectsNullBundle() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new Feature3CompositionRoot().createFacade(null,
                        emptyF2Stub()));
        assertTrue(ex.getMessage().contains("f1Services"));
    }

    @Test
    void createFacadeRejectsNullF2Adapter() {
        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new Feature3CompositionRoot().createFacade(validBundle(),
                        null));
        assertTrue(ex.getMessage().contains("f2Adapter"));
    }

    // ==================== 7.3 successful composition (stub-based) ====================

    @Test
    void validDependenciesProduceFacade() {
        AdvisoryFacade facade = new Feature3CompositionRoot()
                .createFacade(validBundle(), emptyF2Stub());
        assertNotNull(facade);
    }

    // ==================== 7.4 WP06 contract preservation (stub-based) ====================

    @Test
    void composedFacadePreservesWp06NullRequestValidation() {
        AdvisoryFacade facade = new Feature3CompositionRoot()
                .createFacade(validBundle(), emptyF2Stub());
        assertThrows(AdvisoryValidationException.class,
                () -> facade.requestAssessment(null));
    }

    @Test
    void composedFacadePreservesWp06NullPeriodValidation() {
        // DataPeriod itself rejects end-before-start at construction, so the
        // facade-reachable invalid-period path is the null-period request
        AdvisoryFacade facade = new Feature3CompositionRoot()
                .createFacade(validBundle(), emptyF2Stub());
        assertThrows(AdvisoryValidationException.class,
                () -> facade.requestAssessment(new AdvisoryRequest(null,
                        m -> "F2PRD-TEST01")));
    }

    @Test
    void composedFacadePreservesWp06NullMonthKeyValidation() {
        AdvisoryFacade facade = new Feature3CompositionRoot()
                .createFacade(validBundle(), emptyF2Stub());
        AdvisoryRequest request = new AdvisoryRequest(
                new DataPeriod(YearMonth.of(2026, 12), YearMonth.of(2026, 12)),
                null);
        assertThrows(AdvisoryValidationException.class,
                () -> facade.requestAssessment(request));
    }

    // ==================== 7.5 F1 failure behaviour at request time ====================

    @Test
    void unreadyF1ServiceFailsClosedAtRequestTime() {
        // The F1 services in the bundle are never loaded; the facade is
        // still CONSTRUCTED successfully (no readiness probing — WP09-01
        // §6.1 contract) and the not-ready state surfaces at first use as
        // StateIntegrityException (decision 7), propagated unchanged.
        AdvisoryFacade facade = new Feature3CompositionRoot()
                .createFacade(validBundle(), emptyF2Stub());
        AdvisoryRequest request = new AdvisoryRequest(
                new DataPeriod(YearMonth.of(2026, 12), YearMonth.of(2026, 12)),
                m -> "F2PRD-TEST01");
        StateIntegrityException ex = assertThrows(
                StateIntegrityException.class,
                () -> facade.requestAssessment(request));
        assertTrue(ex.getMessage().contains("ready guard")
                        || ex.getMessage().contains("ready"),
                "guard message must be preserved: " + ex.getMessage());
    }

    // ==================== structural invariants ====================

    @Test
    void compositionRootIsStateless() {
        Field[] fields = Feature3CompositionRoot.class.getDeclaredFields();
        assertEquals(0, fields.length,
                "Feature3CompositionRoot must be stateless (no fields)");
    }

    @Test
    void compositionRootIsFinalAndPublic() {
        assertTrue(Modifier.isFinal(
                Feature3CompositionRoot.class.getModifiers()));
        assertTrue(Modifier.isPublic(
                Feature3CompositionRoot.class.getModifiers()));
    }

    @Test
    void compositionRootExposesSinglePublicMethod() {
        long publicDeclared = java.util.Arrays.stream(
                Feature3CompositionRoot.class.getDeclaredMethods())
                .filter(m -> Modifier.isPublic(m.getModifiers())
                        && !m.isSynthetic())
                .count();
        assertEquals(1, publicDeclared,
                "only createFacade may be public on the root");
    }
}
