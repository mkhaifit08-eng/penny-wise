package com.errorocc8.smartstudentbudgettracker.advisor.action;

import java.io.IOException;
import java.util.Objects;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;

/**
 * The user-facing dispatch boundary for Draft Action Plans (final
 * production readiness programme). Ties together the R-05 expiry guard,
 * the persisted plan bookkeeping, and {@link ActionPlanningService}
 * (confirmation gate CA-21, stale-state protection, idempotency) with the
 * {@link ProductionOwnerActionDispatcher} routing to the real F1/F2
 * executors.
 *
 * <p>Guarantees preserved: a Draft is dispatched only after explicit user
 * confirmation is recorded on the request (CR11-C); an expired Draft is
 * cancelled durably and refused; the owner's authoritative response is
 * persisted verbatim — a failed owner operation is never presented as
 * success.</p>
 */
public final class ProductionActionDispatchService {

    private final ActionPlanPersistenceAdapter persistenceAdapter;
    private final ActionPlanningService planningService;

    public ProductionActionDispatchService(ActionPlanPersistenceAdapter persistenceAdapter,
            ActionPlanningService planningService) {
        this.persistenceAdapter = Objects.requireNonNull(persistenceAdapter,
                "persistenceAdapter must not be null.");
        this.planningService = Objects.requireNonNull(planningService,
                "planningService must not be null.");
    }

    /**
     * Confirms and dispatches the Draft plan for the given identity key.
     *
     * @param insightFamilyId the plan's logical trigger family id
     * @param assessmentPeriod the plan's assessment period
     * @param confirmedPayloadOverride the user-supplied concrete payload
     *        (target/category and amount), or null to dispatch the Draft's
     *        original payload verbatim
     * @param currentSourceState the caller-supplied current source state
     *        used for the stale-state check
     * @return the owner's authoritative response (never fabricated)
     */
    public ActionResponse confirmAndDispatch(String insightFamilyId,
            String assessmentPeriod, String confirmedPayloadOverride,
            String currentSourceState)
            throws IOException, PersistenceFormatException {
        ActionRequest draft = persistenceAdapter.findRequest(
                insightFamilyId, assessmentPeriod);
        if (draft == null) {
            return ActionResponse.pending(ResponseCode.NOT_FOUND,
                    "No Action Plan exists for (" + insightFamilyId + ", "
                            + assessmentPeriod + ").");
        }
        // R-05: an expired Draft is cancelled durably and refused.
        if (persistenceAdapter.cancelIfExpired(insightFamilyId, assessmentPeriod)) {
            return ActionResponse.pending(ResponseCode.PERMISSION_OR_CONSENT_REQUIRED,
                    DraftExpiryPolicy.EXPIRY_REASON);
        }
        if (persistenceAdapter.isDispatchUnresolved(insightFamilyId, assessmentPeriod)) {
            return ActionResponse.pending(ResponseCode.STATUS_UNAVAILABLE,
                    "A previous dispatch attempt is unresolved; query the"
                            + " original ActionID before creating a new action"
                            + " (spec §6.4).");
        }
        ActionRequest confirmed = confirmedPayloadOverride == null ? draft
                : new ActionRequest(draft.actionId(), draft.ownerModule(),
                        draft.actionType(), draft.sourceReference(),
                        draft.expectedState(), confirmedPayloadOverride,
                        true, draft.impactSummary());
        if (!confirmed.userConfirmation()) {
            // CR11-C: confirm on the original Draft when no override given.
            confirmed = new ActionRequest(confirmed.actionId(),
                    confirmed.ownerModule(), confirmed.actionType(),
                    confirmed.sourceReference(), confirmed.expectedState(),
                    confirmed.proposedChange(), true,
                    confirmed.impactSummary());
        }
        persistenceAdapter.recordDispatchAttempt(insightFamilyId, assessmentPeriod);
        ActionResponse outcome = planningService.dispatch(confirmed);
        persistenceAdapter.recordOutcome(insightFamilyId, assessmentPeriod,
                outcome, outcome.executionStatus() == ExecutionStatus.SUCCESS
                        ? ActionPlanLifecycle.COMPLETED
                        : outcome.executionStatus() == ExecutionStatus.FAILED
                        || outcome.executionStatus() == ExecutionStatus.CANCELLED
                        ? ActionPlanLifecycle.REJECTED
                        : ActionPlanLifecycle.IN_PROGRESS);
        return outcome;
    }

    /** @return all persisted plans (for GUI rendering) */
    public ActionPlanFileStore.Snapshot[] listPlans() throws IOException,
            PersistenceFormatException {
        return persistenceAdapter.listPlans();
    }
}
