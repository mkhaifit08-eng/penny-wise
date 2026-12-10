package com.errorocc8.smartstudentbudgettracker.advisor.application;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentInput;

/**
 * The stable application-facing outcome (FAC-1: explicit record). Preserves
 * the assembler's payloads and explanations verbatim — by object identity,
 * without copying or reinterpretation — and never manufactures success.
 *
 * <p>Constructor invariants (C-01): exactly one of the two shapes is
 * representable —</p>
 * <ul>
 *   <li><b>Successful:</b> {@code successful == true}, {@code input != null},
 *       {@code supplemental != null}, {@code failedStage == null},
 *       {@code failureReason == null}.</li>
 *   <li><b>Failed:</b> {@code successful == false}, {@code input == null},
 *       {@code supplemental == null}, {@code failedStage != null},
 *       {@code failureReason != null}.</li>
 * </ul>
 * <p>Contradictory combinations are rejected at construction. {@code successful}
 * means ONLY that a validated {@code AssessmentInput} was produced — it does
 * not mean the financial assessment is complete or eligible for scoring;
 * evidence insufficiency lives in the input's non-AVAILABLE slot statuses
 * (never converted into artificial success or failure).</p>
 *
 * <p>{@code aggregateReason} is optional and may be present independently of
 * success or failure: a non-fatal disclosure (e.g. an incomplete multi-month
 * aggregate) that the GUI shows without treating the request as failed.</p>
 *
 * @param successful whether a validated input was produced
 * @param input the validated assessment input; non-null iff successful
 * @param supplemental F3-owned evidence preserved for the future scoring
 *        stage (BUR ratio, D-1 frequency texts, D-7 AME state); non-null iff
 *        successful (FAC-2)
 * @param failedStage the assembler's failure stage verbatim; null on success
 * @param failureReason the assembler's failure reason verbatim; null on
 *        success
 * @param aggregateReason optional non-fatal disclosure; null when nothing
 *        to disclose
 */
public record AdvisoryResult(boolean successful, AssessmentInput input,
        SupplementalEvidence supplemental, String failedStage,
        String failureReason, String aggregateReason) {

    public AdvisoryResult {
        if (successful) {
            if (input == null) {
                throw new IllegalArgumentException(
                        "A successful result requires a non-null input.");
            }
            if (supplemental == null) {
                throw new IllegalArgumentException(
                        "A successful result requires non-null supplemental "
                        + "evidence (FAC-2).");
            }
            if (failedStage != null) {
                throw new IllegalArgumentException(
                        "A successful result must not carry a failedStage.");
            }
            if (failureReason != null) {
                throw new IllegalArgumentException(
                        "A successful result must not carry a failureReason.");
            }
        } else {
            if (input != null) {
                throw new IllegalArgumentException(
                        "A failed result must not carry an input.");
            }
            if (supplemental != null) {
                throw new IllegalArgumentException(
                        "A failed result must not carry supplemental evidence.");
            }
            if (failedStage == null) {
                throw new IllegalArgumentException(
                        "A failed result requires a non-null failedStage.");
            }
            if (failureReason == null) {
                throw new IllegalArgumentException(
                        "A failed result requires a non-null failureReason.");
            }
        }
    }
}
