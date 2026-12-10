package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.application.SupplementalEvidence;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;

/**
 * §3.9 Missing-data tests (G-02): every non-AVAILABLE evidence status flows
 * to the correct metric, indicator and domain outcome — missing/stale/
 * insufficient evidence is never converted to zero. D-1 and D-7 unresolved
 * inputs remain insufficient. Debt Management obeys its ODTI mandatory gate.
 */
class ScoringMissingDataTest {

    // ===== input factory (mirrors the WP06-03 fixture semantics) =====

    /** Fully-available baseline input with positive MNRI. */
    static AssessmentInput fullInput(BigDecimal income, BigDecimal netExpenses,
            BigDecimal savings, BigDecimal ame, BigDecimal commitments,
            BigDecimal outstandingDebt) {
        return new AssessmentInput.Builder()
                .totalIncome(income, AvailabilityStatus.AVAILABLE)
                .netExpenses(netExpenses, AvailabilityStatus.AVAILABLE)
                .grossExpenses(netExpenses, AvailabilityStatus.AVAILABLE)
                .refundsReceived(BigDecimal.ZERO, AvailabilityStatus.AVAILABLE)
                .liquidEmergencySavings(savings, AvailabilityStatus.AVAILABLE)
                .averageMonthlyExpenses(ame, AvailabilityStatus.AVAILABLE)
                .availableBalance(savings, AvailabilityStatus.AVAILABLE)
                .aggregateEligibleNetExpenses(null, AvailabilityStatus.INSUFFICIENT)
                .aggregateEligibleMonthlyBudgets(null, AvailabilityStatus.INSUFFICIENT)
                .overrunCategoryMonths(null, AvailabilityStatus.MISSING)
                .eligibleBudgetedCategoryMonths(null, AvailabilityStatus.MISSING)
                .actualEmergencySavings(null, AvailabilityStatus.MISSING)
                .emergencySavingsTarget(null, AvailabilityStatus.MISSING)
                .currentMonthEtir(null, AvailabilityStatus.MISSING)
                .previousMonthEtir(null, AvailabilityStatus.MISSING)
                .mnri(new MnriResult(new BigDecimal("2000"),
                        AvailabilityStatus.AVAILABLE, 3,
                        "excludes one-off income, refunds, savings interest and"
                                + " internal transfers",
                        null))
                .monthlyDebtCommitments(commitments, AvailabilityStatus.AVAILABLE)
                .totalOutstandingDebt(outstandingDebt, AvailabilityStatus.AVAILABLE)
                .sources(new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference[]{ new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference("TXN-0001", "F1", "CURRENT") })
                .build();
    }

    static SupplementalEvidence burAvailable() {
        return new SupplementalEvidence(new BigDecimal("80"), null, new String[0], 3, 0);
    }

    // ===== ETIR: zero income is INSUFFICIENT_DATA, never a division by zero =====

    @Test
    void zeroTotalIncomeMakesEtitInsufficient() {
        MetricResult etir = FinancialMetricCalculator.etir(fullInput(
                BigDecimal.ZERO, new BigDecimal("800"), new BigDecimal("600"),
                new BigDecimal("500"), new BigDecimal("200"), new BigDecimal("8000")));
        assertEquals(AvailabilityStatus.INSUFFICIENT, etir.getAvailability());
        assertNull(etir.getValue(), "missing evidence is never zero");
    }

