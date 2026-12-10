package com.errorocc8.smartstudentbudgettracker.advisor.insight;

/**
 * The seven project-defined insight category labels (spec §4.2). These are
 * application labels, not standard financial-industry metrics; the
 * documented cautions apply (no FOMO/impulse/fraud inference from
 * transactions alone, PayLater use alone is not proof of a problem, one
 * negative month is not automatically chronic instability).
 */
public enum InsightCategory {
    /** Spending Behaviour Insight. */
    SPENDING_BEHAVIOUR_INSIGHT("SBI"),
    /** Budget Performance Insight. */
    BUDGET_PERFORMANCE_INSIGHT("BPI"),
    /** Savings Progress Insight. */
    SAVINGS_PROGRESS_INSIGHT("SPI"),
    /** Financial Stability Insight. */
    FINANCIAL_STABILITY_INSIGHT("FSI"),
    /** Financial Goals Insight. */
    FINANCIAL_GOALS_INSIGHT("FGI"),
    /** Unusual Financial Activity Insight. */
    UNUSUAL_FINANCIAL_ACTIVITY_INSIGHT("UFAI"),
    /** Debt and PayLater Pressure Insight. */
    DEBT_PAYLATER_PRESSURE_INSIGHT("DPPI");

    private final String abbreviation;

    InsightCategory(String abbreviation) {
        this.abbreviation = abbreviation;
    }

    /** @return the project-defined abbreviation (spec §4.2) */
    public String getAbbreviation() {
        return abbreviation;
    }
}
