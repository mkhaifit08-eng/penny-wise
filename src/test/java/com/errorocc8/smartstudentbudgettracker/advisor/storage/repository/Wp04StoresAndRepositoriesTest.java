package com.errorocc8.smartstudentbudgettracker.advisor.storage.repository;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.AssessmentSnapshot;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.PersistedAssessmentRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.Wp04Fixtures;

/**
 * WP04-03B/03C tests: snapshot store behaviour, repository round trips
 * (nested serialisation), field-count/array-count rejection, BigDecimal
 * scale preservation, headers, missing files, corrupted-data preservation.
 */
class Wp04StoresAndRepositoriesTest {

    @TempDir
    Path tempDir;

    // ---------- AssessmentSnapshotStore ----------

    @Test
    void snapshotStoreAppendsLooksUpGrowsAndReplaces() {
        com.errorocc8.smartstudentbudgettracker.advisor.storage.array.AssessmentSnapshotStore
                store =
                new com.errorocc8.smartstudentbudgettracker.advisor.storage.array.AssessmentSnapshotStore(
                        1);
        AssessmentSnapshot first = Wp04Fixtures.makeSnapshot("SNAP-1", "ASM-1");
        AssessmentSnapshot second = Wp04Fixtures.makeSnapshot("SNAP-2", "ASM-2");
        store.append(first);
        store.append(second); // triggers growth
        assertEquals(2, store.size());
        assertArrayEquals(new AssessmentSnapshot[] {first, second}, store.getAll());
        assertEquals(1, store.indexOfSnapshotId("SNAP-2"));
        assertEquals(0, store.indexOfSnapshotId("SNAP-1"));
        assertNull(store.findBySnapshotId("SNAP-99"));

        AssessmentSnapshot replacement = first.withUpdatedSourceStatuses("SOURCE_MODIFIED",
                new SourceReference[] {Wp04Fixtures.source("SUM-001", "SOURCE_MODIFIED")});
        store.replace(0, replacement);
        assertEquals("SOURCE_MODIFIED",
                store.findBySnapshotId("SNAP-1").getAggregateSourceStatus());
        // Replacement must keep the same SnapshotID.
        assertThrows(IllegalArgumentException.class,
                () -> store.replace(0, second));
    }

    @Test
    void snapshotStoreRejectsNullsAndBadIndices() {
        com.errorocc8.smartstudentbudgettracker.advisor.storage.array.AssessmentSnapshotStore
                store =
                new com.errorocc8.smartstudentbudgettracker.advisor.storage.array.AssessmentSnapshotStore(
                        2);
        assertThrows(IllegalArgumentException.class, () -> store.append(null));
        assertThrows(IndexOutOfBoundsException.class, () -> store.get(0));
        store.append(Wp04Fixtures.makeSnapshot("SNAP-1", "ASM-1"));
        assertThrows(IndexOutOfBoundsException.class, () -> store.replace(1,
                Wp04Fixtures.makeSnapshot("SNAP-1", "ASM-1")));
    }

    // ---------- AssessmentHistoryRepository round trip ----------

