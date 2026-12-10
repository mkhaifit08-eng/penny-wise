package com.errorocc8.smartstudentbudgettracker.advisor.integration;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.DefaultF2ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter.AggregateBURInfo;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter.CategoryInfo;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter.IncomeAllocationInfo;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter.MonthlyBudgetInfo;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter.SourceStatus;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter.UtilisationInfo;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.service.BudgetPlannerService;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.IdCounterRepository;

/**
 * WP06-02C focused tests for {@link F2EvidenceAdapter}: every supported
 * family, status mappings, missing-vs-zero, target-vs-actual, individual
 * mapping dates, unmapped results, revision provenance and null
 * semantics, alert suppression, read-only boundary, and error handling.
 * Stub-based tests give precise status control; live-wire tests run the
 * adapter over the real DefaultF2ReadAdapter + BudgetPlannerService.
 */
class Wp0602CF2EvidenceAdapterTest {

    private static final YearMonth MARCH = YearMonth.of(2026, 3);
    private static final DataPeriod SINGLE_MONTH = new DataPeriod(MARCH, MARCH);
    private static final String F2_PERIOD = "F2PRD-000003";
    private static final LocalDate MAR_05 = LocalDate.of(2026, 3, 5);
    private static final LocalDate MAR_21 = LocalDate.of(2026, 3, 21);

    // ============ stub F2 boundary for precise status control ============

    private static class StubF2 implements F2ReadAdapter {
        MonthlyBudgetInfo[] budgets = new MonthlyBudgetInfo[0];
        IncomeAllocationInfo[] allocations = new IncomeAllocationInfo[0];
        CategoryInfo[] categories = new CategoryInfo[0];
        UtilisationInfo utilisation;
        AggregateBURInfo aggregateBur;
        String resolvedMapping;
        String latestRevisionId;

        @Override
        public MonthlyBudgetInfo[] getMonthlyBudgets(String budgetPeriodId) {
            return budgets;
        }

        @Override
        public MonthlyBudgetInfo getMonthlyBudget(String budgetPeriodId, String categoryId) {
            for (MonthlyBudgetInfo b : budgets) {
                if (b.categoryId().equals(categoryId)) {
                    return b;
                }
            }
            return new MonthlyBudgetInfo(null, budgetPeriodId, categoryId, null,
                    false, SourceStatus.MISSING);
        }

        @Override
        public IncomeAllocationInfo[] getIncomeAllocations(String budgetPeriodId) {
            return allocations;
        }

        @Override
        public IncomeAllocationInfo getIncomeAllocation(String budgetPeriodId, String categoryId) {
            for (IncomeAllocationInfo a : allocations) {
                if (a.categoryId().equals(categoryId)) {
                    return a;
                }
            }
            return new IncomeAllocationInfo(null, budgetPeriodId, categoryId,
                    null, null, null, SourceStatus.MISSING);
        }

        @Override
        public UtilisationInfo getUtilisation(String budgetPeriodId, String categoryId) {
            return utilisation;
        }

        @Override
        public AggregateBURInfo getAggregateBUR(String budgetPeriodId) {
            return aggregateBur;
        }

        @Override
        public CategoryInfo[] getActiveBudgetCategories() {
            return categories;
        }

        @Override
        public String resolveBudgetCategory(String transactionCategoryId, LocalDate transactionDate) {
            return resolvedMapping;
        }

        @Override
        public String[] getTriggeredAlertIds(String budgetPeriodId) {
            return new String[] { "F2ALR-000001" };
        }

        @Override
        public String getLatestRevisionId(String entityType, String entityId) {
            return latestRevisionId;
        }

        @Override
        public void addChangeListener(java.util.function.Consumer<ChangeNotification> listener) {
            // not consumed by the F3 adapter (poll-based currentness)
        }
    }

    private static EvidenceRequest request(EvidenceFamily... families) {
        return new EvidenceRequest(families, SINGLE_MONTH, F2_PERIOD, null);
    }

    private static EvidenceItem singleItem(EvidenceResult result, EvidenceFamily family) {
        for (EvidenceItem item : result.items()) {
            if (item.family() == family) {
                return item;
            }
        }
        return null;
    }

    // ============ construction ============

