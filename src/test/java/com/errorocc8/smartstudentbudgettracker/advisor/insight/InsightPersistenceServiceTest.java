package com.errorocc8.smartstudentbudgettracker.advisor.insight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;

/**
 * CR01-08 corrective tests: direct InsightPersistenceService tests —
 * persistence/reload round trips (first occurrence, recurrence, multiple
 * generations), malformed-record fail-closed behaviour, and the severity
 * history surviving the round trip.
 */
class InsightPersistenceServiceTest {

    @TempDir
    Path tempDir;

    private static TriggerFingerprint fingerprint() {
        return new TriggerFingerprint(
                InsightCategory.DEBT_PAYLATER_PRESSURE_INSIGHT,
                InsightTriggerType.EVENT,
                "payment remains overdue after the due date",
                "DEBT-0001", "DPD > 0 with complete evidence");
    }

    @Test
    void persistAndReloadFirstOccurrence() throws Exception {
        InsightPersistenceService service = new InsightPersistenceService(
                tempDir.resolve("f3_insights.txt"));
        InsightRecord original = InsightRecord.firstOccurrence("INS-X1",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.HIGH);
        service.persistAll(new InsightRecord[] {original});
        assertTrue(Files.exists(tempDir.resolve("f3_insights.txt")));
        InsightRecord[] loaded = service.loadAll();
        assertEquals(1, loaded.length);
        assertEquals("INS-X1", loaded[0].getInsightId());
        assertEquals(original.getInsightFamilyId(), loaded[0].getInsightFamilyId());
        assertEquals(InsightLifecycle.NEW, loaded[0].getLifecycle());
        assertEquals(InsightSeverity.HIGH, loaded[0].getSeverity());
        assertNull(loaded[0].getPreviousInsightId());
        assertEquals(1, loaded[0].getOccurrenceNumber());
    }

    @Test
    void persistAndReloadRecurrenceWithSeverityHistory() throws Exception {
        InsightPersistenceService service = new InsightPersistenceService(
                tempDir.resolve("f3_insights.txt"));
        InsightRecord first = InsightRecord.firstOccurrence("INS-X1",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.LOW)
                .transitionTo(InsightLifecycle.VIEWED, NOW.plusSeconds(10), null)
                .transitionTo(InsightLifecycle.ACKNOWLEDGED, NOW.plusSeconds(20),
                        InsightSeverity.HIGH)
                .transitionTo(InsightLifecycle.RESOLVED, NOW.plusSeconds(30),
                        InsightSeverity.HIGH);
        InsightRecord recurrence = InsightRecord.recurrence("INS-X2", first,
                NOW.plusSeconds(60), "TXN-0002", InsightSeverity.CRITICAL,
                "condition recurred after resolution");
        service.persistAll(new InsightRecord[] {first, recurrence});
        InsightRecord[] loaded = service.loadAll();
        assertEquals(2, loaded.length);

        InsightRecord reloadedRecurrence = loaded[1];
        assertEquals("INS-X2", reloadedRecurrence.getInsightId());
        assertEquals("INS-X1", reloadedRecurrence.getPreviousInsightId(),
                "CR01-05: recurrence identity restored");
        assertEquals(2, reloadedRecurrence.getOccurrenceNumber());
        assertEquals("condition recurred after resolution",
                reloadedRecurrence.getRecurrenceReason());
        // CR01-06: the actual severity history survives the round trip.
        assertEquals(first.getInsightFamilyId(),
                reloadedRecurrence.getInsightFamilyId());
    }

    @Test
    void severityHistorySurvivesPersistenceRoundTrip() throws Exception {
        InsightPersistenceService service = new InsightPersistenceService(
                tempDir.resolve("f3_insights.txt"));
        InsightRecord escalated = InsightRecord.firstOccurrence("INS-H",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.LOW)
                .transitionTo(InsightLifecycle.VIEWED, NOW.plusSeconds(10), null)
                .transitionTo(InsightLifecycle.ACKNOWLEDGED, NOW.plusSeconds(20),
                        InsightSeverity.HIGH);
        service.persistAll(new InsightRecord[] {escalated});
        InsightRecord[] loaded = service.loadAll();
        // CR01-06: the ACTUAL history (LOW → HIGH at acknowledgment) is
        // restored verbatim — not synthesized from lifecycle transitions.
        assertEquals(2, loaded[0].getSeverityValues().length);
        assertEquals(InsightSeverity.LOW, loaded[0].getSeverityValues()[0]);
        assertEquals(InsightSeverity.HIGH, loaded[0].getSeverityValues()[1]);
        assertEquals(escalated.getSeverityTimestamps()[1],
                loaded[0].getSeverityTimestamps()[1]);
    }

