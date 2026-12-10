package com.errorocc8.smartstudentbudgettracker.advisor.storage.id;

import com.errorocc8.smartstudentbudgettracker.model.TransactionType;

/**
 * Feature 1's integration boundary over the shared C-4 counter manager
 * (C4-WP02 §8.3): adapts the shared numeric allocation into the injected
 * {@code Supplier<String>} (transactions) and
 * {@code Function<TransactionType, String>} (categories) consumers used by
 * {@code TransactionService} and {@code CategoryService}. Feature-specific
 * formatting (TXN/INC-CAT/EXP-CAT, width 4, natural growth) is applied
 * here, outside the shared manager.
 *
 * <p>Built-in category IDs ({@code STD-*}) are fixed constants and never
 * pass through this factory (C-4 contract §4.1). Subscription, debt,
 * adjustment and pay-later IDs are outside the 12-counter registry and are
 * deliberately not served here (C4-WP02 Ruling 6).</p>
 */
public final class F1SharedCounterFactory {

    private final IdCounterManager shared;

    /**
     * Creates the F1 factory over the shared manager. The manager must
     * have the F1 counters registered (via {@link SharedCounterRegistry}).
     */
    public F1SharedCounterFactory(IdCounterManager shared) {
        if (shared == null) {
            throw new IllegalArgumentException(
                    "Shared IdCounterManager is required (C-4).");
        }
        this.shared = shared;
    }

    /** @return the shared numeric manager backing this factory */
    public IdCounterManager getSharedManager() {
        return shared;
    }

    /**
     * @return a transaction-ID supplier allocating from
     *         {@code F1_TRANSACTION} and formatting {@code TXN-0001} style
     */
    public java.util.function.Supplier<String> transactionIdSupplier() {
        return () -> FeatureIdFormatter.txn(shared.nextValue("F1_TRANSACTION"));
    }

    /**
     * @return a type-keyed custom-category ID function allocating from
     *         {@code F1_INCOME_CATEGORY} / {@code F1_EXPENSE_CATEGORY} and
     *         formatting {@code INC-CAT-0001} / {@code EXP-CAT-0001} style
     */
    public java.util.function.Function<TransactionType, String> categoryIdFunction() {
        return type -> {
            if (type == null) {
                throw new IllegalArgumentException("TransactionType is required.");
            }
            if (type == TransactionType.INCOME) {
                return FeatureIdFormatter.incomeCategory(
                        shared.nextValue("F1_INCOME_CATEGORY"));
            }
            return FeatureIdFormatter.expenseCategory(
                    shared.nextValue("F1_EXPENSE_CATEGORY"));
        };
    }
}
