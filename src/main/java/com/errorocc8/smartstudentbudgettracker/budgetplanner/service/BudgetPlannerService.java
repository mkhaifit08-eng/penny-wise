package com.errorocc8.smartstudentbudgettracker.budgetplanner.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.AllocationExceededException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.BudgetPeriodClosedException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.BudgetPeriodNotFoundException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.CategoryNotFoundException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.MappingConflictException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.ValidationException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.AlertThresholdState;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetAlert;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetCategory;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetPeriod;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetRevision;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.CategoryBudget;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.CategoryMapping;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.FinancialRecord;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.IncomeAllocation;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.AlertThresholdStateStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.BudgetAlertStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.BudgetCategoryStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.BudgetPeriodStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.BudgetRevisionStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.CategoryBudgetStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.CategoryMappingStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.IdCounterRepository;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.IncomeAllocationStore;

/**
 * Feature 2 — Budget Planner service facade. Java is authoritative for all
 * financial calculations (PROJECT_OVERVIEW §6.1). This class implements the
 * functional rules of FEATURE_2_BUDGET_PLANNER.md v1.0 and the technical
 * decisions of TECHNICAL_DESIGN_FEATURE_2_BUDGET_PLANNER.md (currently a
 * DRAFT proposal). It performs planning and monitoring only — it never
 * executes financial transactions (BR-01, BR-33).
 */
public class BudgetPlannerService {

    /** Default alert thresholds (Spec §15.2). */
    public static final BigDecimal[] DEFAULT_THRESHOLDS = {
            bd(50), bd(75), bd(90), bd(100)
    };
    public static final String ABOVE_100_KEY = "ABOVE100";

    private final BudgetCategoryStore categories = new BudgetCategoryStore();
    private final BudgetPeriodStore periods = new BudgetPeriodStore();
    private final CategoryBudgetStore budgets = new CategoryBudgetStore();
    private final IncomeAllocationStore allocations = new IncomeAllocationStore();
    private final CategoryMappingStore mappings = new CategoryMappingStore();
    private final BudgetAlertStore alerts = new BudgetAlertStore();
    private final AlertThresholdStateStore thresholdStates = new AlertThresholdStateStore();
    private final BudgetRevisionStore revisions = new BudgetRevisionStore();
    private final IdCounterRepository ids;
    private final F1ReadAdapter f1;

    public BudgetPlannerService(IdCounterRepository ids, F1ReadAdapter f1) {
        this.ids = ids;
        this.f1 = f1;
    }

    // ================ stores (persistence layer access) ================

    public BudgetCategoryStore getCategories() {
        return categories;
    }

    public BudgetPeriodStore getPeriods() {
        return periods;
    }

    public CategoryBudgetStore getBudgets() {
        return budgets;
    }

    public IncomeAllocationStore getAllocations() {
        return allocations;
    }

    public CategoryMappingStore getMappings() {
        return mappings;
    }

    public BudgetAlertStore getAlerts() {
        return alerts;
    }

    public AlertThresholdStateStore getThresholdStates() {
        return thresholdStates;
    }

    public BudgetRevisionStore getRevisions() {
        return revisions;
    }

    private static BigDecimal bd(String v) {
        return new BigDecimal(v).setScale(2, RoundingMode.HALF_UP);
    }

