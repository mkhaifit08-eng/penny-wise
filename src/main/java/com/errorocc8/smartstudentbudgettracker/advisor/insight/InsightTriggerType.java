package com.errorocc8.smartstudentbudgettracker.advisor.insight;

/**
 * The four approved insight trigger types (spec §4.1). Java is the
 * authoritative Insight Detection Engine; AI does not create triggers.
 */
public enum InsightTriggerType {
    /** A verifiable event occurs (e.g. payment overdue past a due date). */
    EVENT,
    /** A value crosses an established boundary. */
    THRESHOLD,
    /** A condition persists or changes across comparable periods. */
    TREND,
    /** A pattern differs from a suitable personal baseline. */
    PATTERN
}
