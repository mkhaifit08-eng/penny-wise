package com.errorocc8.smartstudentbudgettracker.advisor.storage.id;

/**
 * Feature-side ID formatting over numeric values allocated by the shared
 * {@link IdCounterManager} (C4-WP02 §6: formatting lives outside the
 * manager). Minimum width is padding, never a maximum — values beyond the
 * width grow naturally.
 *
 * <p>Each feature owns its formatter entry points here; the numeric value
 * is always produced by {@code nextValue(counterName)} on the shared
 * manager.</p>
 */
public final class FeatureIdFormatter {

    private FeatureIdFormatter() {
    }

    /** Formats a numeric value as {@code PREFIX-<zero-padded>}. */
    public static String format(String prefix, int minimumWidth, long value) {
        if (prefix == null || prefix.isBlank()) {
            throw new IllegalArgumentException("prefix must not be null or blank.");
        }
        if (minimumWidth < 1) {
            throw new IllegalArgumentException("minimumWidth must be positive.");
        }
        if (value < 1) {
            throw new IllegalArgumentException(
                    "Only allocated values (>= 1) may be formatted; got " + value + ".");
        }
        String digits = Long.toString(value);
        StringBuilder padded = new StringBuilder();
        for (int i = digits.length(); i < minimumWidth; i++) {
            padded.append('0');
        }
        padded.append(digits);
        return prefix + "-" + padded;
    }

    // ===== Feature 1 (width 4) =====

    /** {@code TXN-0001} style transaction ID (natural growth beyond 4 digits). */
    public static String txn(long value) {
        return format("TXN", 4, value);
    }

    /** {@code INC-CAT-0001} style income category ID. */
    public static String incomeCategory(long value) {
        return format("INC-CAT", 4, value);
    }

    /** {@code EXP-CAT-0001} style expense category ID. */
    public static String expenseCategory(long value) {
        return format("EXP-CAT", 4, value);
    }

    // ===== Feature 2 (width 6) =====

    /** {@code F2CAT-000001} style Feature 2 category ID. */
    public static String f2Category(long value) {
        return format("F2CAT", 6, value);
    }

    /** {@code F2PRD-000001} style Feature 2 period ID. */
    public static String f2Period(long value) {
        return format("F2PRD", 6, value);
    }

    /** {@code F2BUD-000001} style Feature 2 category-budget ID. */
    public static String f2Budget(long value) {
        return format("F2BUD", 6, value);
    }

    /** {@code F2ALC-000001} style Feature 2 income-allocation ID. */
    public static String f2Allocation(long value) {
        return format("F2ALC", 6, value);
    }

    /** {@code F2MAP-000001} style Feature 2 mapping ID. */
    public static String f2Mapping(long value) {
        return format("F2MAP", 6, value);
    }

    /** {@code F2ALR-000001} style Feature 2 alert ID. */
    public static String f2Alert(long value) {
        return format("F2ALR", 6, value);
    }

    /** {@code F2REV-000001} style Feature 2 revision ID. */
    public static String f2Revision(long value) {
        return format("F2REV", 6, value);
    }

    // ===== Feature 3 (width 6, F3ASM per C4-WP02 Ruling 1) =====

    /** {@code F3ASM-000001} style assessment ID. */
    public static String f3Assessment(long value) {
        return format("F3ASM", 6, value);
    }

    /** {@code F3SNP-000001} style snapshot ID. */
    public static String f3Snapshot(long value) {
        return format("F3SNP", 6, value);
    }
}
