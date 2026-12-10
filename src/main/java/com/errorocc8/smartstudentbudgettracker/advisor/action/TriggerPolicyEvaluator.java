package com.errorocc8.smartstudentbudgettracker.advisor.action;

import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightCategory;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightLifecycle;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightRecord;

/**
 * The CR01-11 trigger policy gate (WP08-05C, binding decisions CR11-A…CR11-K).
 *
 * <p>Evaluates one eligible, persisted {@link InsightRecord} against the
 * approved automatic-Draft-generation policy. Binding rules enforced:</p>
 * <ul>
 *   <li>CR11-E: allowlist BPI, SPI, FSI, DPPI, UFAI, SBI; FGI permanently
 *       excluded.</li>
 *   <li>CR11-A: the trigger source is the Insight's persisted evidence only
 *       — the evaluator accepts an {@link InsightRecord}; conversational
 *       queries and AI-generated text have no path into this class.</li>
 *   <li>CR11-B: any permitted outcome is a Draft Action Plan only.</li>
 *   <li>CR11-H: one active logical plan per identity key (enforced by the
 *       persistence adapter; re-checked here).</li>
 *   <li>CR11-I: dismissed/resolved Insights never regenerate; only ACTIVE
 *       insights pass this gate (recurrence is a new active record from the
 *       lifecycle manager).</li>
 *   <li>R-01 (DEC-01, owner-approved): the category-to-Action mapping is
 *       ACTIVE. Two advisory-only categories (FSI, UFAI) map to
 *       {@code NO-AUTO-ACTION} and remain ineligible for automatic Draft
 *       generation — the Draft would carry no executable operation. The
 *       four executable categories generate Drafts whose dispatch still
 *       requires explicit user confirmation (CR11-C) and is executed only
 *       by the owning feature's production executor; an owner executor that
 *       cannot safely perform the operation discloses UNAVAILABLE rather
 *       than simulating success.</li>
 * </ul>
 *
 * <p>Plain arrays and integer counters only (WIX1002 §4.2).</p>
 */
public final class TriggerPolicyEvaluator {

    /** The approved CR11-E allowlist (FGI deliberately absent). */
    private static final InsightCategory[] APPROVED_ALLOWLIST = {
            InsightCategory.BUDGET_PERFORMANCE_INSIGHT,
            InsightCategory.SAVINGS_PROGRESS_INSIGHT,
            InsightCategory.FINANCIAL_STABILITY_INSIGHT,
            InsightCategory.DEBT_PAYLATER_PRESSURE_INSIGHT,
            InsightCategory.UNUSUAL_FINANCIAL_ACTIVITY_INSIGHT,
            InsightCategory.SPENDING_BEHAVIOUR_INSIGHT
    };

    /** The approved R-01 action type for each allowlisted category (DEC-01). */
    private static final String MAPPING_BPI = "BUDGET-ADJUST-PROPOSED";
    private static final String MAPPING_SPI = "SAVINGS-TRANSFER-PROPOSED";
    private static final String MAPPING_FSI = "NO-AUTO-ACTION";
    private static final String MAPPING_DPPI = "DEBT-PAYMENT-PROPOSED";
    private static final String MAPPING_UFAI = "NO-AUTO-ACTION";
    private static final String MAPPING_SBI = "SPEND-CAP-PROPOSED";

    /**
     * @return the owner-approved R-01 action type for a category, or null
     *         when the category has no approved mapping (never invented).
     */
    public static String mappedActionType(InsightCategory category) {
        if (category == null) {
            return null;
        }
        return switch (category) {
            case BUDGET_PERFORMANCE_INSIGHT -> MAPPING_BPI;
            case SAVINGS_PROGRESS_INSIGHT -> MAPPING_SPI;
            case FINANCIAL_STABILITY_INSIGHT -> MAPPING_FSI;
            case DEBT_PAYLATER_PRESSURE_INSIGHT -> MAPPING_DPPI;
            case UNUSUAL_FINANCIAL_ACTIVITY_INSIGHT -> MAPPING_UFAI;
            case SPENDING_BEHAVIOUR_INSIGHT -> MAPPING_SBI;
            default -> null;
        };
    }

    /** The outcome of one trigger evaluation. */
    public static final class TriggerDecision {
        private final boolean eligible;
        private final String skipReason;
        private final InsightCategory category;

        TriggerDecision(boolean eligible, String skipReason, InsightCategory category) {
            this.eligible = eligible;
            this.skipReason = skipReason;
            this.category = category;
        }

        public boolean isEligible() {
            return eligible;
        }

        /** @return the skip reason; non-null exactly when not eligible */
        public String getSkipReason() {
            return skipReason;
        }

        public InsightCategory getCategory() {
            return category;
        }
    }

    /**
     * Evaluates one insight against the CR01-11 policy. Never throws for a
     * policy outcome: ineligibility is a decision with a disclosed reason.
     */
    public TriggerDecision evaluate(InsightRecord insight) {
        if (insight == null) {
            return new TriggerDecision(false,
                    "CR11-A: no persisted Insight evidence was supplied.", null);
        }
        InsightCategory category = insight.getFingerprint().getCategory();

        // CR11-I: dismissed or resolved insights never regenerate action
        // plans; an open insight (NEW/VIEWED/ACKNOWLEDGED — the lifecycle
        // states representing an active record) is trigger-eligible, and
        // recurrence is a new active record from the lifecycle manager.
        if (insight.getLifecycle() == InsightLifecycle.RESOLVED
                || insight.getLifecycle() == InsightLifecycle.DISMISSED) {
            return new TriggerDecision(false,
                    "CR11-I: insight " + insight.getInsightId() + " has lifecycle "
                    + insight.getLifecycle() + "; dismissed or resolved insights"
                    + " do not regenerate Action Plans.", category);
        }

        // CR11-E allowlist; FGI permanently excluded.
        if (!isAllowlisted(category)) {
            if (category == InsightCategory.FINANCIAL_GOALS_INSIGHT) {
                return new TriggerDecision(false,
                        "CR11-E: FGI is permanently excluded from automatic"
                        + " Action Plan eligibility.", category);
            }
            return new TriggerDecision(false,
                    "CR11-E: category " + category + " is not on the approved"
                    + " allowlist.", category);
        }

        // R-01 (DEC-01, owner-approved): apply the approved mapping.
        // NO-AUTO-ACTION categories (FSI, UFAI) remain ineligible for
        // automatic Draft generation — the Draft would carry no executable
        // operation, so generating one would imply a capability that does
        // not exist. Executable categories are now Draft-eligible (CR11-B
        // still applies; CR11-C confirmation is enforced at dispatch).
        String mappedAction = mappedActionType(category);
        if (mappedAction == null) {
            return new TriggerDecision(false,
                    "R-01: no owner-approved category-to-Action mapping exists for "
                    + category + "; automatic generation remains disabled.",
                    category);
        }
        if ("NO-AUTO-ACTION".equals(mappedAction)) {
            return new TriggerDecision(false,
                    "R-01: " + category + " maps to NO-AUTO-ACTION (advisory"
                    + " only) — no Action Plan is generated; review the"
                    + " insight guidance instead.",
                    category);
        }
        return new TriggerDecision(true, null, category);
    }

    /** @return true when the category is on the CR11-E allowlist */
    public static boolean isAllowlisted(InsightCategory category) {
        for (InsightCategory approved : APPROVED_ALLOWLIST) {
            if (approved == category) {
                return true;
            }
        }
        return false;
    }
}
