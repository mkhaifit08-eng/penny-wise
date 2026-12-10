package com.errorocc8.smartstudentbudgettracker.advisor.insight;

import java.util.Objects;

/**
 * The Composite Insight Identity fingerprint (spec §13.2): a project-defined
 * matching concept using category, trigger type, trigger definition, affected
 * entity, metric/condition and relevant financial context. Category match
 * alone is insufficient — two insights with the same category but different
 * entity/condition are different families.
 *
 * <p>Two fingerprints are equal when every component matches; the family ID
 * is derived from the fingerprint so recurrence records link deterministically.</p>
 */
public final class TriggerFingerprint {

    private final InsightCategory category;
    private final InsightTriggerType triggerType;
    private final String triggerDefinition;
    private final String affectedEntity;
    private final String metricCondition;

    /**
     * Creates a fingerprint.
     *
     * @param category the insight category
     * @param triggerType the trigger type
     * @param triggerDefinition the project-defined trigger definition text
     * @param affectedEntity the affected entity identifier (account, goal,
     *        budget category, etc.)
     * @param metricCondition the metric/condition expression evaluated
     */
    public TriggerFingerprint(InsightCategory category, InsightTriggerType triggerType,
            String triggerDefinition, String affectedEntity, String metricCondition) {
        if (category == null || triggerType == null) {
            throw new IllegalArgumentException("category and triggerType are required.");
        }
        if (triggerDefinition == null || triggerDefinition.isBlank()) {
            throw new IllegalArgumentException("triggerDefinition is required.");
        }
        if (affectedEntity == null || affectedEntity.isBlank()) {
            throw new IllegalArgumentException("affectedEntity is required.");
        }
        if (metricCondition == null || metricCondition.isBlank()) {
            throw new IllegalArgumentException("metricCondition is required.");
        }
        this.category = category;
        this.triggerType = triggerType;
        this.triggerDefinition = triggerDefinition;
        this.affectedEntity = affectedEntity;
        this.metricCondition = metricCondition;
    }

    public InsightCategory getCategory() {
        return category;
    }

    public InsightTriggerType getTriggerType() {
        return triggerType;
    }

    public String getTriggerDefinition() {
        return triggerDefinition;
    }

    public String getAffectedEntity() {
        return affectedEntity;
    }

    public String getMetricCondition() {
        return metricCondition;
    }

    /**
     * @return the deterministic family identifier derived from the fingerprint
     *         (all components, hash-consistent)
     */
    public String familyId() {
        return "INSFAM-" + Integer.toHexString(Objects.hash(category, triggerType,
                triggerDefinition, affectedEntity, metricCondition)).toUpperCase();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof TriggerFingerprint that)) {
            return false;
        }
        return category == that.category && triggerType == that.triggerType
                && triggerDefinition.equals(that.triggerDefinition)
                && affectedEntity.equals(that.affectedEntity)
                && metricCondition.equals(that.metricCondition);
    }

    @Override
    public int hashCode() {
        return Objects.hash(category, triggerType, triggerDefinition,
                affectedEntity, metricCondition);
    }
}
