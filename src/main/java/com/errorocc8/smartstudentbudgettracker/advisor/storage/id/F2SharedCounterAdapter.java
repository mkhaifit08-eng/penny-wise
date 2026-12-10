package com.errorocc8.smartstudentbudgettracker.advisor.storage.id;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.IdCounterUnavailableException;

/**
 * Feature 2's allocation boundary over the shared C-4 counter manager
 * (C4-WP02 §8.1): one authoritative writer — the shared
 * {@link IdCounterManager} — owns {@code data/id_counters.txt}; this
 * adapter allocates numeric values through it and applies F2-side
 * formatting. The legacy file-writing behaviour of the former F2 counter
 * repository is retired from production; legacy state is handled only by
 * the explicit migration component ({@link SharedCounterMigrator}).
 *
 * <p>The adapter preserves the legacy constructor shape
 * ({@code nextId(entityKey, prefix)}) so the seven
 * {@code BudgetPlannerService} call sites keep their call signature while
 * the underlying allocation moves to the shared numeric API.</p>
 */
public final class F2SharedCounterAdapter {

    /** Legacy entity key → canonical counter name (C-4 contract §7.2). */
    private static String canonicalNameFor(String entityKey) {
        if (entityKey == null) {
            throw new IdCounterUnavailableException("Entity key is null.", null);
        }
        return switch (entityKey) {
            case "category_counter" -> "F2_CATEGORY";
            case "period_counter" -> "F2_PERIOD";
            case "budget_counter" -> "F2_BUDGET";
            case "allocation_counter" -> "F2_ALLOCATION";
            case "mapping_counter" -> "F2_MAPPING";
            case "alert_counter" -> "F2_ALERT";
            case "revision_counter" -> "F2_REVISION";
            default -> throw new IdCounterUnavailableException(
                    "Unknown entity key: " + entityKey + " (fail closed).", null);
        };
    }

    private static String prefixFor(String entityKey) {
        return switch (entityKey) {
            case "category_counter" -> "F2CAT";
            case "period_counter" -> "F2PRD";
            case "budget_counter" -> "F2BUD";
            case "allocation_counter" -> "F2ALC";
            case "mapping_counter" -> "F2MAP";
            case "alert_counter" -> "F2ALR";
            case "revision_counter" -> "F2REV";
            default -> throw new IdCounterUnavailableException(
                    "Unknown entity key: " + entityKey + " (fail closed).", null);
        };
    }

    private final IdCounterManager shared;

    /**
     * Creates the adapter over the shared manager. The manager must have
     * the F2 counters registered (via {@link SharedCounterRegistry}).
     */
    public F2SharedCounterAdapter(IdCounterManager shared) {
        if (shared == null) {
            throw new IdCounterUnavailableException(
                    "Shared IdCounterManager is required (C-4).", null);
        }
        this.shared = shared;
    }

    /** @return the shared numeric manager backing this adapter */
    public IdCounterManager getSharedManager() {
        return shared;
    }

    /**
     * Allocates the next formatted F2 ID: numeric allocation through the
     * shared manager, feature-side formatting here. Fail-closed behaviour
     * is inherited from the shared manager (no ID on persistence failure).
     */
    public String nextId(String entityKey, String prefix) {
        String expectedPrefix = prefixFor(entityKey);
        if (!expectedPrefix.equals(prefix)) {
            throw new IdCounterUnavailableException("Prefix " + prefix
                    + " does not match the approved prefix " + expectedPrefix
                    + " for " + entityKey + " (fail closed).", null);
        }
        long value = shared.nextValue(canonicalNameFor(entityKey));
        return FeatureIdFormatter.format(expectedPrefix, 6, value);
    }
}
