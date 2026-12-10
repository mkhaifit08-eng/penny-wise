package com.errorocc8.smartstudentbudgettracker.advisor.integration;

import java.time.YearMonth;

/**
 * One retrieved evidence fact with its provenance, availability and typed
 * payload.
 *
 * <p>The payload type must match the family (B-01): each family accepts
 * exactly one factual payload type from {@link EvidencePayload}, plus
 * {@link EvidencePayload.NoPayload} for any family when the evidence is
 * not available. The {@link SourceAvailability} is the retrieval-level
 * truth for this item; a null numeric inside a payload never means zero,
 * and {@code UNAVAILABLE} items carry their reason in the payload's
 * {@code NoPayload} or in the paired {@code RetrievalIssue}.</p>
 *
 * @param family the evidence family this item belongs to
 * @param availability source availability observed at the boundary
 * @param provenance owner, entity type, entity id, revision id and
 *        lifecycle status at capture; entity fields may be null when the
 *        source boundary exposes no identity for this item
 * @param period the single F2 budget period or F1 month (as {@code YearMonth})
 *        this item was retrieved for; null for non-period-scoped families
 * @param payload the typed fact
 */
public record EvidenceItem(
        EvidenceFamily family,
        SourceAvailability availability,
        EvidenceProvenance provenance,
        YearMonth period,
        EvidencePayload payload) {

    public EvidenceItem {
        if (family == null || availability == null || provenance == null
                || payload == null) {
            throw new IllegalArgumentException(
                    "family, availability, provenance and payload are required.");
        }
        validatePayloadMatchesFamily(family, payload);
        if (payload instanceof EvidencePayload.NoPayload
                && availability == SourceAvailability.AVAILABLE) {
            throw new IllegalArgumentException(
                    "An AVAILABLE item must carry a factual payload.");
        }
        if (!(payload instanceof EvidencePayload.NoPayload)
                && availability != SourceAvailability.AVAILABLE) {
            throw new IllegalArgumentException(
                    "A factual payload is only carried by an AVAILABLE item; "
                    + "non-available items must disclose their reason via "
                    + "NoPayload.");
        }
        if (period == null && family.requiresItemPeriod()) {
            throw new IllegalArgumentException(
                    "Period-scoped families require a non-null period.");
        }
        if (period != null && !family.requiresItemPeriod()) {
            throw new IllegalArgumentException(
                    "Non-period-scoped families must not carry a period.");
        }
    }

    /**
     * B-01: each family accepts exactly its own factual payload type (or
     * {@link EvidencePayload.NoPayload} for any family when evidence is
     * unavailable). Every mismatched combination is rejected.
     * {@code F1_DEBT_COMMITMENTS} deliberately has no factual payload while
     * Feature 1 lacks an authoritative frequency vocabulary; it only travels
     * as non-available evidence with {@link EvidencePayload.NoPayload}.
     */
    private static void validatePayloadMatchesFamily(EvidenceFamily family,
            EvidencePayload payload) {
        if (payload instanceof EvidencePayload.NoPayload) {
            return;
        }
        boolean matches = switch (family) {
            case MONTHLY_BUDGETS ->
                payload instanceof EvidencePayload.MonthlyBudgetPayload;
            case INCOME_ALLOCATIONS ->
                payload instanceof EvidencePayload.IncomeAllocationPayload;
            case BUDGET_UTILISATION ->
                payload instanceof EvidencePayload.BudgetUtilisationPayload;
            case AGGREGATE_BUR ->
                payload instanceof EvidencePayload.AggregateBurPayload;
            case BUDGET_CATEGORIES ->
                payload instanceof EvidencePayload.BudgetCategoryPayload;
            case CATEGORY_MAPPINGS ->
                payload instanceof EvidencePayload.CategoryMappingPayload;
            case BUDGET_ALERTS ->
                payload instanceof EvidencePayload.AlertPayload;
            case F1_TRANSACTIONS ->
                payload instanceof EvidencePayload.F1TransactionPayload;
            case F1_PERIOD_SUMMARY ->
                payload instanceof EvidencePayload.F1PeriodSummaryPayload;
            case F1_AVAILABLE_BALANCE ->
                payload instanceof EvidencePayload.F1AvailableBalancePayload;
            case F1_SAVINGS ->
                payload instanceof EvidencePayload.F1SavingsPayload;
            case F1_DEBT_ACCOUNTS ->
                payload instanceof EvidencePayload.F1DebtAccountPayload;
            case F1_DEBT_COMMITMENTS -> false;
            case F1_DEBT_PAYMENT_ALLOCATIONS ->
                payload instanceof EvidencePayload.F1DebtPaymentAllocationPayload;
            case F1_PAYLATER_INSTALLMENTS ->
                payload instanceof EvidencePayload.F1PayLaterInstallmentPayload;
            case F1_SUBSCRIPTIONS ->
                payload instanceof EvidencePayload.F1SubscriptionPayload;
        };
        if (!matches) {
            throw new IllegalArgumentException(
                    "Payload " + payload.getClass().getSimpleName()
                    + " does not match evidence family " + family + ".");
        }
    }

    /** Convenience accessor for the capture-time revision id. */
    public String revisionId() {
        return provenance.revisionId();
    }
}
