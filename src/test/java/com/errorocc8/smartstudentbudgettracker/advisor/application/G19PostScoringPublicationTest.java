package com.errorocc8.smartstudentbudgettracker.advisor.application;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentDomainResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.ContextualEvidence;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.IndicatorResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MetricResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.AssessmentSnapshot;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.PersistedAssessmentRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.RelevantValues;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.repository.AssessmentHistoryRepository;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.repository.AssessmentSnapshotRepository;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.repository.AssessmentTransactionCoordinator;

/**
 * G-19(b) post-scoring publication boundary tests (WP08-02-COMBINED-01 §3).
 * Verifies the publication validation surface and the C-4 fail-closed gate
 * on {@link AssessmentPersistenceStartupService#publishAssessment}; the
 * full successful-creation WAL transaction behaviour is covered by the
 * accepted WP04 coordinator tests with a wired IdCounterManager.
 */
class G19PostScoringPublicationTest {

    @TempDir
    Path tempDir;

    // ---------- fixtures ----------

    private static final SourceReference[] ONE_SOURCE =
            {new SourceReference("SUM-001", "F1", "CURRENT")};

    private static FinancialAssessmentResult completeResult() {
        AssessmentDomainResult[] domains = {
            domain(DomainCode.SPENDING, "37.04",
                IndicatorResult.ofCalibrated(metric(IndicatorCode.ETIR, "63.50"),
                    new BigDecimal("37.04"), null),
                IndicatorResult.ofContext(context(IndicatorCode.SPENDING_TREND))),
            domain(DomainCode.BUDGET, "90.00",
                IndicatorResult.ofCalibrated(metric(IndicatorCode.BUR, "95.00"),
                    new BigDecimal("90.00"), null),
                IndicatorResult.ofCalibrated(metric(IndicatorCode.BOF, "20.00"),
                    new BigDecimal("85.00"), null)),
            domain(DomainCode.SAVINGS, "100",
                IndicatorResult.ofCalibrated(metric(IndicatorCode.ESC, "6.0"),
                    new BigDecimal("100"), null),
                IndicatorResult.ofContext(context(IndicatorCode.ESA))),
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
                        new BigDecimal("150.00"), "Positive net cash flow.",
                        AvailabilityStatus.AVAILABLE, ONE_SOURCE)},
                new BigDecimal("79.26"), FhsStatus.ASSESSED, "M-1.0", "S-1.0",
                "2026-12-08T00:00:00", ONE_SOURCE);
    }

    private static MetricResult metric(IndicatorCode indicator, String value) {
        return new MetricResult(indicator, new BigDecimal(value),
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
    }

    private static ContextualEvidence context(IndicatorCode indicator) {
        return new ContextualEvidence(indicator, null, "Context description.",
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
    }

    private static AssessmentDomainResult domain(DomainCode code, String score,
            IndicatorResult... indicators) {
        return new AssessmentDomainResult(code, indicators, new BigDecimal(score),
                DomainStatus.ASSESSED, "coverage", null);
    }

    private static RelevantValues relevantValues() {
        MetricResult etir = new MetricResult(IndicatorCode.ETIR, new BigDecimal("63.50"),
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        ContextualEvidence trend = new ContextualEvidence(IndicatorCode.SPENDING_TREND,
                null, "Spending stable.", AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        RelevantValues.SpendingEvidence spending = new RelevantValues.SpendingEvidence(etir, trend);
        MetricResult bur = new MetricResult(IndicatorCode.BUR, new BigDecimal("95.00"),
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        MetricResult bof = new MetricResult(IndicatorCode.BOF, new BigDecimal("20.00"),
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        RelevantValues.BudgetEvidence budget = new RelevantValues.BudgetEvidence(bur, bof);
        MetricResult esc = new MetricResult(IndicatorCode.ESC, new BigDecimal("6.0"),
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        ContextualEvidence esa = new ContextualEvidence(IndicatorCode.ESA,
                new BigDecimal("80.00"), "Savings at 80%.", AvailabilityStatus.AVAILABLE,
                ONE_SOURCE);
        RelevantValues.SavingsEvidence savings = new RelevantValues.SavingsEvidence(esc, esa,
                new BigDecimal("800.00"), AvailabilityStatus.AVAILABLE);
        MetricResult dcri = new MetricResult(IndicatorCode.DCRI, new BigDecimal("15.00"),
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        MetricResult pas = new MetricResult(IndicatorCode.PAS, new BigDecimal("80"),
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        MetricResult odti = new MetricResult(IndicatorCode.ODTI, new BigDecimal("10.00"),
                AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MnriResult mnri =
                new com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                        .MnriResult(new BigDecimal("1500.00"),
                        AvailabilityStatus.AVAILABLE, 4, "none", ONE_SOURCE);
        RelevantValues.DebtEvidence debt = new RelevantValues.DebtEvidence(dcri, pas, odti, mnri);
        ContextualEvidence ncf = new ContextualEvidence(IndicatorCode.NCF,
                new BigDecimal("150.00"), "Positive.", AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        ContextualEvidence abc = new ContextualEvidence(IndicatorCode.ABC,
                new BigDecimal("3.0"), "Three months.", AvailabilityStatus.AVAILABLE, ONE_SOURCE);
        RelevantValues.StabilityEvidence stability =
                new RelevantValues.StabilityEvidence(ncf, abc);
        return new RelevantValues(spending, budget, savings, debt, stability);
    }

    private AssessmentSnapshot candidateSnapshot(String assessmentPlaceholder) {
        return new AssessmentSnapshot("CANDIDATE-PENDING", AssessmentSnapshot.RECORD_TYPE_ASSESSMENT,
                new String[] {"SUM-001"}, "2026-12-08T00:00:00", relevantValues(),
                new com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence
                        .DataPeriod(java.time.YearMonth.of(2026, 12),
                        java.time.YearMonth.of(2026, 12)),
                "M-1.0", "CURRENT", ONE_SOURCE, "Post-scoring publication test",
                assessmentPlaceholder);
    }

    private AssessmentPersistenceStartupService service() {
        return new AssessmentPersistenceStartupService(tempDir);
    }

    // ---------- G-19(b) tests ----------

    @Test
    void publicationRejectsIncompleteAssessment() {
        AssessmentPersistenceStartupService svc = service();
        svc.recoverAndPublishOnStartup();
        // A result whose overall FHS was NOT produced is an incomplete
        // assessment: it must never be published as a successful snapshot.
        // All four domains present but INSUFFICIENT_DATA → NOT_PRODUCED FHS:
        // a structurally valid yet incomplete assessment that must never be
        // published as a successful snapshot. INSUFFICIENT_DATA domains
        // permit exclusion-only indicator results (no scores).
        IndicatorResult[] spendingOnly = {
            IndicatorResult.ofCalibrated(metric(IndicatorCode.ETIR, "63.50"), null,
                "Required evidence missing."),
            IndicatorResult.ofContext(context(IndicatorCode.SPENDING_TREND))
        };
        // Full defined indicator sets per domain (SPENDING/BUDGET/SAVINGS = 2,
        // DEBT = 3), all exclusion-only because the evidence is insufficient.
        IndicatorResult[] budgetOnly = {
            IndicatorResult.ofCalibrated(metric(IndicatorCode.BUR, "95.00"), null,
                "Required evidence missing."),
            IndicatorResult.ofCalibrated(metric(IndicatorCode.BOF, "20.00"), null,
                "Required evidence missing.")
        };
        IndicatorResult[] savingsOnly = {
            IndicatorResult.ofCalibrated(metric(IndicatorCode.ESC, "6.0"), null,
                "Required evidence missing."),
            IndicatorResult.ofContext(context(IndicatorCode.ESA))
        };
        IndicatorResult[] debtOnly = {
            IndicatorResult.ofCalibrated(metric(IndicatorCode.DCRI, "15"), null,
                "Required evidence missing."),
            IndicatorResult.ofCalibrated(metric(IndicatorCode.PAS, "80"), null,
                "Required evidence missing."),
            IndicatorResult.ofCalibrated(metric(IndicatorCode.ODTI, "10.00"), null,
                "Required evidence missing.")
        };
        AssessmentDomainResult[] insufficientDomains = {
            new AssessmentDomainResult(DomainCode.SPENDING, spendingOnly, null,
                DomainStatus.INSUFFICIENT_DATA, "coverage",
                new String[] {"Required evidence missing.",
                    "Required evidence missing."}),
            new AssessmentDomainResult(DomainCode.BUDGET, budgetOnly, null,
                DomainStatus.INSUFFICIENT_DATA, "coverage",
                new String[] {"Required evidence missing.",
                    "Required evidence missing."}),
            new AssessmentDomainResult(DomainCode.SAVINGS, savingsOnly, null,
                DomainStatus.INSUFFICIENT_DATA, "coverage",
                new String[] {"Required evidence missing.",
                    "Required evidence missing."}),
            new AssessmentDomainResult(DomainCode.DEBT, debtOnly, null,
                DomainStatus.INSUFFICIENT_DATA, "coverage",
                new String[] {"Required evidence missing.",
                    "Required evidence missing.",
                    "Required evidence missing."})
        };
        FinancialAssessmentResult incomplete = new FinancialAssessmentResult(
                insufficientDomains, new ContextualEvidence[0], null,
                FhsStatus.NOT_PRODUCED, "M-1.0", "S-1.0", "2026-12-08T00:00:00",
                ONE_SOURCE);
        IllegalArgumentException rejected = assertThrows(IllegalArgumentException.class,
                () -> svc.publishAssessment(incomplete, candidateSnapshot("PLACEHOLDER"),
                        null));
        assertTrue(rejected.getMessage().contains("never published"),
                "rejection discloses the incomplete-assessment rule");
    }

    @Test
    void publicationRequiresStartupRecoveryFirst() {
        AssessmentPersistenceStartupService svc = service();
        com.errorocc8.smartstudentbudgettracker.advisor.exception.StateIntegrityException
                rejected = assertThrows(
                com.errorocc8.smartstudentbudgettracker.advisor.exception
                        .StateIntegrityException.class,
                () -> svc.publishAssessment(completeResult(),
                        candidateSnapshot("PLACEHOLDER"), null));
        assertTrue(rejected.getMessage().contains("recovery"),
                "publication before recovery is rejected");
    }

    @Test
    void publicationFailsClosedWhenC4Unresolved() {
        AssessmentPersistenceStartupService svc = service();
        svc.recoverAndPublishOnStartup();
        // The recovery-only coordinator has no IdCounterManager: allocation
        // is C-4-gated and creation fails closed before any WAL write.
        IllegalStateException blocked = assertThrows(IllegalStateException.class,
                () -> svc.publishAssessment(completeResult(),
                        candidateSnapshot("PLACEHOLDER"), "C-4 blocked"));
        assertTrue(blocked.getMessage().contains("C-4"),
                "the C-4 gate is disclosed verbatim");
        // No destination files were created and nothing was published.
        assertEquals(0, svc.getPublishedAssessmentCount());
        assertTrue(!java.nio.file.Files.exists(svc.getHistoryFile()),
                "no history file written by the blocked publication");
    }

    @Test
    void successfulPublicationPersistsAndReloadsWhenIdManagerWired() throws Exception {
        // C-4-resolved variant: a coordinator wired with a test IdCounterManager
        // proves the full publication path (validation → WAL transaction →
        // destination persistence → in-memory publication → reload).
        AssessmentHistoryRepository history = new AssessmentHistoryRepository(
                tempDir.resolve("f3_assessments.txt"), 16);
        AssessmentSnapshotRepository snapshots = new AssessmentSnapshotRepository(
                tempDir.resolve("f3_assessment_snapshots.txt"), 16);
        com.errorocc8.smartstudentbudgettracker.advisor.storage.wal.WriteAheadJournal journal =
                new com.errorocc8.smartstudentbudgettracker.advisor.storage.wal
                        .WriteAheadJournal(tempDir.resolve("f3_assessment_journal.txt"),
                        tempDir.resolve("f3_assessment_journal.txt.lock"));
        com.errorocc8.smartstudentbudgettracker.advisor.storage.id.IdCounterManager ids =
                new com.errorocc8.smartstudentbudgettracker.advisor.storage.id
                        .IdCounterManager(tempDir.resolve("id_counters.txt"),
                        tempDir.resolve("id_counters.txt.lock"));
        ids.register("F3_ASSESSMENT", "F3ASM", 6);
        ids.register("F3_SNAPSHOT", "F3SNP", 6);
        try {
            InstallationState.write(tempDir.resolve("id_counters.txt"),
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        AssessmentTransactionCoordinator coordinator = new AssessmentTransactionCoordinator(
                history, snapshots, journal, ids);

        PersistedAssessmentRecord record = coordinator.createAssessment(
                completeResult(), candidateSnapshot("PLACEHOLDER"),
                "Post-scoring publication");
        assertNotNull(record.getAssessmentId());
        assertTrue(record.getAssessmentId().startsWith("F3ASM-"));
        assertTrue(record.getSnapshotId().startsWith("F3SNP-"));

        // Reload through a fresh startup service over the same files.
        AssessmentPersistenceStartupService reloader = new AssessmentPersistenceStartupService(
                tempDir.resolve("f3_assessments.txt"),
                tempDir.resolve("f3_assessment_snapshots.txt"),
                tempDir.resolve("f3_assessment_journal.txt"),
                tempDir.resolve("f3_assessment_journal.txt.lock"));
        reloader.recoverAndPublishOnStartup();
        assertEquals(1, reloader.getPublishedAssessmentCount());
        PersistedAssessmentRecord reloaded =
                reloader.findPublishedAssessmentById(record.getAssessmentId());
        assertNotNull(reloaded, "published assessment reloads by AssessmentID");
        assertEquals(record.getSnapshotId(), reloaded.getSnapshotId());
        assertEquals(FhsStatus.ASSESSED, reloaded.getResult().getFhsStatus());
        assertEquals(1, reloader.getPublishedSnapshotCount(),
                "snapshot published 1:1 with the assessment");
    }
}
