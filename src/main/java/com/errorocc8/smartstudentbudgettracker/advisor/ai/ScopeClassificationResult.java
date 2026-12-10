package com.errorocc8.smartstudentbudgettracker.advisor.ai;

/**
 * Immutable output produced by {@link RequestScopeClassifier}.
 *
 * @param decision deterministic classification outcome
 * @param reasonCode coarse reason code when {@code decision == ScopeDecision.REJECTED_OUT_OF_SCOPE};
 *        {@code null} otherwise
 * @param validatorRuleVersion classifier rule revision string recorded for audit traceability
 */
public record ScopeClassificationResult(
        ScopeDecision decision,
        RejectionReasonCode reasonCode,
        String validatorRuleVersion) {

    public ScopeClassificationResult {
        if (decision == null) {
            throw new IllegalArgumentException("decision must not be null.");
        }
        if (validatorRuleVersion == null || validatorRuleVersion.isBlank()) {
            throw new IllegalArgumentException("validatorRuleVersion must not be blank.");
        }
        if (decision == ScopeDecision.REJECTED_OUT_OF_SCOPE && reasonCode == null) {
            throw new IllegalArgumentException("reasonCode is required when decision is REJECTED_OUT_OF_SCOPE.");
        }
        if (decision != ScopeDecision.REJECTED_OUT_OF_SCOPE && reasonCode != null) {
            throw new IllegalArgumentException("reasonCode must be null unless decision is REJECTED_OUT_OF_SCOPE.");
        }
    }
}
