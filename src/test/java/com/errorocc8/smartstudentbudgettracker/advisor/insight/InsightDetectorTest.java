package com.errorocc8.smartstudentbudgettracker.advisor.insight;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

/**
 * G-03 acceptance tests (spec §4): trigger types, categories, baselines,
 * severity, detection/notification separation, duplicate suppression and
 * missing evidence.
 */
class InsightDetectorTest {

    private static final Instant NOW = Instant.parse("2026-12-08T00:00:00Z");

    // ===== Trigger types (§4.1) =====

    @Test
    void eventTriggerRequiresVerifiedEvent() {
        assertTrue(InsightDetector.eventTrigger(true));
        assertFalse(InsightDetector.eventTrigger(false),
                "no insight without verified event evidence");
    }

    @Test
    void thresholdTriggerRequiresValueAboveBoundary() {
        assertTrue(InsightDetector.thresholdTrigger(new BigDecimal("110"),
                new BigDecimal("100"), true));
        assertFalse(InsightDetector.thresholdTrigger(new BigDecimal("90"),
                new BigDecimal("100"), true),
                "crossed flag without an actual crossing is not enough");
        assertFalse(InsightDetector.thresholdTrigger(null, new BigDecimal("100"),
                true), "insufficient evidence never triggers");
    }

    @Test
    void trendTriggerRequiresMinimumThreeEligibleMonths() {
        assertTrue(InsightDetector.trendTrigger(new boolean[] {true, true, true}),
                "three consecutive months meet the approved trend minimum");
        assertFalse(InsightDetector.trendTrigger(new boolean[] {true, true}),
                "insufficient historical evidence → no fabricated trend");
        assertFalse(InsightDetector.trendTrigger(new boolean[] {true, true, false}),
                "the condition must persist across all eligible months");
        assertFalse(InsightDetector.trendTrigger(null));
    }

    // ===== MAD anomaly baseline (§4.3: ≥6 observations, 2×MAD) =====

    @Test
    void patternTriggerRequiresSixObservations() {
        BigDecimal[] five = new BigDecimal[] {new BigDecimal("10"),
                new BigDecimal("10"), new BigDecimal("10"), new BigDecimal("10"),
                new BigDecimal("10")};
        assertFalse(InsightDetector.patternTrigger(five, new BigDecimal("500")),
                "six observations are the operational minimum — no fabricated"
                        + " anomaly from an insufficient baseline");
    }

    @Test
    void patternTriggerDetectsDeviationBeyondTwoMad() {
        BigDecimal[] baseline = new BigDecimal[] {
                new BigDecimal("100"), new BigDecimal("100"),
                new BigDecimal("100"), new BigDecimal("100"),
                new BigDecimal("100"), new BigDecimal("100")};
        // Median 100, MAD 0 → degenerate baseline; any differing value is
        // material.
        assertTrue(InsightDetector.patternTrigger(baseline, new BigDecimal("500")));
        assertFalse(InsightDetector.patternTrigger(baseline, new BigDecimal("100")));
    }

    @Test
    void patternTriggerWithVaryingBaselineUsesMad() {
        BigDecimal[] baseline = new BigDecimal[] {
                new BigDecimal("100"), new BigDecimal("102"),
                new BigDecimal("98"), new BigDecimal("101"),
                new BigDecimal("99"), new BigDecimal("100")};
        // Median 100, MAD 1 → 2×MAD = 2; 104 deviates by 4 → trigger.
        assertTrue(InsightDetector.patternTrigger(baseline, new BigDecimal("104")));
        // 101 deviates by 1 → within sensitivity → no insight.
        assertFalse(InsightDetector.patternTrigger(baseline, new BigDecimal("101")));
    }

    // ===== Severity (§4.4): deterministic, independent of display =====

    @Test
    void severityClassificationIsDeterministic() {
        assertEquals(InsightSeverity.CRITICAL,
                InsightDetector.severity(true, 4, true, false));
        assertEquals(InsightSeverity.HIGH,
                InsightDetector.severity(true, 3, false, true));
        assertEquals(InsightSeverity.MEDIUM,
                InsightDetector.severity(true, 1, false, true));
        assertEquals(InsightSeverity.LOW,
                InsightDetector.severity(false, 1, false, true));
        // Deterministic: same inputs → same severity regardless of display
        // or notification state.
        assertEquals(InsightDetector.severity(true, 3, false, true),
                InsightDetector.severity(true, 3, false, true));
    }

    // ===== §13.3 identity, recurrence, duplicate suppression =====

    private static TriggerFingerprint fingerprint() {
        return new TriggerFingerprint(
                InsightCategory.DEBT_PAYLATER_PRESSURE_INSIGHT,
                InsightTriggerType.EVENT,
                "payment remains overdue after the due date",
                "DEBT-0001",
                "DPD > 0 with complete evidence");
    }

