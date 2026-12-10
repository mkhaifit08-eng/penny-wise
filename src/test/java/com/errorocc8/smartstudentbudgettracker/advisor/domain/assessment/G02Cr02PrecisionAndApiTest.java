package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.application.SupplementalEvidence;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;

/**
 * CR-02-A/CR-02-B tests: precision policy compliance (TR-15 Option A —
 * Retain Intermediate Precision) and public-API encapsulation of the
 * internal {@code MetricWithReason} carrier.
 *
 * <p><strong>Precision strategy under test (CR-02-A):</strong> exact
 * {@code BigDecimal} arithmetic (add/subtract/multiply — no context, no
 * rounding) for all exact operations; {@link FinancialAssessmentEngine#DIVISION_CONTEXT}
 * (DECIMAL128, 34 significant digits) only for the non-terminating ratio
 * divisions. The strategy retains far more intermediate precision than the
 * two-decimal display requirement, so no scoring boundary or golden value
 * is affected by intermediate rounding. The choice of 34 digits for
 * non-terminating divisions is recorded in the CR-02 report as subject to
 * owner confirmation of the division-precision policy.</p>
 */
class G02Cr02PrecisionAndApiTest {

    // ===== CR-02-A: exact arithmetic has no premature rounding =====

    @Test
    void exactArithmeticDoesNotRoundIntermediateValues() {
        // 100 − 0.99×33.33… style chain: with exact multiply/subtract the
        // subtraction result retains the full multiplied digits rather than
        // a context-rounded value.
        BigDecimal etir = new BigDecimal("33.333333333333333333");
        BigDecimal score = ScoringFunctions.etirScore(etir);
        // Exact arithmetic: 100 − 0.99 × 33.333333333333333333 retains the
        // full multiplied digits (67.00000000000000000033) — no context
        // rounding truncated them, proving the intermediate precision.
        assertEquals(0, new BigDecimal("67.00000000000000000033")
                .compareTo(score),
                "exact arithmetic retains the multiplied digits: "
                        + score.toPlainString());
        // The score is in range (clamp unchanged) and display rounding to
        // two decimals yields 67.00 without altering the internal value.
    }

    @Test
    void highPrecisionInputsRetainFullPrecisionThroughMetrics() {
        // 20-digit inputs would be truncated by a 16-digit context in a
        // multiply/divide; DECIMAL128 retains them.
        AssessmentInput input = ScoringMissingDataTest.fullInput(
                new BigDecimal("2000.12345678901234567890"),
                new BigDecimal("800.98765432109876543210"),
                new BigDecimal("600.11111111111111111111"),
                new BigDecimal("500.22222222222222222222"),
                new BigDecimal("200.33333333333333333333"),
                new BigDecimal("8000.44444444444444444444"));
        MetricResult etir = FinancialMetricCalculator.etir(input);
        assertEquals(AvailabilityStatus.AVAILABLE, etir.getAvailability());
        // ETIR = 800.987…/2000.123… × 100 ≈ 40.0404… — well above 16-digit
        // context precision would still be retained under DECIMAL128.
        assertTrue(etir.getValue().precision() > 16,
                "DECIMAL128 retains high-precision intermediate results: "
                        + etir.getValue().toPlainString());
    }

    @Test
    void nonTerminatingDivisionRetains34SignificantDigits() {
        // 1/3 in a decimal context is non-terminating; DECIMAL128 yields
        // 34 significant digits (TR-15 Option A: retain intermediate
        // precision — no premature two-decimal rounding).
        MetricResult esc = FinancialMetricCalculator.esc(
                ScoringMissingDataTest.fullInput(new BigDecimal("2000"),
                        new BigDecimal("800"), new BigDecimal("1"),
                        new BigDecimal("500"), new BigDecimal("200"),
                        new BigDecimal("8000")));
        assertEquals(AvailabilityStatus.AVAILABLE, esc.getAvailability());
        // ESC = 1/500 = 0.002 months (terminating); use a non-terminating
        // ratio through DCRI instead: 200/600 is terminating too, so probe
        // via a repeating fraction: 100/300 = 0.333…
        MetricResult probe = FinancialMetricCalculator
                .dcriFromPositiveCommitmentsInternal(
                new BigDecimal("100"),
                new MnriResult(new BigDecimal("300"), AvailabilityStatus.AVAILABLE,
                        3, "exclusions", null)).getMetric();
        assertTrue(probe.getValue().precision() >= 34,
                "non-terminating division retains 34 significant digits: "
                        + probe.getValue().precision());
        // Numeric value check (scale-insensitive): 100/300 = 33.33…%
        assertTrue(probe.getValue().compareTo(new BigDecimal("33.33")) > 0
                        && probe.getValue().compareTo(new BigDecimal("33.34")) < 0,
                "100/300 ≈ 33.33…% numerically");
    }

