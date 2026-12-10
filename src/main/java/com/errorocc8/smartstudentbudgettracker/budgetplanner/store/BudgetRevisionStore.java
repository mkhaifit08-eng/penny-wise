package com.errorocc8.smartstudentbudgettracker.budgetplanner.store;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetRevision;

/**
 * Plain-array store of BudgetRevision with dynamic System.arraycopy growth.
 * Semantically append-only: services must never remove revisions; removal
 * support exists solely for reconciliation rollback of an incomplete
 * staged-write intent group (design §6).
 */
public class BudgetRevisionStore extends ObjectStore<BudgetRevision> {

    private final BudgetRevision[] sample = new BudgetRevision[0];

    public void append(BudgetRevision r) {
        super.add(r);
    }

    public BudgetRevision[] all() {
        return snapshot(sample);
    }

    public BudgetRevision findById(String id) {
        for (BudgetRevision r : all()) {
            if (r.getId().equals(id)) {
                return r;
            }
        }
        return null;
    }
}
