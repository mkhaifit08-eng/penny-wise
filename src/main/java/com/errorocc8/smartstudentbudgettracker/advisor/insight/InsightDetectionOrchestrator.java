package com.errorocc8.smartstudentbudgettracker.advisor.insight;

import java.io.IOException;
import java.time.Instant;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;

/**
 * Orchestrates the insight pipeline (CR01-11): detection via
 * {@link InsightDetector}, lifecycle/identity management via
 * {@link InsightLifecycleManager}, and persistence via
 * {@link InsightPersistenceService} — one coordinated flow so detection,
 * lifecycle management and persistence are not left as disconnected
 * components.
 *
 * <p>Design (spec §4.1/§4.6): Java is the authoritative detection engine;
 * detection, lifecycle state and notification decisions remain separate;
 * persistence uses the approved F3-local TXT conventions (C-4 clean). The
 * orchestrator is stateless apart from the manager and service it wires.</p>
 *
 * <p>Integration point: callers (e.g. the AI guidance flow on an IN_SCOPE
 * assessment outcome, or future monitoring triggers) supply the trigger
 * evidence; the orchestrator performs detect-or-update and persists
 * atomically.</p>
 */
public final class InsightDetectionOrchestrator {

    private final InsightLifecycleManager manager;
    private final InsightPersistenceService persistenceService;

    public InsightDetectionOrchestrator(InsightLifecycleManager manager,
            InsightPersistenceService persistenceService) {
        if (manager == null || persistenceService == null) {
            throw new IllegalArgumentException("manager and persistenceService"
                    + " are required.");
        }
        this.manager = manager;
        this.persistenceService = persistenceService;
    }

    /**
     * Detect-or-update one insight and persist the full record set.
     *
     * @param fingerprint the composite trigger identity
     * @param insightId the new record's identifier (used only when a fresh
     *        record is created — a duplicate-suppressed or materially-updated
     *        detection reuses the existing record's identifier)
     * @param detectedAt detection timestamp
     * @param evidenceReference evidence reference
     * @param severity determined severity (Java-authoritative)
     * @return the record now representing this trigger context
     * @throws IOException on persistence failure
     * @throws PersistenceFormatException on codec failure
     */
    public InsightRecord detectAndPersist(TriggerFingerprint fingerprint,
            String insightId, Instant detectedAt, String evidenceReference,
            InsightSeverity severity) throws IOException,
            PersistenceFormatException {
        InsightRecord record = manager.detect(fingerprint, insightId, detectedAt,
                evidenceReference, severity);
        persistenceService.persistAll(manager.getAllRecords());
        return record;
    }

    /**
     * Applies a lifecycle transition and persists the full record set.
     */
    public InsightRecord transitionAndPersist(String insightId,
            InsightLifecycle to, Instant at, InsightSeverity severityNow)
            throws IOException,
            com.errorocc8.smartstudentbudgettracker.advisor.storage.codec
                    .PersistenceFormatException {
        InsightRecord record = manager.transition(insightId, to, at, severityNow);
        persistenceService.persistAll(manager.getAllRecords());
        return record;
    }

    /** @return the underlying lifecycle manager (records, lookups) */
    public InsightLifecycleManager getManager() {
        return manager;
    }

    /** @return the persistence service */
    public InsightPersistenceService getPersistenceService() {
        return persistenceService;
    }
}
