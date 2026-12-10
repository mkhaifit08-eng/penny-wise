package com.errorocc8.smartstudentbudgettracker.advisor.integration;

/**
 * The outcome of one evidence retrieval.
 *
 * <p>Every family in the request is represented: either by at least one
 * {@link EvidenceItem}, by a {@link RetrievalIssue}, or by both. A family
 * that silently disappears from the result is a contract violation — the
 * caller must always be able to see that a required family was requested
 * but not fulfilled (CROSS_FEATURE_DATA_CONTRACTS §7.3 step 4).</p>
 *
 * <p>{@code items} and {@code issues} are plain exact-size arrays; zero
 * items is valid only when the family is disclosed through an issue.</p>
 *
 * @param items exact-size array of retrieved facts (may be empty)
 * @param issues exact-size array of retrieval-level disclosures (may be
 *        empty)
 */
public record EvidenceResult(EvidenceItem[] items, RetrievalIssue[] issues) {

    public EvidenceResult {
        if (items == null || issues == null) {
            throw new IllegalArgumentException(
                    "items and issues must not be null.");
        }
        for (EvidenceItem item : items) {
            if (item == null) {
                throw new IllegalArgumentException(
                        "items must not contain null.");
            }
        }
        for (RetrievalIssue issue : issues) {
            if (issue == null) {
                throw new IllegalArgumentException(
                        "issues must not contain null.");
            }
        }
        items = items.clone();
        issues = issues.clone();
    }

    /** @return defensive copy of the items array */
    public EvidenceItem[] items() {
        return items.clone();
    }

    /** @return defensive copy of the issues array */
    public RetrievalIssue[] issues() {
        return issues.clone();
    }

    /**
     * @param family the family to check
     * @return whether any item or issue represents the family
     */
    public boolean represents(EvidenceFamily family) {
        for (EvidenceItem item : items) {
            if (item.family() == family) {
                return true;
            }
        }
        for (RetrievalIssue issue : issues) {
            if (issue.family() == family) {
                return true;
            }
        }
        return false;
    }
}
