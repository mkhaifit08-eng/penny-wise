package com.errorocc8.smartstudentbudgettracker.advisor.action;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.service.BudgetPlannerService;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.IdCounterRepository;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTarget;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTargetOpeningAllocation;
import com.errorocc8.smartstudentbudgettracker.service.OpeningBalanceService;
import com.errorocc8.smartstudentbudgettracker.service.SavingsService;
import com.errorocc8.smartstudentbudgettracker.store.OpeningBalanceFileStore;
import com.errorocc8.smartstudentbudgettracker.store.SavingsFileStore;
import com.errorocc8.smartstudentbudgettracker.store.SavingsStore;

/**
 * Final production readiness programme: production owner executors, the
 * routing dispatcher, the R-05 30-day Draft expiry (DEC-02) and the R-03
 * one-active-plan protection (DEC-03) — all against real F1/F2 services.
 */
class ProductionExecutionTest {

    @TempDir
    Path tempDir;

    // ==================== F1 executor ====================

    private SavingsService savingsService() throws IOException {
        OpeningBalanceService openingSvc = new OpeningBalanceService(
                new OpeningBalanceFileStore(tempDir.resolve("opening.txt")));
        openingSvc.initialize(new BigDecimal("300.00"), new BigDecimal("400.00"),
                new BigDecimal("200.00"), new BigDecimal("100.00"),
                new SavingsTargetOpeningAllocation[] {
                        new SavingsTargetOpeningAllocation("CUSTOM-TRIP",
                                new BigDecimal("100.00")) });
        SavingsService savings = new SavingsService(new SavingsStore(),
                new SavingsFileStore(tempDir.resolve("savings.txt")),
                () -> "STG-T-0001");
        savings.initialize(openingSvc.loadExisting(),
                new SavingsTarget[] {
                        new SavingsTarget("CUSTOM-TRIP", "Trip",
                                new BigDecimal("500.00")) },
                true);
        return savings;
    }

    private static ActionRequest request(String actionType, String payload) {
        return new ActionRequest("ACT-TEST-1", "F1", actionType, "SRC-1",
                "state-1", payload, true, "test impact");
    }

    @Test
    void f1ExecutorTransfersUnallocatedToTargetThroughRealService()
            throws IOException {
        SavingsService savings = savingsService();
        F1SavingsActionExecutor executor = new F1SavingsActionExecutor(savings);
        ActionResponse response = executor.dispatch(request(
                F1SavingsActionExecutor.ACTION_SAVINGS_TRANSFER,
                "targetId=CUSTOM-TRIP;amount=50.00"));
        assertEquals(ResponseCode.SUCCESS, response.responseCode());
        assertEquals(ExecutionStatus.SUCCESS, response.executionStatus());
        // The real F1 service applied the movement: balance rose 100 -> 150.
        assertEquals(0, new BigDecimal("150.00")
                .compareTo(savings.getTargetBalance("CUSTOM-TRIP")));
        assertEquals(0, new BigDecimal("50.00")
                .compareTo(savings.getUnallocatedBalance()));
    }

    @Test
    void f1ExecutorPreservesAuthoritativeRejectionAndNoMutation()
            throws IOException {
        SavingsService savings = savingsService();
        F1SavingsActionExecutor executor = new F1SavingsActionExecutor(savings);
        // Overdrawn transfer: F1's own validation must reject, no mutation.
        ActionResponse response = executor.dispatch(request(
                F1SavingsActionExecutor.ACTION_SAVINGS_TRANSFER,
                "targetId=CUSTOM-TRIP;amount=999.00"));
        assertEquals(ResponseCode.VALIDATION_ERROR, response.responseCode());
        assertEquals(ExecutionStatus.PENDING, response.executionStatus());
        assertTrue(response.detail().contains("F1 rejected"));
        assertEquals(0, new BigDecimal("100.00")
                .compareTo(savings.getTargetBalance("CUSTOM-TRIP")),
                "rejected request must not mutate F1 state");
    }