    @Test
    void nullF2AdapterRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new F2EvidenceAdapter(null));
    }

    @Test
    void nullRequestRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new F2EvidenceAdapter(new StubF2()).retrieve(null));
    }

    // ============ MONTHLY_BUDGETS ============

    @Test
    void monthlyBudgetAvailablePreservesValuesAndProvenance() {
        StubF2 stub = new StubF2();
        stub.budgets = new MonthlyBudgetInfo[] {
                new MonthlyBudgetInfo("F2BUD-000001", F2_PERIOD, "F2CAT-000003",
                        new BigDecimal("300.00"), false, SourceStatus.AVAILABLE) };
        stub.latestRevisionId = "F2REV-000005";
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.MONTHLY_BUDGETS));
        EvidenceItem item = singleItem(result, EvidenceFamily.MONTHLY_BUDGETS);
        assertNotNull(item);
        assertEquals(SourceAvailability.AVAILABLE, item.availability());
        assertEquals(MARCH, item.period());
        EvidencePayload.MonthlyBudgetPayload payload =
                (EvidencePayload.MonthlyBudgetPayload) item.payload();
        assertEquals(0, payload.plannedAmount().compareTo(new BigDecimal("300.00")));
        assertFalse(payload.zeroSpendingBudget());
        assertEquals("F2", item.provenance().ownerFeature());
        assertEquals("CategoryBudget", item.provenance().entityType());
        assertEquals("F2BUD-000001", item.provenance().entityId());
        assertEquals("F2REV-000005", item.provenance().revisionId());
    }

    @Test
    void monthlyBudgetMissingIsNotZero() {
        StubF2 stub = new StubF2();
        stub.budgets = new MonthlyBudgetInfo[] {
                new MonthlyBudgetInfo(null, F2_PERIOD, "F2CAT-000003", null,
                        false, SourceStatus.MISSING) };
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.MONTHLY_BUDGETS));
        EvidenceItem item = singleItem(result, EvidenceFamily.MONTHLY_BUDGETS);
        assertEquals(SourceAvailability.MISSING, item.availability());
        assertTrue(item.payload() instanceof EvidencePayload.NoPayload);
        assertTrue(((EvidencePayload.NoPayload) item.payload()).reason().contains("MISSING"));
        // identityless provenance: no record id exists to fabricate
        assertNull(item.provenance().entityId());
        assertNull(item.provenance().revisionId());
    }

    @Test
    void monthlyBudgetExplicitZeroDistinguishable() {
        StubF2 stub = new StubF2();
        stub.budgets = new MonthlyBudgetInfo[] {
                new MonthlyBudgetInfo("F2BUD-000002", F2_PERIOD, "F2CAT-000003",
                        new BigDecimal("0.00"), true, SourceStatus.AVAILABLE) };
        stub.latestRevisionId = "F2REV-000006";
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.MONTHLY_BUDGETS));
        EvidenceItem item = singleItem(result, EvidenceFamily.MONTHLY_BUDGETS);
        assertEquals(SourceAvailability.AVAILABLE, item.availability());
        EvidencePayload.MonthlyBudgetPayload payload =
                (EvidencePayload.MonthlyBudgetPayload) item.payload();
        assertEquals(0, payload.plannedAmount().signum());
        assertTrue(payload.zeroSpendingBudget());
        assertNotNull(item.provenance().entityId());
    }

    @Test
    void monthlyBudgetUnavailablePreservedWithReason() {
        StubF2 stub = new StubF2();
        stub.budgets = new MonthlyBudgetInfo[] {
                new MonthlyBudgetInfo(null, F2_PERIOD, "F2CAT-000003", null,
                        false, SourceStatus.UNAVAILABLE) };
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.MONTHLY_BUDGETS));
        EvidenceItem item = singleItem(result, EvidenceFamily.MONTHLY_BUDGETS);
        assertEquals(SourceAvailability.UNAVAILABLE, item.availability());
        assertEquals("F2 source status: UNAVAILABLE",
                ((EvidencePayload.NoPayload) item.payload()).reason());
    }

    // ============ INCOME_ALLOCATIONS ============

    @Test
    void allocationTargetAndActualPreserved() {
        StubF2 stub = new StubF2();
        stub.allocations = new IncomeAllocationInfo[] {
                new IncomeAllocationInfo("F2ALC-000001", F2_PERIOD, "F2CAT-000003",
                        new BigDecimal("500.00"), new BigDecimal("620.00"),
                        new BigDecimal("120.00"), SourceStatus.AVAILABLE) };
        stub.latestRevisionId = "F2REV-000007";
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.INCOME_ALLOCATIONS));
        EvidenceItem item = singleItem(result, EvidenceFamily.INCOME_ALLOCATIONS);
        assertEquals(SourceAvailability.AVAILABLE, item.availability());
        EvidencePayload.IncomeAllocationPayload payload =
                (EvidencePayload.IncomeAllocationPayload) item.payload();
        assertEquals(0, payload.target().compareTo(new BigDecimal("500.00")));
        assertEquals(0, payload.actual().compareTo(new BigDecimal("620.00")));
        assertEquals(0, payload.overAllocated().compareTo(new BigDecimal("120.00")));
        assertEquals("IncomeAllocation", item.provenance().entityType());
        assertEquals("F2ALC-000001", item.provenance().entityId());
        assertEquals("F2REV-000007", item.provenance().revisionId());
    }

    @Test
    void allocationMissingCarriesNoValues() {
        StubF2 stub = new StubF2();
        stub.allocations = new IncomeAllocationInfo[] {
                new IncomeAllocationInfo(null, F2_PERIOD, "F2CAT-000003",
                        null, null, null, SourceStatus.MISSING) };
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.INCOME_ALLOCATIONS));
        EvidenceItem item = singleItem(result, EvidenceFamily.INCOME_ALLOCATIONS);
        assertEquals(SourceAvailability.MISSING, item.availability());
        assertTrue(item.payload() instanceof EvidencePayload.NoPayload);
    }

    // ============ BUDGET_UTILISATION ============

    @Test
    void utilisationAvailableConsumedVerbatim() {
        StubF2 stub = new StubF2();
        stub.categories = new CategoryInfo[] {
                new CategoryInfo("F2CAT-000001", "Living", null, true, true, null, SourceStatus.AVAILABLE),
                new CategoryInfo("F2CAT-000003", "Food", "F2CAT-000001", false, true,
                        Integer.valueOf(1), SourceStatus.AVAILABLE) };
        stub.utilisation = new UtilisationInfo(F2_PERIOD, "F2CAT-000003",
                new BigDecimal("300.00"), new BigDecimal("210.00"),
                new BigDecimal("70.00"), new BigDecimal("90.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, false, false,
                SourceStatus.AVAILABLE);
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.BUDGET_UTILISATION));
        assertEquals(1, result.items().length); // parent excluded
        EvidenceItem item = result.items()[0];
        assertEquals(SourceAvailability.AVAILABLE, item.availability());
        EvidencePayload.BudgetUtilisationPayload payload =
                (EvidencePayload.BudgetUtilisationPayload) item.payload();
        assertEquals(0, payload.utilisationPercent().compareTo(new BigDecimal("70.00")));
        assertEquals(0, payload.monthlyBudget().compareTo(new BigDecimal("300.00")));
        assertEquals(0, payload.netExpenses().compareTo(new BigDecimal("210.00")));
        assertFalse(payload.unbudgeted());
    }

    @Test
    void utilisationUnavailableNotComplete() {
        StubF2 stub = new StubF2();
        stub.categories = new CategoryInfo[] {
                new CategoryInfo("F2CAT-000003", "Food", "F2CAT-000001", false, true,
                        Integer.valueOf(1), SourceStatus.AVAILABLE) };
        stub.utilisation = new UtilisationInfo(F2_PERIOD, "F2CAT-000003",
                null, null, null, null, null, null, true, false,
                SourceStatus.UNAVAILABLE);
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.BUDGET_UTILISATION));
        EvidenceItem item = result.items()[0];
        assertEquals(SourceAvailability.UNAVAILABLE, item.availability());
        assertTrue(item.payload() instanceof EvidencePayload.NoPayload);
    }

    @Test
    void utilisationNullStatusFailsClosed() {
        StubF2 stub = new StubF2();
        stub.categories = new CategoryInfo[] {
                new CategoryInfo("F2CAT-000003", "Food", "F2CAT-000001", false, true,
                        Integer.valueOf(1), SourceStatus.AVAILABLE) };
        stub.utilisation = new UtilisationInfo(F2_PERIOD, "F2CAT-000003",
                null, null, null, null, null, null, true, false, null);
        assertThrows(com.errorocc8.smartstudentbudgettracker.advisor.exception
                        .StateIntegrityException.class,
                () -> new F2EvidenceAdapter(stub).retrieve(
                        request(EvidenceFamily.BUDGET_UTILISATION)));
    }

    // ============ AGGREGATE_BUR ============

    @Test
    void aggregateBurAvailableConsumedVerbatim() {
        StubF2 stub = new StubF2();
        stub.aggregateBur = new AggregateBURInfo(F2_PERIOD, new BigDecimal("87.50"),
                SourceStatus.AVAILABLE);
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.AGGREGATE_BUR));
        EvidenceItem item = singleItem(result, EvidenceFamily.AGGREGATE_BUR);
        assertEquals(SourceAvailability.AVAILABLE, item.availability());
        assertEquals(0, ((EvidencePayload.AggregateBurPayload) item.payload()).bur()
                .compareTo(new BigDecimal("87.50")));
        // aggregate fact: no own record identity
        assertNull(item.provenance().entityId());
    }

    @Test
    void aggregateBurInsufficientNullNotZero() {
        StubF2 stub = new StubF2();
        stub.aggregateBur = new AggregateBURInfo(F2_PERIOD, null, SourceStatus.INSUFFICIENT);
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.AGGREGATE_BUR));
        EvidenceItem item = singleItem(result, EvidenceFamily.AGGREGATE_BUR);
        assertEquals(SourceAvailability.INSUFFICIENT, item.availability());
        assertTrue(item.payload() instanceof EvidencePayload.NoPayload);
        assertTrue(((EvidencePayload.NoPayload) item.payload()).reason().contains("INSUFFICIENT"));
    }

    // ============ BUDGET_CATEGORIES ============

    @Test
    void categoriesPreserveRelationshipsAndRankNotPeriodScoped() {
        StubF2 stub = new StubF2();
        stub.categories = new CategoryInfo[] {
                new CategoryInfo("F2CAT-000001", "Living", null, true, true, null, SourceStatus.AVAILABLE),
                new CategoryInfo("F2CAT-000003", "Food", "F2CAT-000001", false, true,
                        Integer.valueOf(2), SourceStatus.AVAILABLE) };
        stub.latestRevisionId = "F2REV-000009";
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.BUDGET_CATEGORIES));
        assertEquals(2, result.items().length);
        EvidenceItem child = singleItem(result, EvidenceFamily.BUDGET_CATEGORIES);
        // both items share the family; verify the child explicitly
        for (EvidenceItem item : result.items()) {
            assertNull(item.period()); // not period-scoped
            assertEquals("F2", item.provenance().ownerFeature());
            assertEquals("BudgetCategory", item.provenance().entityType());
        }
        EvidencePayload.BudgetCategoryPayload childPayload = null;
        for (EvidenceItem item : result.items()) {
            EvidencePayload.BudgetCategoryPayload p =
                    (EvidencePayload.BudgetCategoryPayload) item.payload();
            if ("F2CAT-000003".equals(p.categoryId())) {
                childPayload = p;
            }
        }
        assertEquals("F2CAT-000001", childPayload.parentId());
        assertEquals(Integer.valueOf(2), childPayload.priorityRank());
    }

    // ============ CATEGORY_MAPPINGS ============

    @Test
    void mappingUsesEachQueryActualLocalDate() {
        StubF2 stub = new StubF2();
        stub.resolvedMapping = "F2CAT-000003";
        CategoryMappingQuery first = new CategoryMappingQuery("TFOOD", MAR_05);
        CategoryMappingQuery second = new CategoryMappingQuery("TTRANS", MAR_21);
        EvidenceRequest req = new EvidenceRequest(
                new EvidenceFamily[] { EvidenceFamily.CATEGORY_MAPPINGS },
                SINGLE_MONTH, null, new CategoryMappingQuery[] { first, second });
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(req);
        assertEquals(2, result.items().length);
        EvidencePayload.CategoryMappingPayload p0 =
                (EvidencePayload.CategoryMappingPayload) result.items()[0].payload();
        EvidencePayload.CategoryMappingPayload p1 =
                (EvidencePayload.CategoryMappingPayload) result.items()[1].payload();
        assertEquals(MAR_05, p0.resolutionDate());
        assertEquals(MAR_21, p1.resolutionDate());
        assertEquals("TFOOD", p0.transactionCategoryId());
        assertEquals("TTRANS", p1.transactionCategoryId());
        assertEquals("F2CAT-000003", p0.mappedBudgetCategoryId());
    }

    @Test
    void mappingUnmappedRemainsNullNeverFabricated() {
        StubF2 stub = new StubF2();
        stub.resolvedMapping = null;
        EvidenceRequest req = new EvidenceRequest(
                new EvidenceFamily[] { EvidenceFamily.CATEGORY_MAPPINGS },
                SINGLE_MONTH, null,
                new CategoryMappingQuery[] { new CategoryMappingQuery("TUNKNOWN", MAR_05) });
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(req);
        EvidencePayload.CategoryMappingPayload payload =
                (EvidencePayload.CategoryMappingPayload) result.items()[0].payload();
        assertNull(payload.mappedBudgetCategoryId());
        assertEquals(SourceAvailability.AVAILABLE, result.items()[0].availability());
    }

    // ============ revision semantics ============

    @Test
    void nullRevisionIdMeansCurrentnessUnproven() {
        StubF2 stub = new StubF2();
        stub.budgets = new MonthlyBudgetInfo[] {
                new MonthlyBudgetInfo("F2BUD-000001", F2_PERIOD, "F2CAT-000003",
                        new BigDecimal("10.00"), false, SourceStatus.AVAILABLE) };
        stub.latestRevisionId = null; // F2 exposes no revision for this entity
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.MONTHLY_BUDGETS));
        EvidenceItem item = singleItem(result, EvidenceFamily.MONTHLY_BUDGETS);
        assertNull(item.provenance().revisionId());
        assertNotNull(item.provenance().entityId());
    }

    // ============ alert suppression ============

    @Test
    void budgetAlertsSuppressedWithDisclosureNotFabricated() {
        StubF2 stub = new StubF2(); // stub WOULD return an alert id
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.BUDGET_ALERTS));
        assertEquals(0, result.items().length);
        assertEquals(1, result.issues().length);
        assertEquals(EvidenceFamily.BUDGET_ALERTS, result.issues()[0].family());
        assertTrue(result.issues()[0].reason().contains("Unsupported"));
        assertTrue(result.represents(EvidenceFamily.BUDGET_ALERTS));
    }

    @Test
    void mixedRequestSuppressesAlertsAndServesOthers() {
        StubF2 stub = new StubF2();
        stub.aggregateBur = new AggregateBURInfo(F2_PERIOD, new BigDecimal("50.00"),
                SourceStatus.AVAILABLE);
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.AGGREGATE_BUR, EvidenceFamily.BUDGET_ALERTS));
        assertEquals(1, result.items().length);
        assertEquals(1, result.issues().length);
        assertTrue(result.represents(EvidenceFamily.AGGREGATE_BUR));
        assertTrue(result.represents(EvidenceFamily.BUDGET_ALERTS));
    }

    // ============ read-only boundary ============

    @Test
    void adapterIsReadOnlyAndHoldsOnlyTheInterface() throws Exception {
        Field f2Field = F2EvidenceAdapter.class.getDeclaredField("f2");
        assertTrue(Modifier.isFinal(f2Field.getModifiers()));
        assertEquals(F2ReadAdapter.class, f2Field.getType());
        for (Method method : F2EvidenceAdapter.class.getMethods()) {
            if (method.getDeclaringClass() == F2EvidenceAdapter.class
                    || method.getDeclaringClass() == Object.class) {
                String name = method.getName().toLowerCase();
                assertFalse(name.startsWith("set") || name.startsWith("add")
                        || name.startsWith("remove") || name.startsWith("delete")
                        || name.startsWith("update") || name.startsWith("create")
                        || name.startsWith("save") || name.startsWith("write"),
                        () -> "mutation-shaped method: " + method);
            }
        }
    }

    @Test
    void adapterDoesNotConsumeChangeListener() {
        // currentness is poll-based; the adapter must never register a listener
        StubF2 stub = new StubF2() {
            @Override
            public void addChangeListener(java.util.function.Consumer<ChangeNotification> listener) {
                throw new AssertionError("adapter must not register change listeners");
            }
        };
        stub.aggregateBur = new AggregateBURInfo(F2_PERIOD, BigDecimal.ONE,
                SourceStatus.AVAILABLE);
        new F2EvidenceAdapter(stub).retrieve(request(EvidenceFamily.AGGREGATE_BUR));
    }

    // ============ multi-family result ============

    @Test
    void multiFamilyRequestReturnsAllRequestedFamilies() {
        StubF2 stub = new StubF2();
        stub.budgets = new MonthlyBudgetInfo[] {
                new MonthlyBudgetInfo("F2BUD-000001", F2_PERIOD, "F2CAT-000003",
                        BigDecimal.TEN, false, SourceStatus.AVAILABLE) };
        stub.aggregateBur = new AggregateBURInfo(F2_PERIOD, BigDecimal.TEN,
                SourceStatus.AVAILABLE);
        stub.categories = new CategoryInfo[] {
                new CategoryInfo("F2CAT-000003", "Food", "F2CAT-000001", false, true, null, SourceStatus.AVAILABLE) };
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.MONTHLY_BUDGETS, EvidenceFamily.AGGREGATE_BUR,
                        EvidenceFamily.BUDGET_CATEGORIES));
        assertTrue(result.represents(EvidenceFamily.MONTHLY_BUDGETS));
        assertTrue(result.represents(EvidenceFamily.AGGREGATE_BUR));
        assertTrue(result.represents(EvidenceFamily.BUDGET_CATEGORIES));
        assertEquals(3, result.items().length);
        assertEquals(0, result.issues().length);
    }

    // ============ live wire over the real F2 stack ============

    @TempDir
    Path tempDir;

    private static final class EmptyF1
            implements com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter {
        @Override
        public SpendRecord[] getTransactions(TransactionType type, LocalDate from, LocalDate to) {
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

    @Test
    void liveWireBudgetEvidenceThroughRealF2Stack() {
        try {
            InstallationState.write(tempDir.resolve("id_counters.txt"),
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        BudgetPlannerService service = new BudgetPlannerService(
                new IdCounterRepository(tempDir.resolve("id_counters.txt")), new EmptyF1());
        DefaultF2ReadAdapter realAdapter = new DefaultF2ReadAdapter(service);
        var parent = service.createParentCategory("Living");
        var food = service.createChildCategory(parent.getId(), "Food", 1);
        var period = service.createPeriod("2026-03");
        service.activatePeriod(period.getId());
        service.setCategoryBudget(period.getId(), food.getId(), new BigDecimal("300.00"));

        F2EvidenceAdapter adapter = new F2EvidenceAdapter(realAdapter);
        EvidenceResult result = adapter.retrieve(new EvidenceRequest(
                new EvidenceFamily[] { EvidenceFamily.MONTHLY_BUDGETS,
                        EvidenceFamily.AGGREGATE_BUR, EvidenceFamily.BUDGET_CATEGORIES },
                SINGLE_MONTH, period.getId(), null));

        EvidenceItem foodBudget = null;
        for (EvidenceItem item : result.items()) {
            if (item.family() == EvidenceFamily.MONTHLY_BUDGETS
                    && item.payload() instanceof EvidencePayload.MonthlyBudgetPayload p
                    && food.getId().equals(p.categoryId())) {
                foodBudget = item;
            }
        }
        assertNotNull(foodBudget);
        assertEquals(SourceAvailability.AVAILABLE, foodBudget.availability());
        EvidencePayload.MonthlyBudgetPayload p =
                (EvidencePayload.MonthlyBudgetPayload) foodBudget.payload();
        assertEquals(0, p.plannedAmount().compareTo(new BigDecimal("300.00")));
        // F2's actual budget record prefix (BudgetPlannerService uses F2BU)
        assertEquals("F2BU", foodBudget.provenance().entityId().substring(0, 4));
        // revision present for a real setCategoryBudget mutation
        assertNotNull(foodBudget.provenance().revisionId());
        // categories non-period-scoped through the real adapter
        for (EvidenceItem item : result.items()) {
            if (item.family() == EvidenceFamily.BUDGET_CATEGORIES) {
                assertNull(item.period());
            }
        }
    }

    @Test
    void liveWireAbsentBudgetIsMissingNotZero() {
        try {
            InstallationState.write(tempDir.resolve("id_counters.txt"),
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        BudgetPlannerService service = new BudgetPlannerService(
                new IdCounterRepository(tempDir.resolve("id_counters.txt")), new EmptyF1());
        DefaultF2ReadAdapter realAdapter = new DefaultF2ReadAdapter(service);
        var parent = service.createParentCategory("Living");
        service.createChildCategory(parent.getId(), "Food", 1);
        var period = service.createPeriod("2026-03");
        service.activatePeriod(period.getId());
        // NO setCategoryBudget call: every child category is unbudgeted

        F2EvidenceAdapter adapter = new F2EvidenceAdapter(realAdapter);
        EvidenceResult result = adapter.retrieve(new EvidenceRequest(
                new EvidenceFamily[] { EvidenceFamily.MONTHLY_BUDGETS },
                SINGLE_MONTH, period.getId(), null));
        for (EvidenceItem item : result.items()) {
            assertEquals(SourceAvailability.MISSING, item.availability());
            assertTrue(item.payload() instanceof EvidencePayload.NoPayload);
        }
    }

    // ============ CR-01: empty family disclosure ============

    @Test
    void emptyMonthlyBudgetsDisclosedAsIssueNotSilence() {
        StubF2 stub = new StubF2(); // budgets stays empty
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.MONTHLY_BUDGETS));
        assertEquals(0, result.items().length);
        assertEquals(1, result.issues().length);
        assertEquals(EvidenceFamily.MONTHLY_BUDGETS, result.issues()[0].family());
        assertTrue(result.issues()[0].reason().contains("No F2 monthly budget rows"));
        assertTrue(result.represents(EvidenceFamily.MONTHLY_BUDGETS));
    }

    @Test
    void emptyIncomeAllocationsDisclosedAsIssueNotSilence() {
        StubF2 stub = new StubF2();
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.INCOME_ALLOCATIONS));
        assertEquals(0, result.items().length);
        assertEquals(1, result.issues().length);
        assertEquals(EvidenceFamily.INCOME_ALLOCATIONS, result.issues()[0].family());
        assertTrue(result.issues()[0].reason().contains("No F2 income allocation rows"));
        assertTrue(result.represents(EvidenceFamily.INCOME_ALLOCATIONS));
    }

    @Test
    void emptyUtilisationDisclosedAsIssueNotSilence() {
        StubF2 stub = new StubF2(); // no active child categories
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.BUDGET_UTILISATION));
        assertEquals(0, result.items().length);
        assertEquals(1, result.issues().length);
        assertEquals(EvidenceFamily.BUDGET_UTILISATION, result.issues()[0].family());
        assertTrue(result.issues()[0].reason().contains("No F2 utilisation rows"));
        assertTrue(result.represents(EvidenceFamily.BUDGET_UTILISATION));
    }

    @Test
    void emptyBudgetCategoriesDisclosedAsIssueNotSilence() {
        StubF2 stub = new StubF2();
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.BUDGET_CATEGORIES));
        assertEquals(0, result.items().length);
        assertEquals(1, result.issues().length);
        assertEquals(EvidenceFamily.BUDGET_CATEGORIES, result.issues()[0].family());
        assertTrue(result.issues()[0].reason().contains("No active F2 budget categories"));
        assertTrue(result.represents(EvidenceFamily.BUDGET_CATEGORIES));
    }

    @Test
    void nonEmptyFamiliesProduceNoDisclosureIssue() {
        StubF2 stub = new StubF2();
        stub.budgets = new MonthlyBudgetInfo[] {
                new MonthlyBudgetInfo("F2BU-000001", F2_PERIOD, "F2CAT-000003",
                        BigDecimal.TEN, false, SourceStatus.AVAILABLE) };
        stub.latestRevisionId = "F2REV-000005";
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.MONTHLY_BUDGETS));
        assertEquals(1, result.items().length);
        assertEquals(0, result.issues().length);
        assertTrue(result.represents(EvidenceFamily.MONTHLY_BUDGETS));
    }

    // ============ CR-03 (Option A approved): single-month period rules ============

    @Test
    void periodStampingUsesCallerAuthoritativeMonthKey() {
        StubF2 stub = new StubF2();
        stub.budgets = new MonthlyBudgetInfo[] {
                new MonthlyBudgetInfo("F2BU-000001", F2_PERIOD, "F2CAT-000003",
                        BigDecimal.TEN, false, SourceStatus.AVAILABLE) };
        stub.latestRevisionId = "F2REV-000005";
        // single-month DataPeriod as the caller must construct it (rule 3);
        // the stamp equals that month, per the caller-authoritative decision
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.MONTHLY_BUDGETS));
        EvidenceItem item = singleItem(result, EvidenceFamily.MONTHLY_BUDGETS);
        assertEquals(MARCH, item.period());
        // the opaque F2 period id travels verbatim inside the payload,
        // never parsed or reinterpreted
        assertEquals(F2_PERIOD,
                ((EvidencePayload.MonthlyBudgetPayload) item.payload()).budgetPeriodId());
    }

    @Test
    void multiMonthRequestWithPeriodScopedFamilyRejected() {
        // CR-03-FINAL: the single-month invariant is ENFORCED, not just
        // documented. A multi-month DataPeriod naming any F2
        // period-scoped family is rejected with the WP05 validation
        // exception.
        StubF2 stub = new StubF2();
        stub.aggregateBur = new AggregateBURInfo(F2_PERIOD, BigDecimal.TEN,
                SourceStatus.AVAILABLE);
        DataPeriod janToMar = new DataPeriod(YearMonth.of(2026, 1), MARCH);
        EvidenceRequest multi = new EvidenceRequest(
                new EvidenceFamily[] { EvidenceFamily.AGGREGATE_BUR },
                janToMar, F2_PERIOD, null);
        assertThrows(com.errorocc8.smartstudentbudgettracker.advisor.exception
                        .AdvisoryValidationException.class,
                () -> new F2EvidenceAdapter(stub).retrieve(multi));
    }

    @Test
    void multiMonthRejectionOccursBeforeAnyF2BoundaryCall() {
        // CR-03-FINAL rule 4: rejection must happen before any F2 call —
        // the stub throws on every method to prove zero boundary access.
        final class NoCallF2 extends StubF2 {
            private int calls = 0;

            private AssertionError violation(String method) {
                calls++;
                return new AssertionError("F2 boundary called during rejection: " + method);
            }

            @Override
            public MonthlyBudgetInfo[] getMonthlyBudgets(String budgetPeriodId) {
                throw violation("getMonthlyBudgets");
            }

            @Override
            public IncomeAllocationInfo[] getIncomeAllocations(String budgetPeriodId) {
                throw violation("getIncomeAllocations");
            }

            @Override
            public UtilisationInfo getUtilisation(String budgetPeriodId, String categoryId) {
                throw violation("getUtilisation");
            }

            @Override
            public AggregateBURInfo getAggregateBUR(String budgetPeriodId) {
                throw violation("getAggregateBUR");
            }

            @Override
            public CategoryInfo[] getActiveBudgetCategories() {
                throw violation("getActiveBudgetCategories");
            }

            @Override
            public String resolveBudgetCategory(String transactionCategoryId, LocalDate transactionDate) {
                throw violation("resolveBudgetCategory");
            }

            @Override
            public String getLatestRevisionId(String entityType, String entityId) {
                throw violation("getLatestRevisionId");
            }
        }
        NoCallF2 noCall = new NoCallF2();
        DataPeriod janToMar = new DataPeriod(YearMonth.of(2026, 1), MARCH);
        EvidenceRequest multi = new EvidenceRequest(
                new EvidenceFamily[] { EvidenceFamily.MONTHLY_BUDGETS,
                        EvidenceFamily.AGGREGATE_BUR },
                janToMar, F2_PERIOD, null);
        assertThrows(com.errorocc8.smartstudentbudgettracker.advisor.exception
                        .AdvisoryValidationException.class,
                () -> new F2EvidenceAdapter(noCall).retrieve(multi));
        assertEquals(0, noCall.calls);
    }

    @Test
    void multiMonthRequestWithoutPeriodScopedFamiliesStillSupported() {
        // CR-03-FINAL rule 6: non-period-scoped families remain supported
        // with a multi-month DataPeriod — no F2 period-scoped call occurs,
        // so the single-month rule does not apply.
        StubF2 stub = new StubF2();
        stub.categories = new CategoryInfo[] {
                new CategoryInfo("F2CAT-000003", "Food", "F2CAT-000001", false, true,
                        Integer.valueOf(1), SourceStatus.AVAILABLE) };
        DataPeriod janToMar = new DataPeriod(YearMonth.of(2026, 1), MARCH);
        EvidenceRequest multi = new EvidenceRequest(
                new EvidenceFamily[] { EvidenceFamily.BUDGET_CATEGORIES,
                        EvidenceFamily.CATEGORY_MAPPINGS },
                janToMar, null,
                new CategoryMappingQuery[] { new CategoryMappingQuery("TFOOD", MAR_05) });
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(multi);
        assertTrue(result.represents(EvidenceFamily.BUDGET_CATEGORIES));
        assertTrue(result.represents(EvidenceFamily.CATEGORY_MAPPINGS));
        assertEquals(2, result.items().length);
        // non-period-scoped items carry no period stamp
        assertNull(result.items()[0].period());
        assertNull(result.items()[1].period());
    }

    // ============ CR-04 follow-up: utilisation dependency disclosure ============

    @Test
    void utilisationProvenanceRemainsIdentitylessWithNoFabricatedIds() {
        StubF2 stub = new StubF2();
        stub.categories = new CategoryInfo[] {
                new CategoryInfo("F2CAT-000003", "Food", "F2CAT-000001", false, true,
                        Integer.valueOf(1), SourceStatus.AVAILABLE) };
        stub.utilisation = new UtilisationInfo(F2_PERIOD, "F2CAT-000003",
                new BigDecimal("300.00"), new BigDecimal("210.00"),
                new BigDecimal("70.00"), new BigDecimal("90.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, false, false,
                SourceStatus.AVAILABLE);
        EvidenceResult result = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.BUDGET_UTILISATION));
        EvidenceItem item = result.items()[0];
        // identityless by design; never fabricated identity/revision
        assertNull(item.provenance().entityType());
        assertNull(item.provenance().entityId());
        assertNull(item.provenance().revisionId());
        assertEquals("F2", item.provenance().ownerFeature());
    }

    @Test
    void utilisationCompletenessDistinctFromCurrentness() {
        // dataComplete=false arrives as UNAVAILABLE (incompleteness);
        // a complete result carries no currentness claim — availability
        // and currentness are separate axes (CR-04 rule 3)
        StubF2 stub = new StubF2();
        stub.categories = new CategoryInfo[] {
                new CategoryInfo("F2CAT-000003", "Food", "F2CAT-000001", false, true,
                        Integer.valueOf(1), SourceStatus.AVAILABLE) };
        stub.utilisation = new UtilisationInfo(F2_PERIOD, "F2CAT-000003",
                new BigDecimal("300.00"), new BigDecimal("210.00"),
                new BigDecimal("70.00"), new BigDecimal("90.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, false, false,
                SourceStatus.AVAILABLE);
        EvidenceResult complete = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.BUDGET_UTILISATION));
        assertEquals(SourceAvailability.AVAILABLE,
                complete.items()[0].availability());
        // AVAILABLE conveys completeness of the F1 input set, NOT a
        // currentness claim: provenance revision stays null (no identity)
        assertNull(complete.items()[0].provenance().revisionId());

        stub.utilisation = new UtilisationInfo(F2_PERIOD, "F2CAT-000003",
                null, null, null, null, null, null, true, false,
                SourceStatus.UNAVAILABLE);
        EvidenceResult incomplete = new F2EvidenceAdapter(stub).retrieve(
                request(EvidenceFamily.BUDGET_UTILISATION));
        assertEquals(SourceAvailability.UNAVAILABLE,
                incomplete.items()[0].availability());
        assertTrue(incomplete.items()[0].payload() instanceof EvidencePayload.NoPayload);
    }
}
