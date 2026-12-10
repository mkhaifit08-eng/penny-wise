package com.errorocc8.smartstudentbudgettracker.advisor.action;

import java.io.IOException;

import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;

/**
 * The CR01-11 automatic Draft-generation integration (WP08-05C; binding
 * decisions CR11-A…CR11-K).
 *
 * <p>Invoked by the full-assessment flow immediately after
 * {@code InsightEvaluationService.evaluateFromAssessmentResult} returns —
 * at that point every generated {@link InsightRecord} is already persisted
 * (the orchestrator's write-before-return ordering), so a Draft can never
 * reference unpersisted evidence (F-03 ordering guarantee). Conversational
 * queries and AI-generated text have no path into this class: the only
 * accepted input is the persisted Insight records from the evaluation
 * outcome (CR11-A).</p>
 *
 * <p>Every permitted outcome is a Draft Action Plan only (CR11-B) persisted
 * under the approved logical identity key (InsightFamilyID, assessment
 * period) (F-05); one active plan per key (CR11-H); automatic generation is
 * DISABLED for every category while R-01 mappings are unapproved. Plain
 * arrays and integer counters only (WIX1002 §4.2).</p>
 */
public class ActionPlanTriggerIntegration {

    private final TriggerPolicyEvaluator policyEvaluator;
    private final ActionPlanPersistenceAdapter persistenceAdapter;

    public ActionPlanTriggerIntegration(TriggerPolicyEvaluator policyEvaluator,
            ActionPlanPersistenceAdapter persistenceAdapter) {
        if (policyEvaluator == null || persistenceAdapter == null) {
            throw new IllegalArgumentException(
                    "policyEvaluator and persistenceAdapter are required.");
        }
        this.policyEvaluator = policyEvaluator;
        this.persistenceAdapter = persistenceAdapter;
    }

    /**
     * Evaluates the generated insights of one assessment evaluation and
     * creates Draft Action Plans where the full CR01-11 policy is satisfied.
     *
     * @param generated the persisted insight records produced by evidence
     *        evaluation (never query/AI content)
     * @param assessmentPeriod the assessment period of the evaluation (part
     *        of the approved identity key)
     * @return skip reasons, one per non-eligible insight (disclosed, never
     *         swallowed); empty when none
     */
    public String[] evaluateTriggers(InsightRecord[] generated,
            String assessmentPeriod) throws IOException, PersistenceFormatException {
        if (generated == null || assessmentPeriod == null
                || assessmentPeriod.isBlank()) {
            throw new IllegalArgumentException(
                    "generated insights and assessmentPeriod are required.");
        }
        String[] skips = new String[generated.length];
        int skipCount = 0;
        for (InsightRecord insight : generated) {
            TriggerPolicyEvaluator.TriggerDecision decision =
                    policyEvaluator.evaluate(insight);
            if (!decision.isEligible()) {
                skips[skipCount++] = decision.getSkipReason();
                continue;
            }
            // Eligible path (unreachable at Level 1 while R-01 mappings are
            // unapproved): create + persist a Draft under the identity key.
            // CR11-H duplicate check happens inside registerDraft.
            String familyId = insight.getInsightFamilyId();
            if (persistenceAdapter.hasActivePlan(familyId, assessmentPeriod)) {
                skips[skipCount++] = "CR11-H: an active Action Plan already"
                        + " exists for logical trigger (" + familyId + ", "
                        + assessmentPeriod + ").";
                continue;
            }
            persistenceAdapter.registerDraft(familyId, assessmentPeriod,
                    draftRequestFor(insight, assessmentPeriod));
        }
        String[] exact = new String[skipCount];
        System.arraycopy(skips, 0, exact, 0, skipCount);
        return exact;
    }

    /**
     * Builds the Draft ActionRequest for an eligible insight using the
     * owner-approved R-01 mapping (DEC-01): the mapped action type
     * determines the owner module (F2 for budget operations, F1 for savings
     * and debt operations) and the payload carries the insight's evidence
     * reference. CR11-C is preserved — no dispatch before explicit user
     * confirmation. The concrete target/category and amount values are
     * supplied by the user at confirmation time through the GUI; a Draft
     * whose owner executor cannot safely perform the operation discloses
     * UNAVAILABLE rather than simulating success.
     */
    private static ActionRequest draftRequestFor(InsightRecord insight,
            String assessmentPeriod) {
        String actionType = TriggerPolicyEvaluator.mappedActionType(
                insight.getFingerprint().getCategory());
        String ownerModule = switch (actionType) {
            case F2BudgetActionExecutor.ACTION_BUDGET_ADJUST,
                 F2BudgetActionExecutor.ACTION_SPEND_CAP -> "F2";
            case F1SavingsActionExecutor.ACTION_SAVINGS_TRANSFER,
                 "DEBT-PAYMENT-PROPOSED" -> "F1";
            default -> "F3"; // unmapped/no-executor: dispatch discloses unavailability
        };
        return new ActionRequest(
                java.util.UUID.randomUUID().toString(),
                ownerModule,
                actionType,
                insight.getEvidenceReference(),
                assessmentPeriod,
                "Insight " + insight.getInsightId() + " (" + actionType
                        + "): supply target/category and amount at confirmation."
                        + " Evidence: " + insight.getEvidenceReference(),
                false, // CR11-C: no financial dispatch before explicit confirmation
                "Draft Action Plan generated from persisted insight evidence "
                        + insight.getInsightId() + "; explicit user confirmation"
                        + " required before any financial execution.");
    }
}
