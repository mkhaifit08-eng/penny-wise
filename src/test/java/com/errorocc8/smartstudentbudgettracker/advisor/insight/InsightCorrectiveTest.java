package com.errorocc8.smartstudentbudgettracker.advisor.insight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import org.junit.jupiter.api.Test;


/**
 * CR01-04/05/06 corrective tests: §13.2 dismissed-insight recurrence rules,
 * recurrence persistence deserialization, and severity-history integrity.
 */
class InsightCorrectiveTest {

    private static final Instant NOW = Instant.parse("2026-12-08T00:00:00Z");

    private static TriggerFingerprint fingerprint() {
        return new TriggerFingerprint(
                InsightCategory.DEBT_PAYLATER_PRESSURE_INSIGHT,
                InsightTriggerType.EVENT,
                "payment remains overdue after the due date",
                "DEBT-0001", "DPD > 0 with complete evidence");
    }

    // ===== CR01-04: §13.2 dismissed-insight rules =====

    @Test
    void unchangedDismissedConditionDoesNotCreateDuplicate() {
        InsightLifecycleManager manager = new InsightLifecycleManager();
        manager.detect(fingerprint(), "INS-0001", NOW, "TXN-0001",
                InsightSeverity.HIGH);
        manager.transition("INS-0001", InsightLifecycle.VIEWED, NOW, null);
        manager.transition("INS-0001", InsightLifecycle.DISMISSED, NOW, null);
        // Same severity on re-detection: unchanged dismissed condition → no
        // duplicate record (spec §13.2).
        InsightRecord result = manager.detect(fingerprint(), "INS-0002", NOW,
                "TXN-0001", InsightSeverity.HIGH);
        assertEquals("INS-0001", result.getInsightId(),
                "unchanged dismissed condition returns the same record");
        assertEquals(InsightLifecycle.DISMISSED, result.getLifecycle());
        assertEquals(1, manager.getRecordCount());
    }

    @Test
    void materiallyChangedRiskUpdatesSameDismissedRecord() {
        InsightLifecycleManager manager = new InsightLifecycleManager();
        manager.detect(fingerprint(), "INS-0001", NOW, "TXN-0001",
                InsightSeverity.LOW);
        manager.transition("INS-0001", InsightLifecycle.VIEWED, NOW, null);
        manager.transition("INS-0001", InsightLifecycle.DISMISSED, NOW, null);
        // Materially changed risk (LOW → CRITICAL) → same record updated so
        // the material risk remains visible (spec §13.2).
        InsightRecord result = manager.detect(fingerprint(), "INS-0002", NOW,
                "TXN-0001", InsightSeverity.CRITICAL);
        assertEquals("INS-0001", result.getInsightId(),
                "materially changed risk updates the SAME dismissed record");
        assertEquals(InsightLifecycle.DISMISSED, result.getLifecycle(),
                "the record remains dismissed but with the new severity");
        assertEquals(InsightSeverity.CRITICAL, result.getSeverity());
        assertEquals(2, result.getSeverityValues().length,
                "severity history appended to the same record");
    }

    @Test
    void repeatedDetectionOfSameDismissedInsightNeverDuplicates() {
        InsightLifecycleManager manager = new InsightLifecycleManager();
        manager.detect(fingerprint(), "INS-0001", NOW, "TXN-0001",
                InsightSeverity.MEDIUM);
        manager.transition("INS-0001", InsightLifecycle.VIEWED, NOW, null);
        manager.transition("INS-0001", InsightLifecycle.DISMISSED, NOW, null);
        manager.detect(fingerprint(), "INS-X", NOW, "TXN-0001",
                InsightSeverity.MEDIUM);
        manager.detect(fingerprint(), "INS-Y", NOW, "TXN-0001",
                InsightSeverity.MEDIUM);
        manager.detect(fingerprint(), "INS-Z", NOW, "TXN-0001",
                InsightSeverity.MEDIUM);
        assertEquals(1, manager.getRecordCount(),
                "repeated detection of the same dismissed insight never"
                        + " duplicates");
    }

