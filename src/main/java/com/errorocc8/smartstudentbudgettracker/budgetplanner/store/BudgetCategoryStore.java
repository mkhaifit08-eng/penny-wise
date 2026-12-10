package com.errorocc8.smartstudentbudgettracker.budgetplanner.store;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetCategory;

/** Plain-array store of BudgetCategory with dynamic System.arraycopy growth. */
public class BudgetCategoryStore extends ObjectStore<BudgetCategory> {

    private final BudgetCategory[] sample = new BudgetCategory[0];

    public void add(BudgetCategory c) {
        super.add(c);
    }

    public BudgetCategory[] all() {
        return snapshot(sample);
    }

    public BudgetCategory findById(String id) {
        for (BudgetCategory c : all()) {
            if (c.getId().equals(id)) {
                return c;
            }
        }
        return null;
    }

    /** Number of active Child categories under the given parent (CAT-05/11.6). */
    public int activeChildCount(String parentId) {
        int n = 0;
        for (BudgetCategory c : all()) {
            if (c.isActive() && c.getParentId() != null && c.getParentId().equals(parentId)) {
                n++;
            }
        }
        return n;
    }
}
