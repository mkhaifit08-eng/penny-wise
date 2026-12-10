package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;

/**
 * Verifies FinancialAssessmentResult invariants: the closed set of four
 * domains, FHS status validated against domain eligibility counts (R-02),
 * ISO-8601 timestamp validation (R-03), contextual-evidence capacity and
 * defensive copying.
 */
class FinancialAssessmentResultTest {

    private static final SourceReference[] ONE_SOURCE =
            {new SourceReference("SUM-001", "F1", "CURRENT")};

    /**
     * Builds a domain result carrying the approved full indicator
     * membership; eligible (ASSESSED/PROVISIONAL) domains have every
     * calibrated indicator scored, ineligible domains have every calibrated
     * indicator excluded.
     */
    private static AssessmentDomainResult domain(DomainCode code, DomainStatus status) {
        boolean eligible = status == DomainStatus.ASSESSED || status == DomainStatus.PROVISIONAL;
        IndicatorResult[] indicators;
        String[] reasons;
        switch (code) {
            case SPENDING -> {
                indicators = new IndicatorResult[] {
                        eligible ? scored(IndicatorCode.ETIR, "63.50", "37.04")
                                : excluded(IndicatorCode.ETIR),
                        context(IndicatorCode.SPENDING_TREND)};
                reasons = eligible ? null : new String[] {"ETIR evidence incomplete."};
            }
            case BUDGET -> {
                indicators = new IndicatorResult[] {
                        eligible ? scored(IndicatorCode.BUR, "95.00", "100")
                                : excluded(IndicatorCode.BUR),
                        eligible ? scored(IndicatorCode.BOF, "20.00", "80")
                                : excluded(IndicatorCode.BOF)};
                reasons = eligible ? null
                        : new String[] {"BUR evidence incomplete.", "BOF evidence incomplete."};
            }
            case SAVINGS -> {
                indicators = new IndicatorResult[] {
                        eligible ? scored(IndicatorCode.ESC, "6.0", "100")
                                : excluded(IndicatorCode.ESC),
                        context(IndicatorCode.ESA)};
                reasons = eligible ? null : new String[] {"ESC evidence incomplete."};
            }
            case DEBT -> {
                indicators = new IndicatorResult[] {
                        eligible ? scored(IndicatorCode.DCRI, "15", "100")
                                : excluded(IndicatorCode.DCRI),
                        eligible ? scored(IndicatorCode.PAS, "80", "80")
                                : excluded(IndicatorCode.PAS),
                        eligible ? scored(IndicatorCode.ODTI, "10", "100")
                                : excluded(IndicatorCode.ODTI)};
                reasons = eligible ? null
                        : new String[] {"DCRI evidence incomplete.", "PAS evidence incomplete.",
                                "ODTI evidence incomplete."};
            }
            default -> throw new IllegalArgumentException("Unexpected domain.");
        }
        return new AssessmentDomainResult(code, indicators,
                eligible ? new BigDecimal("60") : null, status, "coverage", reasons);
    }

    private static IndicatorResult scored(IndicatorCode indicator, String metric, String score) {
        return IndicatorResult.ofCalibrated(
                new MetricResult(indicator, new BigDecimal(metric), AvailabilityStatus.AVAILABLE,
                        ONE_SOURCE),
                new BigDecimal(score), null);
    }

    private static IndicatorResult excluded(IndicatorCode indicator) {
        return IndicatorResult.ofCalibrated(
                new MetricResult(indicator, null, AvailabilityStatus.INSUFFICIENT, ONE_SOURCE),
                null, "Evidence incomplete.");
    }

    private static IndicatorResult context(IndicatorCode indicator) {
        return IndicatorResult.ofContext(new ContextualEvidence(indicator, null,
                "Context description.", AvailabilityStatus.AVAILABLE, ONE_SOURCE));
    }

