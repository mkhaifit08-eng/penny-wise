package com.errorocc8.smartstudentbudgettracker.advisor.action;

import java.util.Objects;

/**
 * The production owner-routing dispatcher (final production readiness
 * programme): routes each confirmed {@link ActionRequest} to the owning
 * feature's production executor by {@code ownerModule}.
 *
 * <p>Ownership boundaries preserved: F1 mutations are executed only by the
 * F1 executor through real F1 services; F2 mutations only by the F2
 * executor through real F2 services; F3 never writes F1/F2 persistence.
 * An unknown or unconfigured owner module is disclosed as UNAVAILABLE —
 * never fabricated as success.</p>
 */
public final class ProductionOwnerActionDispatcher implements OwnerActionDispatcher {

    /** Owner-module identifiers used in ActionRequest.ownerModule. */
    public static final String OWNER_F1 = "F1";
    public static final String OWNER_F2 = "F2";

    private final F1ActionExecutorPort f1Executor;   // nullable = F1 execution not configured
    private final F2ActionExecutorPort f2Executor;   // nullable = F2 execution not configured

    public ProductionOwnerActionDispatcher(F1ActionExecutorPort f1Executor,
            F2ActionExecutorPort f2Executor) {
        this.f1Executor = f1Executor;
        this.f2Executor = f2Executor;
    }

    @Override
    public ActionResponse dispatch(ActionRequest request) {
        Objects.requireNonNull(request, "request must not be null.");
        return switch (request.ownerModule()) {
            case OWNER_F1 -> f1Executor == null
                    ? unavailable(request, "Feature 1 execution is not configured.")
                    : f1Executor.dispatch(request);
            case OWNER_F2 -> f2Executor == null
                    ? unavailable(request, "Feature 2 execution is not configured.")
                    : f2Executor.dispatch(request);
            default -> unavailable(request, "Owner module " + request.ownerModule()
                    + " has no production executor; the request was not executed.");
        };
    }

    private static ActionResponse unavailable(ActionRequest request, String reason) {
        return ActionResponse.pending(ResponseCode.STATUS_UNAVAILABLE,
                reason + " Action " + request.actionId() + " was not executed.");
    }
}
