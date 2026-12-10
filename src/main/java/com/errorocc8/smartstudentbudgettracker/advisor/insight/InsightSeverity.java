package com.errorocc8.smartstudentbudgettracker.advisor.insight;

/**
 * System severity levels (spec §4.4). Java determines severity from
 * financial impact, persistence, urgency and recoverability; a User Priority
 * Preference is separate and cannot alter objective severity or hide a
 * material risk.
 */
public enum InsightSeverity {
    LOW, MEDIUM, HIGH, CRITICAL
}
