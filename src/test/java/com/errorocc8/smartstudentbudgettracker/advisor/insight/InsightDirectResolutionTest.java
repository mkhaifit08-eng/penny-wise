package com.errorocc8.smartstudentbudgettracker.advisor.insight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.time.Instant;
import org.junit.jupiter.api.Test;

/**
 * CR01-09 owner-decision tests (8 December 2026): NEW → RESOLVED is
 * permitted when (1) category-specific resolution criteria are satisfied and
 * (2) supporting evidence is available; VIEWED is not a mandatory
 * prerequisite. Rejections cover unmet criteria and missing evidence.
 */
class InsightDirectResolutionTest {

    private static final Instant NOW = Instant.parse("2026-12-08T00:00:00Z");

    private static TriggerFingerprint fingerprint() {
        return new TriggerFingerprint(InsightCategory.DEBT_PAYLATER_PRESSURE_INSIGHT,
                InsightTriggerType.EVENT,
                "payment remains overdue after the due date", "DEBT-0001",
                "DPD > 0 with complete evidence");
    }

    @Test
    void validDirectNewToResolvedWithCriteriaAndEvidence() {
        InsightRecord record = InsightRecord.firstOccurrence("INS-D1",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.HIGH);
        InsightRecord resolved = record.resolveDirectly(true, true, NOW,
                InsightSeverity.HIGH);
        assertEquals(InsightLifecycle.RESOLVED, resolved.getLifecycle());
        assertNotNull(resolved.getResolutionTimestamp());
        assertEquals(NOW, resolved.getResolutionTimestamp());
    }

    @Test
    void directResolutionRejectedWhenCriteriaUnmet() {
        InsightRecord record = InsightRecord.firstOccurrence("INS-D2",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.MEDIUM);
        assertThrows(IllegalArgumentException.class,
                () -> record.resolveDirectly(false, true, NOW,
                        InsightSeverity.MEDIUM),
                "resolution criteria unmet → rejected (CR01-09)");
    }

    @Test
    void directResolutionRejectedWhenSupportingEvidenceMissing() {
        InsightRecord record = InsightRecord.firstOccurrence("INS-D3",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.MEDIUM);
        assertThrows(IllegalArgumentException.class,
                () -> record.resolveDirectly(true, false, NOW,
                        InsightSeverity.MEDIUM),
                "supporting evidence missing → rejected (CR01-09)");
    }

    @Test
    void directResolutionRejectedFromNonNewState() {
        InsightRecord viewed = InsightRecord.firstOccurrence("INS-D4",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.LOW)
                .transitionTo(InsightLifecycle.VIEWED, NOW, null);
        assertThrows(IllegalArgumentException.class,
                () -> viewed.resolveDirectly(true, true, NOW, InsightSeverity.LOW),
                "resolveDirectly applies only to a NEW record");
    }

    @Test
    void viewedRemainsOptionalAsPrerequisite() {
        // The approved forward flow via VIEWED remains available; VIEWED is
        // simply not mandatory for resolution any more (CR01-09).
        InsightRecord record = InsightRecord.firstOccurrence("INS-D5",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.LOW)
                .transitionTo(InsightLifecycle.VIEWED, NOW, null)
                .transitionTo(InsightLifecycle.RESOLVED, NOW, InsightSeverity.LOW);
        assertEquals(InsightLifecycle.RESOLVED, record.getLifecycle());
    }

    @Test
    void managerSupportsDirectResolution() {
        InsightLifecycleManager manager = new InsightLifecycleManager();
        manager.detect(fingerprint(), "INS-D6", NOW, "TXN-0001",
                InsightSeverity.HIGH);
        InsightRecord resolved = manager.transition("INS-D6",
                InsightLifecycle.RESOLVED, NOW, InsightSeverity.HIGH);
        assertEquals(InsightLifecycle.RESOLVED, resolved.getLifecycle());
        assertEquals(NOW, resolved.getResolutionTimestamp());
    }

    @Test
    void persistenceRoundTripOfDirectResolution() throws Exception {
        java.nio.file.Path insights =
                java.nio.file.Files.createTempFile("g02cr09", ".txt");
        try {
            InsightPersistenceService service =
                    new InsightPersistenceService(insights);
            InsightRecord resolved = InsightRecord.firstOccurrence("INS-D7",
                    fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                    InsightSeverity.HIGH)
                    .resolveDirectly(true, true, NOW, InsightSeverity.HIGH);
            service.persistAll(new InsightRecord[] {resolved});
            InsightRecord[] loaded = service.loadAll();
            assertEquals(1, loaded.length);
            assertEquals(InsightLifecycle.RESOLVED, loaded[0].getLifecycle());
            assertNotNull(loaded[0].getResolutionTimestamp());
            assertEquals(NOW, loaded[0].getResolutionTimestamp());
        } finally {
            java.nio.file.Files.deleteIfExists(insights);
        }
    }
}