    @Test
    void f1ExecutorUpdatesTargetGoalThroughRealService() throws IOException {
        SavingsService savings = savingsService();
        F1SavingsActionExecutor executor = new F1SavingsActionExecutor(savings);
        ActionResponse response = executor.dispatch(request(
                F1SavingsActionExecutor.ACTION_SAVINGS_TARGET_UPDATE,
                "targetId=CUSTOM-TRIP;goal=750.00"));
        assertEquals(ResponseCode.SUCCESS, response.responseCode());
        assertEquals(0, new BigDecimal("750.00")
                .compareTo(savings.getTargets()[0].targetAmount()));
    }

    @Test
    void f1ExecutorDisclosesUnsupportedActionTypeAsUnavailable() throws IOException {
        F1SavingsActionExecutor executor = new F1SavingsActionExecutor(savingsService());
        ActionResponse response = executor.dispatch(request(
                "DEBT-PAYMENT-PROPOSED", "debtAccountId=D-1;amount=10.00"));
        assertEquals(ResponseCode.STATUS_UNAVAILABLE, response.responseCode());
        assertTrue(response.detail().contains("no supported F1 execution"));
    }

    // ==================== F2 executor ====================

    private BudgetPlannerService budgetPlanner() throws IOException {
        Path counterFile = tempDir.resolve("id_counters.txt");
        InstallationState.write(counterFile, InstallationState.Status.CONFIRMED_NEW);
        var planner = new BudgetPlannerService(new IdCounterRepository(counterFile),
                null);
        var period = planner.createPeriod(YearMonth.now().toString());
        planner.activatePeriod(period.getId());
        var parent = planner.createParentCategory("Living");
        var food = planner.createChildCategory(parent.getId(), "Food", 1);
        planner.setCategoryBudget(period.getId(), food.getId(),
                new BigDecimal("300.00"));
        return planner;
    }

    private static ActionRequest f2Request(String actionType, String payload) {
        return new ActionRequest("ACT-F2-1", "F2", actionType, "SRC-2",
                "state-2", payload, true, "test impact");
    }

    @Test
    void f2ExecutorSetsAbsoluteBudgetThroughRealService() throws IOException {
        BudgetPlannerService planner = budgetPlanner();
        F2BudgetActionExecutor executor = new F2BudgetActionExecutor(planner);
        String periodId = planner.getPeriods().all()[0].getId();
        String categoryId = planner.getBudgets().all()[0].getCategoryId();
        ActionResponse response = executor.dispatch(f2Request(
                F2BudgetActionExecutor.ACTION_BUDGET_SET,
                "periodId=" + periodId + ";categoryId=" + categoryId
                        + ";amount=450.00"));
        assertEquals(ResponseCode.SUCCESS, response.responseCode());
        assertEquals(0, new BigDecimal("450.00").compareTo(
                planner.getBudgets().find(periodId, categoryId).getPlannedAmount()));
    }

    @Test
    void f2ExecutorAdjustsBudgetRelativeDeltaThroughRealService() throws IOException {
        BudgetPlannerService planner = budgetPlanner();
        F2BudgetActionExecutor executor = new F2BudgetActionExecutor(planner);
        String periodId = planner.getPeriods().all()[0].getId();
        String categoryId = planner.getBudgets().all()[0].getCategoryId();
        ActionResponse response = executor.dispatch(f2Request(
                F2BudgetActionExecutor.ACTION_BUDGET_ADJUST,
                "periodId=" + periodId + ";categoryId=" + categoryId
                        + ";delta=-50.00"));
        assertEquals(ResponseCode.SUCCESS, response.responseCode());
        // 300 - 50 = 250: the delta semantics are explicit relative math.
        assertEquals(0, new BigDecimal("250.00").compareTo(
                planner.getBudgets().find(periodId, categoryId).getPlannedAmount()));
    }

    @Test
    void f2ExecutorRejectsAdjustBelowZeroWithoutMutation() throws IOException {
        BudgetPlannerService planner = budgetPlanner();
        F2BudgetActionExecutor executor = new F2BudgetActionExecutor(planner);
        String periodId = planner.getPeriods().all()[0].getId();
        String categoryId = planner.getBudgets().all()[0].getCategoryId();
        ActionResponse response = executor.dispatch(f2Request(
                F2BudgetActionExecutor.ACTION_BUDGET_ADJUST,
                "periodId=" + periodId + ";categoryId=" + categoryId
                        + ";delta=-500.00"));
        assertEquals(ResponseCode.VALIDATION_ERROR, response.responseCode());
        assertEquals(0, new BigDecimal("300.00").compareTo(
                planner.getBudgets().find(periodId, categoryId).getPlannedAmount()),
                "rejected adjustment must not mutate F2 state");
    }

