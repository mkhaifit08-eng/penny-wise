package com.errorocc8.smartstudentbudgettracker.budgetplanner.store;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetPeriod;

/** Plain-array store of BudgetPeriod with dynamic System.arraycopy growth. */
public class BudgetPeriodStore extends ObjectStore<BudgetPeriod> {

    private final BudgetPeriod[] sample = new BudgetPeriod[0];

    public void add(BudgetPeriod p) {
        super.add(p);
    }

    public BudgetPeriod[] all() {
        return snapshot(sample);
    }

    public BudgetPeriod findById(String id) {
        for (BudgetPeriod p : all()) {
            if (p.getId().equals(id)) {
                return p;
            }
        }
        return null;
    }

    public BudgetPeriod findByYearMonth(String yearMonth) {
        for (BudgetPeriod p : all()) {
            if (p.getYearMonth().equals(yearMonth)) {
                return p;
            }
        }
        return null;
    }
}
