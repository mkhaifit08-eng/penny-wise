package com.errorocc8.smartstudentbudgettracker.budgetplanner.model;

import java.time.LocalDateTime;

/**
 * One revision entry (Spec §17). Append-only: revert writes a new RESTORE
 * revision and never deletes or rewrites existing rows (BR-30). Related
 * changes from one user action share a changeGroupId so linked changes can
 * be reverted atomically (BR-31, RH-02/05).
 */
public class BudgetRevision {

    public enum ChangeType { CREATE, UPDATE, DELETE, RESTORE }

    private final String id;
    private final String entityType;
    private final String entityId;
    private final ChangeType changeType;
    private final String previousValue;
    private final String newValue;
    private final String changeGroupId; // links revisions belonging to one user action
    private final LocalDateTime changedAt;

    public BudgetRevision(String id, String entityType, String entityId, ChangeType changeType,
                          String previousValue, String newValue, String changeGroupId,
                          LocalDateTime changedAt) {
        if (id == null || id.isBlank()) {
            throw new IllegalArgumentException("Revision id cannot be blank.");
        }
        if (entityType == null || entityType.isBlank() || entityId == null || entityId.isBlank()) {
            throw new IllegalArgumentException("Revision entity type and id cannot be blank.");
        }
        if (changeType == null) {
            throw new IllegalArgumentException("Revision change type cannot be null.");
        }
        this.id = id;
        this.entityType = entityType;
        this.entityId = entityId;
        this.changeType = changeType;
        this.previousValue = previousValue;
        this.newValue = newValue;
        this.changeGroupId = changeGroupId;
        this.changedAt = changedAt == null ? LocalDateTime.now(java.time.ZoneId.of("Asia/Kuala_Lumpur")) : changedAt;
    }

    public String getId() {
        return id;
    }

    public String getEntityType() {
        return entityType;
    }

    public String getEntityId() {
        return entityId;
    }

    public ChangeType getChangeType() {
        return changeType;
    }

    public String getPreviousValue() {
        return previousValue;
    }

    public String getNewValue() {
        return newValue;
    }

    public String getChangeGroupId() {
        return changeGroupId;
    }

    public LocalDateTime getChangedAt() {
        return changedAt;
    }
}