    @Test
    void missingIncomeSlotMakesEtitInsufficient() {
        AssessmentInput input = new AssessmentInput.Builder()
                .totalIncome(null, AvailabilityStatus.MISSING)
                .netExpenses(new BigDecimal("800"), AvailabilityStatus.AVAILABLE)
                .grossExpenses(new BigDecimal("800"), AvailabilityStatus.AVAILABLE)
                .refundsReceived(BigDecimal.ZERO, AvailabilityStatus.AVAILABLE)
                .liquidEmergencySavings(new BigDecimal("600"), AvailabilityStatus.AVAILABLE)
                .averageMonthlyExpenses(new BigDecimal("500"), AvailabilityStatus.AVAILABLE)
                .availableBalance(new BigDecimal("600"), AvailabilityStatus.AVAILABLE)
                .aggregateEligibleNetExpenses(null, AvailabilityStatus.INSUFFICIENT)
                .aggregateEligibleMonthlyBudgets(null, AvailabilityStatus.INSUFFICIENT)
                .overrunCategoryMonths(null, AvailabilityStatus.MISSING)
                .eligibleBudgetedCategoryMonths(null, AvailabilityStatus.MISSING)
                .actualEmergencySavings(null, AvailabilityStatus.MISSING)
                .emergencySavingsTarget(null, AvailabilityStatus.MISSING)
                .currentMonthEtir(null, AvailabilityStatus.MISSING)
                .previousMonthEtir(null, AvailabilityStatus.MISSING)
                .mnri(new MnriResult(new BigDecimal("2000"),
                        AvailabilityStatus.AVAILABLE, 3, "exclusions", null))
                .monthlyDebtCommitments(new BigDecimal("200"), AvailabilityStatus.AVAILABLE)
                .totalOutstandingDebt(new BigDecimal("8000"), AvailabilityStatus.AVAILABLE)
                .sources(new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference[]{ new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference("TXN-0001", "F1", "CURRENT") })
                .build();
        MetricResult etir = FinancialMetricCalculator.etir(input);
        assertEquals(AvailabilityStatus.INSUFFICIENT, etir.getAvailability());
        assertNull(etir.getValue());
    }

    // ===== BOF: below-minimum observations are INSUFFICIENT, never zero =====

    @Test
    void belowMinimumCategoryMonthsMakesBofInsufficient() {
        AssessmentInput input = fullInput(new BigDecimal("2000"),
                new BigDecimal("800"), new BigDecimal("600"), new BigDecimal("500"),
                new BigDecimal("200"), new BigDecimal("8000"));
        MetricResult bof = FinancialMetricCalculator.bof(input);
        assertEquals(AvailabilityStatus.INSUFFICIENT, bof.getAvailability());
        assertNull(bof.getValue());
    }

    // ===== ESC: zero AME is INSUFFICIENT, never infinite coverage =====

    @Test
    void zeroAverageMonthlyExpensesMakesEscInsufficient() {
        AssessmentInput input = fullInput(new BigDecimal("2000"),
                new BigDecimal("800"), new BigDecimal("600"), BigDecimal.ZERO,
                new BigDecimal("200"), new BigDecimal("8000"));
        MetricResult esc = FinancialMetricCalculator.esc(input);
        assertEquals(AvailabilityStatus.INSUFFICIENT, esc.getAvailability());
        assertNull(esc.getValue());
    }

    // ===== MNRI discipline: absent-or-zero MNRI makes DCRI/ODTI INSUFFICIENT =====

    @Test
    void zeroMnriMakesDcriInsufficientNeverZeroRatio() {
        MnriResult zeroMnri = new MnriResult(BigDecimal.ZERO,
                AvailabilityStatus.AVAILABLE, 3, "exclusions", null);
        MetricResult dcri = FinancialMetricCalculator
                .dcriFromPositiveCommitmentsInternal(
                        new BigDecimal("200"), zeroMnri).getMetric();
        assertEquals(AvailabilityStatus.INSUFFICIENT, dcri.getAvailability());
        assertNull(dcri.getValue());
    }

    @Test
    void insufficientMnriMakesOdtiInsufficient() {
        MnriResult insufficient = new MnriResult(null,
                AvailabilityStatus.INSUFFICIENT, 0, "exclusions", null);
        MetricResult odti = FinancialMetricCalculator
                .odtiFromVerifiedDebtInternal(
                        new BigDecimal("8000"), insufficient).getMetric();
        assertEquals(AvailabilityStatus.INSUFFICIENT, odti.getAvailability());
        assertNull(odti.getValue());
    }

    // ===== D-1 truthfulness: unverified commitments remain INSUFFICIENT =====

