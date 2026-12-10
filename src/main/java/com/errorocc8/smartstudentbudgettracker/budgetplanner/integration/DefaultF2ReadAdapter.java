package com.errorocc8.smartstudentbudgettracker.budgetplanner.integration;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.function.Consumer;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetAlert;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetCategory;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetPeriod;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.CategoryBudget;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.IncomeAllocation;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.service.BudgetPlannerService;

/**
 * The concrete implementation of Feature 2's read-only provider boundary.
 * Wraps BudgetPlannerService and exposes only validated, provenance-stamped
 * facts. It holds no setters and no store references that could mutate
 * Feature 2 state — Feature 3 consumes read results exclusively through
 * this class in tests, demonstrating that no direct mutation path exists.
 *
 * Implementation status: PROPOSAL supporting the proposed F2ReadAdapter
 * interface; subject to joint review with the Feature 3 owner.
 */
public class DefaultF2ReadAdapter implements F2ReadAdapter {

    private final BudgetPlannerService service;
    private Consumer<ChangeNotification> listener; // single-listener extension point (mechanism TBD)
    private long changeSequence = 0;

    public DefaultF2ReadAdapter(BudgetPlannerService service) {
        this.service = service;
    }

    private static final class StatusOnly {
        private StatusOnly() {
        }
    }

    @Override
    public MonthlyBudgetInfo[] getMonthlyBudgets(String budgetPeriodId) {
        BudgetCategory[] children = activeChildren();
        MonthlyBudgetInfo[] out = new MonthlyBudgetInfo[children.length];
        int n = 0;
        for (BudgetCategory c : children) {
            out[n++] = getMonthlyBudget(budgetPeriodId, c.getId());
        }
        MonthlyBudgetInfo[] exact = new MonthlyBudgetInfo[n];
        System.arraycopy(out, 0, exact, 0, n);
        return exact;
    }

    @Override
    public MonthlyBudgetInfo getMonthlyBudget(String budgetPeriodId, String categoryId) {
        BudgetPeriod period = service.getPeriods().findById(budgetPeriodId);
        if (period == null) {
            return new MonthlyBudgetInfo(null, budgetPeriodId, categoryId,
                    null, false, SourceStatus.UNAVAILABLE);
        }
        CategoryBudgetView view = budgetOf(budgetPeriodId, categoryId);
        if (view.unbudgeted) {
            // An absent budget is NOT reported as a zero budget (Contracts §6.4).
            return new MonthlyBudgetInfo(null, budgetPeriodId, categoryId,
                    null, false, SourceStatus.MISSING);
        }
        return new MonthlyBudgetInfo(view.budget.getId(), budgetPeriodId, categoryId,
                view.budget.getPlannedAmount(), view.zeroBudget, SourceStatus.AVAILABLE);
    }

    @Override
    public IncomeAllocationInfo[] getIncomeAllocations(String budgetPeriodId) {
        BudgetCategory[] children = activeChildren();
        IncomeAllocationInfo[] out = new IncomeAllocationInfo[children.length];
        int n = 0;
        for (BudgetCategory c : children) {
            out[n++] = getIncomeAllocation(budgetPeriodId, c.getId());
        }
        IncomeAllocationInfo[] exact = new IncomeAllocationInfo[n];
        System.arraycopy(out, 0, exact, 0, n);
        return exact;
    }

    @Override
    public IncomeAllocationInfo getIncomeAllocation(String budgetPeriodId, String categoryId) {
        IncomeAllocation a = service.getAllocations().find(budgetPeriodId, categoryId);
        if (a == null) {
            return new IncomeAllocationInfo(null, budgetPeriodId, categoryId,
                    null, null, null, SourceStatus.MISSING);
        }
        return new IncomeAllocationInfo(a.getId(), budgetPeriodId, categoryId,
                a.getTarget(), a.getActual(), a.getOverAllocated(), SourceStatus.AVAILABLE);
    }

    @Override
    public UtilisationInfo getUtilisation(String budgetPeriodId, String categoryId) {
        var r = service.computeUtilisation(budgetPeriodId, categoryId);
        if (!r.dataComplete) {
            return new UtilisationInfo(budgetPeriodId, categoryId, r.monthlyBudget,
                    null, null, null, null, null,
                    r.unbudgeted, r.zeroSpendingBudget, SourceStatus.UNAVAILABLE);
        }
        return new UtilisationInfo(budgetPeriodId, categoryId, r.monthlyBudget,
                r.netExpenses, r.utilisationPercent, r.remainingBudget,
                r.budgetExcess, r.excessRefund,
                r.unbudgeted, r.zeroSpendingBudget, SourceStatus.AVAILABLE);
    }

