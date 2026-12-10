package com.errorocc8.smartstudentbudgettracker.advisor.action;

import java.math.BigDecimal;
import java.util.Objects;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.BudgetPlannerException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.service.BudgetPlannerService;

/**
 * Production Feature 2 action executor (final production readiness
 * programme, approved F2 Action Execution setting).
 *
 * <p>Executes budget mutations through the real {@link BudgetPlannerService}
 * — F2 remains the sole authority: it validates the active period, the
 * category, and the amount itself, and records its own revisions. F3 never
 * writes F2 persistence.</p>
 *
 * <p>Explicit budget adjustment semantics (work-order §3):
 * {@code BUDGET-SET-PROPOSED} sets an absolute planned amount;
 * {@code BUDGET-ADJUST-PROPOSED} increases (positive delta) or decreases
 * (negative delta) the CURRENT planned amount by the delta, reading the
 * current value from F2 first; {@code SPEND-CAP-PROPOSED} sets the mapped
 * budget category's planned amount, resolving the mapping through F2's own
 * mapping table (unmapped requests are rejected with the reason). Any other
 * action type is disclosed as UNAVAILABLE — never fabricated as success.</p>
 */
public final class F2BudgetActionExecutor implements F2ActionExecutorPort {

    public static final String ACTION_BUDGET_SET = "BUDGET-SET-PROPOSED";
    public static final String ACTION_BUDGET_ADJUST = "BUDGET-ADJUST-PROPOSED";
    public static final String ACTION_SPEND_CAP = "SPEND-CAP-PROPOSED";

    private final BudgetPlannerService budgetPlannerService;

    public F2BudgetActionExecutor(BudgetPlannerService budgetPlannerService) {
        this.budgetPlannerService = Objects.requireNonNull(budgetPlannerService,
                "budgetPlannerService must not be null.");
    }

    @Override
    public ActionResponse dispatch(ActionRequest request) {
        Objects.requireNonNull(request, "request must not be null.");
        try {
            return switch (request.actionType()) {
                case ACTION_BUDGET_SET -> executeSet(request,
                        F1SavingsActionExecutor.payloadDecimal(
                                request.proposedChange(), "amount"));
                case ACTION_BUDGET_ADJUST -> executeAdjust(request);
                case ACTION_SPEND_CAP -> executeSpendCap(request);
                default -> ActionResponse.pending(
                        ResponseCode.STATUS_UNAVAILABLE,
                        "F2 action type " + request.actionType()
                                + " has no supported F2 execution in this build;"
                                + " the request was not executed.");
            };
        } catch (BudgetPlannerException rejected) {
            // F2's own validation refused the change — authoritative rejection.
            return ActionResponse.pending(ResponseCode.VALIDATION_ERROR,
                    "F2 rejected the request: " + rejected.getMessage());
        } catch (RuntimeException failure) {
            return ActionResponse.pending(ResponseCode.EXECUTION_FAILED,
                    "F2 execution failed — the change was not durably"
                            + " confirmed: " + failure.getMessage());
        }
    }

    private ActionResponse executeSet(ActionRequest request, BigDecimal amount) {
        String periodId = F1SavingsActionExecutor.payloadValue(
                request.proposedChange(), "periodId");
        String categoryId = F1SavingsActionExecutor.payloadValue(
                request.proposedChange(), "categoryId");
        if (periodId == null || categoryId == null || amount == null) {
            return ActionResponse.pending(ResponseCode.VALIDATION_ERROR,
                    "Malformed payload; expected periodId=<id>;categoryId=<id>;"
                            + "amount=<value>.");
        }
        budgetPlannerService.setCategoryBudget(periodId, categoryId, amount);
        return ActionResponse.success("F2 executed: budget for category "
                + categoryId + " in period " + periodId + " set to "
                + amount.toPlainString() + ".");
    }

    private ActionResponse executeAdjust(ActionRequest request) {
        BigDecimal delta = F1SavingsActionExecutor.payloadDecimal(
                request.proposedChange(), "delta");
        String periodId = F1SavingsActionExecutor.payloadValue(
                request.proposedChange(), "periodId");
        String categoryId = F1SavingsActionExecutor.payloadValue(
                request.proposedChange(), "categoryId");
        if (periodId == null || categoryId == null || delta == null) {
            return ActionResponse.pending(ResponseCode.VALIDATION_ERROR,
                    "Malformed payload; expected periodId=<id>;categoryId=<id>;"
                            + "delta=<±value>.");
        }
        var current = budgetPlannerService.getBudgets().find(periodId, categoryId);
        if (current == null) {
            return ActionResponse.pending(ResponseCode.NOT_FOUND,
                    "No existing budget for category " + categoryId
                            + " in period " + periodId
                            + "; use BUDGET-SET-PROPOSED to create one.");
        }
        BigDecimal adjusted = current.getPlannedAmount().add(delta);
        if (adjusted.signum() < 0) {
            return ActionResponse.pending(ResponseCode.VALIDATION_ERROR,
                    "Adjustment would reduce the budget below zero (current "
                            + current.getPlannedAmount().toPlainString()
                            + ", delta " + delta.toPlainString() + ").");
        }
        budgetPlannerService.setCategoryBudget(periodId, categoryId, adjusted);
        return ActionResponse.success("F2 executed: budget for category "
                + categoryId + " in period " + periodId + " adjusted by "
                + delta.toPlainString() + " to " + adjusted.toPlainString() + ".");
    }

    private ActionResponse executeSpendCap(ActionRequest request) {
        String periodId = F1SavingsActionExecutor.payloadValue(
                request.proposedChange(), "periodId");
        String txCategoryId = F1SavingsActionExecutor.payloadValue(
                request.proposedChange(), "transactionCategoryId");
        BigDecimal amount = F1SavingsActionExecutor.payloadDecimal(
                request.proposedChange(), "amount");
        if (periodId == null || txCategoryId == null || amount == null) {
            return ActionResponse.pending(ResponseCode.VALIDATION_ERROR,
                    "Malformed payload; expected periodId=<id>;"
                            + "transactionCategoryId=<id>;amount=<value>.");
        }
        String budgetCategoryId = budgetPlannerService.resolveBudgetCategory(
                txCategoryId, java.time.LocalDate.now());
        if (budgetCategoryId == null) {
            return ActionResponse.pending(ResponseCode.NOT_FOUND,
                    "Transaction category " + txCategoryId
                            + " has no active mapping to a budget category;"
                            + " a spend cap cannot be applied.");
        }
        budgetPlannerService.setCategoryBudget(periodId, budgetCategoryId, amount);
        return ActionResponse.success("F2 executed: spend cap applied — budget"
                + " for mapped category " + budgetCategoryId + " in period "
                + periodId + " set to " + amount.toPlainString() + ".");
    }
}