    @Test
    void unverifiedCommitmentsMakeDcriInsufficient() {
        AssessmentInput input = fullInput(new BigDecimal("2000"),
                new BigDecimal("800"), new BigDecimal("600"), new BigDecimal("500"),
                new BigDecimal("200"), new BigDecimal("8000"));
        AssessmentInput unverified = new AssessmentInput.Builder()
                .totalIncome(input.getTotalIncome(), AvailabilityStatus.AVAILABLE)
                .netExpenses(input.getNetExpenses(), AvailabilityStatus.AVAILABLE)
                .grossExpenses(input.getGrossExpenses(), AvailabilityStatus.AVAILABLE)
                .refundsReceived(input.getRefundsReceived(), AvailabilityStatus.AVAILABLE)
                .liquidEmergencySavings(input.getLiquidEmergencySavings(),
                        AvailabilityStatus.AVAILABLE)
                .averageMonthlyExpenses(input.getAverageMonthlyExpenses(),
                        AvailabilityStatus.AVAILABLE)
                .availableBalance(input.getAvailableBalance(), AvailabilityStatus.AVAILABLE)
                .aggregateEligibleNetExpenses(null, AvailabilityStatus.INSUFFICIENT)
                .aggregateEligibleMonthlyBudgets(null, AvailabilityStatus.INSUFFICIENT)
                .overrunCategoryMonths(null, AvailabilityStatus.MISSING)
                .eligibleBudgetedCategoryMonths(null, AvailabilityStatus.MISSING)
                .actualEmergencySavings(null, AvailabilityStatus.MISSING)
                .emergencySavingsTarget(null, AvailabilityStatus.MISSING)
                .currentMonthEtir(null, AvailabilityStatus.MISSING)
                .previousMonthEtir(null, AvailabilityStatus.MISSING)
                .mnri(input.getMnri())
                .monthlyDebtCommitments(null, AvailabilityStatus.INSUFFICIENT)
                .totalOutstandingDebt(new BigDecimal("8000"), AvailabilityStatus.AVAILABLE)
                .sources(new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference[]{ new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference("TXN-0001", "F1", "CURRENT") })
                .build();
        MetricResult dcri = FinancialMetricCalculator.dcri(unverified);
        assertEquals(AvailabilityStatus.INSUFFICIENT, dcri.getAvailability());
        assertNull(dcri.getValue(), "D-1 unresolved commitments are never zero");
    }

    // ===== ODTI: incomplete outstanding-debt evidence is INSUFFICIENT =====

    @Test
    void incompleteOutstandingDebtMakesOdtiInsufficient() {
        AssessmentInput input = fullInput(new BigDecimal("2000"),
                new BigDecimal("800"), new BigDecimal("600"), new BigDecimal("500"),
                new BigDecimal("200"), new BigDecimal("8000"));
        AssessmentInput incomplete = new AssessmentInput.Builder()
                .totalIncome(input.getTotalIncome(), AvailabilityStatus.AVAILABLE)
                .netExpenses(input.getNetExpenses(), AvailabilityStatus.AVAILABLE)
                .grossExpenses(input.getGrossExpenses(), AvailabilityStatus.AVAILABLE)
                .refundsReceived(input.getRefundsReceived(), AvailabilityStatus.AVAILABLE)
                .liquidEmergencySavings(input.getLiquidEmergencySavings(),
                        AvailabilityStatus.AVAILABLE)
                .averageMonthlyExpenses(input.getAverageMonthlyExpenses(),
                        AvailabilityStatus.AVAILABLE)
                .availableBalance(input.getAvailableBalance(), AvailabilityStatus.AVAILABLE)
                .aggregateEligibleNetExpenses(null, AvailabilityStatus.INSUFFICIENT)
                .aggregateEligibleMonthlyBudgets(null, AvailabilityStatus.INSUFFICIENT)
                .overrunCategoryMonths(null, AvailabilityStatus.MISSING)
                .eligibleBudgetedCategoryMonths(null, AvailabilityStatus.MISSING)
                .actualEmergencySavings(null, AvailabilityStatus.MISSING)
                .emergencySavingsTarget(null, AvailabilityStatus.MISSING)
                .currentMonthEtir(null, AvailabilityStatus.MISSING)
                .previousMonthEtir(null, AvailabilityStatus.MISSING)
                .mnri(input.getMnri())
                .monthlyDebtCommitments(new BigDecimal("200"), AvailabilityStatus.AVAILABLE)
                .totalOutstandingDebt(null, AvailabilityStatus.INSUFFICIENT)
                .sources(new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference[]{ new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference("TXN-0001", "F1", "CURRENT") })
                .build();
        MetricResult odti = FinancialMetricCalculator.odti(incomplete);
        assertEquals(AvailabilityStatus.INSUFFICIENT, odti.getAvailability());
        assertNull(odti.getValue(), "no partial ODTI calculation permitted");
    }