    @Test
    void boundaryValuesUnaffectedByPrecisionStrategy() {
        // The §3.9 boundaries are exact in decimal and must be unchanged by
        // the exact/division-context strategy.
        assertEquals(0, new BigDecimal("99.98").compareTo(
                ScoringFunctions.dcriScore(new BigDecimal("20.01"))));
        assertEquals(0, BigDecimal.ZERO.compareTo(
                ScoringFunctions.dcriScore(new BigDecimal("60"))));
        assertEquals(0, new BigDecimal("99.98").compareTo(
                ScoringFunctions.odtiScore(new BigDecimal("25.01"))));
        assertEquals(0, new BigDecimal("1").compareTo(
                ScoringFunctions.etirScore(new BigDecimal("100"))));
    }

    @Test
    void domainAndFhsAggregationRetainInternalPrecision() {
        // Two domains with non-terminating domain scores: 50/3 = 16.66… and
        // 95/3 = 31.66…; FHS mean of the three scores must retain precision.
        AssessmentDomainResult d1 = new AssessmentDomainResult(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.SPENDING,
                new IndicatorResult[] {
                        scored(IndicatorCode.ETIR, new BigDecimal("50")),
                        IndicatorResult.ofContext(context(
                                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.SPENDING_TREND)) },
                new BigDecimal("50"), DomainStatus.ASSESSED, "SPENDING ASSESSED",
                new String[0]);
        AssessmentDomainResult d2 = new AssessmentDomainResult(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.BUDGET,
                new IndicatorResult[] {
                        scored(IndicatorCode.BUR, new BigDecimal("80")),
                        scored(IndicatorCode.BOF, new BigDecimal("20")) },
                new BigDecimal("80"), DomainStatus.ASSESSED, "BUDGET ASSESSED",
                new String[0]);
        AssessmentDomainResult d3 = new AssessmentDomainResult(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.SAVINGS,
                new IndicatorResult[] {
                        scored(IndicatorCode.ESC, new BigDecimal("3")),
                        IndicatorResult.ofContext(context(
                                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.ESA)) },
                new BigDecimal("50"), DomainStatus.ASSESSED, "SAVINGS ASSESSED",
                new String[0]);
        AssessmentDomainResult d4 = new AssessmentDomainResult(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.DEBT,
                new IndicatorResult[] {
                        scored(IndicatorCode.DCRI, new BigDecimal("10")),
                        IndicatorResult.ofCalibrated(FinancialMetricCalculator
                                .pasInternal().getMetric(), null, "PAS INSUFFICIENT"),
                        scored(IndicatorCode.ODTI, new BigDecimal("30")) },
                new BigDecimal("95"), DomainStatus.PROVISIONAL, "DEBT PROVISIONAL",
                new String[] {"PAS INSUFFICIENT"});

        FinancialHealthScoreAggregator.FhsOutcome outcome =
                FinancialHealthScoreAggregator.aggregate(
                        new AssessmentDomainResult[] {d1, d2, d3, d4});
        assertEquals(FhsStatus.ASSESSED, outcome.getFhsStatus());
        // Equal-weight mean of 50, 80, 50, 95 = 275/4 = 68.75 (exact).
        assertEquals(0, new BigDecimal("68.75").compareTo(outcome.getFhsValue()));
    }

    @Test
    void finalPresentationRoundingDoesNotAlterInternalValues() {
        BigDecimal internal = ScoringFunctions.etirScore(new BigDecimal("33"));
        // Display two decimals per spec §3.3 without altering the internal value.
        BigDecimal display = internal.setScale(2, java.math.RoundingMode.HALF_UP);
        assertEquals(0, internal.compareTo(display),
                "display rounding must not change the internal value's numeric"
                        + " meaning");
        assertEquals(2, display.scale());
        assertTrue(internal.scale() != 2 || internal.compareTo(display) == 0);
    }

    private static IndicatorResult scored(IndicatorCode code, BigDecimal value) {
        return IndicatorResult.ofCalibrated(new MetricResult(code, value,
                AvailabilityStatus.AVAILABLE, null),
                FinancialAssessmentScoreFixture.score(code, value), null);
    }

    private static com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
            .ContextualEvidence context(
            com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode
                    indicator) {
        return new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                .ContextualEvidence(indicator, null, "context record",
                AvailabilityStatus.MISSING, null);
    }

    // ===== CR-02-B: MetricWithReason encapsulation =====

    @Test
    void metricWithReasonIsNoLongerPublic() throws ClassNotFoundException {
        Class<?> carrier = Class.forName(
                "com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment"
                        + ".FinancialMetricCalculator$MetricWithReason");
        assertTrue(!Modifier.isPublic(carrier.getModifiers())
                        && !Modifier.isProtected(carrier.getModifiers()),
                "MetricWithReason must be package-private (CR-02-B)");
    }

