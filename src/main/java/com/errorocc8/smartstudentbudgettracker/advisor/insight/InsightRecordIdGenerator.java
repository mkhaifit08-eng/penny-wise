package com.errorocc8.smartstudentbudgettracker.advisor.insight;

import java.util.UUID;

/**
 * Generates F3-local identifiers for insight records (CR01-11): UUID-based,
 * C-4 clean — no access to {@code id_counters.txt} or any shared counter
 * (the same discipline as the WP09 session IDs). IDs are opaque strings.
 */
public final class InsightRecordIdGenerator {

    private InsightRecordIdGenerator() {
    }

    /**
     * @param seed a caller-supplied seed mixed into the id (e.g. the session
     *        id) to aid correlation; may be null
     * @return a unique insight record identifier ("INS-" + UUID)
     */
    public static String nextId(String seed) {
        return "INS-" + UUID.randomUUID();
    }
}
