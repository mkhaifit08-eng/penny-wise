package com.errorocc8.smartstudentbudgettracker.model;

import java.util.Objects;

/** Common identity and classification shared by standard and custom categories. */
public abstract class Category {
    private final String id;
    private final String name;
    private final TransactionType transactionType;

    protected Category(String id, String name, TransactionType transactionType) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Category ID is required.");
        }
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Category name is required.");
        }
        this.id = id;
        this.name = name;
        this.transactionType = Objects.requireNonNull(transactionType, "Transaction type is required.");
    }

    public final String getId() {
        return id;
    }

    public final String getName() {
        return name;
    }

    public final TransactionType getTransactionType() {
        return transactionType;
    }

    public abstract boolean isStandard();

    public abstract boolean isActive();
}
