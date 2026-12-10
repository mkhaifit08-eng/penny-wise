package com.errorocc8.smartstudentbudgettracker.advisor.ai;

/**
 * Deterministic request scope outcomes (SG-06, SG-09 Option A, PROP-PROHIB, SG-12-THRESH).
 */
public enum ScopeDecision {
    IN_SCOPE,
    CLARIFICATION_AMBIGUOUS,
    CLARIFICATION_MIXED_INTENT,
    REJECTED_OUT_OF_SCOPE
}
