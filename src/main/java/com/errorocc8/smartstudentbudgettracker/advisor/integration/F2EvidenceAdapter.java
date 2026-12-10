package com.errorocc8.smartstudentbudgettracker.advisor.integration;

import java.time.YearMonth;

import com.errorocc8.smartstudentbudgettracker.advisor.exception.AdvisoryValidationException;
import com.errorocc8.smartstudentbudgettracker.advisor.exception.StateIntegrityException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter.AggregateBURInfo;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter.CategoryInfo;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter.IncomeAllocationInfo;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter.MonthlyBudgetInfo;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter.SourceStatus;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter.UtilisationInfo;

/**
 * The F3 implementation of {@link Feature3EvidenceRetriever} over the
 * approved F2 read boundary (F2ReadAdapter, frozen per WP06-01 Q1).
 *
 * <p>Contract-following principle: every value is consumed verbatim —
 * no F2-owned financial metric (BUR, utilisation) is recomputed, no DTO
 * field is defaulted, and no F2 service, store or repository is touched.
 * The adapter holds the {@link F2ReadAdapter} interface only.</p>
 *
 * <p>Alerts: BUDGET_ALERTS is unsupported until the acknowledged-alert
 * defect (WP06-01 C1/Q2) is fixed and verified. Requests for it yield a
 * {@link RetrievalIssue} and zero alert items — never fabricated alert
 * evidence.</p>
 *
 * <p>Staleness: for AVAILABLE facts backed by a stable record identity,
 * the adapter queries F2's {@code getLatestRevisionId(entityType,
 * entityId)} at capture time and stores the revision id on the item's
 * {@link EvidenceProvenance}. A null revision id means currentness cannot
 * be proven (F2 exposes no revision for the entity); no completeness of
 * staleness detection is claimed while F2's revision coverage is
 * unconfirmed (WP06-01 Q5). Notifications ({@code addChangeListener})
 * are not consumed: currentness verification is poll-based.</p>
 */
public final class F2EvidenceAdapter implements Feature3EvidenceRetriever {

    /** F2 entity type names used with getLatestRevisionId (F2-owner vocabulary). */
    private static final String ENTITY_TYPE_CATEGORY_BUDGET = "CategoryBudget";
    private static final String ENTITY_TYPE_INCOME_ALLOCATION = "IncomeAllocation";
    private static final String ENTITY_TYPE_BUDGET_CATEGORY = "BudgetCategory";

    private final F2ReadAdapter f2;

    /** @param f2 the approved F2 read boundary; must not be null */
    public F2EvidenceAdapter(F2ReadAdapter f2) {
        if (f2 == null) {
            throw new IllegalArgumentException(
                    "F2ReadAdapter must not be null.");
        }
        this.f2 = f2;
    }

