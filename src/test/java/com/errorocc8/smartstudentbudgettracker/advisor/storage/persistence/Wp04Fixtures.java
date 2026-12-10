package com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence;

import java.math.BigDecimal;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentDomainResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.ContextualEvidence;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.IndicatorResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MetricResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MnriResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;

/** Shared WP04 test fixtures (mirrors the WP-02/WP-03 fixture style). */
public final class Wp04Fixtures {

    static final SourceReference[] ONE_SOURCE =
            {new SourceReference("SUM-001", "F1", "CURRENT")};
    public static final String TIMESTAMP = "2026-12-05T10:00:00";

    private Wp04Fixtures() {
    }

    public static FinancialAssessmentResult makeResult() {
        return new FinancialAssessmentResult(
                new AssessmentDomainResult[] {domain(DomainCode.SPENDING, "37.04"),
                        domain(DomainCode.BUDGET, "90.00"),
                        domain(DomainCode.SAVINGS, "100"),
                        domain(DomainCode.DEBT, "90.00")},
                new ContextualEvidence[] {new ContextualEvidence(IndicatorCode.NCF,
                        new BigDecimal("150.00"), "Positive net cash flow.",
                        AvailabilityStatus.AVAILABLE, ONE_SOURCE)},
                new BigDecimal("79.26"), FhsStatus.ASSESSED, "M-1.0", "S-1.0", TIMESTAMP,
                ONE_SOURCE);
    }

    private static AssessmentDomainResult domain(DomainCode code, String score) {
        IndicatorResult[] indicators;
        switch (code) {
            case SPENDING -> indicators = new IndicatorResult[] {
                    scored(IndicatorCode.ETIR, "63.50", "37.04"),
                    context(IndicatorCode.SPENDING_TREND)};
            case BUDGET -> indicators = new IndicatorResult[] {
                    scored(IndicatorCode.BUR, "95.00", "100"),
                    scored(IndicatorCode.BOF, "20.00", "80")};
            case SAVINGS -> indicators = new IndicatorResult[] {
                    scored(IndicatorCode.ESC, "6.0", "100"),
                    context(IndicatorCode.ESA)};
            case DEBT -> indicators = new IndicatorResult[] {
                    scored(IndicatorCode.DCRI, "15", "100"),
                    scored(IndicatorCode.PAS, "80", "80"),
                    scored(IndicatorCode.ODTI, "10.00", "90.00")};
            default -> throw new IllegalArgumentException("Unexpected domain.");
        }
        return new AssessmentDomainResult(code, indicators, new BigDecimal(score),
                DomainStatus.ASSESSED, "coverage", null);
    }

    public static IndicatorResult scored(IndicatorCode indicator, String metric, String score) {
        return IndicatorResult.ofCalibrated(
                new MetricResult(indicator, new BigDecimal(metric), AvailabilityStatus.AVAILABLE,
                        ONE_SOURCE),
                new BigDecimal(score), null);
    }

    public static IndicatorResult context(IndicatorCode indicator) {
        return IndicatorResult.ofContext(new ContextualEvidence(indicator, null,
                "Context description.", AvailabilityStatus.AVAILABLE, ONE_SOURCE));
    }

    public static SourceReference source(String id, String status) {
        return new SourceReference(id, "F1", status);
    }

    public static RelevantValues makeRelevantValues() {
        MetricResult etir = new MetricResult(IndicatorCode.ETIR, new BigDecimal("63.50"),
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        ContextualEvidence trend = new ContextualEvidence(IndicatorCode.SPENDING_TREND, null,
                "Spending stable.", AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        RelevantValues.SpendingEvidence spending =
                new RelevantValues.SpendingEvidence(etir, trend);
        MetricResult bur = new MetricResult(IndicatorCode.BUR, new BigDecimal("95.00"),
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        MetricResult bof = new MetricResult(IndicatorCode.BOF, new BigDecimal("20.00"),
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        RelevantValues.BudgetEvidence budget = new RelevantValues.BudgetEvidence(bur, bof);
        MetricResult esc = new MetricResult(IndicatorCode.ESC, new BigDecimal("6.0"),
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        ContextualEvidence esa = new ContextualEvidence(IndicatorCode.ESA,
                new BigDecimal("80.00"), "Savings at 80% of target.",
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        RelevantValues.SavingsEvidence savings = new RelevantValues.SavingsEvidence(esc, esa,
                new BigDecimal("800.00"), AvailabilityStatus.AVAILABLE);
        MetricResult dcri = new MetricResult(IndicatorCode.DCRI, new BigDecimal("15.00"),
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        MetricResult pas = new MetricResult(IndicatorCode.PAS, new BigDecimal("80"),
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        MetricResult odti = new MetricResult(IndicatorCode.ODTI, new BigDecimal("10.00"),
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        MnriResult mnri = new MnriResult(new BigDecimal("1500.00"),
                AvailabilityStatus.AVAILABLE, 4, "none", ONE_SOURCE);
        RelevantValues.DebtEvidence debt = new RelevantValues.DebtEvidence(dcri, pas, odti,
                mnri);
        ContextualEvidence ncf = new ContextualEvidence(IndicatorCode.NCF,
                new BigDecimal("150.00"), "Positive.", AvailabilityStatus.AVAILABLE,
                ONE_SOURCE);
        ContextualEvidence abc = new ContextualEvidence(IndicatorCode.ABC,
                new BigDecimal("3.0"), "Three months.", AvailabilityStatus.AVAILABLE,
                ONE_SOURCE);
        RelevantValues.StabilityEvidence stability =
                new RelevantValues.StabilityEvidence(ncf, abc);
        return new RelevantValues(spending, budget, savings, debt, stability);
    }

    public static AssessmentSnapshot makeSnapshot(String snapshotId, String assessmentId) {
        SourceReference[] sources = {source("SUM-001", "CURRENT")};
        return new AssessmentSnapshot(snapshotId, AssessmentSnapshot.RECORD_TYPE_ASSESSMENT,
                new String[] {"SUM-001"}, TIMESTAMP, makeRelevantValues(),
                new DataPeriod(java.time.YearMonth.of(2026, 11),
                        java.time.YearMonth.of(2026, 11)),
                "M-1.0", "CURRENT", sources, "Assessment evidence snapshot", assessmentId);
    }
}