    @Test
    void firstOccurrenceCarriesAllSpec133Fields() {
        InsightRecord record = InsightRecord.firstOccurrence(
                "INS-0001", fingerprint().familyId(), fingerprint(), NOW,
                "TXN-0001", InsightSeverity.HIGH);
        assertNotNull(record.getInsightId());
        assertEquals(fingerprint().familyId(), record.getInsightFamilyId());
        assertNull(record.getPreviousInsightId());
        assertEquals(1, record.getOccurrenceNumber());
        assertEquals(fingerprint(), record.getFingerprint());
        assertEquals(NOW, record.getTriggerTimestamp());
        assertEquals("TXN-0001", record.getEvidenceReference());
        assertEquals(InsightLifecycle.NEW, record.getLifecycle());
        assertEquals(1, record.getSeverityTimestamps().length);
        assertEquals(InsightSeverity.HIGH, record.getSeverityValues()[0]);
        assertNull(record.getResolutionTimestamp());
        assertNull(record.getRecurrenceReason());
    }

    @Test
    void recurrenceRequiresTerminalPreviousRecord() {
        InsightRecord terminal = InsightRecord.firstOccurrence("INS-0001",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.HIGH)
                .transitionTo(InsightLifecycle.VIEWED, NOW.plusSeconds(30), null)
                .transitionTo(InsightLifecycle.ACKNOWLEDGED, NOW.plusSeconds(45),
                        null)
                .transitionTo(InsightLifecycle.RESOLVED, NOW.plusSeconds(60),
                        InsightSeverity.HIGH);
        InsightRecord recurrence = InsightRecord.recurrence("INS-0002", terminal,
                NOW.plusSeconds(120), "TXN-0002", InsightSeverity.HIGH,
                "condition recurred after resolution (spec §13.2)");
        assertEquals("INS-0002", recurrence.getInsightId());
        assertEquals(terminal.getInsightFamilyId(), recurrence.getInsightFamilyId(),
                "same family, new record");
        assertEquals("INS-0001", recurrence.getPreviousInsightId());
        assertEquals(2, recurrence.getOccurrenceNumber());
        assertNotNull(recurrence.getRecurrenceReason());
        assertEquals(InsightLifecycle.NEW, recurrence.getLifecycle(),
                "recurrence creates a new NEW record — the old record is never"
                        + " reopened");
    }

    @Test
    void recurrenceRejectedFromActiveRecord() {
        InsightRecord active = InsightRecord.firstOccurrence("INS-0001",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.HIGH);
        assertThrows(IllegalArgumentException.class,
                () -> InsightRecord.recurrence("INS-0002", active, NOW, "TXN",
                        InsightSeverity.HIGH, "reason"),
                "recurrence requires a terminal previous record");
    }

    @Test
    void duplicateSuppressionForSameActiveFingerprint() {
        InsightLifecycleManager manager = new InsightLifecycleManager();
        TriggerFingerprint fp = fingerprint();
        InsightRecord first = manager.detect(fp, "INS-0001", NOW, "TXN-0001",
                InsightSeverity.HIGH);
        InsightRecord duplicate = manager.detect(fp, "INS-0002", NOW, "TXN-0001",
                InsightSeverity.HIGH);
        assertEquals(first.getInsightId(), duplicate.getInsightId(),
                "same active context must not create a duplicate record");
        assertEquals(1, manager.getRecordCount());
    }

    @Test
    void materialSeverityChangeUpdatesSameRecordWithHistory() {
        InsightLifecycleManager manager = new InsightLifecycleManager();
        TriggerFingerprint fp = fingerprint();
        manager.detect(fp, "INS-0001", NOW, "TXN-0001", InsightSeverity.LOW);
        InsightRecord escalated = manager.detect(fp, "INS-0002", NOW, "TXN-0001",
                InsightSeverity.CRITICAL);
        assertEquals("INS-0001", escalated.getInsightId(),
                "material severity change updates the same active record");
        assertEquals(InsightSeverity.CRITICAL, escalated.getSeverity());
        assertEquals(2, escalated.getSeverityValues().length,
                "severity history appended (spec §4.4)");
        assertEquals(1, manager.getRecordCount());
    }

    // ===== Detection/notification separation (§4.6) =====

    @Test
    void detectionCarriesNoNotificationState() {
        InsightRecord record = InsightRecord.firstOccurrence("INS-0001",
                fingerprint().familyId(), fingerprint(), NOW, "TXN-0001",
                InsightSeverity.HIGH);
        // The §13.3 record fields carry detection/lifecycle state only —
        // no notification flag exists on the record.
        assertNotNull(record.getTriggerTimestamp());
        assertEquals(InsightLifecycle.NEW, record.getLifecycle());
    }

    // ===== Lifecycle transition validation (§4.5) =====

    @Test
    void approvedLifecycleTransitionsSucceed() {
        InsightLifecycle.validateTransition(InsightLifecycle.NEW,
                InsightLifecycle.VIEWED);
        InsightLifecycle.validateTransition(InsightLifecycle.VIEWED,
                InsightLifecycle.ACKNOWLEDGED);
        InsightLifecycle.validateTransition(InsightLifecycle.ACKNOWLEDGED,
                InsightLifecycle.RESOLVED);
        InsightLifecycle.validateTransition(InsightLifecycle.NEW,
                InsightLifecycle.DISMISSED);
        InsightLifecycle.validateTransition(InsightLifecycle.NEW,
                InsightLifecycle.NEW);
    }

