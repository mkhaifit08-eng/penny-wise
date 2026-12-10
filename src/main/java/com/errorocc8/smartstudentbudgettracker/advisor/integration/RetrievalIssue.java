package com.errorocc8.smartstudentbudgettracker.advisor.integration;

/**
 * A retrieval-level failure or disclosure, distinct from both domain
 * assessment statuses and exceptions (WP-05 propagation contract:
 * categories are never collapsed).
 *
 * <p>Examples: the requested F2 budget period is unknown at the boundary;
 * the alert family is untrusted pending WP06-01 Q2; a family the adapter
 * cannot serve. An issue never fabricates evidence — it explains an
 * absence.</p>
 *
 * @param family the family the issue concerns
 * @param reason human-readable explanation preserved for disclosure
 */
public record RetrievalIssue(EvidenceFamily family, String reason) {

    public RetrievalIssue {
        if (family == null) {
            throw new IllegalArgumentException("family is required.");
        }
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException(
                    "A retrieval issue must carry a non-blank reason.");
        }
    }
}
