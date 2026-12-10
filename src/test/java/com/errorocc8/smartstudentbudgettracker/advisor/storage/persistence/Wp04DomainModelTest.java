package com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.YearMonth;
import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;

/**
 * WP04-03A domain-model tests: DataPeriod validation, evidence-group
 * immutability and validation, snapshot field validation, aggregate status
 * vocabulary.
 */
class Wp04DomainModelTest {

    // ---------- DataPeriod ----------

    @Test
    void dataPeriodAcceptsValidRange() {
        DataPeriod period = new DataPeriod(YearMonth.of(2026, 1), YearMonth.of(2026, 3));
        assertEquals(YearMonth.of(2026, 1), period.getStartPeriod());
        assertEquals(YearMonth.of(2026, 3), period.getEndPeriod());
    }

    @Test
    void singleMonthPeriodUsesEqualBounds() {
        DataPeriod period = new DataPeriod(YearMonth.of(2026, 11), YearMonth.of(2026, 11));
        assertEquals(period.getStartPeriod(), period.getEndPeriod());
    }

    @Test
    void dataPeriodRejectsNullAndInvertedBounds() {
        assertThrows(IllegalArgumentException.class,
                () -> new DataPeriod(null, YearMonth.of(2026, 1)));
        assertThrows(IllegalArgumentException.class,
                () -> new DataPeriod(YearMonth.of(2026, 1), null));
        assertThrows(IllegalArgumentException.class,
                () -> new DataPeriod(YearMonth.of(2026, 3), YearMonth.of(2026, 1)));
    }

    // ---------- RelevantValues and evidence groups ----------

    @Test
    void relevantValuesRejectsNullGroup() {
        assertThrows(IllegalArgumentException.class,
                () -> new RelevantValues(null, Wp04Fixtures.makeRelevantValues().getBudget(),
                        Wp04Fixtures.makeRelevantValues().getSavings(),
                        Wp04Fixtures.makeRelevantValues().getDebt(),
                        Wp04Fixtures.makeRelevantValues().getStability()));
    }

    @Test
    void savingsEvidenceStoresAmeOnceWithStatusSemantics() {
        RelevantValues values = Wp04Fixtures.makeRelevantValues();
        assertEquals(new java.math.BigDecimal("800.00"),
                values.getSavings().getAverageMonthlyExpenses());
        assertEquals(AvailabilityStatus.AVAILABLE,
                values.getSavings().getAverageMonthlyExpensesStatus());
        // Unavailable AME carries no value.
        RelevantValues.SavingsEvidence unavailable =
                new RelevantValues.SavingsEvidence(
                        new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MetricResult(
                                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.ESC,
                                new java.math.BigDecimal("6.0"), AvailabilityStatus.AVAILABLE,
                                Wp04Fixtures.ONE_SOURCE),
                        new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.ContextualEvidence(
                                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.ESA,
                                null, "No AME evidence.", AvailabilityStatus.MISSING,
                                Wp04Fixtures.ONE_SOURCE),
                        null, AvailabilityStatus.MISSING);
        assertNull(unavailable.getAverageMonthlyExpenses());
        // AVAILABLE AME must not be negative; non-AVAILABLE must not carry a value.
        assertThrows(IllegalArgumentException.class,
                () -> new RelevantValues.SavingsEvidence(
                        new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MetricResult(
                                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.ESC,
                                new java.math.BigDecimal("6.0"), AvailabilityStatus.AVAILABLE,
                                Wp04Fixtures.ONE_SOURCE),
                        new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.ContextualEvidence(
                                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.ESA,
                                null, "d", AvailabilityStatus.AVAILABLE,
                                Wp04Fixtures.ONE_SOURCE),
                        new java.math.BigDecimal("-1"), AvailabilityStatus.AVAILABLE));
    }

    @Test
    void evidenceGroupsRejectWrongIndicators() {
        assertThrows(IllegalArgumentException.class, () -> new RelevantValues.SpendingEvidence(
                new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MetricResult(
                        com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.BUR,
                        new java.math.BigDecimal("95"), AvailabilityStatus.AVAILABLE,
                        Wp04Fixtures.ONE_SOURCE),
                new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.ContextualEvidence(
                        com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.SPENDING_TREND,
                        null, "d", AvailabilityStatus.AVAILABLE, Wp04Fixtures.ONE_SOURCE)));
    }

    // ---------- AssessmentSnapshot ----------

