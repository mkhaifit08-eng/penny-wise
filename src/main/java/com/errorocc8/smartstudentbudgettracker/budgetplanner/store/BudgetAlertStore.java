package com.errorocc8.smartstudentbudgettracker.budgetplanner.store;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetAlert;

/** Plain-array store of BudgetAlert with dynamic System.arraycopy growth. */
public class BudgetAlertStore extends ObjectStore<BudgetAlert> {

    private final BudgetAlert[] sample = new BudgetAlert[0];

    public void add(BudgetAlert a) {
        super.add(a);
    }

    public BudgetAlert[] all() {
        return snapshot(sample);
    }

    public BudgetAlert findById(String id) {
        for (BudgetAlert a : all()) {
            if (a.getId().equals(id)) {
                return a;
            }
        }
        return null;
    }
}
