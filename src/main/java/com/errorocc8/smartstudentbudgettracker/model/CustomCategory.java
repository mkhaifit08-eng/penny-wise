package com.errorocc8.smartstudentbudgettracker.model;

/** A user-created category whose active state can be changed without deleting it. */
public final class CustomCategory extends Category {
    private final boolean active;

    public CustomCategory(String id, String name, TransactionType transactionType, boolean active) {
        super(id, name, transactionType);
        this.active = active;
    }

    @Override
    public boolean isStandard() {
        return false;
    }

    @Override
    public boolean isActive() {
        return active;
    }

    public CustomCategory withActiveStatus(boolean active) {
        return new CustomCategory(getId(), getName(), getTransactionType(), active);
    }

    public CustomCategory withName(String name) {
        return new CustomCategory(getId(), name, getTransactionType(), isActive());
    }
}
