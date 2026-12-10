package com.errorocc8.smartstudentbudgettracker.model;

/** A built-in category with a fixed identity that remains active and undeletable. */
public final class StandardCategory extends Category {
    public StandardCategory(String id, String name, TransactionType transactionType) {
        super(id, name, transactionType);
    }

    @Override
    public boolean isStandard() {
        return true;
    }

    @Override
    public boolean isActive() {
        return true;
    }
}