    @Test
    void f2ExecutorAppliesSpendCapThroughOwnMapping() throws IOException {
        BudgetPlannerService planner = budgetPlanner();
        var parent = planner.createParentCategory("Living2");
        var food = planner.createChildCategory(parent.getId(), "Food2", 2);
        planner.addMapping("STD-EXPENSE-FOOD-BEVERAGES", food.getId());
        F2BudgetActionExecutor executor = new F2BudgetActionExecutor(planner);
        String periodId = planner.getPeriods().all()[0].getId();
        ActionResponse response = executor.dispatch(f2Request(
                F2BudgetActionExecutor.ACTION_SPEND_CAP,
                "periodId=" + periodId
                        + ";transactionCategoryId=STD-EXPENSE-FOOD-BEVERAGES"
                        + ";amount=120.00"));
        assertEquals(ResponseCode.SUCCESS, response.responseCode());
        assertEquals(0, new BigDecimal("120.00").compareTo(
                planner.getBudgets().find(periodId, food.getId()).getPlannedAmount()));
    }

    @Test
    void f2ExecutorRejectsUnmappedSpendCapWithReason() throws IOException {
        BudgetPlannerService planner = budgetPlanner();
        F2BudgetActionExecutor executor = new F2BudgetActionExecutor(planner);
        String periodId = planner.getPeriods().all()[0].getId();
        ActionResponse response = executor.dispatch(f2Request(
                F2BudgetActionExecutor.ACTION_SPEND_CAP,
                "periodId=" + periodId
                        + ";transactionCategoryId=STD-EXPENSE-UNKNOWN;amount=10.00"));
        assertEquals(ResponseCode.NOT_FOUND, response.responseCode());
        assertTrue(response.detail().contains("no active mapping"));
    }

    // ==================== routing dispatcher ====================

    @Test
    void dispatcherRoutesByOwnerModuleAndDisclosesUnknownOwners() {
        ProductionOwnerActionDispatcher dispatcher =
                new ProductionOwnerActionDispatcher(null, null);
        ActionResponse f1 = dispatcher.dispatch(new ActionRequest("A1", "F1",
                "X", "S", "E", "P", true, "i"));
        assertEquals(ResponseCode.STATUS_UNAVAILABLE, f1.responseCode());
        ActionResponse unknown = dispatcher.dispatch(new ActionRequest("A2",
                "F9", "X", "S", "E", "P", true, "i"));
        assertEquals(ResponseCode.STATUS_UNAVAILABLE, unknown.responseCode());
        assertTrue(unknown.detail().contains("no production executor"));
    }

    // ==================== R-05 expiry (DEC-02) ====================

    @Test
    void expiredDraftIsCancelledOnRestoreAndCannotBeDispatched()
            throws Exception {
        Path planFile = tempDir.resolve("plans.txt");
        Instant generated = Instant.parse("2026-01-01T00:00:00Z");
        Clock fixedOld = Clock.fixed(generated, ZoneOffset.UTC);
        // Register a Draft "31 days ago" under a clock frozen at generation.
        ActionPlanPersistenceAdapter writer = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(planFile, fixedOld),
                new ActionIdempotencyRegistry(),
                new DraftExpiryPolicy(fixedOld));
        writer.registerDraft("FAM-EXP", "2026-01", request(
                F1SavingsActionExecutor.ACTION_SAVINGS_TRANSFER,
                "targetId=CUSTOM-TRIP;amount=10.00"));

