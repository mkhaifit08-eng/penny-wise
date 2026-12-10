package com.errorocc8.smartstudentbudgettracker.advisor.application;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.RetrievalIssue;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.SourceAvailability;

/**
 * The single authorised translation layer between retrieval-level evidence
 * state and domain input statuses (WP06-04-01). Pure static functions; no
 * state; the six status vocabularies stay separate and are never collapsed.
 *
 * <p>Rules (all preserved by construction):</p>
 * <ul>
 *   <li>MISSING never becomes zero — MISSING maps to MISSING with a null
 *       value expectation (the Builder's {@code checked()} enforces the
 *       null side).</li>
 *   <li>INSUFFICIENT retains its reason — reasons are carried into the
 *       returned mapping detail, not dropped.</li>
 *   <li>UNAVAILABLE never becomes AVAILABLE — retrieval-level unavailability
 *       maps to a domain MISSING/INSUFFICIENT status with the reason
 *       preserved, never to a value.</li>
 *   <li>STALE never becomes current — STALE maps to STALE (excluded until
 *       revalidated, FA-AC-04).</li>
 *   <li>NOT_APPLICABLE stays distinct from MISSING.</li>
 *   <li>Partial evidence is never complete — INSUFFICIENT from the source
 *       stays INSUFFICIENT at the slot.</li>
 * </ul>
 */
public final class AssessmentStatusMapper {

    private AssessmentStatusMapper() {
    }

    /**
     * One slot-status mapping outcome: the domain status plus the preserved
     * retrieval-level explanation (never null for non-AVAILABLE states).
     */
    public record SlotStatus(AvailabilityStatus status, String reason) {

        public SlotStatus {
            if (status == null) {
                throw new IllegalArgumentException("status is required.");
            }
            if (status != AvailabilityStatus.AVAILABLE
                    && (reason == null || reason.isBlank())) {
                throw new IllegalArgumentException(
                        "Non-AVAILABLE slot statuses must carry a reason.");
            }
        }
    }

    /**
     * Maps a source availability to the domain input status for a slot.
     *
     * <p>{@code UNAVAILABLE} is a retrieval-level condition without a
     * domain equivalent (WP06-02B contract): it maps to {@code MISSING}
     * with the reason preserved — the evidence was never obtained, so
     * nothing is known; it is never zero and never AVAILABLE.</p>
     */
    public static SlotStatus fromSourceAvailability(SourceAvailability availability,
            String detail) {
        if (availability == null) {
            throw new IllegalArgumentException("availability is required.");
        }
        return switch (availability) {
            case AVAILABLE -> new SlotStatus(AvailabilityStatus.AVAILABLE, null);
            case MISSING -> new SlotStatus(AvailabilityStatus.MISSING,
                    reason("source reported MISSING", detail));
            case INSUFFICIENT -> new SlotStatus(AvailabilityStatus.INSUFFICIENT,
                    reason("source reported INSUFFICIENT", detail));
            case STALE -> new SlotStatus(AvailabilityStatus.STALE,
                    reason("source reported STALE", detail));
            case NOT_APPLICABLE -> new SlotStatus(AvailabilityStatus.NOT_APPLICABLE,
                    reason("source reported NOT_APPLICABLE", detail));
            case UNAVAILABLE -> new SlotStatus(AvailabilityStatus.MISSING,
                    reason("retrieval-level UNAVAILABLE — evidence never "
                            + "obtained, not zero", detail));
        };
    }

    /** Maps a retrieval issue (family-level failure) to a slot status. */
    public static SlotStatus fromRetrievalIssue(RetrievalIssue issue) {
        if (issue == null) {
            throw new IllegalArgumentException("issue is required.");
        }
        // a disclosed retrieval issue means the family's evidence was not
        // obtained: MISSING at the domain level, reason preserved verbatim
        return new SlotStatus(AvailabilityStatus.MISSING, issue.reason());
    }

    /**
     * D-1: an uninterpretable commitment frequency. The frequency text is
     * preserved by the caller (adapter payload); this mapping yields the
     * mandated INSUFFICIENT with the precise reason. No monthly amount is
     * inferred.
     */
    public static SlotStatus unverifiedFrequency(String rawFrequency) {
        return new SlotStatus(AvailabilityStatus.INSUFFICIENT,
                "commitment frequency \"" + rawFrequency + "\" is unverified: "
                + "no authoritative F1 frequency vocabulary exists; no "
                + "monthly amount is inferred (D-1)");
    }

    /**
     * D-7: month-completeness evaluation for AME. A month is eligible only
     * when it is a complete calendar month with valid and complete
     * transaction history. Until F1 provides a completeness mechanism, a
     * month with zero retrieved expenses is NOT marked eligible solely for
     * that absence — the limitation is preserved and the AME input becomes
     * INSUFFICIENT.
     *
     * @param monthHasCompleteHistory whether completeness is established
     *        (only ever true when backed by an explicit F1 mechanism;
     *        currently always false — caller must not guess)
     * @param monthsClaimedComplete number of months claimed complete
     *        (0–3); a month with no expenses counts only when completeness
     *        was established independently
     * @return the AME slot status: 0 months ⇒ INSUFFICIENT; 1–2 ⇒
     *         provisional (INSUFFICIENT with a provisional reason — AME is
     *         not scored on a provisional basis, per the conservative
     *         reading); 3 ⇒ AVAILABLE
     */
    public static SlotStatus averageMonthlyExpensesEligibility(
            boolean monthHasCompleteHistory, int monthsClaimedComplete) {
        if (!monthHasCompleteHistory || monthsClaimedComplete <= 0) {
            return new SlotStatus(AvailabilityStatus.INSUFFICIENT,
                    "AME INSUFFICIENT: no eligible complete month is "
                    + "established (D-7) — F1 provides no completeness "
                    + "mechanism, so a zero-expense month is not treated "
                    + "as a complete RM0 month");
        }
        if (monthsClaimedComplete < 3) {
            return new SlotStatus(AvailabilityStatus.INSUFFICIENT,
                    "AME provisional basis (" + monthsClaimedComplete + " of 3 "
                    + "months) is insufficient for scoring until the full "
                    + "recent-month basis exists (D-7)");
        }
        return new SlotStatus(AvailabilityStatus.AVAILABLE, null);
    }

    private static String reason(String explanation, String detail) {
        if (detail == null || detail.isBlank()) {
            return explanation;
        }
        return explanation + ": " + detail;
    }
}
