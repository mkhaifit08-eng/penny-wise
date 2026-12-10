package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;

/**
 * Verifies AssessmentDomainResult invariants: approved indicator membership
 * per domain (R-01), completeness, no duplicates, score/status consistency
 * (R-05), fixed capacity and defensive copying.
 */
class AssessmentDomainResultTest {

    private static IndicatorResult scored(IndicatorCode indicator, String metric, String score) {
        return IndicatorResult.ofCalibrated(
                new MetricResult(indicator, new BigDecimal(metric), AvailabilityStatus.AVAILABLE,
                        new SourceReference[] {new SourceReference("S-1", "F1", "CURRENT")}),
                new BigDecimal(score), null);
    }

    private static IndicatorResult excluded(IndicatorCode indicator, AvailabilityStatus status) {
        return IndicatorResult.ofCalibrated(
                new MetricResult(indicator, null, status,
                        new SourceReference[] {new SourceReference("S-1", "F1", "CURRENT")}),
                null, "Evidence " + status + ".");
    }

    private static IndicatorResult notApplicable(IndicatorCode indicator) {
        return IndicatorResult.ofCalibrated(
                new MetricResult(indicator, null, AvailabilityStatus.NOT_APPLICABLE,
                        new SourceReference[] {new SourceReference("S-1", "F1", "CURRENT")}),
                null, "Indicator does not apply to the user's circumstances.");
    }

    private static IndicatorResult contextOnly(IndicatorCode indicator) {
        return IndicatorResult.ofContext(new ContextualEvidence(indicator, null,
                "Context description.", AvailabilityStatus.AVAILABLE,
                new SourceReference[] {new SourceReference("S-1", "F1", "CURRENT")}));
    }

    @Test
    void twoIndicatorDomainIsAccepted() {
        AssessmentDomainResult result = new AssessmentDomainResult(DomainCode.SPENDING,
                new IndicatorResult[] {scored(IndicatorCode.ETIR, "63.50", "37.04"),
                        contextOnly(IndicatorCode.SPENDING_TREND)},
                new BigDecimal("37.04"), DomainStatus.ASSESSED,
                "defined 2; evidence-sufficient 1; eligible to contribute 1 (ETIR)", null);
        assertEquals(DomainCode.SPENDING, result.getDomain());
        assertEquals(2, result.getIndicatorCount());
        assertEquals(new BigDecimal("37.04"), result.getDomainScore());
    }

    @Test
    void threeIndicatorDebtDomainIsAccepted() {
        AssessmentDomainResult result = new AssessmentDomainResult(DomainCode.DEBT,
                new IndicatorResult[] {scored(IndicatorCode.DCRI, "15.00", "100"),
                        scored(IndicatorCode.PAS, "80", "80"),
                        scored(IndicatorCode.ODTI, "10.00", "100")},
                new BigDecimal("93.33"), DomainStatus.ASSESSED,
                "defined 3; evidence-sufficient 3; eligible to contribute 3", null);
        assertEquals(3, result.getIndicatorCount());
        assertEquals(AssessmentDomainResult.INDICATOR_CAPACITY, 3);
    }

    @Test
    void savingsDomainRequiresItsContextIndicator() {
        // The approved membership is ESC + ESA; ESA is context-only.
        AssessmentDomainResult result = new AssessmentDomainResult(DomainCode.SAVINGS,
                new IndicatorResult[] {scored(IndicatorCode.ESC, "6.0", "100"),
                        contextOnly(IndicatorCode.ESA)},
                new BigDecimal("100"), DomainStatus.ASSESSED, "coverage", null);
        assertEquals(2, result.getIndicatorCount());
    }

    @Test
    void budgetDomainContainsBothCalibratedIndicators() {
        AssessmentDomainResult result = new AssessmentDomainResult(DomainCode.BUDGET,
                new IndicatorResult[] {scored(IndicatorCode.BUR, "95.00", "100"),
                        scored(IndicatorCode.BOF, "20.00", "80")},
                new BigDecimal("90"), DomainStatus.ASSESSED, "coverage", null);
        assertEquals(DomainCode.BUDGET, result.getDomain());
    }

