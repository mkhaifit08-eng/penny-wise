package com.errorocc8.smartstudentbudgettracker.budgetplanner.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * A Budget Category in the two-level hierarchy (Spec §11.1): PARENT or CHILD.
 * A Parent must contain at least one Child (CAT-01); Parent Budget is always
 * derived from Child Budgets and is never stored (§11.2).
 */
public class BudgetCategory extends FinancialRecord {

    public enum CategoryType { PARENT, CHILD }

    private String name;
    private final String parentId; // null for PARENT categories
    private final CategoryType type;
    private boolean active;
    private int priorityRank; // 0 = unranked; 1 = highest (global over Child Categories, §16.3)

    public BudgetCategory(String id, String name, String parentId, CategoryType type,
                          boolean active, int priorityRank, LocalDateTime createdAt) {
        super(id, createdAt);
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Category name cannot be empty.");
        }
        if (type == CategoryType.PARENT && parentId != null) {
            throw new IllegalArgumentException("A Parent category cannot have a parent id.");
        }
        if (type == CategoryType.CHILD && parentId == null) {
            throw new IllegalArgumentException("A Child category requires a parent id (CAT-01).");
        }
        this.name = name;
        this.parentId = parentId;
        this.type = type;
        this.active = active;
        this.priorityRank = priorityRank;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Category name cannot be empty.");
        }
        this.name = name;
    }

    public String getParentId() {
        return parentId;
    }

    public CategoryType getType() {
        return type;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public int getPriorityRank() {
        return priorityRank;
    }

    public void setPriorityRank(int priorityRank) {
        this.priorityRank = priorityRank;
    }

    @Override
    public BigDecimal getAmount() {
        // Categories themselves hold no money; Parent Budget is derived from
        // Child Budgets and is never stored (§11.2). Zero is a structural
        // value here, not a financial one.
        return BigDecimal.ZERO.setScale(2);
    }

    @Override
    public String describe() {
        return (type == CategoryType.PARENT ? "Parent" : "Child") + " category '" + name + "'"
                + (active ? "" : " [inactive]");
    }
}
