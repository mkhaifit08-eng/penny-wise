package com.errorocc8.smartstudentbudgettracker.advisor.integration;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;

/**
 * The evidence-retrieval requirement for one operation.
 *
 * <p>Requests name the minimum families an operation needs
 * (CROSS_FEATURE_DATA_CONTRACTS §5.2); there is no "everything" request.
 * Period semantics follow the owning features: F2 families are scoped to
 * a single F2 budget period, identified both by the F3
 * {@link DataPeriod} (domain contract) and by the F2 budget-period
 * record identifier (owner contract). A multi-month F3 {@code DataPeriod}
 * does not imply one F2 period — F2 period-scoped retrieval requires the
 * explicit single F2 period id (design requirement E).</p>
 *
 * <p>For {@link EvidenceFamily#CATEGORY_MAPPINGS}, the request carries
 * typed {@link CategoryMappingQuery} entries — the actual inputs the F2
 * mapping API needs — where each transaction category id has its own
 * actual resolution date (B-03). Dates are never defaulted to the first
 * day of a month and never inferred from the {@code DataPeriod}.</p>
 *
 * <p>All arrays are defensively copied at construction and on access
 * (B-02): external mutation of the arrays passed in or returned can
 * never alter a constructed request.</p>
 *
 * @param requiredFamilies exact-size array of families; non-null, no
 *        null elements, no duplicates
 * @param period F3 domain period for the operation; non-null
 * @param f2BudgetPeriodId the F2 budget-period record identifier required
 *        by F2 period-scoped families; must be non-blank when any
 *        requested family {@link EvidenceFamily#isF2PeriodScoped()}
 * @param mappingQueries typed category-mapping queries; required
 *        (non-empty, valid entries) when {@code CATEGORY_MAPPINGS} is
 *        requested, ignored (treated as empty) otherwise
 */
public record EvidenceRequest(
        EvidenceFamily[] requiredFamilies,
        DataPeriod period,
        String f2BudgetPeriodId,
        CategoryMappingQuery[] mappingQueries) {

    public EvidenceRequest {
        requiredFamilies = validateFamilies(requiredFamilies);
        if (period == null) {
            throw new IllegalArgumentException("period is required.");
        }
        if (f2BudgetPeriodId == null || f2BudgetPeriodId.isBlank()) {
            for (EvidenceFamily family : requiredFamilies) {
                if (family.isF2PeriodScoped()) {
                    throw new IllegalArgumentException(
                            "F2 period-scoped families require a non-blank "
                            + "f2BudgetPeriodId.");
                }
            }
            f2BudgetPeriodId = null;
        }
        mappingQueries = validateMappingQueries(requiredFamilies, mappingQueries);
        requiredFamilies = requiredFamilies.clone();
        mappingQueries = mappingQueries.clone();
    }

    private static EvidenceFamily[] validateFamilies(
            EvidenceFamily[] families) {
        if (families == null) {
            throw new IllegalArgumentException(
                    "requiredFamilies must not be null.");
        }
        for (EvidenceFamily family : families) {
            if (family == null) {
                throw new IllegalArgumentException(
                        "requiredFamilies must not contain null.");
            }
        }
        for (int i = 0; i < families.length; i++) {
            for (int j = i + 1; j < families.length; j++) {
                if (families[i] == families[j]) {
                    throw new IllegalArgumentException(
                            "requiredFamilies must not contain duplicates: "
                            + families[i]);
                }
            }
        }
        return families;
    }

    private static CategoryMappingQuery[] validateMappingQueries(
            EvidenceFamily[] families, CategoryMappingQuery[] queries) {
        boolean needsMapping = false;
        for (EvidenceFamily family : families) {
            if (family == EvidenceFamily.CATEGORY_MAPPINGS) {
                needsMapping = true;
            }
        }
        if (!needsMapping) {
            return new CategoryMappingQuery[0];
        }
        if (queries == null || queries.length == 0) {
            throw new IllegalArgumentException(
                    "CATEGORY_MAPPINGS requires at least one "
                    + "CategoryMappingQuery.");
        }
        for (CategoryMappingQuery query : queries) {
            if (query == null) {
                throw new IllegalArgumentException(
                        "mappingQueries must not contain null entries.");
            }
        }
        return queries;
    }

    /** @return defensive copy of the required families */
    public EvidenceFamily[] requiredFamilies() {
        return requiredFamilies.clone();
    }

    /** @return defensive copy of the typed mapping queries */
    public CategoryMappingQuery[] mappingQueries() {
        return mappingQueries.clone();
    }

    /** @return whether the request asks for the given family */
    public boolean requires(EvidenceFamily family) {
        for (EvidenceFamily required : requiredFamilies) {
            if (required == family) {
                return true;
            }
        }
        return false;
    }
}
