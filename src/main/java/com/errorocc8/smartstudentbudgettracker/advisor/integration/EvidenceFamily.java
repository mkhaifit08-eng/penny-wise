package com.errorocc8.smartstudentbudgettracker.advisor.integration;

/**
 * Evidence families Feature 3 may request from a retriever.
 *
 * <p>Families follow the approved data groups in
 * CROSS_FEATURE_DATA_CONTRACTS §6.2. There is deliberately no
 * "everything" family: requests must name the minimum evidence an
 * operation needs (Contracts §5.2).</p>
 *
 * <ul>
 *   <li>{@code MONTHLY_BUDGETS}, {@code INCOME_ALLOCATIONS},
 *       {@code BUDGET_UTILISATION} and {@code AGGREGATE_BUR} are F2
 *       period-scoped families and require the F2 budget-period
 *       identifier on the request.</li>
 *   <li>{@code BUDGET_CATEGORIES} is <strong>not</strong> F2
 *       period-scoped: F2's {@code getActiveBudgetCategories()} takes no
 *       period argument and returns the currently active budget
 *       categories regardless of period, matching
 *       {@link #isF2PeriodScoped()}.</li>
 *   <li>{@code CATEGORY_MAPPINGS} resolves transaction categories to
 *       budget categories for explicit query inputs.</li>
 *   <li>{@code BUDGET_ALERTS} is part of the vocabulary but its
 *       underlying F2 contract is currently untrusted (WP06-01 C1);
 *       a compliant retriever must disclose it as a retrieval issue
 *       rather than return unverified alert evidence.</li>
 *   <li>{@code F1_TRANSACTIONS} and {@code F1_PERIOD_SUMMARY} are F1
 *       month-scoped families ({@link #isF1MonthScopedRequest()}): each
 *       retrieval covers one month and stamps that {@code YearMonth} on
 *       returned items.</li>
 *   <li>{@code F1_AVAILABLE_BALANCE}, {@code F1_SAVINGS},
 *       {@code F1_DEBT_ACCOUNTS}, {@code F1_DEBT_COMMITMENTS},
 *       {@code F1_DEBT_PAYMENT_ALLOCATIONS}, {@code F1_PAYLATER_INSTALLMENTS}
 *       and {@code F1_SUBSCRIPTIONS} are current-position or entity-level F1
 *       families: not month-scoped and never stamped with an artificial
 *       period.</li>
 * </ul>
 */
public enum EvidenceFamily {
    MONTHLY_BUDGETS,
    INCOME_ALLOCATIONS,
    BUDGET_UTILISATION,
    AGGREGATE_BUR,
    BUDGET_CATEGORIES,
    CATEGORY_MAPPINGS,
    BUDGET_ALERTS,
    F1_TRANSACTIONS,
    F1_PERIOD_SUMMARY,
    F1_AVAILABLE_BALANCE,
    F1_SAVINGS,
    F1_DEBT_ACCOUNTS,
    F1_DEBT_COMMITMENTS,
    F1_DEBT_PAYMENT_ALLOCATIONS,
    F1_PAYLATER_INSTALLMENTS,
    F1_SUBSCRIPTIONS;

    /** @return whether this family is scoped to a single F2 budget period:
     *         true for MONTHLY_BUDGETS, INCOME_ALLOCATIONS,
     *         BUDGET_UTILISATION and AGGREGATE_BUR; false for
     *         BUDGET_CATEGORIES (F2's {@code getActiveBudgetCategories()}
     *         API is not period-scoped), CATEGORY_MAPPINGS, BUDGET_ALERTS
     *         and all F1 families. */
    public boolean isF2PeriodScoped() {
        return this == MONTHLY_BUDGETS || this == INCOME_ALLOCATIONS
                || this == BUDGET_UTILISATION || this == AGGREGATE_BUR;
    }

    /** @return whether this family is an F1 month-scoped request family:
     *         true for F1_TRANSACTIONS and F1_PERIOD_SUMMARY only; false for
     *         all current-position/entity F1 families and all F2 families. */
    public boolean isF1MonthScopedRequest() {
        return this == F1_TRANSACTIONS || this == F1_PERIOD_SUMMARY;
    }

    /** @return whether items of this family require a non-null {@code YearMonth}
     *         period stamp (true for F2 period-scoped and F1 month-scoped
     *         families; false for all non-scoped families). */
    public boolean requiresItemPeriod() {
        return isF2PeriodScoped() || isF1MonthScopedRequest();
    }
}