    @Test
    void snapshotRejectsInvalidAggregateStatus() {
        assertThrows(IllegalArgumentException.class,
                () -> new AssessmentSnapshot("SNAP-1", AssessmentSnapshot.RECORD_TYPE_ASSESSMENT,
                        new String[] {"S1"}, Wp04Fixtures.TIMESTAMP,
                        Wp04Fixtures.makeRelevantValues(),
                        new DataPeriod(YearMonth.of(2026, 11), YearMonth.of(2026, 11)),
                        "M-1.0", "AVAILABLE", // wrong vocabulary
                        new SourceReference[] {Wp04Fixtures.source("S1", "CURRENT")},
                        "purpose", "ASM-1"));
    }

    @Test
    void snapshotRejectsWrongRecordTypeAndBlankFields() {
        assertThrows(IllegalArgumentException.class,
                () -> new AssessmentSnapshot("SNAP-1", "INSIGHT", new String[] {"S1"},
                        Wp04Fixtures.TIMESTAMP, Wp04Fixtures.makeRelevantValues(),
                        new DataPeriod(YearMonth.of(2026, 11), YearMonth.of(2026, 11)),
                        "M-1.0", "CURRENT",
                        new SourceReference[] {Wp04Fixtures.source("S1", "CURRENT")},
                        "purpose", "ASM-1"));
        assertThrows(IllegalArgumentException.class,
                () -> new AssessmentSnapshot(" ", AssessmentSnapshot.RECORD_TYPE_ASSESSMENT,
                        new String[] {"S1"}, Wp04Fixtures.TIMESTAMP,
                        Wp04Fixtures.makeRelevantValues(),
                        new DataPeriod(YearMonth.of(2026, 11), YearMonth.of(2026, 11)),
                        "M-1.0", "CURRENT",
                        new SourceReference[] {Wp04Fixtures.source("S1", "CURRENT")},
                        "purpose", "ASM-1"));
    }

    @Test
    void snapshotRequiresBidirectionalAssessmentReference() {
        assertThrows(IllegalArgumentException.class,
                () -> new AssessmentSnapshot("SNAP-1", AssessmentSnapshot.RECORD_TYPE_ASSESSMENT,
                        new String[] {"S1"}, Wp04Fixtures.TIMESTAMP,
                        Wp04Fixtures.makeRelevantValues(),
                        new DataPeriod(YearMonth.of(2026, 11), YearMonth.of(2026, 11)),
                        "M-1.0", "CURRENT",
                        new SourceReference[] {Wp04Fixtures.source("S1", "CURRENT")},
                        "purpose", null));
    }

    @Test
    void statusUpdateReplacementPreservesCapturedValues() {
        AssessmentSnapshot original = Wp04Fixtures.makeSnapshot("SNAP-1", "ASM-1");
        SourceReference[] updated =
                {Wp04Fixtures.source("SUM-001", "SOURCE_MODIFIED")};
        AssessmentSnapshot replacement =
                original.withUpdatedSourceStatuses("SOURCE_MODIFIED", updated);
        assertEquals("SOURCE_MODIFIED", replacement.getAggregateSourceStatus());
        assertEquals("SOURCE_MODIFIED",
                replacement.getSourceReferences()[0].getSourceStatus());
        // Captured values are the same immutable objects (never rewritten).
        assertEquals(original.getRelevantValues(), replacement.getRelevantValues());
        assertEquals(original.getDataPeriod(), replacement.getDataPeriod());
        assertEquals(original.getGeneratedTimestamp(), replacement.getGeneratedTimestamp());
    }

    // ---------- PersistedAssessmentRecord ----------

    @Test
    void persistedRecordRejectsBlankIds() {
        assertThrows(IllegalArgumentException.class,
                () -> new PersistedAssessmentRecord(null, "SNAP-1",
                        Wp04Fixtures.makeResult()));
        assertThrows(IllegalArgumentException.class,
                () -> new PersistedAssessmentRecord("ASM-1", " ",
                        Wp04Fixtures.makeResult()));
        assertThrows(IllegalArgumentException.class,
                () -> new PersistedAssessmentRecord("ASM-1", "SNAP-1", null));
    }

    @Test
    void persistedRecordKeepsIdsOutsideTheDomainResult() {
        PersistedAssessmentRecord record =
                new PersistedAssessmentRecord("ASM-1", "SNAP-1", Wp04Fixtures.makeResult());
        assertEquals("ASM-1", record.getAssessmentId());
        assertEquals("SNAP-1", record.getSnapshotId());
        // The domain result carries no persistence identifiers (its API is
        // unchanged from WP-02).
        assertEquals(com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus.ASSESSED, record.getResult().getFhsStatus());
    }
}
