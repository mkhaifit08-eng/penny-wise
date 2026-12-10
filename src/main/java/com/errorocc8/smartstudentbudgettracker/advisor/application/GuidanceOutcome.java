package com.errorocc8.smartstudentbudgettracker.advisor.application;

/**
 * Stable outcome categories exposed by {@link AdvisoryFacade#requestGuidance}
 * (FAC-AI-API Option A).
 */
public enum GuidanceOutcome {
    ANSWERED,
    CLARIFICATION_REQUIRED,
    REJECTED_OUT_OF_SCOPE,
    FALLBACK_AI_UNAVAILABLE,
    FALLBACK_LOGGING_FAILED
}
