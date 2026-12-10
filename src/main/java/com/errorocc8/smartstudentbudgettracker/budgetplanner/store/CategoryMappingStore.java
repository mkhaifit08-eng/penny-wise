package com.errorocc8.smartstudentbudgettracker.budgetplanner.store;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.CategoryMapping;

/** Plain-array store of CategoryMapping with dynamic System.arraycopy growth. */
public class CategoryMappingStore extends ObjectStore<CategoryMapping> {

    private final CategoryMapping[] sample = new CategoryMapping[0];

    public void add(CategoryMapping m) {
        super.add(m);
    }

    public CategoryMapping[] all() {
        return snapshot(sample);
    }

    public CategoryMapping findById(String id) {
        for (CategoryMapping m : all()) {
            if (m.getId().equals(id)) {
                return m;
            }
        }
        return null;
    }

    /** The active mapping for a transaction category, if any (BR-18). */
    public CategoryMapping findActive(String transactionCategoryId) {
        for (CategoryMapping m : all()) {
            if (m.getTransactionCategoryId().equals(transactionCategoryId) && m.isActive()) {
                return m;
            }
        }
        return null;
    }

    /** The mapping governing a transaction category on a given date (historical mapping). */
    public CategoryMapping findForDate(String transactionCategoryId, java.time.LocalDate date) {
        for (CategoryMapping m : all()) {
            if (m.getTransactionCategoryId().equals(transactionCategoryId) && m.covers(date)) {
                return m;
            }
        }
        return null;
    }
}
