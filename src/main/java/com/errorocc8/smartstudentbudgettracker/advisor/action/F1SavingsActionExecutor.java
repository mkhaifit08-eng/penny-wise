package com.errorocc8.smartstudentbudgettracker.advisor.action;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;

import com.errorocc8.smartstudentbudgettracker.service.SavingsService;

/**
 * Production Feature 1 action executor (final production readiness
 * programme, approved F1 Action Execution setting).
 *
 * <p>Executes only operations with legitimate business semantics in the
 * existing F1 domain, through the real {@link SavingsService} — F1 remains
 * the sole authority and performs its own validation. F3 never writes F1
 * persistence.</p>
 *
 * <p>Supported action types:
 * <ul>
 *   <li>{@code SAVINGS-TRANSFER-PROPOSED} — moves actual money from
 *       Unallocated Savings into a custom target (payload:
 *       {@code targetId=<id>;amount=<positive value>}).</li>
 *   <li>{@code SAVINGS-TARGET-UPDATE-PROPOSED} — changes a target's goal
 *       amount (payload: {@code targetId=<id>;goal=<positive value>}).</li>
 * </ul>
 * Any other action type is disclosed as UNAVAILABLE — never fabricated as
 * success (e.g. DEBT-PAYMENT-PROPOSED has no safe generic F1 mutation and
 * is not executed here).</p>
 */
public final class F1SavingsActionExecutor implements F1ActionExecutorPort {

    /** Payload key/value separator used in ActionRequest.proposedChange. */
    public static final String ACTION_SAVINGS_TRANSFER = "SAVINGS-TRANSFER-PROPOSED";
    public static final String ACTION_SAVINGS_TARGET_UPDATE = "SAVINGS-TARGET-UPDATE-PROPOSED";

    private final SavingsService savingsService;

    public F1SavingsActionExecutor(SavingsService savingsService) {
        this.savingsService = Objects.requireNonNull(savingsService,
                "savingsService must not be null.");
    }

    @Override
    public ActionResponse dispatch(ActionRequest request) {
        Objects.requireNonNull(request, "request must not be null.");
        try {
            return switch (request.actionType()) {
                case ACTION_SAVINGS_TRANSFER -> executeTransfer(request);
                case ACTION_SAVINGS_TARGET_UPDATE -> executeTargetUpdate(request);
                default -> ActionResponse.pending(
                        ResponseCode.STATUS_UNAVAILABLE,
                        "F1 action type " + request.actionType()
                                + " has no supported F1 execution in this build;"
                                + " the request was not executed.");
            };
        } catch (IllegalArgumentException rejected) {
            // F1's own validation refused the change — authoritative rejection.
            return ActionResponse.pending(ResponseCode.VALIDATION_ERROR,
                    "F1 rejected the request: " + rejected.getMessage());
        } catch (IllegalStateException notReady) {
            return ActionResponse.pending(ResponseCode.INSUFFICIENT_DATA,
                    "F1 service unavailable: " + notReady.getMessage());
        } catch (java.io.IOException persistenceFailure) {
            return ActionResponse.pending(ResponseCode.EXECUTION_FAILED,
                    "F1 persistence failure — the change was not durably"
                            + " recorded: " + persistenceFailure.getMessage());
        }
    }

    private ActionResponse executeTransfer(ActionRequest request) throws java.io.IOException {
        String targetId = payloadValue(request.proposedChange(), "targetId");
        BigDecimal amount = payloadDecimal(request.proposedChange(), "amount");
        if (targetId == null || amount == null) {
            return ActionResponse.pending(ResponseCode.VALIDATION_ERROR,
                    "Malformed payload; expected targetId=<id>;amount=<value>.");
        }
        savingsService.transferUnallocatedToTarget(targetId, amount,
                LocalDate.now());
        return ActionResponse.success("F1 executed: transferred "
                + amount.toPlainString() + " from Unallocated Savings to target "
                + targetId + ".");
    }

    private ActionResponse executeTargetUpdate(ActionRequest request) throws java.io.IOException {
        String targetId = payloadValue(request.proposedChange(), "targetId");
        BigDecimal goal = payloadDecimal(request.proposedChange(), "goal");
        if (targetId == null || goal == null) {
            return ActionResponse.pending(ResponseCode.VALIDATION_ERROR,
                    "Malformed payload; expected targetId=<id>;goal=<value>.");
        }
        boolean applied = savingsService.updateTargetAmount(targetId, goal);
        if (!applied) {
            return ActionResponse.pending(ResponseCode.NOT_FOUND,
                    "F1 target " + targetId + " does not exist.");
        }
        return ActionResponse.success("F1 executed: target " + targetId
                + " goal set to " + goal.toPlainString() + ".");
    }

    static String payloadValue(String payload, String key) {
        if (payload == null) {
            return null;
        }
        for (String part : payload.split(";")) {
            String trimmed = part.trim();
            int eq = trimmed.indexOf('=');
            if (eq > 0 && key.equals(trimmed.substring(0, eq))) {
                String value = trimmed.substring(eq + 1).trim();
                return value.isEmpty() ? null : value;
            }
        }
        return null;
    }

    static BigDecimal payloadDecimal(String payload, String key) {
        String value = payloadValue(payload, key);
        if (value == null) {
            return null;
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException malformed) {
            return null;
        }
    }
}