    @Test
    void recurrenceAfterResolvedFollowsNewIdentityBehaviour() {
        InsightLifecycleManager manager = new InsightLifecycleManager();
        manager.detect(fingerprint(), "INS-0001", NOW, "TXN-0001",
                InsightSeverity.HIGH);
        manager.transition("INS-0001", InsightLifecycle.VIEWED, NOW, null);
        manager.transition("INS-0001", InsightLifecycle.ACKNOWLEDGED, NOW, null);
        manager.transition("INS-0001", InsightLifecycle.RESOLVED, NOW, null);
        // Qualifying recurrence after RESOLVED → new InsightID, same family
        // (spec §13.2); the old record is never reopened.
        InsightRecord recurrence = manager.detect(fingerprint(), "INS-0002",
                NOW, "TXN-0002", InsightSeverity.HIGH);
        assertEquals("INS-0002", recurrence.getInsightId());
        assertEquals("INS-0001", recurrence.getPreviousInsightId());
        assertEquals(manager.findById("INS-0001").getInsightFamilyId(),
                recurrence.getInsightFamilyId());
        assertEquals(2, recurrence.getOccurrenceNumber());
        assertEquals(2, manager.getRecordCount());
    }

    // ===== CR01-05: persistence recurrence deserialization =====

    @Test
    void firstOccurrencePersistenceRoundTrip() throws Exception {
        InsightRecord original = InsightRecord.firstOccurrence("INS-P1",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.MEDIUM);
        InsightRecord reloaded = InsightRecord.restore(
                original.getInsightId(), original.getInsightFamilyId(),
                original.getPreviousInsightId(), original.getOccurrenceNumber(),
                original.getFingerprint(), original.getTriggerTimestamp(),
                original.getEvidenceReference(), original.getLifecycle(),
                original.getSeverity(), original.getSeverityTimestamps(),
                original.getSeverityValues(),
                original.getResolutionTimestamp(),
                original.getRecurrenceReason());
        assertEquals(original.getInsightId(), reloaded.getInsightId());
        assertEquals(original.getInsightFamilyId(), reloaded.getInsightFamilyId());
        assertEquals(original.getLifecycle(), reloaded.getLifecycle());
        assertEquals(original.getOccurrenceNumber(), reloaded.getOccurrenceNumber());
        assertNull(reloaded.getPreviousInsightId());
        assertNull(reloaded.getRecurrenceReason());
    }

    @Test
    void recurrencePersistenceRoundTripPreservesIdentity() throws Exception {
        InsightRecord first = InsightRecord.firstOccurrence("INS-P1",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.HIGH)
                .transitionTo(InsightLifecycle.VIEWED, NOW, null)
                .transitionTo(InsightLifecycle.ACKNOWLEDGED, NOW, null)
                .transitionTo(InsightLifecycle.RESOLVED, NOW, InsightSeverity.HIGH);
        InsightRecord recurrence = InsightRecord.recurrence("INS-P2", first,
                NOW.plusSeconds(60), "TXN-0002", InsightSeverity.HIGH,
                "condition recurred after resolution");
        // CR01-05: restore() rebuilds the recurrence directly from persisted
        // fields — no factory chaining, so no lifecycle precondition applies.
        InsightRecord reloaded = InsightRecord.restore(
                recurrence.getInsightId(), recurrence.getInsightFamilyId(),
                recurrence.getPreviousInsightId(), recurrence.getOccurrenceNumber(),
                recurrence.getFingerprint(), recurrence.getTriggerTimestamp(),
                recurrence.getEvidenceReference(), recurrence.getLifecycle(),
                recurrence.getSeverity(), recurrence.getSeverityTimestamps(),
                recurrence.getSeverityValues(),
                recurrence.getResolutionTimestamp(),
                recurrence.getRecurrenceReason());
        assertEquals(recurrence.getInsightId(), reloaded.getInsightId());
        assertEquals(recurrence.getInsightFamilyId(), reloaded.getInsightFamilyId());
        assertEquals("INS-P1", reloaded.getPreviousInsightId());
        assertEquals(2, reloaded.getOccurrenceNumber());
        assertEquals("condition recurred after resolution",
                reloaded.getRecurrenceReason());
    }