        // Restore "31+ days later": the Draft must be CANCELLED durably.
        Clock later = Clock.fixed(generated.plus(java.time.Duration.ofDays(31)),
                ZoneOffset.UTC);
        ActionPlanPersistenceAdapter restored = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(planFile), new ActionIdempotencyRegistry(),
                new DraftExpiryPolicy(later));
        assertEquals(ActionPlanLifecycle.CANCELLED,
                restored.listPlans()[0].lifecycle,
                "R-05: expired Draft cancelled during restore");
        assertTrue(restored.listPlans()[0].latestResponse.detail()
                .contains("R-05 expiry"));
        // Identity key released: a fresh recurrence can register again.
        assertFalse(restored.hasActivePlan("FAM-EXP", "2026-01"));
        ActionPlanPersistenceAdapter reRegistrant = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(planFile, later), new ActionIdempotencyRegistry(),
                new DraftExpiryPolicy(later));
        reRegistrant.registerDraft("FAM-EXP", "2026-01", request(
                F1SavingsActionExecutor.ACTION_SAVINGS_TRANSFER,
                "targetId=CUSTOM-TRIP;amount=10.00"));
        assertEquals(ActionPlanLifecycle.DRAFT,
                reRegistrant.listPlans()[1].lifecycle,
                "after expiry, the released key accepts a fresh Draft");
    }

    @Test
    void freshDraftSurvivesRestoreAndDispatchGuardAllowsIt() throws Exception {
        Path planFile = tempDir.resolve("plans2.txt");
        Clock now = Clock.systemUTC();
        ActionPlanPersistenceAdapter writer = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(planFile), new ActionIdempotencyRegistry(),
                new DraftExpiryPolicy(now));
        writer.registerDraft("FAM-FRESH", "2026-12", request(
                F1SavingsActionExecutor.ACTION_SAVINGS_TRANSFER,
                "targetId=CUSTOM-TRIP;amount=10.00"));
        ActionPlanPersistenceAdapter restored = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(planFile), new ActionIdempotencyRegistry(),
                new DraftExpiryPolicy(now));
        assertEquals(ActionPlanLifecycle.DRAFT,
                restored.listPlans()[0].lifecycle);
        assertFalse(restored.isDraftExpired("FAM-FRESH", "2026-12"));
        restored.recordDispatchAttempt("FAM-FRESH", "2026-12");
        assertEquals(ExecutionStatus.PENDING,
                restored.findLatestResponse("FAM-FRESH", "2026-12")
                        .executionStatus());
    }

    // ==================== R-03 (DEC-03) ====================

    @Test
    void oneActivePlanPerKeyRemainsEnforced() throws Exception {
        Path planFile = tempDir.resolve("plans3.txt");
        ActionPlanPersistenceAdapter adapter = new ActionPlanPersistenceAdapter(
                new ActionPlanFileStore(planFile), new ActionIdempotencyRegistry());
        adapter.registerDraft("FAM-R03", "2026-12", request(
                F1SavingsActionExecutor.ACTION_SAVINGS_TRANSFER,
                "targetId=CUSTOM-TRIP;amount=10.00"));
        try {
            adapter.registerDraft("FAM-R03", "2026-12", request(
                    F1SavingsActionExecutor.ACTION_SAVINGS_TRANSFER,
                    "targetId=CUSTOM-TRIP;amount=20.00"));
            org.junit.jupiter.api.Assertions.fail(
                    "CR11-H must reject a second active plan for the same key");
        } catch (IllegalArgumentException expected) {
            assertTrue(expected.getMessage().contains("CR11-H"));
        }
        assertEquals(1, adapter.getPlanCount());
    }

    // ==================== F1 savings-target read adapter ====================

    @Test
    void f1SavingsTargetServiceAdapterReadsRealBalanceAndDisclosesUnknown()
            throws IOException {
        SavingsService savings = savingsService();
        var adapter = new com.errorocc8.smartstudentbudgettracker.advisor.goal
                .F1SavingsTargetServiceAdapter(savings);
        // Real balance read: 100.00 from the opening allocation.
        assertEquals(0, new BigDecimal("100.00").compareTo(
                adapter.readLinkedBalance("CUSTOM-TRIP")));
        assertTrue(adapter.isLinked("CUSTOM-TRIP"));
        // Unknown target: null (never zero), not linked.
        assertEquals(null, adapter.readLinkedBalance("CUSTOM-MISSING"));
        assertFalse(adapter.isLinked("CUSTOM-MISSING"));
        // Genuine zero balance is a real zero, not unavailable.
        savings.transferTargetToUnallocated("CUSTOM-TRIP",
                new BigDecimal("100.00"), LocalDate.now());
        assertEquals(0, BigDecimal.ZERO.compareTo(
                adapter.readLinkedBalance("CUSTOM-TRIP")),
                "an existing target with an empty balance reports RM0.00");
    }
}