    private static ContextualEvidence contextEvidence(IndicatorCode indicator) {
        return new ContextualEvidence(indicator, BigDecimal.TEN, "Numeric context.",
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
    }

    private static AssessmentDomainResult[] domains(DomainStatus... statuses) {
        return new AssessmentDomainResult[] {domain(DomainCode.SPENDING, statuses[0]),
                domain(DomainCode.BUDGET, statuses[1]), domain(DomainCode.SAVINGS, statuses[2]),
                domain(DomainCode.DEBT, statuses[3])};
    }

    private static final String TIMESTAMP = "2026-12-05T10:00:00Z";

    @Test
    void fourEligibleDomainsRequireAssessedFhs() {
        FinancialAssessmentResult result = new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.ASSESSED),
                new ContextualEvidence[] {contextEvidence(IndicatorCode.NCF)},
                new BigDecimal("60.00"), FhsStatus.ASSESSED, "M-1.0", "S-1.0", TIMESTAMP,
                ONE_SOURCE);
        assertEquals(FhsStatus.ASSESSED, result.getFhsStatus());
        assertEquals(new BigDecimal("60.00"), result.getFhsValue());
        assertEquals(4, result.getDomainCount());
        assertEquals(1, result.getContextualEvidenceCount());
    }

    @Test
    void threeEligibleDomainsRequireProvisionalFhs() {
        FinancialAssessmentResult result = new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.INSUFFICIENT_DATA),
                null, new BigDecimal("60.00"), FhsStatus.PROVISIONAL, "M-1.0", "S-1.0",
                TIMESTAMP, ONE_SOURCE);
        assertEquals(FhsStatus.PROVISIONAL, result.getFhsStatus());
    }

    @Test
    void twoEligibleDomainsRequireProvisionalFhs() {
        FinancialAssessmentResult result = new FinancialAssessmentResult(
                domains(DomainStatus.PROVISIONAL, DomainStatus.ASSESSED,
                        DomainStatus.INSUFFICIENT_DATA, DomainStatus.INSUFFICIENT_DATA),
                null, new BigDecimal("50.00"), FhsStatus.PROVISIONAL, "M-1.0", "S-1.0",
                TIMESTAMP, ONE_SOURCE);
        assertEquals(FhsStatus.PROVISIONAL, result.getFhsStatus());
    }

    @Test
    void oneEligibleDomainRequiresNotProducedFhs() {
        FinancialAssessmentResult result = new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.INSUFFICIENT_DATA,
                        DomainStatus.INSUFFICIENT_DATA, DomainStatus.STALE),
                null, null, FhsStatus.NOT_PRODUCED, "M-1.0", "S-1.0", TIMESTAMP, ONE_SOURCE);
        assertEquals(FhsStatus.NOT_PRODUCED, result.getFhsStatus());
        assertNull(result.getFhsValue());
    }

    @Test
    void zeroEligibleDomainsRequireNotProducedFhs() {
        FinancialAssessmentResult result = new FinancialAssessmentResult(
                domains(DomainStatus.INSUFFICIENT_DATA, DomainStatus.INSUFFICIENT_DATA,
                        DomainStatus.INSUFFICIENT_DATA, DomainStatus.STALE),
                null, null, FhsStatus.NOT_PRODUCED, "M-1.0", "S-1.0", TIMESTAMP, ONE_SOURCE);
        assertEquals(FhsStatus.NOT_PRODUCED, result.getFhsStatus());
    }

    @Test
    void fhsStatusInconsistentWithEligibleCountIsRejected() {
        // 4 eligible domains but status claims PROVISIONAL (R-02).
        assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.ASSESSED),
                null, new BigDecimal("60"), FhsStatus.PROVISIONAL, "M-1.0", "S-1.0", TIMESTAMP,
                ONE_SOURCE));
        // 2 eligible domains but status claims ASSESSED (R-02).
        assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.INSUFFICIENT_DATA, DomainStatus.INSUFFICIENT_DATA),
                null, new BigDecimal("60"), FhsStatus.ASSESSED, "M-1.0", "S-1.0", TIMESTAMP,
                ONE_SOURCE));
        // 1 eligible domain but status claims PROVISIONAL (R-02).
        assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.INSUFFICIENT_DATA,
                        DomainStatus.INSUFFICIENT_DATA, DomainStatus.INSUFFICIENT_DATA),
                null, new BigDecimal("60"), FhsStatus.PROVISIONAL, "M-1.0", "S-1.0", TIMESTAMP,
                ONE_SOURCE));
        // 3 eligible domains but status claims NOT_PRODUCED (R-02).
        assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.STALE),
                null, null, FhsStatus.NOT_PRODUCED, "M-1.0", "S-1.0", TIMESTAMP, ONE_SOURCE));
        // 4 eligible domains but status claims NOT_PRODUCED (R-02).
        assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.ASSESSED),
                null, null, FhsStatus.NOT_PRODUCED, "M-1.0", "S-1.0", TIMESTAMP, ONE_SOURCE));
    }

    @Test
    void notProducedFhsCarriesNoValue() {
        FinancialAssessmentResult result = new FinancialAssessmentResult(
                domains(DomainStatus.INSUFFICIENT_DATA, DomainStatus.INSUFFICIENT_DATA,
                        DomainStatus.INSUFFICIENT_DATA, DomainStatus.INSUFFICIENT_DATA),
                null, null, FhsStatus.NOT_PRODUCED, "M-1.0", "S-1.0", TIMESTAMP, ONE_SOURCE);
        assertEquals(FhsStatus.NOT_PRODUCED, result.getFhsStatus());
        assertNull(result.getFhsValue());
    }

    @Test
    void notProducedWithAValueIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                domains(DomainStatus.INSUFFICIENT_DATA, DomainStatus.INSUFFICIENT_DATA,
                        DomainStatus.INSUFFICIENT_DATA, DomainStatus.INSUFFICIENT_DATA),
                null, new BigDecimal("50"), FhsStatus.NOT_PRODUCED, "M-1.0", "S-1.0", TIMESTAMP,
                ONE_SOURCE));
    }

    @Test
    void producedFhsWithoutValueIsRejected() {
        for (FhsStatus status : FhsStatus.values()) {
            if (status == FhsStatus.NOT_PRODUCED) {
                continue;
            }
            AssessmentDomainResult[] allEligible =
                    domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                            DomainStatus.ASSESSED, DomainStatus.ASSESSED);
            assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                    allEligible, null, null, status, "M-1.0", "S-1.0", TIMESTAMP, ONE_SOURCE),
                    "Value required for status " + status);
        }
    }

    @Test
    void outOfRangeFhsValueIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.ASSESSED),
                null, new BigDecimal("100.01"), FhsStatus.ASSESSED, "M-1.0", "S-1.0", TIMESTAMP,
                ONE_SOURCE));
        assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.ASSESSED),
                null, new BigDecimal("-1"), FhsStatus.ASSESSED, "M-1.0", "S-1.0", TIMESTAMP,
                ONE_SOURCE));
    }

    @Test
    void wrongDomainCountOrOrderIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                new AssessmentDomainResult[] {
                        domain(DomainCode.SPENDING, DomainStatus.ASSESSED)},
                null, new BigDecimal("60"), FhsStatus.ASSESSED, "M-1.0", "S-1.0", TIMESTAMP,
                ONE_SOURCE));
        AssessmentDomainResult[] swapped =
                {domain(DomainCode.BUDGET, DomainStatus.ASSESSED),
                        domain(DomainCode.SPENDING, DomainStatus.ASSESSED),
                        domain(DomainCode.SAVINGS, DomainStatus.ASSESSED),
                        domain(DomainCode.DEBT, DomainStatus.ASSESSED)};
        assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                swapped, null, new BigDecimal("60"), FhsStatus.ASSESSED, "M-1.0", "S-1.0",
                TIMESTAMP, ONE_SOURCE));
        assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                new AssessmentDomainResult[4], null, new BigDecimal("60"), FhsStatus.ASSESSED,
                "M-1.0", "S-1.0", TIMESTAMP, ONE_SOURCE));
    }

    @Test
    void validIsoTimestampsAreAccepted() {
        FinancialAssessmentResult withOffset = new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.ASSESSED),
                null, new BigDecimal("60"), FhsStatus.ASSESSED, "M-1.0", "S-1.0",
                "2026-12-05T10:15:30+08:00", ONE_SOURCE);
        assertEquals("2026-12-05T10:15:30+08:00", withOffset.getGeneratedAt());
        new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.ASSESSED),
                null, new BigDecimal("60"), FhsStatus.ASSESSED, "M-1.0", "S-1.0",
                "2026-12-05T10:15:30", ONE_SOURCE);
    }

    @Test
    void invalidIsoTimestampsAreRejected() {
        String[] invalid = {null, "not a timestamp", "05/12/2026 10:00",
                "2026-12-05 10:00:00", "2026-13-05T10:00:00Z", "10:00:00", ""};
        for (String candidate : invalid) {
            assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                    domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                            DomainStatus.ASSESSED, DomainStatus.ASSESSED),
                    null, new BigDecimal("60"), FhsStatus.ASSESSED, "M-1.0", "S-1.0", candidate,
                    ONE_SOURCE),
                    "Timestamp must be rejected: " + candidate);
        }
    }

    @Test
    void contextualCapacityIsFour() {
        ContextualEvidence[] five = {contextEvidence(IndicatorCode.NCF),
                contextEvidence(IndicatorCode.ABC), contextEvidence(IndicatorCode.ESA),
                contextEvidence(IndicatorCode.SPENDING_TREND),
                contextEvidence(IndicatorCode.NCF)};
        assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.ASSESSED),
                five, new BigDecimal("60"), FhsStatus.ASSESSED, "M-1.0", "S-1.0", TIMESTAMP,
                ONE_SOURCE));
    }

    @Test
    void duplicateContextualIndicatorIsRejected() {
        ContextualEvidence[] duplicates = {contextEvidence(IndicatorCode.NCF),
                contextEvidence(IndicatorCode.NCF)};
        assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.ASSESSED),
                duplicates, new BigDecimal("60"), FhsStatus.ASSESSED, "M-1.0", "S-1.0",
                TIMESTAMP, ONE_SOURCE));
    }

    @Test
    void calibratedIndicatorCannotEnterContextualArray() {
        // The class distinction is enforced structurally by ContextualEvidence.
        assertThrows(IllegalArgumentException.class, () -> new ContextualEvidence(
                IndicatorCode.ETIR, BigDecimal.TEN, "Impossible", AvailabilityStatus.AVAILABLE,
                ONE_SOURCE));
    }

    @Test
    void blankRuleVersionsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.ASSESSED),
                null, new BigDecimal("60"), FhsStatus.ASSESSED, null, "S-1.0", TIMESTAMP,
                ONE_SOURCE));
        assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.ASSESSED),
                null, new BigDecimal("60"), FhsStatus.ASSESSED, "M-1.0", " ", TIMESTAMP,
                ONE_SOURCE));
    }

    @Test
    void nullFhsStatusIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.ASSESSED),
                null, new BigDecimal("60"), null, "M-1.0", "S-1.0", TIMESTAMP, ONE_SOURCE));
    }

    @Test
    void domainLookupReturnsTheRequestedDomain() {
        FinancialAssessmentResult result = new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.ASSESSED),
                null, new BigDecimal("60"), FhsStatus.ASSESSED, "M-1.0", "S-1.0", TIMESTAMP,
                ONE_SOURCE);
        assertEquals(DomainCode.DEBT, result.getDomain(DomainCode.DEBT).getDomain());
        assertEquals(DomainCode.SPENDING, result.getDomain(DomainCode.SPENDING).getDomain());
    }

    @Test
    void domainArrayIsDefensivelyCopied() {
        AssessmentDomainResult[] input = domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                DomainStatus.ASSESSED, DomainStatus.ASSESSED);
        FinancialAssessmentResult result = new FinancialAssessmentResult(input, null,
                new BigDecimal("60"), FhsStatus.ASSESSED, "M-1.0", "S-1.0", TIMESTAMP,
                ONE_SOURCE);
        input[0] = domain(DomainCode.BUDGET, DomainStatus.ASSESSED);
        assertEquals(DomainCode.SPENDING, result.getDomains()[0].getDomain());

        AssessmentDomainResult[] output = result.getDomains();
        output[0] = domain(DomainCode.BUDGET, DomainStatus.ASSESSED);
        assertEquals(DomainCode.SPENDING, result.getDomains()[0].getDomain());
    }

    @Test
    void contextualArrayIsDefensivelyCopied() {
        ContextualEvidence[] input = {contextEvidence(IndicatorCode.NCF)};
        FinancialAssessmentResult result = new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.ASSESSED),
                input, new BigDecimal("60"), FhsStatus.ASSESSED, "M-1.0", "S-1.0", TIMESTAMP,
                ONE_SOURCE);
        input[0] = contextEvidence(IndicatorCode.ABC);
        assertEquals(IndicatorCode.NCF, result.getContextualEvidence()[0].getIndicator());

        ContextualEvidence[] output = result.getContextualEvidence();
        output[0] = contextEvidence(IndicatorCode.ABC);
        assertEquals(IndicatorCode.NCF, result.getContextualEvidence()[0].getIndicator());
    }

    @Test
    void sourceArrayIsDefensivelyCopied() {
        SourceReference[] input = {new SourceReference("A", "F1", "CURRENT")};
        FinancialAssessmentResult result = new FinancialAssessmentResult(
                domains(DomainStatus.ASSESSED, DomainStatus.ASSESSED, DomainStatus.ASSESSED,
                        DomainStatus.ASSESSED),
                null, new BigDecimal("60"), FhsStatus.ASSESSED, "M-1.0", "S-1.0", TIMESTAMP,
                input);
        input[0] = new SourceReference("B", "F1", "CURRENT");
        assertEquals("A", result.getSources()[0].getSourceId());

        SourceReference[] output = result.getSources();
        output[0] = new SourceReference("C", "F2", "CURRENT");
        assertEquals("A", result.getSources()[0].getSourceId());
    }
}
