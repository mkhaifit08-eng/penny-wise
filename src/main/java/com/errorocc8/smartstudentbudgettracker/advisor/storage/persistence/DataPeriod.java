package com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence;

import java.time.YearMonth;

/**
 * Immutable period value object (WP04-02A): {@code startPeriod <= endPeriod},
 * both non-null. A single-month period uses equal start and end values.
 * Serialised per field as {@code YYYY-MM} by the repositories.
 */
public final class DataPeriod {

    private final YearMonth startPeriod;
    private final YearMonth endPeriod;

    /**
     * Creates a period.
     *
     * @throws IllegalArgumentException if either bound is null or
     *         {@code startPeriod} is after {@code endPeriod}
     */
    public DataPeriod(YearMonth startPeriod, YearMonth endPeriod) {
        if (startPeriod == null || endPeriod == null) {
            throw new IllegalArgumentException("Period bounds must not be null.");
        }
        if (startPeriod.isAfter(endPeriod)) {
            throw new IllegalArgumentException(
                    "startPeriod must not be after endPeriod.");
        }
        this.startPeriod = startPeriod;
        this.endPeriod = endPeriod;
    }

    /** @return the inclusive first month of the period */
    public YearMonth getStartPeriod() {
        return startPeriod;
    }

    /** @return the inclusive last month of the period */
    public YearMonth getEndPeriod() {
        return endPeriod;
    }
}