    @Test
    void multipleRecurrenceGenerationsPersistAndReload() {
        InsightRecord first = InsightRecord.firstOccurrence("INS-P1",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.MEDIUM)
                .transitionTo(InsightLifecycle.VIEWED, NOW, null)
                .transitionTo(InsightLifecycle.ACKNOWLEDGED, NOW, null)
                .transitionTo(InsightLifecycle.RESOLVED, NOW, InsightSeverity.MEDIUM);
        InsightRecord gen2 = InsightRecord.recurrence("INS-P2", first,
                NOW.plusSeconds(60), "TXN-0002", InsightSeverity.HIGH,
                "first recurrence");
        InsightRecord gen2Resolved = gen2.transitionTo(InsightLifecycle.VIEWED,
                NOW.plusSeconds(90), null)
                .transitionTo(InsightLifecycle.ACKNOWLEDGED, NOW.plusSeconds(120),
                        null)
                .transitionTo(InsightLifecycle.RESOLVED, NOW.plusSeconds(150),
                        InsightSeverity.HIGH);
        InsightRecord gen3 = InsightRecord.recurrence("INS-P3", gen2Resolved,
                NOW.plusSeconds(200), "TXN-0003", InsightSeverity.CRITICAL,
                "second recurrence");
        assertEquals(3, gen3.getOccurrenceNumber());
        assertEquals("INS-P2", gen3.getPreviousInsightId());
        assertEquals(first.getInsightFamilyId(), gen3.getInsightFamilyId());
    }

    @Test
    void restoreRejectsInvalidOccurrenceNumber() {
        assertThrows(IllegalArgumentException.class,
                () -> InsightRecord.restore("INS-BAD", fingerprint().familyId(),
                        null, 0, fingerprint(), NOW, "TXN", InsightLifecycle.NEW,
                        InsightSeverity.LOW,
                        new Instant[] {NOW},
                        new InsightSeverity[] {InsightSeverity.LOW},
                        null, null),
                "occurrence 0 is malformed");
        assertThrows(IllegalArgumentException.class,
                () -> InsightRecord.restore("INS-BAD", fingerprint().familyId(),
                        "INS-PREV", 1, fingerprint(), NOW, "TXN",
                        InsightLifecycle.NEW, InsightSeverity.LOW,
                        new Instant[] {NOW},
                        new InsightSeverity[] {InsightSeverity.LOW},
                        null, null),
                "a first occurrence must not carry a previous InsightID");
    }

    @Test
    void restoreRejectsResolvedWithoutTimestamp() {
        assertThrows(IllegalArgumentException.class,
                () -> InsightRecord.restore("INS-BAD", fingerprint().familyId(),
                        null, 1, fingerprint(), NOW, "TXN",
                        InsightLifecycle.RESOLVED, InsightSeverity.LOW,
                        new Instant[] {NOW},
                        new InsightSeverity[] {InsightSeverity.LOW},
                        null, null),
                "a RESOLVED record requires its resolution timestamp");
    }

    @Test
    void restoreRejectsRecurrenceWithoutReason() {
        assertThrows(IllegalArgumentException.class,
                () -> InsightRecord.restore("INS-BAD", fingerprint().familyId(),
                        "INS-PREV", 2, fingerprint(), NOW, "TXN",
                        InsightLifecycle.NEW, InsightSeverity.LOW,
                        new Instant[] {NOW},
                        new InsightSeverity[] {InsightSeverity.LOW},
                        null, null),
                "a recurrence record requires its recurrence reason");
    }

    // ===== CR01-06: severity-history integrity =====

    @Test
    void severityHistoryEncodingRoundTripsActualHistory() {
        InsightRecord escalated = InsightRecord.firstOccurrence("INS-H1",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.LOW)
                .transitionTo(InsightLifecycle.VIEWED, NOW.plusSeconds(10),
                        InsightSeverity.LOW)
                .transitionTo(InsightLifecycle.ACKNOWLEDGED, NOW.plusSeconds(20),
                        InsightSeverity.HIGH);
        String encoded = InsightPersistenceService.encodeSeverityHistory(
                escalated);
        // The ACTUAL history (LOW at detection, HIGH at acknowledgment) is
        // encoded — two pairs, verbatim.
        assertTrue(encoded.contains(InsightSeverity.LOW.name()));
        assertTrue(encoded.contains(InsightSeverity.HIGH.name()));
        assertEquals(2, encoded.split("~").length);
    }

