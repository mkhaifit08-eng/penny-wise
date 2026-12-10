package com.errorocc8.smartstudentbudgettracker.budgetplanner.integration;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Feature 2's read-only provider boundary for Feature 3 — Financial Advisor
 * (Project Leader review, PR #23; CROSS_FEATURE_DATA_CONTRACTS §6/§7;
 * INTEGRATION_ACCEPTANCE_CRITERIA IA-F23-01..08).
 *
 * PROPOSAL STATUS: like F1ReadAdapter, nothing here is an approved final
 * contract. Class names, DTO shapes, method signatures and the notification
 * mechanism are proposed for joint review with the Feature 3 owner (Khairul)
 * and project-level coordination. This interface exposes VALIDATED Feature 2
 * information without granting Feature 3 any authority to mutate Feature 2
 * records (read access does not transfer ownership — Contracts §2.3, §10).
 *
 * Design properties required by the review:
 * - Data sufficiency: every supplied record carries an explicit availability
 *   status; an absent budget is never misreported as a zero budget.
 * - Provenance: records carry stable source identity, owning module (F2),
 *   source status and the relevant budget period, so Feature 3 can reference
 *   the evidence used in assessment snapshots.
 * - Source vs processing status: this boundary reports SOURCE status only;
 *   Feature 3's own dependent processing status is Feature 3's responsibility
 *   and is never reported here (Contracts §8).
 * - Change awareness: listeners allow Feature 3 to determine whether its
 *   previously retrieved evidence remains current; historical snapshots are
 *   never overwritten through this boundary.
 */
public interface F2ReadAdapter {

    /** Logical source availability conditions (Contracts §2.4, §8.2). */
    enum SourceStatus { AVAILABLE, MISSING, INSUFFICIENT, STALE, UNAVAILABLE, NOT_APPLICABLE }

    /**
     * One validated Monthly Budget fact for a category within a budget
     * period. plannedAmount == null with status MISSING/UNBUDGETED semantics
     * is distinct from an explicit RM0 budget (Zero Spending Budget) — the
     * status field carries that distinction; the amount is never defaulted
     * to zero to paper over an absent budget.
     */
    record MonthlyBudgetInfo(
            String budgetRecordId,      // stable F2 record identity
            String budgetPeriodId,      // relevant reporting period
            String categoryId,
            BigDecimal plannedAmount,   // null when no budget row exists (Unbudgeted)
            boolean zeroSpendingBudget, // explicit RM0 budget flag (§12.1)
            SourceStatus status) {
    }

    /**
     * One validated Income Allocation fact: the Income Allocation Target and
     * the Actual Planned Allocation remain distinct fields (Spec §20.8).
     */
    record IncomeAllocationInfo(
            String allocationRecordId,
            String budgetPeriodId,
            String categoryId,
            BigDecimal target,          // Income Allocation Target
            BigDecimal actual,          // Actual Planned Allocation
            BigDecimal overAllocated,   // max(0, actual − target)
            SourceStatus status) {
    }

    /**
     * Budget Utilisation for one category-month. utilisationPercent is null
     * for Zero Spending Budget and Unbudgeted categories — no ordinary
     * percentage is computed for them (Spec §14.9, §12).
     */
    record UtilisationInfo(
            String budgetPeriodId,
            String categoryId,
            BigDecimal monthlyBudget,
            BigDecimal netExpenses,
            BigDecimal utilisationPercent, // null when no positive budget exists
            BigDecimal remainingBudget,
            BigDecimal budgetExcess,
            BigDecimal excessRefund,
            boolean unbudgeted,
            boolean zeroSpendingBudget,
            SourceStatus status) {
    }

    /**
     * The aggregate Budget Utilisation Ratio (Contracts §6.3): aggregate
     * eligible Net Expenses over aggregate eligible Monthly Budgets, excluding
     * unbudgeted and zero-budget categories and excluding periods whose F1
     * evidence is incomplete. bur == null with status != AVAILABLE means the
     * ratio is not computable for the stated reason (e.g. zero aggregate
     * budget) — never silently zero.
     */
    record AggregateBURInfo(
            String budgetPeriodId,
            BigDecimal bur,
            SourceStatus status) {
    }

    /**
     * Provenance-stamped category information for Feature 3 interpretation
     * (Contracts §10.2): identity, owner and period are always retained.
     */
    record CategoryInfo(
            String categoryId,
            String name,
            String parentId,            // null for Parent categories
            boolean parentCategory,
            boolean active,
            Integer priorityRank,       // Child categories only; null otherwise
            SourceStatus status) {
    }

    /**
     * A change notification for previously supplied Feature 2 evidence.
     * Historical Feature 3 snapshots must never be overwritten through this
     * boundary; the notification triggers currentness reassessment only.
     */
    record ChangeNotification(
            String entityType,          // e.g. "CategoryBudget", "IncomeAllocation", "CategoryMapping"
            String entityId,
            String changeType,          // CREATE / UPDATE / DELETE / RESTORE
            String budgetPeriodId,      // null when not period-scoped
            String revisionId,          // stable reference to the F2 revision record
            long sequence) {            // monotonic change sequence for ordering
    }

    // ============ Monthly Budgets (data group 1) ============

    /** All validated budgets for a period; rows absent from the result are Unbudgeted. */
    MonthlyBudgetInfo[] getMonthlyBudgets(String budgetPeriodId);

    /** One category's budget; status MISSING when no row exists (never a fabricated RM0). */
    MonthlyBudgetInfo getMonthlyBudget(String budgetPeriodId, String categoryId);

    // ============ Income Allocations (data group 2) ============

    IncomeAllocationInfo[] getIncomeAllocations(String budgetPeriodId);

    IncomeAllocationInfo getIncomeAllocation(String budgetPeriodId, String categoryId);

    // ============ Budget Utilisation incl. aggregate BUR (data group 3) ============

    UtilisationInfo getUtilisation(String budgetPeriodId, String categoryId);

    AggregateBURInfo getAggregateBUR(String budgetPeriodId);

    // ============ Categories and mappings (data group 4) ============

    CategoryInfo[] getActiveBudgetCategories();

    /**
     * The budget category a transaction category mapped to on a date, or
     * null when unmapped (Unassigned Expenses — BR-20). Historical mappings
     * remain distinguishable through the mapping validity windows.
     */
    String resolveBudgetCategory(String transactionCategoryId, LocalDate transactionDate);

    // ============ Monitoring summary (data group 5) ============

    /** Triggered (unacknowledged) alert ids for a period, for F3 insight context. */
    String[] getTriggeredAlertIds(String budgetPeriodId);

    // ============ Source revision / change awareness (data group 6) ============

    /**
     * The latest revision id for an entity, so Feature 3 can compare against
     * the reference it captured earlier and detect staleness.
     */
    String getLatestRevisionId(String entityType, String entityId);

    /**
     * Registers a listener for Feature 2 source changes (budget, allocation,
     * mapping, utilisation-affecting changes). The concrete dispatch
     * mechanism (synchronous vs polling, delivery guarantees) remains subject
     * to joint technical agreement — registration is the extension point.
     */
    void addChangeListener(java.util.function.Consumer<ChangeNotification> listener);
}