    @Override
    public AggregateBURInfo getAggregateBUR(String budgetPeriodId) {
        BigDecimal bur = service.computeAggregateBUR(budgetPeriodId);
        if (bur == null) {
            // zero aggregate budget or no eligible categories — explicitly not
            // computable rather than zero (Contracts §6.3/§6.4)
            return new AggregateBURInfo(budgetPeriodId, null, SourceStatus.INSUFFICIENT);
        }
        return new AggregateBURInfo(budgetPeriodId, bur, SourceStatus.AVAILABLE);
    }

    @Override
    public CategoryInfo[] getActiveBudgetCategories() {
        BudgetCategory[] all = service.getCategories().all();
        CategoryInfo[] out = new CategoryInfo[all.length];
        int n = 0;
        for (BudgetCategory c : all) {
            if (c.isActive()) {
                out[n++] = new CategoryInfo(c.getId(), c.getName(), c.getParentId(),
                        c.getType() == BudgetCategory.CategoryType.PARENT,
                        c.isActive(),
                        c.getType() == BudgetCategory.CategoryType.CHILD
                                ? Integer.valueOf(c.getPriorityRank()) : null,
                        SourceStatus.AVAILABLE);
            }
        }
        CategoryInfo[] exact = new CategoryInfo[n];
        System.arraycopy(out, 0, exact, 0, n);
        return exact;
    }

    @Override
    public String resolveBudgetCategory(String transactionCategoryId, LocalDate transactionDate) {
        return service.resolveBudgetCategory(transactionCategoryId, transactionDate);
    }

    @Override
    public String[] getTriggeredAlertIds(String budgetPeriodId) {
        BudgetAlert[] all = service.getAlerts().all();
        String[] out = new String[all.length];
        int n = 0;
        for (BudgetAlert a : all) {
            if (a.getBudgetPeriodId().equals(budgetPeriodId)) {
                out[n++] = a.getId();
            }
        }
        String[] exact = new String[n];
        System.arraycopy(out, 0, exact, 0, n);
        return exact;
    }

    @Override
    public String getLatestRevisionId(String entityType, String entityId) {
        var revisions = service.getRevisions().all();
        String latest = null;
        for (var r : revisions) {
            if (r.getEntityType().equals(entityType) && r.getEntityId().equals(entityId)) {
                latest = r.getId(); // revisions are append-ordered; last match wins
            }
        }
        return latest; // null = no change recorded since capture (still current)
    }

    @Override
    public void addChangeListener(Consumer<ChangeNotification> listener) {
        this.listener = listener;
    }

    /**
     * Internal (Feature 2-side) hook: services invoke this after a successful
     * source change so registered Feature 3 listeners can reassess evidence
     * currentness. Not exposed on the F2ReadAdapter interface — Feature 3
     * cannot push changes through the read boundary.
     */
    public void notifySourceChange(String entityType, String entityId,
                                   String changeType, String budgetPeriodId, String revisionId) {
        if (listener != null) {
            listener.accept(new ChangeNotification(entityType, entityId,
                    changeType, budgetPeriodId, revisionId, ++changeSequence));
        }
    }

    // ==================== internal helpers ====================

    private record CategoryBudgetView(CategoryBudget budget, boolean unbudgeted, boolean zeroBudget) {
    }

    private CategoryBudgetView budgetOf(String periodId, String categoryId) {
        CategoryBudget cb = service.getBudgets().find(periodId, categoryId);
        if (cb == null) {
            return new CategoryBudgetView(null, true, false);
        }
        return new CategoryBudgetView(cb, false, cb.getPlannedAmount().signum() == 0);
    }

    private BudgetCategory[] activeChildren() {
        BudgetCategory[] all = service.getCategories().all();
        BudgetCategory[] out = new BudgetCategory[all.length];
        int n = 0;
        for (BudgetCategory c : all) {
            if (c.isActive() && c.getType() == BudgetCategory.CategoryType.CHILD) {
                out[n++] = c;
            }
        }
        BudgetCategory[] exact = new BudgetCategory[n];
        System.arraycopy(out, 0, exact, 0, n);
        return exact;
    }
}