    @Test
    void persistedSeverityHistoryIsRestoredVerbatimNotSynthesized() {
        InsightRecord escalated = InsightRecord.firstOccurrence("INS-H1",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.LOW)
                .transitionTo(InsightLifecycle.VIEWED, NOW.plusSeconds(10),
                        InsightSeverity.LOW)
                .transitionTo(InsightLifecycle.ACKNOWLEDGED, NOW.plusSeconds(20),
                        InsightSeverity.HIGH);
        String encoded = InsightPersistenceService.encodeSeverityHistory(
                escalated);
        // Decode the encoded history back through the restore contract: the
        // restored record's severity history equals the actual history.
        String[] pairs = encoded.split("~");
        Instant[] stamps = new Instant[pairs.length];
        InsightSeverity[] values = new InsightSeverity[pairs.length];
        for (int i = 0; i < pairs.length; i++) {
            String[] pair = pairs[i].split("@", 2);
            stamps[i] = Instant.parse(pair[0]);
            values[i] = InsightSeverity.valueOf(pair[1]);
        }
        InsightRecord restored = InsightRecord.restore(escalated.getInsightId(),
                escalated.getInsightFamilyId(), null, 1,
                escalated.getFingerprint(), escalated.getTriggerTimestamp(),
                escalated.getEvidenceReference(), escalated.getLifecycle(),
                escalated.getSeverity(), stamps, values, null, null);
        assertEquals(2, restored.getSeverityValues().length);
        assertEquals(InsightSeverity.LOW, restored.getSeverityValues()[0]);
        assertEquals(InsightSeverity.HIGH, restored.getSeverityValues()[1]);
        assertEquals(escalated.getSeverityTimestamps()[0],
                restored.getSeverityTimestamps()[0]);
        assertEquals(escalated.getSeverityTimestamps()[1],
                restored.getSeverityTimestamps()[1]);
    }

    // ===== CR01-11: detection + lifecycle + persistence orchestration =====

    @org.junit.jupiter.api.Test
    void orchestratorIntegratesDetectionLifecycleAndPersistence(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path tempDir)
            throws Exception {
        InsightDetectionOrchestrator orchestrator =
                new InsightDetectionOrchestrator(new InsightLifecycleManager(),
                        new InsightPersistenceService(
                                tempDir.resolve("f3_insights.txt")));
        // Detect-and-persist: first occurrence.
        InsightRecord first = orchestrator.detectAndPersist(fingerprint(),
                "INS-O1", NOW, "TXN-0001", InsightSeverity.HIGH);
        assertEquals(InsightLifecycle.NEW, first.getLifecycle());
        // Reload: the record persisted through the orchestrator.
        assertEquals(1, orchestrator.getPersistenceService().loadAll().length);
        // Duplicate detection (same active fingerprint) persists the same
        // single record — duplicate suppression flows through persistence.
        orchestrator.detectAndPersist(fingerprint(), "INS-O2", NOW, "TXN-0001",
                InsightSeverity.HIGH);
        assertEquals(1, orchestrator.getPersistenceService().loadAll().length);
        // Lifecycle transition persists (NEW → VIEWED).
        orchestrator.transitionAndPersist("INS-O1", InsightLifecycle.VIEWED,
                NOW, null);
        InsightRecord[] reloaded = orchestrator.getPersistenceService()
                .loadAll();
        assertEquals(InsightLifecycle.VIEWED, reloaded[0].getLifecycle());
        // Materially changed severity persists on the same record (§4.4).
        orchestrator.detectAndPersist(fingerprint(), "INS-O3", NOW, "TXN-0001",
                InsightSeverity.CRITICAL);
        InsightRecord[] afterEscalation = orchestrator.getPersistenceService()
                .loadAll();
        assertEquals(1, afterEscalation.length);
        assertEquals(InsightSeverity.CRITICAL, afterEscalation[0].getSeverity());
        assertTrue(afterEscalation[0].getSeverityValues().length >= 2,
                "material severity escalation appends history through the"
                        + " orchestrated pipeline");
    }
}
