package com.errorocc8.smartstudentbudgettracker.model;

import java.time.YearMonth;
import java.util.Objects;

/** Optional Account Book filter selections; multiple values within a field are ORed. */
public record AccountBookFilter(YearMonth[] months, TransactionType[] types, String[] categoryIds,
        PaymentMethod[] paymentMethods, String descriptionSearch) {
    public AccountBookFilter {
        months = months == null ? new YearMonth[0] : months.clone();
        types = types == null ? new TransactionType[0] : types.clone();
        categoryIds = categoryIds == null ? new String[0] : categoryIds.clone();
        paymentMethods = paymentMethods == null ? new PaymentMethod[0] : paymentMethods.clone();
        descriptionSearch = descriptionSearch == null ? "" : descriptionSearch.trim();
        for (YearMonth month : months) Objects.requireNonNull(month, "Selected month cannot be null.");
        for (TransactionType type : types) Objects.requireNonNull(type, "Selected transaction type cannot be null.");
        for (String categoryId : categoryIds) {
            if (categoryId == null || categoryId.isBlank()) throw new IllegalArgumentException("Selected category ID is required.");
        }
    }

    @Override public YearMonth[] months() { return months.clone(); }
    @Override public TransactionType[] types() { return types.clone(); }
    @Override public String[] categoryIds() { return categoryIds.clone(); }
    @Override public PaymentMethod[] paymentMethods() { return paymentMethods.clone(); }
}