    private static BigDecimal bd(double v) {
        return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP);
    }

    private String newId(String key, String prefix) {
        return ids.nextId(key, prefix);
    }

    private void record(ChangeGroup g, BudgetRevision.ChangeType type,
                        FinancialRecord rec, String previous, String current) {
        g.add(revisions, newId("revision_counter", "F2REV"), type, rec, previous, current);
    }

    private void recordEntityless(ChangeGroup g, BudgetRevision.ChangeType type,
                                  String entityType, String entityId,
                                  String previous, String current) {
        String revId = newId("revision_counter", "F2REV");
        revisions.append(new BudgetRevision(revId, entityType, entityId, type,
                previous, current, g.groupId, null));
    }

    /**
     * Groups revisions belonging to one user action for atomic revert (BR-31).
     * Revision ids are held in a plain array with a separate counter
     * (no Collections storage), growing via System.arraycopy.
     */
    public static final class ChangeGroup {
        final String groupId = "GRP-" + java.util.UUID.randomUUID();
        private String[] revisionIds = new String[4];
        private int revisionIdCount = 0;
        private final BudgetRevisionStore revisions;

        private ChangeGroup(BudgetRevisionStore revisions) {
            this.revisions = revisions;
        }

        private void trackRevisionId(String revId) {
            if (revisionIdCount == revisionIds.length) {
                String[] bigger = new String[revisionIds.length * 2];
                System.arraycopy(revisionIds, 0, bigger, 0, revisionIdCount);
                revisionIds = bigger;
            }
            revisionIds[revisionIdCount++] = revId;
        }

        static ChangeGroup create(BudgetRevisionStore revisions) {
            return new ChangeGroup(revisions);
        }

        void add(BudgetRevisionStore store, String revId, BudgetRevision.ChangeType type,
                 FinancialRecord rec, String previous, String current) {
            store.append(new BudgetRevision(revId, entityTypeOf(rec), rec.getId(), type,
                    previous, current, groupId, null));
            trackRevisionId(revId);
        }

        String[] trackedIds() {
            String[] copy = new String[revisionIdCount];
            System.arraycopy(revisionIds, 0, copy, 0, revisionIdCount);
            return copy;
        }

        private static String entityTypeOf(FinancialRecord rec) {
            if (rec instanceof CategoryBudget) {
                return "CategoryBudget";
            }
            if (rec instanceof IncomeAllocation) {
                return "IncomeAllocation";
            }
            if (rec instanceof BudgetCategory) {
                return "BudgetCategory";
            }
            return rec.getClass().getSimpleName();
        }
    }

    // ==================== Budget Category Management (§11) ====================

    /** Creates a Parent category. Must receive at least one Child at activation (CAT-01). */
    public BudgetCategory createParentCategory(String name) {
        ChangeGroup g = ChangeGroup.create(revisions);
        BudgetCategory c = new BudgetCategory(newId("category_counter", "F2CAT"),
                name, null, BudgetCategory.CategoryType.PARENT, false, 0, null);
        categories.add(c);
        record(g, BudgetRevision.ChangeType.CREATE, c, null, c.describe());
        // A parent starts inactive because it has no active child yet (§11.1, §11.6).
        return c;
    }

    /** Creates a Child category under an active Parent; reactivates the parent (§11.6). */
    public BudgetCategory createChildCategory(String parentCategoryId, String name, int priorityRank) {
        BudgetCategory parent = requireCategory(parentCategoryId);
        if (parent.getType() != BudgetCategory.CategoryType.PARENT) {
            throw new ValidationException("Parent id does not reference a Parent category.");
        }
        if (priorityRank < 0) {
            throw new ValidationException("Priority rank cannot be negative.");
        }
        ChangeGroup g = ChangeGroup.create(revisions);
        BudgetCategory child = new BudgetCategory(newId("category_counter", "F2CAT"),
                name, parent.getId(), BudgetCategory.CategoryType.CHILD, true, priorityRank, null);
        categories.add(child);
        record(g, BudgetRevision.ChangeType.CREATE, child, null, child.describe());
        if (!parent.isActive()) {
            parent.setActive(true);
            record(g, BudgetRevision.ChangeType.UPDATE, parent, "inactive", "active");
        }
        return child;
    }

    /**
     * Deactivates a Child category (soft delete — history preserved, §11.4).
     * If it was the last active Child, the Parent is auto-deactivated (CAT-05).
     */
    public void deactivateCategory(String categoryId) {
        BudgetCategory c = requireCategory(categoryId);
        ChangeGroup g = ChangeGroup.create(revisions);
        c.setActive(false);
        record(g, BudgetRevision.ChangeType.UPDATE, c, "active", "inactive");
        if (c.getType() == BudgetCategory.CategoryType.CHILD) {
            BudgetCategory parent = requireCategory(c.getParentId());
            if (parent.isActive() && categories.activeChildCount(parent.getId()) == 0) {
                parent.setActive(false);
                record(g, BudgetRevision.ChangeType.UPDATE, parent, "active", "inactive");
            }
        }
    }

    /** Reactivates a Child category (§11.7). History is untouched (CAT-07). */
    public void reactivateCategory(String categoryId) {
        BudgetCategory c = requireCategory(categoryId);
        if (c.getType() == BudgetCategory.CategoryType.CHILD) {
            BudgetCategory parent = requireCategory(c.getParentId());
            if (!parent.isActive()) {
                throw new ValidationException(
                        "Reactivating a child requires its Parent to be active first (CAT-06).");
            }
        }
        ChangeGroup g = ChangeGroup.create(revisions);
        c.setActive(true);
        record(g, BudgetRevision.ChangeType.UPDATE, c, "inactive", "active");
    }

    /** Derived Parent Budget: PB = Σ CB_i over the period's child budgets (§11.2). */
    public BigDecimal deriveParentBudget(String periodId, String parentCategoryId) {
        BigDecimal total = BigDecimal.ZERO.setScale(2);
        for (BudgetCategory child : categories.all()) {
            if (child.isActive() && parentCategoryId.equals(child.getParentId())) {
                CategoryBudget cb = budgets.find(periodId, child.getId());
                if (cb != null) {
                    total = total.add(cb.getPlannedAmount());
                }
            }
        }
        return total;
    }

    private BudgetCategory requireCategory(String id) {
        BudgetCategory c = categories.findById(id);
        if (c == null) {
            throw new CategoryNotFoundException(id);
        }
        return c;
    }

    // ==================== Monthly Budget Management (§8–9) ====================

    /** Creates a DRAFT period for a YYYY-MM month (one per month, §8.2). */
    public BudgetPeriod createPeriod(String yearMonth) {
        if (periods.findByYearMonth(yearMonth) != null) {
            throw new ValidationException("A budget period already exists for " + yearMonth);
        }
        BudgetPeriod p = new BudgetPeriod(newId("period_counter", "F2PRD"), yearMonth,
                BudgetPeriod.Status.DRAFT, null);
        periods.add(p);
        ChangeGroup g = ChangeGroup.create(revisions);
        recordEntityless(g, BudgetRevision.ChangeType.CREATE, "BudgetPeriod", p.getId(),
                null, "period " + yearMonth + " created");
        return p;
    }

    public BudgetPeriod activatePeriod(String periodId) {
        BudgetPeriod p = requirePeriod(periodId);
        p.setStatus(BudgetPeriod.Status.ACTIVE);
        ChangeGroup g = ChangeGroup.create(revisions);
        recordEntityless(g, BudgetRevision.ChangeType.UPDATE, "BudgetPeriod", p.getId(),
                "DRAFT", "ACTIVE");
        return p;
    }

    /** Closing a period freezes it: edits are blocked afterwards (§11.3 design). */
    public BudgetPeriod closePeriod(String periodId) {
        BudgetPeriod p = requirePeriod(periodId);
        p.setStatus(BudgetPeriod.Status.CLOSED);
        ChangeGroup g = ChangeGroup.create(revisions);
        recordEntityless(g, BudgetRevision.ChangeType.UPDATE, "BudgetPeriod", p.getId(),
                "ACTIVE", "CLOSED");
        return p;
    }

    /**
     * Sets (or replaces) a category's monthly budget. plannedAmount 0.00 is a
     * Zero Spending Budget; absence of a row = Unbudgeted (§12). Editing a
     * CLOSED period is rejected.
     */
    public CategoryBudget setCategoryBudget(String periodId, String categoryId, BigDecimal amount) {
        requirePeriod(periodId);
        if (requirePeriod(periodId).getStatus() == BudgetPeriod.Status.CLOSED) {
            throw new BudgetPeriodClosedException(periodId);
        }
        BudgetCategory cat = requireCategory(categoryId);
        if (cat.getType() == BudgetCategory.CategoryType.PARENT) {
            throw new ValidationException(
                    "Parent budgets are derived from child budgets; set child budgets instead (§11.2).");
        }
        if (!cat.isActive()) {
            throw new ValidationException("Cannot budget an inactive category.");
        }
        if (amount == null || amount.signum() < 0) {
            throw new ValidationException("Budget amount cannot be null or negative.");
        }
        ChangeGroup g = ChangeGroup.create(revisions);
        CategoryBudget existing = budgets.find(periodId, categoryId);
        CategoryBudget cb;
        if (existing == null) {
            cb = new CategoryBudget(newId("budget_counter", "F2BUD"), periodId, categoryId,
                    amount, BigDecimal.ZERO.setScale(2), null, null);
            budgets.add(cb);
            record(g, BudgetRevision.ChangeType.CREATE, cb, null, cb.describe());
        } else {
            String before = "AMOUNT=" + existing.getPlannedAmount().toPlainString();
            existing.setPlannedAmount(amount);
            record(g, BudgetRevision.ChangeType.UPDATE, existing, before,
                    "AMOUNT=" + existing.getPlannedAmount().toPlainString());
            cb = existing;
        }
        return cb;
    }

    /**
     * Creates a new month's plan by reusing the previous plan's values as a
     * starting point (§9.2): new CategoryBudget rows; historical rows remain.
     * Optionally carries forward unfulfilled Income Allocation Targets (§10).
     */
    public BudgetPeriod reusePreviousPlan(String previousPeriodId, String newYearMonth,
                                          boolean carryForwardTargets) {
        BudgetPeriod prev = requirePeriod(previousPeriodId);
        if (carryForwardTargets && prev.getStatus() != BudgetPeriod.Status.CLOSED) {
            throw new ValidationException(
                    "Carry forward decisions require the previous period to be CLOSED (§10.2).");
        }
        BudgetPeriod next = createPeriod(newYearMonth);
        ChangeGroup g = ChangeGroup.create(revisions);
        for (CategoryBudget cb : budgets.all()) {
            if (cb.getBudgetPeriodId().equals(previousPeriodId)) {
                BigDecimal carried = BigDecimal.ZERO.setScale(2);
                if (carryForwardTargets) {
                    IncomeAllocation alloc = allocations.find(previousPeriodId, cb.getCategoryId());
                    if (alloc != null) {
                        // Carry Forward applies to unfulfilled Income Allocation
                        // Targets only, never to unused spending budgets (BR-06).
                        carried = alloc.getRemainingTarget();
                    }
                }
                CategoryBudget copy = new CategoryBudget(newId("budget_counter", "F2BUD"),
                        next.getId(), cb.getCategoryId(), cb.getPlannedAmount(), carried,
                        "reused from " + previousPeriodId, null);
                budgets.add(copy);
                record(g, BudgetRevision.ChangeType.CREATE, copy, null, copy.describe());
            }
        }
        return next;
    }

    /** Per-category user Carry Forward choice for one category (CF-01/02/03, §10.3). */
    public void applyCarryForward(String closedPeriodId, String categoryId,
                                  String choice, BigDecimal partialAmount) {
        BudgetPeriod prev = requirePeriod(closedPeriodId);
        if (prev.getStatus() != BudgetPeriod.Status.CLOSED) {
            throw new ValidationException("Carry forward applies at month end (§10.2).");
        }
        IncomeAllocation alloc = allocations.find(closedPeriodId, categoryId);
        BigDecimal unfulfilled = alloc == null ? BigDecimal.ZERO.setScale(2) : alloc.getRemainingTarget();
        BigDecimal carried;
        switch (choice) {
            case "FULL" -> carried = unfulfilled;
            case "PARTIAL" -> {
                if (partialAmount == null || partialAmount.signum() < 0
                        || partialAmount.compareTo(unfulfilled) > 0) {
                    throw new ValidationException(
                            "Partial carry forward must be between 0 and the unfulfilled amount.");
                }
                carried = partialAmount;
            }
            case "RESET" -> carried = BigDecimal.ZERO.setScale(2);
            default -> throw new ValidationException("Carry forward choice must be FULL, PARTIAL or RESET.");
        }
        // The carried amount is realised on the new period's budget row when the
        // user creates/reuses the next plan (§10.4); it is a planning value, not
        // debt or cash (BR-08).
        ChangeGroup g = ChangeGroup.create(revisions);
        recordEntityless(g, BudgetRevision.ChangeType.UPDATE, "CarryForward",
                closedPeriodId + "/" + categoryId, "unfulfilled " + unfulfilled, "carried " + carried);
    }

    private BudgetPeriod requirePeriod(String id) {
        BudgetPeriod p = periods.findById(id);
        if (p == null) {
            throw new BudgetPeriodNotFoundException(id);
        }
        return p;
    }

    // ==================== Income Allocation (§3–7) ====================

    /**
     * Configures one category's allocation target. A period's plan uses one
     * method at a time (BR-05/S§5.3): mixing FIXED and PERCENTAGE in the same
     * period is rejected.
     */
    public IncomeAllocation setAllocationTarget(String periodId, String categoryId,
                                                IncomeAllocation.AllocationType type,
                                                BigDecimal rateOrAmount, BigDecimal target) {
        requirePeriod(periodId);
        if (requirePeriod(periodId).getStatus() == BudgetPeriod.Status.CLOSED) {
            throw new BudgetPeriodClosedException(periodId);
        }
        requireCategory(categoryId);
        // method consistency: check existing allocations in this period
        for (IncomeAllocation a : allocations.all()) {
            if (a.getBudgetPeriodId().equals(periodId) && a.getAllocationType() != type) {
                throw new ValidationException(
                        "A plan cannot mix Fixed Amount and Percentage-Based allocation (§5.3).");
            }
        }
        // IA-04: total allocation percentage must not exceed 100 at configuration time.
        if (type == IncomeAllocation.AllocationType.PERCENTAGE) {
            BigDecimal existingPct = BigDecimal.ZERO.setScale(2);
            for (IncomeAllocation a : allocations.all()) {
                if (a.getBudgetPeriodId().equals(periodId)) {
                    existingPct = existingPct.add(a.getRateOrAmount());
                }
            }
            if (existingPct.add(rateOrAmount).compareTo(bd(100)) > 0) {
                throw new ValidationException("Total allocation percentage exceeds 100 (IA-04).");
            }
        }
        ChangeGroup g = ChangeGroup.create(revisions);
        IncomeAllocation existing = allocations.find(periodId, categoryId);
        IncomeAllocation alloc;
        if (existing == null) {
            alloc = new IncomeAllocation(newId("allocation_counter", "F2ALC"),
                    periodId, categoryId, type, rateOrAmount, target, null);
            allocations.add(alloc);
            record(g, BudgetRevision.ChangeType.CREATE, alloc, null, alloc.describe());
        } else {
            String before = "RATE=" + existing.getRateOrAmount().toPlainString();
            existing.setRateOrAmount(rateOrAmount);
            // Target is immutable once set (design §6); a genuine target change
            // is a new revision of the target through a dedicated method. Here
            // only the rate/amount setting is edited.
            record(g, BudgetRevision.ChangeType.UPDATE, existing, before,
                    "RATE=" + existing.getRateOrAmount().toPlainString());
            alloc = existing;
        }
        return alloc;
    }

    /**
     * Allocates one eligible income receipt incrementally (IA-06, §6.2):
     * PA_i = EI_i × p_i / 100 for PERCENTAGE plans; the fixed amount for FIXED
     * plans, capped at the remaining target (IA-08). Never recalculates
     * previous allocations. Allocation must not exceed actual eligible income
     * available (BR-04).
     */
    public BigDecimal allocateIncome(String periodId, BigDecimal eligibleIncomeAmount) {
        if (eligibleIncomeAmount == null || eligibleIncomeAmount.signum() < 0) {
            throw new ValidationException("Eligible income amount cannot be null or negative.");
        }
        if (requirePeriod(periodId).getStatus() == BudgetPeriod.Status.CLOSED) {
            throw new BudgetPeriodClosedException(periodId);
        }
        // Sum of percentage rates must not exceed 100 (IA-04).
        BigDecimal pctSum = BigDecimal.ZERO.setScale(2);
        BigDecimal fixedSum = BigDecimal.ZERO.setScale(2);
        IncomeAllocation[] planSource = allocations.all();
        IncomeAllocation[] plan = new IncomeAllocation[planSource.length];
        int planCount = 0;
        for (IncomeAllocation a : planSource) {
            if (a.getBudgetPeriodId().equals(periodId)) {
                plan[planCount++] = a;
                if (a.getAllocationType() == IncomeAllocation.AllocationType.PERCENTAGE) {
                    pctSum = pctSum.add(a.getRateOrAmount());
                } else {
                    fixedSum = fixedSum.add(a.getRateOrAmount());
                }
            }
        }
        if (pctSum.compareTo(bd(100)) > 0) {
            throw new ValidationException("Total allocation percentage exceeds 100 (IA-04).");
        }
        // For FIXED plans the per-receipt amounts must not exceed the receipt (BR-04).
        if (fixedSum.compareTo(eligibleIncomeAmount) > 0) {
            throw new AllocationExceededException(
                    "Fixed allocation amounts exceed the eligible income received (BR-04).");
        }
        BigDecimal remainingIncome = eligibleIncomeAmount;
        ChangeGroup g = ChangeGroup.create(revisions);
        for (IncomeAllocation a : plan) {
            BigDecimal wanted;
            if (a.getAllocationType() == IncomeAllocation.AllocationType.PERCENTAGE) {
                wanted = eligibleIncomeAmount.multiply(a.getRateOrAmount())
                        .divide(bd(100), 2, RoundingMode.HALF_UP);
            } else {
                wanted = a.getRateOrAmount();
            }
            // Cap at the remaining Monthly Allocation Target (IA-08). Excess goes
            // to Additional Allocation through the user-decision flow (§7).
            BigDecimal cap = a.getRemainingTarget().min(remainingIncome);
            BigDecimal granted = wanted.min(cap);
            if (granted.signum() > 0) {
                String before = a.describe();
                a.addActual(granted);
                record(g, BudgetRevision.ChangeType.UPDATE, a, before, a.describe());
                remainingIncome = remainingIncome.subtract(granted);
            }
        }
        return remainingIncome; // Unallocated Income (IA-05); user decides via Additional Allocation
    }

    /**
     * Additional Allocation (§7): allocates leftover income to a destination
     * chosen by the user. Never auto-distributed (§7.5). May exceed the
     * category target only with the user's explicit choice (IA-17).
     */
    public void applyAdditionalAllocation(String periodId, String categoryId,
                                          BigDecimal amount, boolean allowBeyondTarget) {
        if (amount == null || amount.signum() <= 0) {
            throw new ValidationException("Additional allocation amount must be positive.");
        }
        if (requirePeriod(periodId).getStatus() == BudgetPeriod.Status.CLOSED) {
            throw new BudgetPeriodClosedException(periodId);
        }
        IncomeAllocation a = allocations.find(periodId, categoryId);
        if (a == null) {
            throw new ValidationException(
                    "No allocation plan exists for this category in the period; create a target first.");
        }
        if (!allowBeyondTarget && a.getRemainingTarget().compareTo(amount) < 0) {
            throw new AllocationExceededException(
                    "Amount exceeds the remaining target; user must choose the treatment (IA-17).");
        }
        ChangeGroup g = ChangeGroup.create(revisions);
        String before = a.describe();
        a.addActual(amount);
        record(g, BudgetRevision.ChangeType.UPDATE, a, before, a.describe());
    }

    // ==================== Category Mapping (§13) ====================

    /**
     * Maps a Transaction Category to a Budget Category. Rejects a second
     * active mapping for the same transaction category (BR-18, CM-02).
     */
    public CategoryMapping addMapping(String transactionCategoryId, String budgetCategoryId) {
        return addMapping(transactionCategoryId, budgetCategoryId, LocalDate.now());
    }

    /**
     * Mapping with an explicit validity start, so the GUI can record whether
     * the user wants the mapping to govern historical transactions (§13.5).
     */
    public CategoryMapping addMapping(String transactionCategoryId, String budgetCategoryId,
                                      LocalDate activeFrom) {
        requireCategory(budgetCategoryId);
        if (mappings.findActive(transactionCategoryId) != null) {
            throw new MappingConflictException(transactionCategoryId);
        }
        CategoryMapping m = new CategoryMapping(newId("mapping_counter", "F2MAP"),
                transactionCategoryId, budgetCategoryId, activeFrom, null);
        mappings.add(m);
        ChangeGroup g = ChangeGroup.create(revisions);
        recordEntityless(g, BudgetRevision.ChangeType.CREATE, "CategoryMapping", m.getId(),
                null, m.getTransactionCategoryId() + " -> " + m.getBudgetCategoryId());
        return m;
    }

    /**
     * Changes a mapping. FUTURE_ONLY closes the old row and opens a new one
     * (§13.6); ALL_HISTORICAL also recalculates affected periods' utilisation
     * without touching F1 records (§13.7, BR-22). Potential impact should be
     * displayed before confirmation (§13.5) — the GUI's responsibility.
     */
    public void changeMapping(String transactionCategoryId, String newBudgetCategoryId,
                              String scope) {
        requireCategory(newBudgetCategoryId);
        CategoryMapping active = mappings.findActive(transactionCategoryId);
        ChangeGroup g = ChangeGroup.create(revisions);
        switch (scope) {
            case "FUTURE_ONLY" -> {
                if (active == null) {
                    throw new ValidationException("No active mapping exists to change.");
                }
                active.close(LocalDate.now());
                recordEntityless(g, BudgetRevision.ChangeType.UPDATE, "CategoryMapping",
                        active.getId(),
                        active.getTransactionCategoryId() + " -> " + active.getBudgetCategoryId(),
                        "closed " + active.getActiveTo());
                CategoryMapping m = new CategoryMapping(newId("mapping_counter", "F2MAP"),
                        transactionCategoryId, newBudgetCategoryId, LocalDate.now(), null);
                mappings.add(m);
                recordEntityless(g, BudgetRevision.ChangeType.CREATE, "CategoryMapping", m.getId(),
                        null, m.getTransactionCategoryId() + " -> " + m.getBudgetCategoryId());
            }
            case "ALL_HISTORICAL" -> {
                if (active == null) {
                    throw new ValidationException("No active mapping exists to change.");
                }
                String old = active.getBudgetCategoryId();
                active.setBudgetCategoryId(newBudgetCategoryId);
                recordEntityless(g, BudgetRevision.ChangeType.UPDATE, "CategoryMapping",
                        active.getId(), transactionCategoryId + " -> " + old,
                        transactionCategoryId + " -> " + newBudgetCategoryId);
                // Historical utilisation is recalculated on demand from the new
                // mapping; F1 transaction records remain untouched (BR-22).
            }
            default -> throw new ValidationException("Scope must be FUTURE_ONLY or ALL_HISTORICAL.");
        }
    }

    /** Resolves the budget category for a transaction on a date; null = unmapped (§13.4). */
    public String resolveBudgetCategory(String transactionCategoryId, LocalDate transactionDate) {
        CategoryMapping m = mappings.findForDate(transactionCategoryId, transactionDate);
        return m == null ? null : m.getBudgetCategoryId();
    }

    // ==================== Budget Utilisation (§14) ====================

    public static final class UtilisationResult {
        public final String categoryId;
        public final BigDecimal monthlyBudget;   // MB
        public final BigDecimal grossExpenses;   // GE
        public final BigDecimal refundsReceived; // R
        public final BigDecimal netExpenses;     // NE = max(0, GE − R)
        public final BigDecimal utilisationPercent; // null when MB == 0 (Zero Spending Budget)
        public final BigDecimal remainingBudget;    // RB = MB − NE
        public final BigDecimal budgetExcess;       // BE = max(0, NE − MB)
        public final BigDecimal excessRefund;       // max(0, R − GE)
        public final boolean zeroSpendingBudget;    // explicit RM0 budget (§12.1)
        public final boolean unbudgeted;            // no budget row (§12.2)
        public final boolean dataComplete;          // F1 data status complete (Contracts §2.4)

        UtilisationResult(String categoryId, BigDecimal mb, BigDecimal ge, BigDecimal r,
                          BigDecimal ne, BigDecimal bu, BigDecimal rb, BigDecimal be,
                          BigDecimal excessRefund, boolean zeroBudget, boolean unbudgeted,
                          boolean dataComplete) {
            this.categoryId = categoryId;
            this.monthlyBudget = mb;
            this.grossExpenses = ge;
            this.refundsReceived = r;
            this.netExpenses = ne;
            this.utilisationPercent = bu;
            this.remainingBudget = rb;
            this.budgetExcess = be;
            this.excessRefund = excessRefund;
            this.zeroSpendingBudget = zeroBudget;
            this.unbudgeted = unbudgeted;
            this.dataComplete = dataComplete;
        }
    }

    /**
     * Computes utilisation for one category in one period from F1 validated
     * data (§14). Refunds are recognised in the period received (BR-13).
     * Zero-budget categories get no ordinary percentage (§14.9); unbudgeted
     * categories are reported distinctly (§12.2).
     */
    public UtilisationResult computeUtilisation(String periodId, String categoryId) {
        BudgetPeriod p = requirePeriod(periodId);
        requireCategory(categoryId);
        CategoryBudget cb = budgets.find(periodId, categoryId);
        boolean zeroBudget = cb != null && cb.getPlannedAmount().compareTo(BigDecimal.ZERO) == 0;
        boolean unbudgeted = cb == null;

        YearMonth ym = YearMonth.parse(p.getYearMonth());
        LocalDate from = ym.atDay(1);
        LocalDate to = ym.atEndOfMonth();

        BigDecimal ge = BigDecimal.ZERO.setScale(2);
        BigDecimal refunds = BigDecimal.ZERO.setScale(2);
        boolean dataComplete = true;

        for (F1ReadAdapter.SpendRecord rec : f1.getTransactions(F1ReadAdapter.TransactionType.EXPENSE, from, to)) {
            if (rec.status() != F1ReadAdapter.RecordStatus.AVAILABLE) {
                if (rec.status() != F1ReadAdapter.RecordStatus.NOT_APPLICABLE) {
                    dataComplete = false;
                }
                continue;
            }
            String mapped = resolveBudgetCategory(rec.transactionCategoryId(), rec.transactionDate());
            if (categoryId.equals(mapped)) {
                ge = ge.add(rec.amount());
            }
        }
        for (F1ReadAdapter.SpendRecord rec : f1.getTransactions(F1ReadAdapter.TransactionType.REFUND, from, to)) {
            if (rec.status() != F1ReadAdapter.RecordStatus.AVAILABLE) {
                if (rec.status() != F1ReadAdapter.RecordStatus.NOT_APPLICABLE) {
                    dataComplete = false;
                }
                continue;
            }
            // Refunds follow the category of their original Expense (§13.8, CM-07).
            String mapped = resolveRefundCategory(rec);
            if (categoryId.equals(mapped)) {
                refunds = refunds.add(rec.amount());
            }
        }

        BigDecimal mb = zeroBudget ? BigDecimal.ZERO.setScale(2)
                : (unbudgeted ? null : cb.getPlannedAmount());
        BigDecimal ne = ge.subtract(refunds).max(BigDecimal.ZERO.setScale(2));
        BigDecimal bu;
        if (mb == null || zeroBudget) {
            bu = null; // no ordinary percentage for zero-budget/unbudgeted (§12.1, §14.9)
        } else {
            bu = ne.multiply(bd(100)).divide(mb, 2, RoundingMode.HALF_UP);
        }
        BigDecimal rb = mb == null ? null : mb.subtract(ne);
        BigDecimal be = mb == null ? null : ne.subtract(mb).max(BigDecimal.ZERO.setScale(2));
        BigDecimal excessRefund = refunds.subtract(ge).max(BigDecimal.ZERO.setScale(2));
        return new UtilisationResult(categoryId, mb, ge, refunds, ne, bu, rb, be,
                excessRefund, zeroBudget, unbudgeted, dataComplete);
    }

    /**
     * Resolves a refund's budget category through its ORIGINAL expense (CM-07,
     * §13.8): the refund must not be treated as an independent category
     * assignment. Falls back to the refund row's own category only when F1
     * cannot supply the original expense.
     */
    private String resolveRefundCategory(F1ReadAdapter.SpendRecord refund) {
        if (refund.originalExpenseRef() != null) {
            F1ReadAdapter.SpendRecord original = f1.getTransactionById(refund.originalExpenseRef());
            if (original != null && original.status() == F1ReadAdapter.RecordStatus.AVAILABLE) {
                return resolveBudgetCategory(original.transactionCategoryId(), original.transactionDate());
            }
        }
        return resolveBudgetCategory(refund.transactionCategoryId(), refund.transactionDate());
    }

    /**
     * Aggregate Budget Utilisation Ratio (BUR) per Contracts §6.3:
     * Σ eligible Net Expenses ÷ Σ eligible Monthly Budgets × 100%.
     * Excludes Unbudgeted and zero-budget categories; aggregates before
     * dividing; never averages per-category percentages.
     */
    public BigDecimal computeAggregateBUR(String periodId) {
        BigDecimal totalNE = BigDecimal.ZERO.setScale(2);
        BigDecimal totalMB = BigDecimal.ZERO.setScale(2);
        for (BudgetCategory c : categories.all()) {
            if (!c.isActive() || c.getType() == BudgetCategory.CategoryType.PARENT) {
                continue;
            }
            UtilisationResult r = computeUtilisation(periodId, c.getId());
            if (r.unbudgeted || r.zeroSpendingBudget || !r.dataComplete) {
                continue; // ineligible per Contracts §6.3 / §6.4
            }
            totalNE = totalNE.add(r.netExpenses);
            totalMB = totalMB.add(r.monthlyBudget);
        }
        if (totalMB.compareTo(BigDecimal.ZERO) == 0) {
            return null; // zero aggregate budget → BUR excluded (F3 dependency D3)
        }
        return totalNE.multiply(bd(100)).divide(totalMB, 2, RoundingMode.HALF_UP);
    }

    // ==================== Budget Monitoring and Alerts (§15) ====================

    /**
     * Budget Exceed Warning (§15.13): evaluates a PROPOSED new expense before
     * it is saved. Distinct from the post-transaction threshold alert (BR-28).
     * Returns the potential excess; the GUI shows confirm/cancel and Feature 1
     * records the transaction only on confirm.
     */
    public BigDecimal evaluateBudgetExceedWarning(String periodId, String categoryId,
                                                  BigDecimal proposedExpenseAmount) {
        UtilisationResult current = computeUtilisation(periodId, categoryId);
        if (current.unbudgeted || current.zeroSpendingBudget || current.monthlyBudget == null) {
            return null; // no ordinary budget to exceed
        }
        BigDecimal projectedNE = current.netExpenses.add(proposedExpenseAmount);
        return projectedNE.subtract(current.monthlyBudget).max(BigDecimal.ZERO.setScale(2));
    }

    /**
     * Budget Threshold Alert evaluation after an eligible new expense was
     * successfully recorded by Feature 1 (BA-20). Historical edits/deletes and
     * mapping changes never trigger alerts (BR-25). One transaction crossing
     * multiple thresholds → one notification for the highest crossed, all
     * marked triggered (§15.6). Triggered state resets monthly (§15.7).
     */
    public BudgetAlert evaluateThresholdAlert(String periodId, String categoryId) {
        BudgetPeriod p = requirePeriod(periodId);
        UtilisationResult r = computeUtilisation(periodId, categoryId);
        if (r.unbudgeted || !r.dataComplete) {
            return null; // unbudgeted generates no alerts (§15.11); incomplete data cannot be judged
        }
        if (r.zeroSpendingBudget) {
            // Zero Spending Budget special alert when spending occurs (§15.10)
            if (r.grossExpenses.signum() > 0) {
                AlertThresholdState st = thresholdStates.find(periodId, categoryId, "ZERO");
                if (st == null || !st.isTriggered()) {
                    if (st == null) {
                        st = new AlertThresholdState(periodId, categoryId, "ZERO");
                        thresholdStates.add(st);
                    }
                    st.markTriggered();
                    BudgetAlert alert = new BudgetAlert(newId("alert_counter", "F2ALR"),
                            periodId, categoryId, BigDecimal.ZERO.setScale(2), null,
                            "Zero Spending Budget category received spending of " + r.grossExpenses);
                    alerts.add(alert);
                    return alert;
                }
                return null;
            }
            return null;
        }
        BigDecimal bu = r.utilisationPercent;
        String highestCrossed = null;
        for (BigDecimal t : DEFAULT_THRESHOLDS) {
            String key = t.stripTrailingZeros().toPlainString();
            AlertThresholdState st = thresholdStates.find(periodId, categoryId, key);
            if (st != null && st.isTriggered()) {
                continue; // already triggered this month (§15.5)
            }
            if (bu.compareTo(t) >= 0) {
                highestCrossed = key;
                if (st == null) {
                    st = new AlertThresholdState(periodId, categoryId, key);
                    thresholdStates.add(st);
                }
                st.markTriggered();
            }
        }
        if (bu.compareTo(bd(100)) > 0) {
            AlertThresholdState st = thresholdStates.find(periodId, categoryId, ABOVE_100_KEY);
            if (st == null || !st.isTriggered()) {
                highestCrossed = ABOVE_100_KEY;
                if (st == null) {
                    st = new AlertThresholdState(periodId, categoryId, ABOVE_100_KEY);
                    thresholdStates.add(st);
                }
                st.markTriggered();
            }
        }
        if (highestCrossed == null) {
            return null;
        }
        BudgetAlert alert = new BudgetAlert(newId("alert_counter", "F2ALR"),
                periodId, categoryId,
                ABOVE_100_KEY.equals(highestCrossed) ? bd(100.01) : bd(Double.parseDouble(highestCrossed)),
                null, "Utilisation " + bu + "% crossed threshold " + highestCrossed + "%");
        alerts.add(alert);
        return alert;
    }

    /** Monthly reset of threshold trigger state (BA-06). */
    public void resetThresholdsForNewMonth(String periodId) {
        requirePeriod(periodId);
        for (AlertThresholdState st : thresholdStates.all()) {
            if (st.getBudgetPeriodId().equals(periodId) && st.isTriggered()) {
                st.reset();
            }
        }
    }

    // ==================== Priority Ranking (§16) ====================

    /** Global ranking of active Child Categories by stored rank (§16.3). */
    public BudgetCategory[] getPriorityRanking() {
        BudgetCategory[] source = categories.all();
        BudgetCategory[] children = new BudgetCategory[source.length];
        int childCount = 0;
        for (BudgetCategory c : source) {
            if (c.isActive() && c.getType() == BudgetCategory.CategoryType.CHILD) {
                children[childCount++] = c;
            }
        }
        // trim to exact size
        BudgetCategory[] exact = new BudgetCategory[childCount];
        System.arraycopy(children, 0, exact, 0, childCount);
        children = exact;
        // insertion sort by rank (plain arrays, no Collections sorting of storage)
        for (int i = 1; i < children.length; i++) {
            BudgetCategory key = children[i];
            int j = i - 1;
            while (j >= 0 && children[j].getPriorityRank() > key.getPriorityRank()) {
                children[j + 1] = children[j];
                j--;
            }
            children[j + 1] = key;
        }
        return children;
    }

    /**
     * Balanced Consideration weighting — UNAPPROVED PROPOSAL (design §7).
     * Returns a suggested split only; never auto-applies (§7.5, §16.6).
     * Must not be treated as an approved rule until reviewed.
     */
    public SuggestedAllocation[] suggestAdditionalAllocation(
            String periodId, BigDecimal shortfallAmount) {
        if (shortfallAmount == null || shortfallAmount.signum() <= 0) {
            throw new ValidationException("Shortfall amount must be positive.");
        }
        BudgetCategory[] ranked = getPriorityRanking();
        // parallel plain arrays: category ids and their 1/rank weights
        String[] ids = new String[ranked.length];
        BigDecimal[] weights = new BigDecimal[ranked.length];
        int weightCount = 0;
        BigDecimal weightTotal = BigDecimal.ZERO.setScale(4);
        for (BudgetCategory c : ranked) {
            if (c.getPriorityRank() <= 0) {
                continue;
            }
            BigDecimal w = BigDecimal.ONE.divide(BigDecimal.valueOf(c.getPriorityRank()), 4, RoundingMode.HALF_UP);
            ids[weightCount] = c.getId();
            weights[weightCount] = w;
            weightCount++;
            weightTotal = weightTotal.add(w);
        }
        SuggestedAllocation[] out = new SuggestedAllocation[ranked.length];
        int outCount = 0;
        if (weightTotal.signum() == 0) {
            return new SuggestedAllocation[0];
        }
        BigDecimal allocated = BigDecimal.ZERO.setScale(2);
        for (int i = 0; i < ids.length; i++) {
            BigDecimal share;
            if (i == ids.length - 1) {
                share = shortfallAmount.subtract(allocated); // remainder avoids rounding drift
            } else {
                share = shortfallAmount.multiply(weights[i]).divide(weightTotal, 2, RoundingMode.HALF_UP);
            }
            if (share.signum() > 0) {
                out[outCount++] = new SuggestedAllocation(ids[i], share);
                allocated = allocated.add(share);
            }
        }
        SuggestedAllocation[] exactOut = new SuggestedAllocation[outCount];
        System.arraycopy(out, 0, exactOut, 0, outCount);
        return exactOut;
    }

    /** One suggested additional-allocation share (proposal output; never auto-applied). */
    public static final class SuggestedAllocation {
        public final String categoryId;
        public final BigDecimal suggestedAmount;

        SuggestedAllocation(String categoryId, BigDecimal suggestedAmount) {
            this.categoryId = categoryId;
            this.suggestedAmount = suggestedAmount;
        }
    }

    // ==================== Revision History (§17) ====================

    /**
     * Reverts one revision by creating a new RESTORE revision (BR-30, RH-03).
     * Original rows are never deleted or rewritten. Undoing a setting does
     * NOT recalculate previously recorded allocations (BR-32).
     */
    public void revertRevision(String revisionId) {
        BudgetRevision rev = revisions.findById(revisionId);
        if (rev == null) {
            throw new ValidationException("Revision not found: " + revisionId);
        }
        if (rev.getChangeType() == BudgetRevision.ChangeType.RESTORE) {
            throw new ValidationException("Revision is already a restore record.");
        }
        String previous = rev.getPreviousValue();
        if (previous == null) {
            // CREATE revisions have no previous state to restore; the documented
            // revert semantics for CREATE is deactivation of the created entity
            // (soft reverse), preserving history. Amount-bearing entities are
            // deactivated where supported; otherwise the revert is rejected.
            revertCreatedEntity(rev);
        } else {
            restoreEntityValue(rev, previous);
        }
        // The revision trail itself is always append-only (BR-30): the revert
        // is recorded as a new RESTORE revision; original rows stay untouched.
        BudgetRevision restore = new BudgetRevision(newId("revision_counter", "F2REV"),
                rev.getEntityType(), rev.getEntityId(), BudgetRevision.ChangeType.RESTORE,
                rev.getNewValue(), rev.getPreviousValue(), null, null);
        revisions.append(restore);
    }

    /** Soft-reverses an entity created by the reverted revision (BR-30 boundary). */
    private void revertCreatedEntity(BudgetRevision rev) {
        if ("BudgetCategory".equals(rev.getEntityType())) {
            BudgetCategory c = categories.findById(rev.getEntityId());
            if (c != null && c.isActive()) {
                c.setActive(false);
            }
        } else {
            throw new ValidationException(
                    "Reverting a CREATE revision of " + rev.getEntityType()
                            + " is not supported; use the entity's own deactivation flow.");
        }
    }

    /**
     * Genuinely restores the entity's mutable state from the recorded
     * previous value (review point 2). UPDATE revisions store structured
     * values ("AMOUNT=...", "RATE=...") so restoration is exact. Model
     * setter validation applies during restoration, preserving data
     * consistency. Unsupported types are explicitly rejected rather than
     * pretending to restore.
     */
    private void restoreEntityValue(BudgetRevision rev, String previous) {
        switch (rev.getEntityType()) {
            case "CategoryBudget" -> {
                CategoryBudget cb = budgets.findById(rev.getEntityId());
                if (cb == null) {
                    throw new ValidationException("Budget record no longer exists: " + rev.getEntityId());
                }
                if (previous == null || !previous.startsWith("AMOUNT=")) {
                    throw new ValidationException(
                            "Revision has no restorable previous amount for " + rev.getEntityId());
                }
                cb.setPlannedAmount(new BigDecimal(previous.substring("AMOUNT=".length())));
            }
            case "IncomeAllocation" -> {
                IncomeAllocation ia = allocations.findById(rev.getEntityId());
                if (ia == null) {
                    throw new ValidationException("Allocation record no longer exists: " + rev.getEntityId());
                }
                if (previous == null || !previous.startsWith("RATE=")) {
                    throw new ValidationException(
                            "Revision has no restorable previous rate for " + rev.getEntityId());
                }
                ia.setRateOrAmount(new BigDecimal(previous.substring("RATE=".length())));
            }
            default -> throw new ValidationException(
                    "Revert of " + rev.getEntityType() + " revisions is not supported by "
                            + "restoration yet; the revision record is retained for history.");
        }
    }

    /** All revisions belonging to one user action (atomic revert set, RH-05). */
    public BudgetRevision[] getRevisionGroup(String changeGroupId) {
        BudgetRevision[] all = revisions.all();
        BudgetRevision[] matched = new BudgetRevision[all.length];
        int count = 0;
        for (BudgetRevision r : all) {
            if (changeGroupId.equals(r.getChangeGroupId())) {
                matched[count++] = r;
            }
        }
        BudgetRevision[] exact = new BudgetRevision[count];
        System.arraycopy(matched, 0, exact, 0, count);
        return exact;
    }
}
