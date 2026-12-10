package com.errorocc8.smartstudentbudgettracker.budgetplanner.model;

/**
 * Threshold-triggered state for one (period, category, threshold) triple.
 * Persists across restarts and resets at the beginning of each calendar
 * month (BA-06). A separate plain class — it deliberately does not extend
 * FinancialRecord because it holds no monetary value or audit identity needs
 * beyond its own id (design §3.1 justification, point 4).
 */
public class AlertThresholdState {

    private final String id; // period|categoryId|threshold composite id
    private final String budgetPeriodId;
    private final String categoryId;
    private final String thresholdKey; // e.g. "50", "75", "90", "100", "ABOVE100"
    private boolean triggered;

    public AlertThresholdState(String budgetPeriodId, String categoryId, String thresholdKey) {
        if (budgetPeriodId == null || categoryId == null || thresholdKey == null) {
            throw new IllegalArgumentException("Threshold state components cannot be null.");
        }
        this.id = budgetPeriodId + "|" + categoryId + "|" + thresholdKey;
        this.budgetPeriodId = budgetPeriodId;
        this.categoryId = categoryId;
        this.thresholdKey = thresholdKey;
        this.triggered = false;
    }

    public String getId() {
        return id;
    }

    public String getBudgetPeriodId() {
        return budgetPeriodId;
    }

    public String getCategoryId() {
        return categoryId;
    }

    public String getThresholdKey() {
        return thresholdKey;
    }

    public boolean isTriggered() {
        return triggered;
    }

    public void markTriggered() {
        this.triggered = true;
    }

    /** Resets at the start of a new calendar month (BA-06). */
    public void reset() {
        this.triggered = false;
    }
}