    // ===== PAS truthfulness: never fabricated as zero arrears =====

    @Test
    void pasIsInsufficientInCurrentEvidenceContract() {
        MetricResult pas = FinancialMetricCalculator.pas();
        assertEquals(AvailabilityStatus.INSUFFICIENT, pas.getAvailability());
        assertNull(pas.getValue(), "missing PAS evidence is never zero arrears");
    }

    // ===== Valid zero commitments: DCRI 0% (score 100), not missing =====

    @Test
    void validZeroCommitmentsGiveDcriZeroPercentWithScore100() {
        AssessmentInput input = fullInput(new BigDecimal("2000"),
                new BigDecimal("800"), new BigDecimal("600"), new BigDecimal("500"),
                BigDecimal.ZERO, new BigDecimal("8000"));
        MetricResult dcri = FinancialMetricCalculator.dcri(input);
        assertEquals(AvailabilityStatus.AVAILABLE, dcri.getAvailability());
        assertEquals(0, BigDecimal.ZERO.compareTo(dcri.getValue()),
                "a valid zero commitment gives DCRI = 0%, not missing data");
        assertEquals(0, H().compareTo(
                ScoringFunctions.dcriScore(dcri.getValue())));
    }

    // ===== Debt Management aggregation under the ODTI mandatory gate =====

    private static IndicatorResult scored(IndicatorCode code, BigDecimal value) {
        return IndicatorResult.ofCalibrated(new MetricResult(code, value,
                AvailabilityStatus.AVAILABLE, null),
                FinancialAssessmentScoreFixture.score(code, value), null);
    }

    private static BigDecimal H() {
        return new BigDecimal("100");
    }

    @Test
    void debtDomainInsufficientWhenOdtiAloneEligible() {
        IndicatorResult dcri = IndicatorResult.ofCalibrated(new MetricResult(
                IndicatorCode.DCRI, null, AvailabilityStatus.INSUFFICIENT, null),
                null, "DCRI INSUFFICIENT (D-1)");
        IndicatorResult pas = IndicatorResult.ofCalibrated(
                FinancialMetricCalculator.pasInternal().getMetric(),
                null, "PAS INSUFFICIENT (evidence contract)");
        IndicatorResult odti = scored(IndicatorCode.ODTI, new BigDecimal("30"));
        AssessmentDomainResult debt = DomainAssessmentAggregator.debt(
                dcri, pas, odti, false);
        assertEquals(DomainStatus.INSUFFICIENT_DATA, debt.getStatus());
        assertNull(debt.getDomainScore(), "no domain score with ODTI alone");
    }

    @Test
    void debtDomainProvisionalWithOdtiPlusOneOther() {
        IndicatorResult dcri = scored(IndicatorCode.DCRI, new BigDecimal("10"));
        IndicatorResult pas = IndicatorResult.ofCalibrated(
                FinancialMetricCalculator.pasInternal().getMetric(),
                null, "PAS INSUFFICIENT (evidence contract)");
        IndicatorResult odti = scored(IndicatorCode.ODTI, new BigDecimal("30"));
        AssessmentDomainResult debt = DomainAssessmentAggregator.debt(
                dcri, pas, odti, false);
        assertEquals(DomainStatus.PROVISIONAL, debt.getStatus());
        assertNotNull(debt.getDomainScore());
        // Mean of DCRI 100 (DCRI 10% → 100) and ODTI 30% → 100 − 2(5) = 90.
        assertEquals(0, new BigDecimal("95").compareTo(debt.getDomainScore()));
    }