    @Test
    void publicCalculatorMethodsReturnPlainMetricResult() throws Exception {
        // Public pre-CR-01 signatures preserved: each returns plain
        // MetricResult with its original parameter list.
        assertEquals(MetricResult.class, FinancialMetricCalculator.class
                .getMethod("etir", AssessmentInput.class).getReturnType());
        assertEquals(MetricResult.class, FinancialMetricCalculator.class
                .getMethod("bur", SupplementalEvidence.class).getReturnType());
        assertEquals(MetricResult.class, FinancialMetricCalculator.class
                .getMethod("bof", AssessmentInput.class).getReturnType());
        assertEquals(MetricResult.class, FinancialMetricCalculator.class
                .getMethod("esc", AssessmentInput.class).getReturnType());
        assertEquals(MetricResult.class, FinancialMetricCalculator.class
                .getMethod("dcri", AssessmentInput.class).getReturnType());
        assertEquals(MetricResult.class, FinancialMetricCalculator.class
                .getMethod("odti", AssessmentInput.class).getReturnType());
        assertEquals(MetricResult.class, FinancialMetricCalculator.class
                .getMethod("pas").getReturnType());
    }

    @Test
    void internalMethodsRemainPackagePrivateWithReasonCarrier() throws Exception {
        Method m = FinancialMetricCalculator.class
                .getDeclaredMethod("etirInternal", AssessmentInput.class);
        assertTrue(!Modifier.isPublic(m.getModifiers())
                        && Modifier.isStatic(m.getModifiers()),
                "internal method must be package-private static");
        Class<?> carrier = m.getReturnType();
        assertEquals(FinancialMetricCalculator.MetricWithReason.class, carrier);
        // The carrier type itself is package-private.
        assertTrue(!Modifier.isPublic(carrier.getModifiers())
                        && !Modifier.isProtected(carrier.getModifiers()),
                "MetricWithReason must be package-private (CR-02-B)");
    }

    @Test
    void endToEndReasonPreservationStillWorksAfterEncapsulation() {
        // Full engine run with D-1-unverified commitments; the specific D-1
        // reason must survive to the DEBT domain exclusions (CR-01 behaviour
        // preserved by CR-02-B encapsulation).
        AssessmentInput base = ScoringMissingDataTest.fullInput(new BigDecimal("2000"),
                new BigDecimal("800"), new BigDecimal("600"), new BigDecimal("500"),
                new BigDecimal("200"), new BigDecimal("8000"));
        AssessmentInput unverified = new AssessmentInput.Builder()
                .totalIncome(base.getTotalIncome(), AvailabilityStatus.AVAILABLE)
                .netExpenses(base.getNetExpenses(), AvailabilityStatus.AVAILABLE)
                .grossExpenses(base.getGrossExpenses(), AvailabilityStatus.AVAILABLE)
                .refundsReceived(base.getRefundsReceived(), AvailabilityStatus.AVAILABLE)
                .liquidEmergencySavings(base.getLiquidEmergencySavings(),
                        AvailabilityStatus.AVAILABLE)
                .averageMonthlyExpenses(base.getAverageMonthlyExpenses(),
                        AvailabilityStatus.AVAILABLE)
                .availableBalance(base.getAvailableBalance(), AvailabilityStatus.AVAILABLE)
                .aggregateEligibleNetExpenses(null, AvailabilityStatus.INSUFFICIENT)
                .aggregateEligibleMonthlyBudgets(null, AvailabilityStatus.INSUFFICIENT)
                .overrunCategoryMonths(null, AvailabilityStatus.MISSING)
                .eligibleBudgetedCategoryMonths(null, AvailabilityStatus.MISSING)
                .actualEmergencySavings(null, AvailabilityStatus.MISSING)
                .emergencySavingsTarget(null, AvailabilityStatus.MISSING)
                .currentMonthEtir(null, AvailabilityStatus.MISSING)
                .previousMonthEtir(null, AvailabilityStatus.MISSING)
                .mnri(base.getMnri())
                .monthlyDebtCommitments(null, AvailabilityStatus.INSUFFICIENT)
                .totalOutstandingDebt(new BigDecimal("8000"), AvailabilityStatus.AVAILABLE)
                .sources(new com.errorocc8.smartstudentbudgettracker.advisor.domain
                        .assessment.SourceReference[] {
                        new com.errorocc8.smartstudentbudgettracker.advisor.domain
                                .assessment.SourceReference("TXN-0001", "F1",
                                "CURRENT") })
                .build();
        FinancialAssessmentResult result = FinancialAssessmentEngine.assess(
                unverified, ScoringMissingDataTest.burAvailable(), false,
                "2026-12-08T00:00:00");
        AssessmentDomainResult debt = result.getDomain(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.DEBT);
        boolean d1ReasonSurvived = false;
        for (String reason : debt.getExclusionReasons()) {
            if (reason != null && reason.contains("D-1")) {
                d1ReasonSurvived = true;
            }
        }
        assertTrue(d1ReasonSurvived,
                "the D-1-specific reason must survive after encapsulation");
    }
}
