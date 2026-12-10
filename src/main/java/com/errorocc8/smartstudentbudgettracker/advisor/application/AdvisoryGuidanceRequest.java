package com.errorocc8.smartstudentbudgettracker.advisor.application;

/**
 * Application-level request for free-form Feature 3 AI guidance (FAC-AI-API Option A,
 * PROP-SESSION Option A, CF-04 / §20.2).
 *
 * @param sessionId F3-issued active UUID session identifier (caller cannot invent/override)
 * @param query raw user question
 * @param educationLevelConsent explicit user consent flag before including {@code educationLevel}
 * @param educationLevel optional education level, ignored unless {@code educationLevelConsent == true}
 * @param assessmentContext optional pre-validated F3 assessment outcome; never raw F1/F2 stores
 */
public record AdvisoryGuidanceRequest(
        String sessionId,
        String query,
        boolean educationLevelConsent,
        String educationLevel,
        AdvisoryResult assessmentContext) {
}