    @Test
    void debtDomainNotApplicableWhenNoApplicableActiveDebt() {
        // With no applicable active debt, the indicators themselves are
        // NOT_APPLICABLE (the carrier invariant requires every calibrated
        // indicator of a NOT_APPLICABLE domain to be NOT_APPLICABLE).
        IndicatorResult dcri = IndicatorResult.ofCalibrated(new MetricResult(
                IndicatorCode.DCRI, null, AvailabilityStatus.NOT_APPLICABLE, null),
                null, "No applicable active debt (spec §3.4 rule 1).");
        IndicatorResult pas = IndicatorResult.ofCalibrated(new MetricResult(
                IndicatorCode.PAS, null, AvailabilityStatus.NOT_APPLICABLE, null),
                null, "No applicable active debt (spec §3.4 rule 1).");
        IndicatorResult odti = IndicatorResult.ofCalibrated(new MetricResult(
                IndicatorCode.ODTI, null, AvailabilityStatus.NOT_APPLICABLE, null),
                null, "No applicable active debt (spec §3.4 rule 1).");
        AssessmentDomainResult debt = DomainAssessmentAggregator.debt(
                dcri, pas, odti, true);
        assertEquals(DomainStatus.NOT_APPLICABLE, debt.getStatus());
        assertNull(debt.getDomainScore(), "NOT_APPLICABLE is not a zero-score domain");
    }

    // ===== FHS eligibility respects domain coverage statuses =====

    @Test
    void fhsNotProducedWithFewerThanTwoEligibleDomains() {
        // Simulate: DEBT + SAVINGS eligible, SPENDING/BUDGET insufficient.
        AssessmentDomainResult spending = new AssessmentDomainResult(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.SPENDING,
                new IndicatorResult[] {
                        IndicatorResult.ofCalibrated(new MetricResult(
                                IndicatorCode.ETIR, null,
                                AvailabilityStatus.INSUFFICIENT, null), null,
                                "ETIR insufficient"),
                        IndicatorResult.ofContext(new ContextualEvidence(
                                IndicatorCode.SPENDING_TREND, null,
                                "context unavailable", AvailabilityStatus.MISSING, null)) },
                null, DomainStatus.INSUFFICIENT_DATA,
                "Spending INSUFFICIENT", new String[] {"ETIR insufficient"});
        AssessmentDomainResult budget = new AssessmentDomainResult(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.BUDGET,
                new IndicatorResult[] {
                        IndicatorResult.ofCalibrated(new MetricResult(
                                IndicatorCode.BUR, null,
                                AvailabilityStatus.INSUFFICIENT, null), null,
                                "BUR insufficient"),
                        IndicatorResult.ofCalibrated(new MetricResult(
                                IndicatorCode.BOF, null,
                                AvailabilityStatus.INSUFFICIENT, null), null,
                                "BOF insufficient") },
                null, DomainStatus.INSUFFICIENT_DATA,
                "Budget INSUFFICIENT", new String[] {"BUR insufficient",
                        "BOF insufficient"});
        AssessmentDomainResult savings = new AssessmentDomainResult(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.SAVINGS,
                new IndicatorResult[] {
                        IndicatorResult.ofCalibrated(new MetricResult(
                                IndicatorCode.ESC, null,
                                AvailabilityStatus.INSUFFICIENT, null), null,
                                "ESC insufficient (AME unavailable)"),
                        IndicatorResult.ofContext(new ContextualEvidence(
                                IndicatorCode.ESA, null, "target missing",
                                AvailabilityStatus.MISSING, null)) },
                null, DomainStatus.INSUFFICIENT_DATA,
                "Savings INSUFFICIENT", new String[] {"ESC insufficient"});
        AssessmentDomainResult debt = new AssessmentDomainResult(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.DEBT,
                new IndicatorResult[] {
                        IndicatorResult.ofCalibrated(FinancialMetricCalculator.pasInternal().getMetric(),
                                null, "PAS INSUFFICIENT"),
                        IndicatorResult.ofCalibrated(new MetricResult(
                                IndicatorCode.ODTI, null,
                                AvailabilityStatus.INSUFFICIENT, null), null,
                                "ODTI insufficient"),
                        IndicatorResult.ofCalibrated(new MetricResult(
                                IndicatorCode.DCRI, null,
                                AvailabilityStatus.INSUFFICIENT, null), null,
                                "DCRI insufficient") },
                null, DomainStatus.INSUFFICIENT_DATA,
                "Debt INSUFFICIENT (ODTI mandatory gate)",
                new String[] {"PAS INSUFFICIENT", "ODTI insufficient",
                        "DCRI insufficient"});

        FinancialHealthScoreAggregator.FhsOutcome outcome =
                FinancialHealthScoreAggregator.aggregate(
                        new AssessmentDomainResult[] {spending, budget, savings, debt});
        assertEquals(FhsStatus.NOT_PRODUCED, outcome.getFhsStatus());
        assertNull(outcome.getFhsValue(), "no FHS value with fewer than two"
                + " eligible domains");
    }

