package com.errorocc8.smartstudentbudgettracker.advisor.integration;

import java.time.LocalDate;

/**
 * One category-mapping query: the actual inputs the F2 mapping API
 * requires (B-03). Each transaction category id carries its own actual
 * resolution date — dates are never defaulted to the first day of a month
 * and never inferred from the request's {@code DataPeriod}.
 *
 * @param transactionCategoryId the F1 transaction category identifier
 * @param resolutionDate the date the mapping must be valid for
 */
public record CategoryMappingQuery(
        String transactionCategoryId,
        LocalDate resolutionDate) {

    public CategoryMappingQuery {
        if (transactionCategoryId == null || transactionCategoryId.isBlank()) {
            throw new IllegalArgumentException(
                    "transactionCategoryId must be non-null and non-blank.");
        }
        if (resolutionDate == null) {
            throw new IllegalArgumentException(
                    "resolutionDate is required.");
        }
    }
}
