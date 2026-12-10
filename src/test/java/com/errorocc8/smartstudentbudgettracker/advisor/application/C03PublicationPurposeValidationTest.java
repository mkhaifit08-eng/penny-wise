package com.errorocc8.smartstudentbudgettracker.advisor.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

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
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.IdCounterManager;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.AssessmentSnapshot;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.PersistedAssessmentRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.RelevantValues;

/**
 * WP08-02-CORRECTION-03: the effective snapshot purpose is resolved and
 * validated before any {@code IdCounterManager.nextId(...)} call, so invalid
 * purposes leave counters, WAL, history and snapshot files untouched.
 */
class C03PublicationPurposeValidationTest {

    private static final SourceReference[] SRC = {new SourceReference("SUM-001", "F1", "CURRENT")};
    private static final DataPeriod PERIOD =
            new DataPeriod(YearMonth.of(2026, 12), YearMonth.of(2026, 12));

    @TempDir
    Path dir;

    private IdCounterManager ids;
    private AssessmentPersistenceStartupService service;

    private void setUp() {
        ids = new IdCounterManager(dir.resolve("id_counters.txt"),
                dir.resolve("id_counters.txt.lock"));
        ids.register("F3_ASSESSMENT", "F3ASM", 6);
        ids.register("F3_SNAPSHOT", "F3SNP", 6);
        try {
            InstallationState.write(dir.resolve("id_counters.txt"),
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        service = new AssessmentPersistenceStartupService(
                dir.resolve("f3_assessments.txt"),
                dir.resolve("f3_assessment_snapshots.txt"),
                dir.resolve("f3_assessment_journal.txt"),
                dir.resolve("f3_assessment_journal.txt.lock"), ids);
        service.recoverAndPublishOnStartup();
    }

    private void assertNothingWritten() {
        assertEquals(0L, ids.latestValue("F3_ASSESSMENT"));
        assertEquals(0L, ids.latestValue("F3_SNAPSHOT"));
        assertFalse(Files.exists(dir.resolve("f3_assessment_journal.txt")));
        assertFalse(Files.exists(dir.resolve("f3_assessments.txt")));
        assertFalse(Files.exists(dir.resolve("f3_assessment_snapshots.txt")));
        assertEquals(0, service.getPublishedAssessmentCount());
    }

    @Test
    void nullPurposeUsesCandidateSnapshotPurpose() {
        setUp();
        PersistedAssessmentRecord record =
                service.publishAssessment(result(), candidate("Candidate purpose"), null);
        assertEquals("F3ASM-000001", record.getAssessmentId());
        assertEquals("F3SNP-000001", record.getSnapshotId());
        assertEquals(1L, ids.latestValue("F3_ASSESSMENT"));
        assertEquals(1L, ids.latestValue("F3_SNAPSHOT"));
        assertEquals(1, service.getPublishedAssessmentCount());
    }

    @Test
    void emptyPurposeRejectedWithoutAllocationOrWrites() {
        setUp();
        assertThrows(IllegalArgumentException.class,
                () -> service.publishAssessment(result(), candidate("Candidate purpose"), ""));
        assertNothingWritten();
    }

    @Test
    void whitespaceOnlyPurposeRejectedWithoutAllocationOrWrites() {
        setUp();
        assertThrows(IllegalArgumentException.class,
                () -> service.publishAssessment(result(), candidate("Candidate purpose"), " \t "));
        assertNothingWritten();
    }

    @Test
    void countersUnchangedAfterInvalidInputAndNextValidPublicationGetsFirstIds() {
        setUp();
        assertThrows(IllegalArgumentException.class,
                () -> service.publishAssessment(result(), candidate("Candidate purpose"), "   "));
        assertThrows(IllegalArgumentException.class,
                () -> service.publishAssessment(result(), candidate("Candidate purpose"), ""));
        assertNothingWritten();
        PersistedAssessmentRecord record =
                service.publishAssessment(result(), candidate("Candidate purpose"), "Explicit");
        assertEquals("F3ASM-000001", record.getAssessmentId());
        assertEquals("F3SNP-000001", record.getSnapshotId());
    }

    // ---------- fixtures ----------

    private static MetricResult metric(IndicatorCode code, String v) {
        return new MetricResult(code, new BigDecimal(v), AvailabilityStatus.AVAILABLE, SRC);
    }

    private static ContextualEvidence ctx(IndicatorCode code) {
        return new ContextualEvidence(code, null, "Context.", AvailabilityStatus.AVAILABLE, SRC);
    }

    private static AssessmentDomainResult domain(DomainCode c, String score, IndicatorResult... i) {
        return new AssessmentDomainResult(c, i, new BigDecimal(score), DomainStatus.ASSESSED,
                "coverage", null);
    }

    private static FinancialAssessmentResult result() {
        AssessmentDomainResult[] domains = {
            domain(DomainCode.SPENDING, "37.04",
                IndicatorResult.ofCalibrated(metric(IndicatorCode.ETIR, "63.50"),
                    new BigDecimal("37.04"), null),
                IndicatorResult.ofContext(ctx(IndicatorCode.SPENDING_TREND))),
            domain(DomainCode.BUDGET, "90.00",
                IndicatorResult.ofCalibrated(metric(IndicatorCode.BUR, "95.00"),
                    new BigDecimal("90.00"), null),
                IndicatorResult.ofCalibrated(metric(IndicatorCode.BOF, "20.00"),
                    new BigDecimal("85.00"), null)),
            domain(DomainCode.SAVINGS, "100",
                IndicatorResult.ofCalibrated(metric(IndicatorCode.ESC, "6.0"),
                    new BigDecimal("100"), null),
                IndicatorResult.ofContext(ctx(IndicatorCode.ESA))),
            domain(DomainCode.DEBT, "90.00",
                IndicatorResult.ofCalibrated(metric(IndicatorCode.DCRI, "15"),
                    new BigDecimal("100"), null),
                IndicatorResult.ofCalibrated(metric(IndicatorCode.PAS, "80"),
                    new BigDecimal("80"), null),
                IndicatorResult.ofCalibrated(metric(IndicatorCode.ODTI, "10.00"),
                    new BigDecimal("90.00"), null))
        };
        return new FinancialAssessmentResult(domains,
                new ContextualEvidence[] {new ContextualEvidence(IndicatorCode.NCF,
                        new BigDecimal("150.00"), "Positive.", AvailabilityStatus.AVAILABLE, SRC)},
                new BigDecimal("79.26"), FhsStatus.ASSESSED, "MRV-1.0", "SRV-1.0",
                "2026-12-08T04:00:00", SRC);
    }

    private static AssessmentSnapshot candidate(String purpose) {
        RelevantValues.SpendingEvidence spending = new RelevantValues.SpendingEvidence(
                metric(IndicatorCode.ETIR, "63.50"), ctx(IndicatorCode.SPENDING_TREND));
        RelevantValues.BudgetEvidence budget = new RelevantValues.BudgetEvidence(
                metric(IndicatorCode.BUR, "95.00"), metric(IndicatorCode.BOF, "20.00"));
        RelevantValues.SavingsEvidence savings = new RelevantValues.SavingsEvidence(
                metric(IndicatorCode.ESC, "6.0"),
                new ContextualEvidence(IndicatorCode.ESA, new BigDecimal("80.00"), "Savings.",
                        AvailabilityStatus.AVAILABLE, SRC),
                new BigDecimal("800.00"), AvailabilityStatus.AVAILABLE);
        RelevantValues.DebtEvidence debt = new RelevantValues.DebtEvidence(
                metric(IndicatorCode.DCRI, "15.00"), metric(IndicatorCode.PAS, "80"),
                metric(IndicatorCode.ODTI, "10.00"),
                new MnriResult(new BigDecimal("1500.00"), AvailabilityStatus.AVAILABLE, 4,
                        "none", SRC));
        RelevantValues.StabilityEvidence stability = new RelevantValues.StabilityEvidence(
                new ContextualEvidence(IndicatorCode.NCF, new BigDecimal("150.00"), "Positive.",
                        AvailabilityStatus.AVAILABLE, SRC),
                new ContextualEvidence(IndicatorCode.ABC, new BigDecimal("3.0"), "Three.",
                        AvailabilityStatus.AVAILABLE, SRC));
        return new AssessmentSnapshot("CANDIDATE-PENDING", AssessmentSnapshot.RECORD_TYPE_ASSESSMENT,
                new String[] {"SUM-001"}, "2026-12-08T04:00:00",
                new RelevantValues(spending, budget, savings, debt, stability), PERIOD,
                "MRV-1.0", "CURRENT", SRC, purpose, "PLACEHOLDER");
    }
}