    @Test
    void fhsProvisionalWithExactlyTwoEligibleDomains() {
        // Eligible mean: savings 50 + debt 95 → FHS 72.5 (equal weight).
        AssessmentDomainResult[] domains = eligibleTwoDomains();
        FinancialHealthScoreAggregator.FhsOutcome outcome =
                FinancialHealthScoreAggregator.aggregate(domains);
        assertEquals(FhsStatus.PROVISIONAL, outcome.getFhsStatus());
        assertNotNull(outcome.getFhsValue());
        assertEquals(0, new BigDecimal("72.5").compareTo(outcome.getFhsValue()));
    }

    private static AssessmentDomainResult[] eligibleTwoDomains() {
        return new AssessmentDomainResult[] {
                insufficientSpending(),
                insufficientBudget(),
                new AssessmentDomainResult(
                        com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.SAVINGS,
                        new IndicatorResult[] {
                                scored(IndicatorCode.ESC, new BigDecimal("3")),
                                IndicatorResult.ofContext(new ContextualEvidence(
                                        IndicatorCode.ESA, null, "target missing",
                                        AvailabilityStatus.MISSING, null)) },
                        new BigDecimal("50"), DomainStatus.ASSESSED,
                        "Savings ASSESSED", new String[0]),
                new AssessmentDomainResult(
                        com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.DEBT,
                        new IndicatorResult[] {
                                scored(IndicatorCode.DCRI, new BigDecimal("10")),
                                IndicatorResult.ofCalibrated(FinancialMetricCalculator.pasInternal().getMetric(),
                                        null, "PAS INSUFFICIENT"),
                                scored(IndicatorCode.ODTI, new BigDecimal("30")) },
                        new BigDecimal("95"), DomainStatus.PROVISIONAL,
                        "Debt PROVISIONAL", new String[] {"PAS INSUFFICIENT"}),
        };
    }

    private static AssessmentDomainResult insufficientSpending() {
        return new AssessmentDomainResult(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.SPENDING,
                new IndicatorResult[] {
                        IndicatorResult.ofCalibrated(new MetricResult(
                                IndicatorCode.ETIR, null,
                                AvailabilityStatus.INSUFFICIENT, null), null,
                                "ETIR insufficient"),
                        IndicatorResult.ofContext(new ContextualEvidence(
                                IndicatorCode.SPENDING_TREND, null,
                                "context unavailable", AvailabilityStatus.MISSING, null)) },
                null, DomainStatus.INSUFFICIENT_DATA,
                "Spending INSUFFICIENT", new String[] {"ETIR insufficient"});
    }

    private static AssessmentDomainResult insufficientBudget() {
        return new AssessmentDomainResult(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.BUDGET,
                new IndicatorResult[] {
                        IndicatorResult.ofCalibrated(new MetricResult(
                                IndicatorCode.BUR, null,
                                AvailabilityStatus.INSUFFICIENT, null), null,
                                "BUR insufficient"),
                        IndicatorResult.ofCalibrated(new MetricResult(
                                IndicatorCode.BOF, null,
                                AvailabilityStatus.INSUFFICIENT, null), null,
                                "BOF insufficient") },
                null, DomainStatus.INSUFFICIENT_DATA,
                "Budget INSUFFICIENT", new String[] {"BUR insufficient",
                        "BOF insufficient"});
    }
}
