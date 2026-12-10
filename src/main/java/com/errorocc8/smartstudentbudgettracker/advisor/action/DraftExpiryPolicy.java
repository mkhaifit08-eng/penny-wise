package com.errorocc8.smartstudentbudgettracker.advisor.action;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

/**
 * R-05 Draft expiry policy (DEC-02, owner-approved): a DRAFT Action Plan
 * expires 30 days after generation.
 *
 * <p>Approved behaviour:
 * <ul>
 *   <li>An expired Draft transitions DRAFT → CANCELLED with the disclosed
 *       reason "R-05 expiry".</li>
 *   <li>Expiry is evaluated during startup restoration and before dispatch
 *       — an expired Draft can never be confirmed or dispatched.</li>
 *   <li>Expiry does not consume the ActionID: the identity key
 *       (InsightFamilyID, assessmentPeriod) is released, so a future
 *       recurrence of the same insight can generate a fresh Draft under the
 *       CR11-H one-active-plan rule.</li>
 *   <li>Only DRAFT plans expire; plans past DRAFT (PROPOSED/ACCEPTED/…)
 *       were reviewed by the user and follow their own lifecycle.</li>
 * </ul>
 *
 * <p>Time is supplied through an injected {@link Clock} (the project's
 * established time-abstraction convention) so tests use fixed clocks and no
 * hardcoded system-time dependencies.</p>
 */
public final class DraftExpiryPolicy {

    /** The owner-approved R-05 expiry duration (DEC-02): 30 days. */
    public static final Duration EXPIRY_DURATION = Duration.ofDays(30);
    /** The disclosed cancellation reason for an expired Draft. */
    public static final String EXPIRY_REASON =
            "R-05 expiry: the Draft Action Plan was generated more than 30"
            + " days ago and can no longer be confirmed or dispatched.";

    private final Clock clock;

    public DraftExpiryPolicy(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock must not be null.");
    }

    /** @return the policy's current instant (tests inject fixed clocks) */
    public Instant now() {
        return clock.instant();
    }

    /**
     * @param generatedAt the Draft's generation timestamp (from the
     *        persisted IDENTITY record write time)
     * @return true when the Draft is in DRAFT lifecycle and older than the
     *         approved expiry duration
     */
    public boolean isExpired(ActionPlanLifecycle lifecycle, Instant generatedAt) {
        if (lifecycle != ActionPlanLifecycle.DRAFT || generatedAt == null) {
            return false;
        }
        Instant now = clock.instant();
        return Duration.between(generatedAt, now).compareTo(EXPIRY_DURATION) >= 0;
    }
}
