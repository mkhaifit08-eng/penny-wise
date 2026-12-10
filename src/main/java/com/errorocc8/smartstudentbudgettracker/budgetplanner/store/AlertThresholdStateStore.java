package com.errorocc8.smartstudentbudgettracker.budgetplanner.store;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.AlertThresholdState;

/** Plain-array store of AlertThresholdState with dynamic System.arraycopy growth. */
public class AlertThresholdStateStore extends ObjectStore<AlertThresholdState> {

    private final AlertThresholdState[] sample = new AlertThresholdState[0];

    public void add(AlertThresholdState s) {
        super.add(s);
    }

    public AlertThresholdState[] all() {
        return snapshot(sample);
    }

    public AlertThresholdState find(String budgetPeriodId, String categoryId, String thresholdKey) {
        String id = budgetPeriodId + "|" + categoryId + "|" + thresholdKey;
        for (AlertThresholdState s : all()) {
            if (s.getId().equals(id)) {
                return s;
            }
        }
        return null;
    }
}
