package com.errorocc8.smartstudentbudgettracker.budgetplanner.store;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.CategoryBudget;

/** Plain-array store of CategoryBudget with dynamic System.arraycopy growth. */
public class CategoryBudgetStore extends ObjectStore<CategoryBudget> {

    private final CategoryBudget[] sample = new CategoryBudget[0];

    public void add(CategoryBudget b) {
        super.add(b);
    }

    public CategoryBudget[] all() {
        return snapshot(sample);
    }

    public CategoryBudget findById(String id) {
        for (CategoryBudget b : all()) {
            if (b.getId().equals(id)) {
                return b;
            }
        }
        return null;
    }

    public CategoryBudget find(String periodId, String categoryId) {
        for (CategoryBudget b : all()) {
            if (b.getBudgetPeriodId().equals(periodId) && b.getCategoryId().equals(categoryId)) {
                return b;
            }
        }
        return null;
    }
}
