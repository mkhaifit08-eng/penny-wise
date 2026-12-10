package com.errorocc8.smartstudentbudgettracker.advisor.integration;

/**
 * Provenance of one evidence item: everything needed to determine whether
 * captured evidence remains current (CROSS_FEATURE_DATA_CONTRACTS §10).
 *
 * <p>Preserves the entity type and entity identifier separately wherever
 * the source revision API requires both — entity type is never inferred
 * from the identifier (WP06-02B design requirement D). Entity type
 * vocabulary is owner-confirmed at adapter construction (e.g. F2's
 * {@code "CategoryBudget"}, {@code "IncomeAllocation"},
 * {@code "BudgetCategory"}); this record carries it verbatim.</p>
 *
 * <p>Identity consistency (B-04, tightened by CR-02 C-01): either both
 * {@code entityType} and {@code entityId} are non-null <em>and</em>
 * non-blank, or both are exactly {@code null}. Rejected states: one null
 * and one blank; one null and one present; both blank strings. Supplied
 * values are never silently normalised or discarded — a blank string is
 * a validation failure, not an absence.</p>
 *
 * <p>{@code revisionId} may be null where the source does not expose a
 * revision; until revision coverage is confirmed (WP06-01 Q5), a null
 * revision id means "currentness unproven", never "current".</p>
 *
 * @param ownerFeature owning feature — "F1" or "F2" only, matching the
 *        {@code SourceReference} owner convention
 * @param entityType owner-confirmed entity type name, or null when the
 *        source exposes no entity identity for this kind of evidence
 * @param entityId stable owner-issued identifier, or null under the same
 *        condition as {@code entityType}
 * @param revisionId owner revision identifier captured at retrieval time;
 *        may be null
 * @param lifecycleStatus source lifecycle status at capture time —
 *        CURRENT, SOURCE_MODIFIED or SOURCE_DELETED only
 */
public record EvidenceProvenance(
        String ownerFeature,
        String entityType,
        String entityId,
        String revisionId,
        String lifecycleStatus) {

    public EvidenceProvenance {
        if (ownerFeature == null
                || !("F1".equals(ownerFeature) || "F2".equals(ownerFeature))) {
            throw new IllegalArgumentException(
                    "ownerFeature must be \"F1\" or \"F2\".");
        }
        if (lifecycleStatus == null || lifecycleStatus.isBlank()) {
            throw new IllegalArgumentException(
                    "lifecycleStatus is required.");
        }
        if (!LIFECYCLE_CURRENT.equals(lifecycleStatus)
                && !LIFECYCLE_SOURCE_MODIFIED.equals(lifecycleStatus)
                && !LIFECYCLE_SOURCE_DELETED.equals(lifecycleStatus)) {
            throw new IllegalArgumentException(
                    "lifecycleStatus must be CURRENT, SOURCE_MODIFIED or "
                    + "SOURCE_DELETED: " + lifecycleStatus);
        }
        if ((entityType == null) != (entityId == null)) {
            throw new IllegalArgumentException(
                    "entityType and entityId must both be present (stable "
                    + "entity identity) or both be null (no entity identity); "
                    + "a half-filled identity is not a valid state.");
        }
        if (entityType != null
                && (entityType.isBlank() || entityId.isBlank())) {
            throw new IllegalArgumentException(
                    "entityType and entityId must be non-blank when present; "
                    + "blank identity values are rejected, not normalised.");
        }
    }

    /** Source lifecycle vocabulary, shared with {@code SourceReference}. */
    public static final String LIFECYCLE_CURRENT =
            com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                    .SourceReference.STATUS_CURRENT;
    public static final String LIFECYCLE_SOURCE_MODIFIED =
            com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                    .SourceReference.STATUS_SOURCE_MODIFIED;
    public static final String LIFECYCLE_SOURCE_DELETED =
            com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                    .SourceReference.STATUS_SOURCE_DELETED;
}