    @Test
    void historyRepositoryRoundTripsRecordWithNestedSerialization() throws IOException,
            PersistenceFormatException {
        Path file = tempDir.resolve("f3_assessments.txt");
        AssessmentHistoryRepository repository = new AssessmentHistoryRepository(file, 4);
        PersistedAssessmentRecord record =
                new PersistedAssessmentRecord("ASM-000001", "SNAP-000001",
                        Wp04Fixtures.makeResult());
        String encoded = repository.encodeRecord(record);
        PersistedAssessmentRecord decoded = repository.decodeRecord(encoded);
        assertEquals(record.getAssessmentId(), decoded.getAssessmentId());
        assertEquals(record.getSnapshotId(), decoded.getSnapshotId());
        assertEquals(record.getResult().getGeneratedAt(),
                decoded.getResult().getGeneratedAt());
        assertEquals(record.getResult().getFhsValue(), decoded.getResult().getFhsValue());
        assertEquals(record.getResult().getFhsStatus(), decoded.getResult().getFhsStatus());
        assertEquals(record.getResult().getMetricRuleVersion(),
                decoded.getResult().getMetricRuleVersion());
        assertEquals(record.getResult().getScoringRuleVersion(),
                decoded.getResult().getScoringRuleVersion());
        // AssessmentDomainResult has no value equals(); compare field-wise.
        for (int i = 0; i < record.getResult().getDomains().length; i++) {
            assertEquals(record.getResult().getDomains()[i].getDomain(),
                    decoded.getResult().getDomains()[i].getDomain());
            assertEquals(record.getResult().getDomains()[i].getStatus(),
                    decoded.getResult().getDomains()[i].getStatus());
            assertEquals(record.getResult().getDomains()[i].getDomainScore(),
                    decoded.getResult().getDomains()[i].getDomainScore());
            assertEquals(record.getResult().getDomains()[i].getCoverageDisplay(),
                    decoded.getResult().getDomains()[i].getCoverageDisplay());
            assertEquals(record.getResult().getDomains()[i].getIndicatorCount(),
                    decoded.getResult().getDomains()[i].getIndicatorCount());
        }
        // BigDecimal scale is preserved through the round trip (D-4).
        assertEquals(new BigDecimal("37.04").scale(),
                decoded.getResult().getFhsValue().scale());
    }

    @Test
    void historyRepositoryRejectsWrongFieldCounts() {
        AssessmentHistoryRepository repository =
                new AssessmentHistoryRepository(tempDir.resolve("a.txt"), 2);
        assertThrows(PersistenceFormatException.class,
                () -> repository.decodeRecord("only|five|fields|here|x|y|z"));
    }

    @Test
    void historyRepositoryRejectsDuplicateIdsInMemory() {
        AssessmentHistoryRepository repository =
                new AssessmentHistoryRepository(tempDir.resolve("a.txt"), 2);
        repository.append(new PersistedAssessmentRecord("ASM-1", "SNAP-1",
                Wp04Fixtures.makeResult()));
        assertThrows(IllegalArgumentException.class,
                () -> repository.append(new PersistedAssessmentRecord("ASM-1", "SNAP-2",
                        Wp04Fixtures.makeResult())));
        assertThrows(IllegalArgumentException.class,
                () -> repository.append(new PersistedAssessmentRecord("ASM-2", "SNAP-1",
                        Wp04Fixtures.makeResult())));
    }

    @Test
    void historyRepositoryPersistAndReloadRoundTrip() throws IOException,
            PersistenceFormatException {
        Path file = tempDir.resolve("f3_assessments.txt");
        AssessmentHistoryRepository repository = new AssessmentHistoryRepository(file, 2);
        PersistedAssessmentRecord record =
                new PersistedAssessmentRecord("ASM-000001", "SNAP-000001",
                        Wp04Fixtures.makeResult());
        repository.append(record);
        repository.persistAll();

        AssessmentHistoryRepository reloaded = new AssessmentHistoryRepository(file, 2);
        PersistedAssessmentRecord[] candidates = reloaded.loadCandidates();
        assertEquals(1, candidates.length);
        assertEquals("ASM-000001", candidates[0].getAssessmentId());
        assertEquals(Wp04Fixtures.makeResult().getFhsValue(),
                candidates[0].getResult().getFhsValue());
        // Header validated on load.
        assertEquals("#F3_ASSESSMENTS|schemaVersion=1",
                Files.readAllLines(file).get(0));
    }

    @Test
    void historyRepositoryMissingFileIsNotTreatedAsEmptyHistory() {
        AssessmentHistoryRepository repository =
                new AssessmentHistoryRepository(tempDir.resolve("missing.txt"), 2);
        assertThrows(PersistenceFormatException.class, () -> repository.loadCandidates());
    }

