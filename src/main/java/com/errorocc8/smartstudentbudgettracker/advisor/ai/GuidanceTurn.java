package com.errorocc8.smartstudentbudgettracker.advisor.ai;

/**
 * Immutable completed exchange (user query + assistant reply) inside an active
 * {@link AdvisorySessionManager} session (SG-10-BOUND Option A).
 */
public record GuidanceTurn(String userQuery, String assistantReply) {

    public GuidanceTurn {
        if (userQuery == null || userQuery.isBlank()) {
            throw new IllegalArgumentException("userQuery must not be blank.");
        }
        if (assistantReply == null || assistantReply.isBlank()) {
            throw new IllegalArgumentException("assistantReply must not be blank.");
        }
    }

    /** Total character count across both query and reply in this completed exchange. */
    public int charLength() {
        return userQuery.length() + assistantReply.length();
    }
}
