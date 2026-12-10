package com.errorocc8.smartstudentbudgettracker.advisor.application;

import java.math.BigDecimal;
import java.time.YearMonth;

/**
 * F3-owned supplemental evidence retained after successful assembly, so
 * contextual facts that have no {@code AssessmentInput} slot — F2's
 * verbatim BUR ratio, D-1 commitment frequency texts, D-7 AME eligibility
 * state — survive to the future scoring stage without fabricating slot
 * values or modifying any approved contract (WP06-04-CP-01, B02/B05/B06).
 *
 * <p>Plain arrays + counters; no Collections (WIX1002 §4.2). All values
 * are consumed verbatim from the adapters; nothing here is inferred.</p>
 */
public final class SupplementalEvidence {

    /** The F2 aggregate Budget Utilisation Ratio, verbatim; null when the
     * ratio was not computable (never zero — the null + reason pair is the
     * honest not-computable representation). */
    private final BigDecimal burRatio;
    private final String burNote; // null when the ratio is present

    /** D-1: raw commitment frequency texts as supplied by F1 (never
     * normalised, never converted to monthly amounts). */
    private final String[] commitmentFrequencies;
    private final int commitmentFrequencyCount;

    /** D-7: AME eligibility state over the retrieved months, preserving the
     * accepted business rule even while completeness cannot be established. */
    private final int eligibleMonthsEstablished; // 0 until an F1 completeness mechanism exists
    private final int monthsWithTransactionEvidence; // months with >=1 row (NOT completeness)
    private final AmEligibilityState ameState;

    public enum AmEligibilityState {
        /** Zero eligible months — AME INSUFFICIENT. */
        NO_ELIGIBLE_MONTHS,
        /** One or two eligible months — provisional AME permitted by the
         * accepted rule (not reachable today: completeness unestablishable). */
        PROVISIONAL,
        /** Three eligible months — full recent-month basis. */
        FULL_BASIS
    }

    public SupplementalEvidence(BigDecimal burRatio, String burNote,
            String[] commitmentFrequencies,
            int monthsWithTransactionEvidence, int eligibleMonthsEstablished) {
        this.burRatio = burRatio; // immutable BigDecimal, shared safely
        this.burNote = burNote;
        if (commitmentFrequencies == null) {
            this.commitmentFrequencies = new String[0];
            this.commitmentFrequencyCount = 0;
        } else {
            this.commitmentFrequencies = commitmentFrequencies.clone();
            this.commitmentFrequencyCount = commitmentFrequencies.length;
        }
        this.monthsWithTransactionEvidence = monthsWithTransactionEvidence;
        this.eligibleMonthsEstablished = eligibleMonthsEstablished;
        // the accepted D-7 rule, evaluated honestly for the current
        // completeness condition
        if (eligibleMonthsEstablished >= 3) {
            this.ameState = AmEligibilityState.FULL_BASIS;
        } else if (eligibleMonthsEstablished >= 1) {
            this.ameState = AmEligibilityState.PROVISIONAL;
        } else {
            this.ameState = AmEligibilityState.NO_ELIGIBLE_MONTHS;
        }
    }

    /** @return the F2 aggregate BUR ratio verbatim, or null when not computable */
    public BigDecimal burRatio() {
        return burRatio;
    }

    /** @return the not-computable note when {@code burRatio()} is null */
    public String burNote() {
        return burNote;
    }

    /** @return defensive copy of the raw commitment frequency texts (D-1) */
    public String[] commitmentFrequencies() {
        return commitmentFrequencies.clone();
    }

    public int commitmentFrequencyCount() {
        return commitmentFrequencyCount;
    }

    public AmEligibilityState ameState() {
        return ameState;
    }

    /** @return months whose completeness is ESTABLISHED (currently always 0) */
    public int eligibleMonthsEstablished() {
        return eligibleMonthsEstablished;
    }

    /** @return months with at least one retrieved transaction row (an
     * evidence-observation basis, explicitly NOT a completeness attestation) */
    public int monthsWithTransactionEvidence() {
        return monthsWithTransactionEvidence;
    }

    /**
     * B05: whether the accepted provisional rule is currently reachable.
     * The rule is PRESERVED (PROVISIONAL state exists) but is not produced
     * today because F1 provides no completeness mechanism; a month is not
     * eligible merely because rows were retrieved.
     */
    public boolean provisionalReachableToday() {
        return false;
    }

    /** @return whether the F2 BUR ratio survived assembly available to scoring */
    public boolean burAvailableToScoring() {
        return burRatio != null;
    }

    /** Year-month keys of the months contributing transaction evidence, as
     * a defensive copy; aligned with {@code monthsWithTransactionEvidence}. */
    public YearMonth[] evidenceMonths(YearMonth start) {
        YearMonth[] out = new YearMonth[monthsWithTransactionEvidence];
        YearMonth month = start;
        for (int i = 0; i < out.length && month != null; i++) {
            out[i] = month;
            month = month.plusMonths(1);
        }
        return out;
    }
}