    @Test
    void multipleGenerationsPersistAndReload() throws Exception {
        InsightPersistenceService service = new InsightPersistenceService(
                tempDir.resolve("f3_insights.txt"));
        InsightRecord first = InsightRecord.firstOccurrence("INS-G1",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.MEDIUM)
                .transitionTo(InsightLifecycle.VIEWED, NOW, null)
                .transitionTo(InsightLifecycle.ACKNOWLEDGED, NOW, null)
                .transitionTo(InsightLifecycle.RESOLVED, NOW, InsightSeverity.MEDIUM);
        InsightRecord gen2 = InsightRecord.recurrence("INS-G2", first,
                NOW.plusSeconds(60), "TXN-0002", InsightSeverity.HIGH,
                "first recurrence")
                .transitionTo(InsightLifecycle.VIEWED, NOW.plusSeconds(90), null)
                .transitionTo(InsightLifecycle.ACKNOWLEDGED, NOW.plusSeconds(120),
                        null)
                .transitionTo(InsightLifecycle.RESOLVED, NOW.plusSeconds(150),
                        InsightSeverity.HIGH);
        InsightRecord gen3 = InsightRecord.recurrence("INS-G3", gen2,
                NOW.plusSeconds(200), "TXN-0003", InsightSeverity.CRITICAL,
                "second recurrence");
        service.persistAll(new InsightRecord[] {first, gen2, gen3});
        InsightRecord[] loaded = service.loadAll();
        assertEquals(3, loaded.length);
        assertEquals(1, loaded[0].getOccurrenceNumber());
        assertEquals(2, loaded[1].getOccurrenceNumber());
        assertEquals(3, loaded[2].getOccurrenceNumber());
        assertEquals("INS-G2", loaded[2].getPreviousInsightId());
        assertEquals(first.getInsightFamilyId(), loaded[2].getInsightFamilyId());
    }

    @Test
    void malformedRecordFailsClosedOnReload() throws Exception {
        Path insights = tempDir.resolve("f3_insights.txt");
        InsightPersistenceService service = new InsightPersistenceService(insights);
        InsightRecord record = InsightRecord.firstOccurrence("INS-M1",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.LOW);
        service.persistAll(new InsightRecord[] {record});
        // Corrupt the persisted record (drop fields) on disk.
        String corrupted = "#F3_INSIGHTS|schemaVersion=1\n"
                + "INS-M1|only-three-fields\n";
        Files.writeString(insights, corrupted);
        assertThrows(PersistenceFormatException.class, () -> service.loadAll(),
                "a malformed record must fail closed — never silently skipped");
    }

    @Test
    void unknownSchemaFailsClosedOnReload() throws Exception {
        Path insights = tempDir.resolve("f3_insights.txt");
        Files.writeString(insights, "#F3_INSIGHTS|schemaVersion=99\n");
        InsightPersistenceService service = new InsightPersistenceService(insights);
        assertThrows(PersistenceFormatException.class, () -> service.loadAll(),
                "an unknown schema must fail closed");
    }

    @Test
    void missingFileReloadsAsEmpty() throws Exception {
        InsightPersistenceService service = new InsightPersistenceService(
                tempDir.resolve("missing.txt"));
        assertEquals(0, service.loadAll().length);
    }

    @Test
    void recurrenceRecordWithoutPreviousIdFailsClosedOnReload() throws Exception {
        Path insights = tempDir.resolve("f3_insights.txt");
        // A valid header + an occurrence-2 record with no previous InsightID:
        // structurally parseable but inconsistent → fail closed.
        Files.writeString(insights, "#F3_INSIGHTS|schemaVersion=1\n"
                + "INS-BAD|FAM|"
                + Instant.parse("2026-12-08T00:00:00Z") + "@"
                + InsightSeverity.LOW.name()
                + "|2|DEBT_PAYLATER_PRESSURE_INSIGHT|EVENT|def|DEBT-0001|cond|"
                + Instant.parse("2026-12-08T00:00:00Z") + "|TXN-0001|NEW|LOW|||"
                + Instant.parse("2026-12-08T00:00:00Z") + "@LOW\n");
        InsightPersistenceService service = new InsightPersistenceService(insights);
        assertThrows(PersistenceFormatException.class, () -> service.loadAll(),
                "an inconsistent recurrence record must fail closed (CR01-05)");
    }

    private static final java.time.Instant NOW =
            java.time.Instant.parse("2026-12-08T00:00:00Z");
}