    @Test
    void wrongIndicatorCountIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.SAVINGS,
                new IndicatorResult[] {scored(IndicatorCode.ESC, "6.0", "100")},
                new BigDecimal("100"), DomainStatus.ASSESSED, "coverage", null));
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.DEBT,
                new IndicatorResult[] {scored(IndicatorCode.ODTI, "10.00", "100"),
                        excluded(IndicatorCode.DCRI, AvailabilityStatus.INSUFFICIENT)},
                null, DomainStatus.INSUFFICIENT_DATA, "coverage", null));
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.BUDGET, null, null, DomainStatus.INSUFFICIENT_DATA, "c", null));
    }

    @Test
    void missingRequiredIndicatorIsRejected() {
        // Wrong indicator in the slot: DCRI does not belong to SPENDING,
        // so SPENDING is also missing its required ETIR entry.
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.SPENDING,
                new IndicatorResult[] {scored(IndicatorCode.DCRI, "15", "100"),
                        contextOnly(IndicatorCode.SPENDING_TREND)},
                new BigDecimal("100"), DomainStatus.ASSESSED, "coverage", null));
        // BUDGET with an ESC indicator: membership violation.
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.BUDGET,
                new IndicatorResult[] {scored(IndicatorCode.BUR, "95", "100"),
                        scored(IndicatorCode.ESC, "6", "100")},
                new BigDecimal("100"), DomainStatus.ASSESSED, "coverage", null));
        // SAVINGS missing ESA entirely (count is right but members are wrong).
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.SAVINGS,
                new IndicatorResult[] {scored(IndicatorCode.ESC, "6", "100"),
                        scored(IndicatorCode.ETIR, "50", "50.5")},
                new BigDecimal("75.25"), DomainStatus.ASSESSED, "coverage", null));
    }

    @Test
    void wrongDomainIndicatorAssignmentIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.DEBT,
                new IndicatorResult[] {scored(IndicatorCode.DCRI, "15", "100"),
                        scored(IndicatorCode.PAS, "80", "80"),
                        scored(IndicatorCode.ESC, "6", "100")},
                new BigDecimal("93.33"), DomainStatus.ASSESSED, "coverage", null));
    }

    @Test
    void duplicateIndicatorIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.BUDGET,
                new IndicatorResult[] {scored(IndicatorCode.BUR, "95", "100"),
                        scored(IndicatorCode.BUR, "90", "100")},
                new BigDecimal("100"), DomainStatus.ASSESSED, "coverage", null));
    }

    @Test
    void nullIndicatorElementIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.BUDGET, new IndicatorResult[] {null, null},
                null, DomainStatus.INSUFFICIENT_DATA, "coverage", null));
    }

    @Test
    void assessedOrProvisionalRequiresScore() {
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.SPENDING,
                new IndicatorResult[] {scored(IndicatorCode.ETIR, "63.50", "37.04"),
                        contextOnly(IndicatorCode.SPENDING_TREND)},
                null, DomainStatus.ASSESSED, "coverage", null));
    }

    @Test
    void noScoreStatusesMustNotCarryScore() {
        for (DomainStatus status : DomainStatus.values()) {
            if (status == DomainStatus.ASSESSED || status == DomainStatus.PROVISIONAL) {
                continue;
            }
            assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                    DomainCode.DEBT,
                    new IndicatorResult[] {scored(IndicatorCode.DCRI, "15", "100"),
                            scored(IndicatorCode.PAS, "80", "80"),
                            scored(IndicatorCode.ODTI, "10", "100")},
                    new BigDecimal("93.33"), status, "coverage", null),
                    "Score must be rejected for status " + status);
        }
    }

    @Test
    void assessedWithNotApplicableIndicatorIsAccepted() {
        // R-07: spec §3.5 defines ASSESSED as "all applicable indicators
        // assessed"; a NOT_APPLICABLE indicator is not applicable, so a
        // domain whose remaining applicable indicators are all scored
        // remains ASSESSED (e.g. a user with no budget of their own).
        AssessmentDomainResult result = new AssessmentDomainResult(DomainCode.BUDGET,
                new IndicatorResult[] {notApplicable(IndicatorCode.BUR),
                        scored(IndicatorCode.BOF, "20.00", "80")},
                new BigDecimal("80"), DomainStatus.ASSESSED,
                "defined 2; applicable 1; evidence-sufficient 1; eligible 1 (BOF)",
                new String[] {"BUR does not apply to the user's circumstances."});
        assertEquals(DomainStatus.ASSESSED, result.getStatus());
        assertEquals(new BigDecimal("80"), result.getDomainScore());
    }

    @Test
    void assessedWithAllIndicatorsNotApplicableIsRejected() {
        // No applicable indicator remains: the domain itself is NOT_APPLICABLE
        // (spec §3.5), so ASSESSED cannot apply.
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.BUDGET,
                new IndicatorResult[] {notApplicable(IndicatorCode.BUR),
                        notApplicable(IndicatorCode.BOF)},
                new BigDecimal("80"), DomainStatus.ASSESSED, "coverage", null));
    }

    @Test
    void debtDomainNotApplicableWhenAllIndicatorsNotApplicable() {
        // Spec §3.3: "If there are no active debt accounts, Debt Management
        // is NOT_APPLICABLE rather than a zero-score domain."
        AssessmentDomainResult result = new AssessmentDomainResult(DomainCode.DEBT,
                new IndicatorResult[] {notApplicable(IndicatorCode.DCRI),
                        notApplicable(IndicatorCode.PAS),
                        notApplicable(IndicatorCode.ODTI)},
                null, DomainStatus.NOT_APPLICABLE,
                "defined 3; applicable 0; no applicable active debt",
                new String[] {"No applicable active debt (DCRI).",
                        "No applicable active debt (PAS).",
                        "No applicable active debt (ODTI)."});
        assertEquals(DomainStatus.NOT_APPLICABLE, result.getStatus());
        assertNull(result.getDomainScore());
    }

    @Test
    void notApplicableDomainWithApplicableIndicatorIsRejected() {
        // A NOT_APPLICABLE domain label requires every calibrated indicator
        // to be NOT_APPLICABLE; one still-applicable indicator contradicts
        // the status (spec §3.5).
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.DEBT,
                new IndicatorResult[] {notApplicable(IndicatorCode.DCRI),
                        notApplicable(IndicatorCode.PAS),
                        scored(IndicatorCode.ODTI, "10", "100")},
                null, DomainStatus.NOT_APPLICABLE, "coverage", null));
    }

    @Test
    void assessedWithUnscoredApplicableIndicatorIsRejected() {
        // An excluded (INSUFFICIENT) applicable indicator blocks ASSESSED —
        // only NOT_APPLICABLE exclusions are permitted under §3.5.
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.DEBT,
                new IndicatorResult[] {scored(IndicatorCode.DCRI, "15", "100"),
                        excluded(IndicatorCode.PAS, AvailabilityStatus.INSUFFICIENT),
                        scored(IndicatorCode.ODTI, "10", "100")},
                new BigDecimal("90"), DomainStatus.ASSESSED, "coverage",
                new String[] {"PAS evidence incomplete."}));
    }

    @Test
    void insufficientDataWithNotApplicableAndExcludedIndicatorsIsAccepted() {
        // Applicable indicators: ODTI (excluded) drives INSUFFICIENT_DATA;
        // DCRI/PAS NOT_APPLICABLE are legitimately excluded alongside.
        AssessmentDomainResult result = new AssessmentDomainResult(DomainCode.DEBT,
                new IndicatorResult[] {notApplicable(IndicatorCode.DCRI),
                        notApplicable(IndicatorCode.PAS),
                        excluded(IndicatorCode.ODTI, AvailabilityStatus.INSUFFICIENT)},
                null, DomainStatus.INSUFFICIENT_DATA,
                "defined 3; applicable 1; eligible 0",
                new String[] {"DCRI not applicable.", "PAS not applicable.",
                        "ODTI evidence incomplete."});
        assertEquals(DomainStatus.INSUFFICIENT_DATA, result.getStatus());
    }

    @Test
    void insufficientDataWithAllApplicableScoredIsRejected() {
        // All applicable indicators scored, yet the domain claims
        // INSUFFICIENT_DATA: inconsistent (spec §3.5).
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.DEBT,
                new IndicatorResult[] {scored(IndicatorCode.DCRI, "15", "100"),
                        notApplicable(IndicatorCode.PAS),
                        scored(IndicatorCode.ODTI, "10", "100")},
                null, DomainStatus.INSUFFICIENT_DATA, "coverage", null));
    }

    @Test
    void carrierHoldsCalculatedMeanAtInternalPrecisionWithoutRecomputation() {
        // R-09 boundary: spec §3.6 / F3-TD-01 §4.2 assign the mean
        // calculation to the aggregation policy; AssessmentDomainResult
        // carries the supplied score unchanged, including its unrounded
        // internal precision (spec §3.3 "round at the final result/display
        // stage, not during intermediate calculations").
        AssessmentDomainResult result = new AssessmentDomainResult(DomainCode.DEBT,
                new IndicatorResult[] {scored(IndicatorCode.DCRI, "15", "100"),
                        scored(IndicatorCode.PAS, "80", "80"),
                        scored(IndicatorCode.ODTI, "10", "91")},
                new BigDecimal("90.333333333333333333333333333333"), DomainStatus.ASSESSED,
                "defined 3; applicable 3; eligible 3", null);
        assertEquals(new BigDecimal("90.333333333333333333333333333333"),
                result.getDomainScore());
    }

    @Test
    void carrierDoesNotVerifySuppliedScoreAgainstTheMean() {
        // R-09 boundary evidence: a supplied score that differs from the
        // arithmetic mean of the eligible indicator scores is NOT rejected
        // here — verification belongs to the aggregation policy classes
        // (F3-TD-01 §2.3/§4.2), which are outside WP-02 scope. The carrier
        // enforces presence, range and status consistency only.
        AssessmentDomainResult result = new AssessmentDomainResult(DomainCode.BUDGET,
                new IndicatorResult[] {scored(IndicatorCode.BUR, "95.00", "100"),
                        scored(IndicatorCode.BOF, "20.00", "80")},
                new BigDecimal("95"), DomainStatus.ASSESSED, "coverage", null);
        assertEquals(new BigDecimal("95"), result.getDomainScore());
    }

    @Test
    void suppliedMeanOverMultipleEligibleIndicatorsIsCarried() {
        // Correct mean: (100 + 80) / 2 = 90 across two eligible indicators.
        AssessmentDomainResult result = new AssessmentDomainResult(DomainCode.BUDGET,
                new IndicatorResult[] {scored(IndicatorCode.BUR, "95.00", "100"),
                        scored(IndicatorCode.BOF, "20.00", "80")},
                new BigDecimal("90"), DomainStatus.ASSESSED, "coverage", null);
        assertEquals(new BigDecimal("90"), result.getDomainScore());
    }

    @Test
    void notApplicableIndicatorIsExcludedFromEligibilityButRetainedAsMember() {
        // The carrier keeps NOT_APPLICABLE indicators in the array (they are
        // defined members per R-01) while the mean over eligible indicators
        // is the policy's concern; here BOF alone is applicable and the
        // supplied mean is over that single eligible indicator.
        AssessmentDomainResult result = new AssessmentDomainResult(DomainCode.BUDGET,
                new IndicatorResult[] {notApplicable(IndicatorCode.BUR),
                        scored(IndicatorCode.BOF, "20.00", "80")},
                new BigDecimal("80"), DomainStatus.ASSESSED,
                "defined 2; applicable 1; eligible 1 (BOF)",
                new String[] {"BUR does not apply."});
        assertEquals(new BigDecimal("80"), result.getDomainScore());
        assertEquals(2, result.getIndicatorCount());
    }

    @Test
    void provisionalDomainCarriesMeanOverEligibleIndicatorsOnly() {
        // PROVISIONAL debt domain (spec §3.4 rule 5): ODTI + PAS eligible,
        // DCRI excluded — the policy's mean covers the two eligible scores
        // (100 + 80) / 2 = 90; the carrier holds it with its exclusion
        // disclosure.
        AssessmentDomainResult result = new AssessmentDomainResult(DomainCode.DEBT,
                new IndicatorResult[] {
                        excluded(IndicatorCode.DCRI, AvailabilityStatus.INSUFFICIENT),
                        scored(IndicatorCode.PAS, "80", "80"),
                        scored(IndicatorCode.ODTI, "10.00", "100")},
                new BigDecimal("90"), DomainStatus.PROVISIONAL,
                "defined 3; evidence-sufficient 2; eligible 2 (ODTI, PAS)",
                new String[] {"DCRI: monthly commitments unverifiable."});
        assertEquals(new BigDecimal("90"), result.getDomainScore());
        assertEquals(DomainStatus.PROVISIONAL, result.getStatus());
    }

    @Test
    void decimalPrecisionBeyondTwoPlacesIsPreserved() {
        // Spec §3.3/§19.1: internal precision is preserved; two-decimal
        // display rounding happens at the presentation boundary, not here.
        AssessmentDomainResult result = new AssessmentDomainResult(DomainCode.DEBT,
                new IndicatorResult[] {scored(IndicatorCode.DCRI, "15", "100"),
                        scored(IndicatorCode.PAS, "80", "80"),
                        scored(IndicatorCode.ODTI, "10", "95.125")},
                new BigDecimal("91.708333333333333333"), DomainStatus.ASSESSED,
                "coverage", null);
        assertEquals(new BigDecimal("91.708333333333333333"), result.getDomainScore());
    }

    @Test
    void scorePresenceRemainsCoupledToStatus() {
        // The carrier invariants that ARE its responsibility (R-05): scored
        // statuses require a value; no-score statuses forbid one.
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.BUDGET,
                new IndicatorResult[] {scored(IndicatorCode.BUR, "95", "100"),
                        scored(IndicatorCode.BOF, "20", "80")},
                null, DomainStatus.ASSESSED, "coverage", null));
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.DEBT,
                new IndicatorResult[] {
                        excluded(IndicatorCode.DCRI, AvailabilityStatus.INSUFFICIENT),
                        excluded(IndicatorCode.PAS, AvailabilityStatus.INSUFFICIENT),
                        excluded(IndicatorCode.ODTI, AvailabilityStatus.INSUFFICIENT)},
                new BigDecimal("90"), DomainStatus.INSUFFICIENT_DATA, "coverage",
                new String[] {"a", "b", "c"}));
    }

    @Test
    void domainScoreRangeRemainsEnforced() {
        // Range 0–100 is a carrier invariant (approved clamp domain).
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.BUDGET,
                new IndicatorResult[] {scored(IndicatorCode.BUR, "95", "100"),
                        scored(IndicatorCode.BOF, "20", "80")},
                new BigDecimal("100.01"), DomainStatus.ASSESSED, "coverage", null));
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.BUDGET,
                new IndicatorResult[] {scored(IndicatorCode.BUR, "95", "100"),
                        scored(IndicatorCode.BOF, "20", "80")},
                new BigDecimal("-0.01"), DomainStatus.ASSESSED, "coverage", null));
    }

    @Test
    void assessedRequiresEveryCalibratedIndicatorScored() {
        // ODTI excluded but status claims ASSESSED: rejected (R-05).
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.DEBT,
                new IndicatorResult[] {scored(IndicatorCode.DCRI, "15", "100"),
                        scored(IndicatorCode.PAS, "80", "80"),
                        excluded(IndicatorCode.ODTI, AvailabilityStatus.INSUFFICIENT)},
                new BigDecimal("90"), DomainStatus.ASSESSED, "coverage",
                new String[] {"ODTI evidence incomplete."}));
    }

    @Test
    void noScoreStatusRequiresAtLeastOneExclusion() {
        // All calibrated indicators scored, yet the domain claims
        // INSUFFICIENT_DATA: inconsistent with the indicator outcomes (R-05).
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.DEBT,
                new IndicatorResult[] {scored(IndicatorCode.DCRI, "15", "100"),
                        scored(IndicatorCode.PAS, "80", "80"),
                        scored(IndicatorCode.ODTI, "10", "100")},
                null, DomainStatus.INSUFFICIENT_DATA, "coverage", null));
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.DEBT,
                new IndicatorResult[] {scored(IndicatorCode.DCRI, "15", "100"),
                        scored(IndicatorCode.PAS, "80", "80"),
                        scored(IndicatorCode.ODTI, "10", "100")},
                null, DomainStatus.NOT_APPLICABLE, "coverage", null));
    }

    @Test
    void provisionalDebtDomainWithExcludedDcriIsAccepted() {
        // ODTI + PAS eligible, DCRI excluded → PROVISIONAL (spec §3.4).
        AssessmentDomainResult result = new AssessmentDomainResult(DomainCode.DEBT,
                new IndicatorResult[] {
                        excluded(IndicatorCode.DCRI, AvailabilityStatus.INSUFFICIENT),
                        scored(IndicatorCode.PAS, "80", "80"),
                        scored(IndicatorCode.ODTI, "10.00", "100")},
                new BigDecimal("90"), DomainStatus.PROVISIONAL,
                "defined 3; evidence-sufficient 2; eligible to contribute 2 (ODTI, PAS)",
                new String[] {"DCRI: monthly commitments unverifiable."});
        assertEquals(DomainStatus.PROVISIONAL, result.getStatus());
        assertEquals(new BigDecimal("90"), result.getDomainScore());
    }

    @Test
    void everyExcludedIndicatorRequiresAnExclusionReason() {
        // Two excluded calibrated indicators, only one reason supplied (R-05).
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.DEBT,
                new IndicatorResult[] {
                        excluded(IndicatorCode.DCRI, AvailabilityStatus.INSUFFICIENT),
                        excluded(IndicatorCode.PAS, AvailabilityStatus.INSUFFICIENT),
                        excluded(IndicatorCode.ODTI, AvailabilityStatus.INSUFFICIENT)},
                null, DomainStatus.INSUFFICIENT_DATA, "coverage",
                new String[] {"Only one reason."}));
    }

    @Test
    void outOfRangeDomainScoreIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.SPENDING,
                new IndicatorResult[] {scored(IndicatorCode.ETIR, "63.50", "37.04"),
                        contextOnly(IndicatorCode.SPENDING_TREND)},
                new BigDecimal("101"), DomainStatus.ASSESSED, "coverage", null));
    }

    @Test
    void missingCoverageDisplayIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.SAVINGS,
                new IndicatorResult[] {scored(IndicatorCode.ESC, "6.0", "100"),
                        contextOnly(IndicatorCode.ESA)},
                new BigDecimal("100"), DomainStatus.ASSESSED, null, null));
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.SAVINGS,
                new IndicatorResult[] {scored(IndicatorCode.ESC, "6.0", "100"),
                        contextOnly(IndicatorCode.ESA)},
                new BigDecimal("100"), DomainStatus.ASSESSED, " ", null));
    }

    @Test
    void insufficientDataDomainCarriesNoScore() {
        AssessmentDomainResult result = new AssessmentDomainResult(DomainCode.DEBT,
                new IndicatorResult[] {
                        excluded(IndicatorCode.DCRI, AvailabilityStatus.INSUFFICIENT),
                        excluded(IndicatorCode.PAS, AvailabilityStatus.INSUFFICIENT),
                        excluded(IndicatorCode.ODTI, AvailabilityStatus.INSUFFICIENT)},
                null, DomainStatus.INSUFFICIENT_DATA,
                "defined 3; evidence-sufficient 0; eligible to contribute 0",
                new String[] {"DCRI evidence incomplete.", "PAS evidence incomplete.",
                        "ODTI evidence incomplete."});
        assertNull(result.getDomainScore());
        assertEquals(DomainStatus.INSUFFICIENT_DATA, result.getStatus());
        assertEquals(3, result.getExclusionReasonCount());
    }

    @Test
    void blankExclusionReasonIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.DEBT,
                new IndicatorResult[] {
                        excluded(IndicatorCode.DCRI, AvailabilityStatus.INSUFFICIENT),
                        excluded(IndicatorCode.PAS, AvailabilityStatus.INSUFFICIENT),
                        excluded(IndicatorCode.ODTI, AvailabilityStatus.INSUFFICIENT)},
                null, DomainStatus.INSUFFICIENT_DATA, "coverage",
                new String[] {"Valid.", null}));
    }

    @Test
    void indicatorArrayIsDefensivelyCopied() {
        IndicatorResult[] input = {
                scored(IndicatorCode.ETIR, "63.50", "37.04"),
                contextOnly(IndicatorCode.SPENDING_TREND)};
        AssessmentDomainResult result = new AssessmentDomainResult(DomainCode.SPENDING, input,
                new BigDecimal("37.04"), DomainStatus.ASSESSED, "coverage", null);
        input[0] = null;
        assertEquals(IndicatorCode.ETIR, result.getIndicators()[0].getMetric().getIndicator());

        IndicatorResult[] output = result.getIndicators();
        output[0] = null;
        assertEquals(IndicatorCode.ETIR, result.getIndicators()[0].getMetric().getIndicator());
    }

    @Test
    void exclusionReasonsAreDefensivelyCopied() {
        String[] reasons = {"Reason one.", "Reason two.", "Reason three."};
        AssessmentDomainResult result = new AssessmentDomainResult(DomainCode.DEBT,
                new IndicatorResult[] {
                        excluded(IndicatorCode.DCRI, AvailabilityStatus.INSUFFICIENT),
                        excluded(IndicatorCode.PAS, AvailabilityStatus.INSUFFICIENT),
                        excluded(IndicatorCode.ODTI, AvailabilityStatus.INSUFFICIENT)},
                null, DomainStatus.INSUFFICIENT_DATA, "coverage", reasons);
        reasons[0] = "Mutated.";
        assertEquals("Reason one.", result.getExclusionReasons()[0]);

        String[] output = result.getExclusionReasons();
        output[0] = "Mutated.";
        assertEquals("Reason one.", result.getExclusionReasons()[0]);
    }

    @Test
    void nullDomainOrStatusIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(null,
                new IndicatorResult[] {scored(IndicatorCode.ETIR, "63.50", "37.04"),
                        contextOnly(IndicatorCode.SPENDING_TREND)},
                new BigDecimal("37.04"), DomainStatus.ASSESSED, "coverage", null));
        assertThrows(IllegalArgumentException.class, () -> new AssessmentDomainResult(
                DomainCode.SPENDING,
                new IndicatorResult[] {scored(IndicatorCode.ETIR, "63.50", "37.04"),
                        contextOnly(IndicatorCode.SPENDING_TREND)},
                new BigDecimal("37.04"), null, "coverage", null));
    }
}