    @Test
    void historyRepositoryRejectsUnsupportedSchemaVersion() throws IOException {
        Path file = tempDir.resolve("f3_assessments.txt");
        Files.write(file, ("#F3_ASSESSMENTS|schemaVersion=2\n"
                + "ASM-1|SNAP-1|x\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        AssessmentHistoryRepository repository = new AssessmentHistoryRepository(file, 2);
        assertThrows(PersistenceFormatException.class, () -> repository.loadCandidates());
        // Original corrupted/unsupported data is preserved (never rewritten).
        assertEquals("#F3_ASSESSMENTS|schemaVersion=2", Files.readAllLines(file).get(0));
    }

    // ---------- AssessmentSnapshotRepository round trip ----------

    @Test
    void snapshotRepositoryRoundTripsSnapshotWithRelevantValues() throws IOException,
            PersistenceFormatException {
        Path file = tempDir.resolve("f3_assessment_snapshots.txt");
        AssessmentSnapshotRepository repository = new AssessmentSnapshotRepository(file, 2);
        AssessmentSnapshot snapshot = Wp04Fixtures.makeSnapshot("SNAP-000001", "ASM-000001");
        String encoded = repository.encodeRecord(snapshot);
        AssessmentSnapshot decoded = repository.decodeRecord(encoded);
        assertEquals(snapshot.getSnapshotId(), decoded.getSnapshotId());
        assertEquals(snapshot.getAssessmentId(), decoded.getAssessmentId());
        assertEquals(snapshot.getAggregateSourceStatus(), decoded.getAggregateSourceStatus());
        assertEquals(snapshot.getSourceRecordIdCount(), decoded.getSourceRecordIdCount());
        assertEquals(snapshot.getDataPeriod().getStartPeriod(),
                decoded.getDataPeriod().getStartPeriod());
        assertEquals(snapshot.getDataPeriod().getEndPeriod(),
                decoded.getDataPeriod().getEndPeriod());
        assertEquals(snapshot.getRelevantValues().getSavings().getAverageMonthlyExpenses(),
                decoded.getRelevantValues().getSavings().getAverageMonthlyExpenses());
        assertEquals(
                snapshot.getRelevantValues().getDebt().getMnri().getMonthlyAmount(),
                decoded.getRelevantValues().getDebt().getMnri().getMonthlyAmount());
        assertEquals(
                snapshot.getRelevantValues().getSpending().getEtir().getValue(),
                decoded.getRelevantValues().getSpending().getEtir().getValue());
    }

    @Test
    void snapshotRepositoryPersistAndReloadRoundTrip() throws IOException,
            PersistenceFormatException {
        Path file = tempDir.resolve("f3_assessment_snapshots.txt");
        AssessmentSnapshotRepository repository = new AssessmentSnapshotRepository(file, 2);
        repository.append(Wp04Fixtures.makeSnapshot("SNAP-000001", "ASM-000001"));
        repository.persistAll();
        AssessmentSnapshotRepository reloaded = new AssessmentSnapshotRepository(file, 2);
        AssessmentSnapshot[] candidates = reloaded.loadCandidates();
        assertEquals(1, candidates.length);
        assertEquals("SNAP-000001", candidates[0].getSnapshotId());
        assertEquals("#F3_ASSESSMENT_SNAPSHOTS|schemaVersion=1",
                Files.readAllLines(file).get(0));
    }

    @Test
    void snapshotRepositoryRejectsMalformedEvidenceCount() {
        AssessmentSnapshotRepository repository =
                new AssessmentSnapshotRepository(tempDir.resolve("s.txt"), 2);
        // A valid snapshot line with the evidence count mutated to 4 (structural bound is 5).
        AssessmentSnapshot snapshot = Wp04Fixtures.makeSnapshot("SNAP-1", "ASM-1");
        String encoded = repository.encodeRecord(snapshot);
        // The evidence-group count is the second-to-last top-level field.
        String broken = encoded.replaceFirst("\\|5\\|", "|4|");
        assertThrows(PersistenceFormatException.class, () -> repository.decodeRecord(broken));
    }
}