    @Override
    public EvidenceResult retrieve(EvidenceRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("request must not be null.");
        }
        // CR-03-FINAL: enforce the single-month invariant BEFORE any F2
        // boundary call. A multi-month DataPeriod is only legal for
        // requests that name no F2 period-scoped family (non-period-scoped
        // families remain supported); otherwise the caller violated the
        // approved caller-authoritative month-key rule and the request is
        // rejected as invalid external input (WP05 AdvisoryValidationException).
        boolean requestsPeriodScopedFamily = false;
        for (EvidenceFamily family : request.requiredFamilies()) {
            if (family.isF2PeriodScoped()) {
                requestsPeriodScopedFamily = true;
                break;
            }
        }
        if (requestsPeriodScopedFamily
                && !request.period().getStartPeriod()
                        .equals(request.period().getEndPeriod())) {
            throw new AdvisoryValidationException(
                    "Multi-month DataPeriod with F2 period-scoped families "
                    + "violates the single-month retrieval rule (CR-03 "
                    + "Option A, rule 3): retrieve each month separately.");
        }
        EvidenceItem[] items = new EvidenceItem[0];
        RetrievalIssue[] issues = new RetrievalIssue[0];
        int itemCount = 0;
        int issueCount = 0;
        for (EvidenceFamily family : request.requiredFamilies()) {
            switch (family) {
                case MONTHLY_BUDGETS -> {
                    EvidenceItem[] produced = monthlyBudgets(request);
                    items = append(items, itemCount, produced);
                    itemCount += produced.length;
                    if (produced.length == 0) {
                        issues = append(issues, issueCount, new RetrievalIssue[] {
                                new RetrievalIssue(EvidenceFamily.MONTHLY_BUDGETS,
                                        "No F2 monthly budget rows returned for period "
                                        + request.f2BudgetPeriodId()) });
                        issueCount++;
                    }
                }
                case INCOME_ALLOCATIONS -> {
                    EvidenceItem[] produced = incomeAllocations(request);
                    items = append(items, itemCount, produced);
                    itemCount += produced.length;
                    if (produced.length == 0) {
                        issues = append(issues, issueCount, new RetrievalIssue[] {
                                new RetrievalIssue(EvidenceFamily.INCOME_ALLOCATIONS,
                                        "No F2 income allocation rows returned for "
                                        + "period " + request.f2BudgetPeriodId()) });
                        issueCount++;
                    }
                }
                case BUDGET_UTILISATION -> {
                    EvidenceItem[] produced = budgetUtilisation(request);
                    items = append(items, itemCount, produced);
                    itemCount += produced.length;
                    if (produced.length == 0) {
                        issues = append(issues, issueCount, new RetrievalIssue[] {
                                new RetrievalIssue(EvidenceFamily.BUDGET_UTILISATION,
                                        "No F2 utilisation rows: no active child "
                                        + "budget categories for period "
                                        + request.f2BudgetPeriodId()) });
                        issueCount++;
                    }
                }
                case AGGREGATE_BUR -> {
                    EvidenceItem produced = aggregateBur(request);
                    items = append(items, itemCount, new EvidenceItem[] { produced });
                    itemCount++;
                }
                case BUDGET_CATEGORIES -> {
                    EvidenceItem[] produced = budgetCategories();
                    items = append(items, itemCount, produced);
                    itemCount += produced.length;
                    if (produced.length == 0) {
                        issues = append(issues, issueCount, new RetrievalIssue[] {
                                new RetrievalIssue(EvidenceFamily.BUDGET_CATEGORIES,
                                        "No active F2 budget categories exist") });
                        issueCount++;
                    }
                }
                case CATEGORY_MAPPINGS -> {
                    EvidenceItem[] produced = categoryMappings(request);
                    items = append(items, itemCount, produced);
                    itemCount += produced.length;
                }
                case BUDGET_ALERTS -> {
                    issues = append(issues, issueCount, new RetrievalIssue[] {
                            new RetrievalIssue(EvidenceFamily.BUDGET_ALERTS,
                                    "Unsupported: F2 alert contract unverified "
                                    + "(acknowledged-alert defect, WP06-01 Q2 "
                                    + "pending)") });
                    issueCount++;
                }
            }
        }
        return new EvidenceResult(items, issues);
    }

    // ==================== MONTHLY_BUDGETS ====================

    private EvidenceItem[] monthlyBudgets(EvidenceRequest request) {
        MonthlyBudgetInfo[] budgets =
                f2.getMonthlyBudgets(request.f2BudgetPeriodId());
        YearMonth period = periodOf(request);
        EvidenceItem[] out = new EvidenceItem[budgets.length];
        for (int i = 0; i < budgets.length; i++) {
            MonthlyBudgetInfo budget = budgets[i];
            SourceAvailability availability = mapStatus(budget.status());
            EvidenceProvenance provenance = budgetRecordProvenance(
                    availability, budget.budgetRecordId());
            EvidencePayload payload = availability == SourceAvailability.AVAILABLE
                    ? new EvidencePayload.MonthlyBudgetPayload(
                            budget.budgetRecordId(), budget.budgetPeriodId(),
                            budget.categoryId(), budget.plannedAmount(),
                            budget.zeroSpendingBudget())
                    : new EvidencePayload.NoPayload(statusReason(budget.status()));
            out[i] = new EvidenceItem(EvidenceFamily.MONTHLY_BUDGETS,
                    availability, provenance, period, payload);
        }
        return out;
    }

    // ==================== INCOME_ALLOCATIONS ====================

    private EvidenceItem[] incomeAllocations(EvidenceRequest request) {
        IncomeAllocationInfo[] allocations =
                f2.getIncomeAllocations(request.f2BudgetPeriodId());
        YearMonth period = periodOf(request);
        EvidenceItem[] out = new EvidenceItem[allocations.length];
        for (int i = 0; i < allocations.length; i++) {
            IncomeAllocationInfo allocation = allocations[i];
            SourceAvailability availability = mapStatus(allocation.status());
            EvidenceProvenance provenance = allocationRecordProvenance(
                    availability, allocation.allocationRecordId());
            EvidencePayload payload = availability == SourceAvailability.AVAILABLE
                    ? new EvidencePayload.IncomeAllocationPayload(
                            allocation.allocationRecordId(),
                            allocation.budgetPeriodId(), allocation.categoryId(),
                            allocation.target(), allocation.actual(),
                            allocation.overAllocated())
                    : new EvidencePayload.NoPayload(statusReason(allocation.status()));
            out[i] = new EvidenceItem(EvidenceFamily.INCOME_ALLOCATIONS,
                    availability, provenance, period, payload);
        }
        return out;
    }

    // ==================== BUDGET_UTILISATION ====================

    private EvidenceItem[] budgetUtilisation(EvidenceRequest request) {
        // one item per active budget category row, so every category-month
        // in the period is represented (F2 exposes no "all utilisation rows"
        // read; category rows are the scope F3 needs for BOF/BUR context)
        CategoryInfo[] categories = f2.getActiveBudgetCategories();
        EvidenceItem[] out = new EvidenceItem[categories.length];
        int n = 0;
        for (CategoryInfo category : categories) {
            if (category.parentCategory()) {
                continue; // utilisation is a child-category (category-month) fact
            }
            out[n++] = utilisationItem(request, category.categoryId());
        }
        EvidenceItem[] exact = new EvidenceItem[n];
        System.arraycopy(out, 0, exact, 0, n);
        return exact;
    }

    private EvidenceItem utilisationItem(EvidenceRequest request, String categoryId) {
        UtilisationInfo utilisation =
                f2.getUtilisation(request.f2BudgetPeriodId(), categoryId);
        YearMonth period = periodOf(request);
        SourceAvailability availability = mapStatus(utilisation.status());
        EvidenceProvenance provenance = identitylessProvenance();
        EvidencePayload payload;
        if (availability == SourceAvailability.AVAILABLE) {
            payload = new EvidencePayload.BudgetUtilisationPayload(
                    utilisation.budgetPeriodId(), utilisation.categoryId(),
                    utilisation.monthlyBudget(), utilisation.netExpenses(),
                    utilisation.utilisationPercent(), utilisation.remainingBudget(),
                    utilisation.budgetExcess(), utilisation.excessRefund(),
                    utilisation.unbudgeted(), utilisation.zeroSpendingBudget());
        } else {
            payload = new EvidencePayload.NoPayload(statusReason(utilisation.status()));
        }
        return new EvidenceItem(EvidenceFamily.BUDGET_UTILISATION,
                availability, provenance, period, payload);
    }

    /**
     * Utilisation facts carry identityless provenance by design (CR-04):
     * F2's UtilisationInfo exposes no record id, and F3 must never
     * fabricate one.
     *
     * <p>Utilisation currentness cannot be established from F2-side
     * revisions alone. F2's computation draws on all of the following, and
     * a change in any of them can change utilisation while every F2
     * revision stays unchanged:</p>
     * <ol>
     *   <li><b>F2 CategoryBudget row</b> for (period, category) — monthly
     *       budget, zero/unbudgeted classification; revision visible via
     *       MONTHLY_BUDGETS provenance.</li>
     *   <li><b>F2 BudgetCategory</b> — active/parent-child structure that
     *       scopes which categories are utilisation rows; revision visible
     *       via BUDGET_CATEGORIES provenance.</li>
     *   <li><b>F2 CategoryMapping</b> — maps each F1 transaction category
     *       to a budget category for the transaction's date; a mapping
     *       change reassigns expenses between categories and therefore
     *       changes utilisation. F2 DOES record CategoryMapping revisions
     *       (queryable generically via
     *       {@code getLatestRevisionId("CategoryMapping", mappingId)}),
     *       but the boundary's resolver
     *       {@code resolveBudgetCategory(transactionCategoryId, date)}
     *       returns only the resolved budget category ID — it does not
     *       expose the mapping record ID. F3 therefore cannot reliably
     *       look up a mapping's revision from a resolution result alone;
     *       mapping currentness through the current read contract is
     *       limited to that gap (not to a missing F2 revision mechanism).</li>
     *   <li><b>F1 transaction evidence</b> — F2's utilisation is computed
     *       from F1 expense and refund records in the period (including
     *       refund-category resolution through the original expense).
     *       F1 transaction changes (edits, deletions, additions) change
     *       utilisation with no F2 revision change. The F2 boundary
     *       surfaces F1 incompleteness only as dataComplete=false
     *       (UNAVAILABLE availability).</li>
     * </ol>
     *
     * <p>WP06-04 obligations (documented for the assembler, not
     * implemented here): (a) request utilisation together with
     * MONTHLY_BUDGETS and BUDGET_CATEGORIES in the same request and match
     * by (budgetPeriodId, categoryId) for the F2-side constituent
     * revisions; (b) additionally require currentness evidence for F1
     * transaction evidence and for category mappings from the F1/F2 sides
     * before claiming utilisation currentness; (c) <em>completeness is not
     * currentness</em> — dataComplete=false (UNAVAILABLE) means the F1
     * input set is incomplete, while a complete input set can still be
     * stale; both must be checked separately; (d) if any required
     * dependency's revision or currentness evidence is unavailable, the
     * utilisation evidence must be treated as currentness-unproven, never
     * as current. This adapter supplies the F2-side constituent items
     * with full provenance whenever those families are requested.</p>
     */

    // ==================== AGGREGATE_BUR ====================

    private EvidenceItem aggregateBur(EvidenceRequest request) {
        AggregateBURInfo aggregate =
                f2.getAggregateBUR(request.f2BudgetPeriodId());
        YearMonth period = periodOf(request);
        SourceAvailability availability = mapStatus(aggregate.status());
        EvidencePayload payload = availability == SourceAvailability.AVAILABLE
                ? new EvidencePayload.AggregateBurPayload(
                        aggregate.budgetPeriodId(), aggregate.bur())
                : new EvidencePayload.NoPayload(statusReason(aggregate.status()));
        return new EvidenceItem(EvidenceFamily.AGGREGATE_BUR, availability,
                identitylessProvenance(), period, payload);
    }

    // ==================== BUDGET_CATEGORIES ====================

    private EvidenceItem[] budgetCategories() {
        CategoryInfo[] categories = f2.getActiveBudgetCategories();
        EvidenceItem[] out = new EvidenceItem[categories.length];
        for (int i = 0; i < categories.length; i++) {
            CategoryInfo category = categories[i];
            SourceAvailability availability = mapStatus(category.status());
            EvidenceProvenance provenance = categoryRecordProvenance(category);
            EvidencePayload payload = availability == SourceAvailability.AVAILABLE
                    ? new EvidencePayload.BudgetCategoryPayload(
                            category.categoryId(), category.name(),
                            category.parentId(), category.parentCategory(),
                            category.active(), category.priorityRank())
                    : new EvidencePayload.NoPayload(statusReason(category.status()));
            out[i] = new EvidenceItem(EvidenceFamily.BUDGET_CATEGORIES,
                    availability, provenance, null, payload);
        }
        return out;
    }

    // ==================== CATEGORY_MAPPINGS ====================

    private EvidenceItem[] categoryMappings(EvidenceRequest request) {
        CategoryMappingQuery[] queries = request.mappingQueries();
        EvidenceItem[] out = new EvidenceItem[queries.length];
        for (int i = 0; i < queries.length; i++) {
            CategoryMappingQuery query = queries[i];
            String mapped = f2.resolveBudgetCategory(
                    query.transactionCategoryId(), query.resolutionDate());
            // F2 records CategoryMapping revisions, but the resolver
            // returns only the resolved budget category ID, not the
            // mapping record ID (CR-04-FINAL): the mapping entity behind
            // a resolution cannot be identified from the result alone,
            // so provenance is query-scoped and identityless here
            EvidencePayload payload = new EvidencePayload.CategoryMappingPayload(
                    query.transactionCategoryId(), query.resolutionDate(), mapped);
            out[i] = new EvidenceItem(EvidenceFamily.CATEGORY_MAPPINGS,
                    SourceAvailability.AVAILABLE, identitylessProvenance(),
                    null, payload);
        }
        return out;
    }

    // ==================== helpers ====================

    private YearMonth periodOf(EvidenceRequest request) {
        // Period semantics — owner decision CR-03 Option A (APPROVED),
        // ENFORCED by retrieve() before any F2 boundary call:
        // 1. f2BudgetPeriodId is an opaque F2 record id (F2PRD-xxxxxx),
        //    never parsed or verified by F3.
        // 2. The CALLER must derive DataPeriod and f2BudgetPeriodId from
        //    the same month key, so both share one source of truth.
        // 3. Every period-scoped F2 retrieval request represents exactly
        //    one month — a multi-month request naming any F2
        //    period-scoped family is rejected with
        //    AdvisoryValidationException before any F2 call.
        // 4. A multi-month F3 assessment retrieves each F2 month
        //    separately and aggregates evidence at the F3 layer
        //    (WP06-04 assembler); this adapter never aggregates.
        // 5. getStartPeriod() is reached here only after the single-month
        //    check passed (or no period-scoped family was requested, in
        //    which case the stamp is unused for period-scoped purposes).
        return request.period().getStartPeriod();
    }

    private static SourceAvailability mapStatus(SourceStatus status) {
        if (status == null) {
            // CR-02: fail closed with the WP-05 state-integrity exception —
            // a null status from the boundary is an integrity fault, not an
            // ordinary state error, and must not be defaulted.
            throw new StateIntegrityException(
                    "F2 boundary supplied a null source status; failing closed.");
        }
        return switch (status) {
            case AVAILABLE -> SourceAvailability.AVAILABLE;
            case MISSING -> SourceAvailability.MISSING;
            case INSUFFICIENT -> SourceAvailability.INSUFFICIENT;
            case STALE -> SourceAvailability.STALE;
            case UNAVAILABLE -> SourceAvailability.UNAVAILABLE;
            case NOT_APPLICABLE -> SourceAvailability.NOT_APPLICABLE;
        };
    }

    private static String statusReason(SourceStatus status) {
        return "F2 source status: " + status;
    }

    private EvidenceProvenance budgetRecordProvenance(
            SourceAvailability availability, String budgetRecordId) {
        if (budgetRecordId == null || budgetRecordId.isBlank()) {
            return identitylessProvenance();
        }
        String revisionId = f2.getLatestRevisionId(
                ENTITY_TYPE_CATEGORY_BUDGET, budgetRecordId);
        return new EvidenceProvenance("F2", ENTITY_TYPE_CATEGORY_BUDGET,
                budgetRecordId, revisionId,
                EvidenceProvenance.LIFECYCLE_CURRENT);
    }

    private EvidenceProvenance allocationRecordProvenance(
            SourceAvailability availability, String allocationRecordId) {
        if (allocationRecordId == null || allocationRecordId.isBlank()) {
            return identitylessProvenance();
        }
        String revisionId = f2.getLatestRevisionId(
                ENTITY_TYPE_INCOME_ALLOCATION, allocationRecordId);
        return new EvidenceProvenance("F2", ENTITY_TYPE_INCOME_ALLOCATION,
                allocationRecordId, revisionId,
                EvidenceProvenance.LIFECYCLE_CURRENT);
    }

    private EvidenceProvenance categoryRecordProvenance(CategoryInfo category) {
        String revisionId = f2.getLatestRevisionId(
                ENTITY_TYPE_BUDGET_CATEGORY, category.categoryId());
        return new EvidenceProvenance("F2", ENTITY_TYPE_BUDGET_CATEGORY,
                category.categoryId(), revisionId,
                EvidenceProvenance.LIFECYCLE_CURRENT);
    }

    private static EvidenceProvenance identitylessProvenance() {
        return new EvidenceProvenance("F2", null, null, null,
                EvidenceProvenance.LIFECYCLE_CURRENT);
    }

    private static <T> T[] append(T[] base, int baseCount, T[] additions) {
        if (additions.length == 0) {
            return base;
        }
        @SuppressWarnings("unchecked")
        T[] out = (T[]) java.lang.reflect.Array.newInstance(
                base.getClass().getComponentType(), baseCount + additions.length);
        System.arraycopy(base, 0, out, 0, baseCount);
        System.arraycopy(additions, 0, out, baseCount, additions.length);
        return out;
    }
}