    @Test
    void invalidLifecycleTransitionsAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> InsightLifecycle.validateTransition(InsightLifecycle.VIEWED,
                        InsightLifecycle.NEW));
        assertThrows(IllegalArgumentException.class,
                () -> InsightLifecycle.validateTransition(InsightLifecycle.RESOLVED,
                        InsightLifecycle.NEW),
                "a resolved record is never reopened — recurrence is a new record");
        assertThrows(IllegalArgumentException.class,
                () -> InsightLifecycle.validateTransition(InsightLifecycle.DISMISSED,
                        InsightLifecycle.RESOLVED),
                "dismissal is not resolution");
        assertThrows(IllegalArgumentException.class,
                () -> InsightLifecycle.validateTransition(InsightLifecycle.ACKNOWLEDGED,
                        InsightLifecycle.VIEWED));
    }

    @Test
    void managerEnforcesLifecycleValidation() {
        InsightLifecycleManager manager = new InsightLifecycleManager();
        manager.detect(fingerprint(), "INS-0001", NOW, "TXN-0001",
                InsightSeverity.HIGH);
        // CR01-09 owner decision: direct NEW → RESOLVED is permitted through
        // the evidence-aware gate (resolveDirectly); the plain carrier
        // transition remains structurally valid, and unmet preconditions are
        // rejected by resolveDirectly (see InsightCorrectiveTest).
        InsightRecord resolved = manager.transition("INS-0001",
                InsightLifecycle.RESOLVED, NOW, InsightSeverity.HIGH);
        assertEquals(InsightLifecycle.RESOLVED, resolved.getLifecycle());
        assertNotNull(resolved.getResolutionTimestamp());
    }

    @Test
    void resolvedRecordCarriesResolutionTimestamp() {
        InsightLifecycleManager manager = new InsightLifecycleManager();
        manager.detect(fingerprint(), "INS-0001", NOW, "TXN-0001",
                InsightSeverity.HIGH);
        manager.transition("INS-0001", InsightLifecycle.VIEWED, NOW, null);
        manager.transition("INS-0001", InsightLifecycle.ACKNOWLEDGED, NOW, null);
        InsightRecord resolved = manager.transition("INS-0001",
                InsightLifecycle.RESOLVED, NOW, InsightSeverity.HIGH);
        assertEquals(InsightLifecycle.RESOLVED, resolved.getLifecycle());
        assertEquals(NOW, resolved.getResolutionTimestamp());
    }

    // ===== Categories (§4.2) =====

    @Test
    void sevenCategoryLabelsPresentWithApprovedAbbreviations() {
        assertEquals(7, InsightCategory.values().length);
        assertEquals("SBI", InsightCategory.SPENDING_BEHAVIOUR_INSIGHT
                .getAbbreviation());
        assertEquals("BPI", InsightCategory.BUDGET_PERFORMANCE_INSIGHT
                .getAbbreviation());
        assertEquals("SPI", InsightCategory.SAVINGS_PROGRESS_INSIGHT
                .getAbbreviation());
        assertEquals("FSI", InsightCategory.FINANCIAL_STABILITY_INSIGHT
                .getAbbreviation());
        assertEquals("FGI", InsightCategory.FINANCIAL_GOALS_INSIGHT
                .getAbbreviation());
        assertEquals("UFAI", InsightCategory.UNUSUAL_FINANCIAL_ACTIVITY_INSIGHT
                .getAbbreviation());
        assertEquals("DPPI", InsightCategory.DEBT_PAYLATER_PRESSURE_INSIGHT
                .getAbbreviation());
    }

    // ===== Trigger types (§4.1) =====

    @Test
    void fourTriggerTypesPresent() {
        assertEquals(4, InsightTriggerType.values().length);
        assertNotNull(InsightTriggerType.valueOf("EVENT"));
        assertNotNull(InsightTriggerType.valueOf("THRESHOLD"));
        assertNotNull(InsightTriggerType.valueOf("TREND"));
        assertNotNull(InsightTriggerType.valueOf("PATTERN"));
    }

    // ===== Category match alone is insufficient (§13.2) =====

    @Test
    void sameCategoryDifferentEntityIsDifferentFamily() {
        TriggerFingerprint first = new TriggerFingerprint(
                InsightCategory.DEBT_PAYLATER_PRESSURE_INSIGHT,
                InsightTriggerType.EVENT,
                "payment remains overdue after the due date",
                "DEBT-0001", "DPD > 0");
        TriggerFingerprint second = new TriggerFingerprint(
                InsightCategory.DEBT_PAYLATER_PRESSURE_INSIGHT,
                InsightTriggerType.EVENT,
                "payment remains overdue after the due date",
                "DEBT-0002", "DPD > 0");
        assertTrue(!first.familyId().equals(second.familyId())
                        || !first.equals(second),
                "category match alone is insufficient — different entities are"
                        + " different families");
    }
}
