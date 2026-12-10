package com.errorocc8.smartstudentbudgettracker.advisor.application;

/**
 * Application-level outcome of one {@link AdvisoryFacade#requestGuidance} invocation
 * (FAC-AI-API Option A). Uses plain Java arrays only (WIX1002 §4.2).
 */
public record AdvisoryGuidanceResult(
        GuidanceOutcome outcome,
        String message,
        String[] clarificationPrompts,
        String[] sourceAttributions,
        String rejectionReasonCode) {

    public AdvisoryGuidanceResult {
        if (outcome == null) {
            throw new IllegalArgumentException("outcome must not be null.");
        }
        if (message == null || message.isBlank()) {
            throw new IllegalArgumentException("message must not be blank.");
        }
        clarificationPrompts = copyArray(clarificationPrompts);
        sourceAttributions = copyArray(sourceAttributions);
    }

    public static AdvisoryGuidanceResult answered(String reply, String[] attributions) {
        return new AdvisoryGuidanceResult(GuidanceOutcome.ANSWERED, reply,
                new String[0], attributions, null);
    }

    public static AdvisoryGuidanceResult clarificationRequired(String message, String[] prompts) {
        return new AdvisoryGuidanceResult(GuidanceOutcome.CLARIFICATION_REQUIRED, message,
                prompts, new String[0], null);
    }

    public static AdvisoryGuidanceResult rejectedOutOfScope(String message, String reasonCode) {
        return new AdvisoryGuidanceResult(GuidanceOutcome.REJECTED_OUT_OF_SCOPE, message,
                new String[0], new String[0], reasonCode);
    }

    public static AdvisoryGuidanceResult fallbackAiUnavailable(String message) {
        return new AdvisoryGuidanceResult(GuidanceOutcome.FALLBACK_AI_UNAVAILABLE, message,
                new String[0], new String[0], null);
    }

    public static AdvisoryGuidanceResult fallbackLoggingFailed(String message) {
        return new AdvisoryGuidanceResult(GuidanceOutcome.FALLBACK_LOGGING_FAILED, message,
                new String[0], new String[0], null);
    }

    @Override
    public String[] clarificationPrompts() {
        return copyArray(clarificationPrompts);
    }

    @Override
    public String[] sourceAttributions() {
        return copyArray(sourceAttributions);
    }

    private static String[] copyArray(String[] source) {
        if (source == null || source.length == 0) {
            return new String[0];
        }
        String[] copy = new String[source.length];
        System.arraycopy(source, 0, copy, 0, source.length);
        return copy;
    }
}
