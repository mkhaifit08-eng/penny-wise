package com.errorocc8.smartstudentbudgettracker.budgetplanner.store;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.IncomeAllocation;

/** Plain-array store of IncomeAllocation with dynamic System.arraycopy growth. */
public class IncomeAllocationStore extends ObjectStore<IncomeAllocation> {

    private final IncomeAllocation[] sample = new IncomeAllocation[0];

    public void add(IncomeAllocation a) {
        super.add(a);
    }

    public IncomeAllocation[] all() {
        return snapshot(sample);
    }

    public IncomeAllocation findById(String id) {
        for (IncomeAllocation a : all()) {
            if (a.getId().equals(id)) {
                return a;
            }
        }
        return null;
    }

    public IncomeAllocation find(String periodId, String categoryId) {
        for (IncomeAllocation a : all()) {
            if (a.getBudgetPeriodId().equals(periodId) && a.getCategoryId().equals(categoryId)) {
                return a;
            }
        }
        return null;
    }
}
