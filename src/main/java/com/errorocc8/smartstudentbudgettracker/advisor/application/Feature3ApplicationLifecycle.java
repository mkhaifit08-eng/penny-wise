package com.errorocc8.smartstudentbudgettracker.advisor.application;

import com.errorocc8.smartstudentbudgettracker.advisor.ai.RetentionPurgeService;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.PersistedAssessmentRecord;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter;

/**
 * GUI-agnostic Feature 3 application startup and shutdown lifecycle coordinator
 * (WP09-04-B, D-E-PURGE Option A, PROP-SESSION Option A, CF-10).
 *
 * <p>Coordinates the strictly ordered, synchronous, single-execution startup sequence:</p>
 * <ol>
 *   <li>Validate supplied Feature 1 and Feature 2 dependencies fail-fast.</li>
 *   <li>Run {@link RetentionPurgeService#runStartupPurge()} exactly once synchronously on
 *       the calling thread (no background thread or periodic scheduler).</li>
 *   <li>Capture and report independent cleanup outcomes via {@link PurgeOutcomeReporter}.</li>
 *   <li>Continue core Feature 3 initialization when individual per-file cleanup errors are
 *       reported inside {@link RetentionPurgeService.PurgeSummary} (CF-10).</li>
 *   <li>Run non-snapshot assessment WAL startup recovery and candidate publication via
 *       {@link AssessmentPersistenceStartupService} (G-19, without touching
 *       {@code id_counters.txt} or performing snapshot capture).</li>
 *   <li>Complete Feature 3 composition via {@link Feature3CompositionRoot}.</li>
 *   <li>Publish {@link AdvisoryFacade} through {@link #getAdvisoryFacade()} only after
 *       startup initialization completes and the lifecycle transitions to
 *       {@link LifecycleState#RUNNING}.</li>
 * </ol>
 *
 * <p>Unexpected {@link RuntimeException} or {@link Error} failures during purge or
 * composition transition the lifecycle to terminal {@link LifecycleState#FAILED}
 * (taking precedence over concurrent shutdown requests) and propagate to the caller.</p>
 *
 * <p>Single-mechanism shutdown: {@link #shutdown()} delegates to
 * {@link AdvisoryFacade#shutdownGuidanceSessions()} without introducing a second session
 * lifecycle mechanism or registering a JVM shutdown hook (deferred until real production
 * bootstrap and GUI shutdown integration). Graceful shutdown (Option A) rejects new
 * sessions and new requests immediately, while an already-running {@code AIHelper} HTTP
 * request that has passed entry validation cannot be cancelled and may finish gracefully.</p>
 *
 * <p>Java reference caveat: {@link #getAdvisoryFacade()} is the sole publication point for
 * the initialized facade, but Java cannot revoke an {@link AdvisoryFacade} reference that
 * a caller already obtained before {@link #shutdown()}. Permanent session shutdown inside
 * {@code AdvisorySessionManager} ensures that subsequent {@code startGuidanceSession()}
 * and {@code requestGuidance(...)} calls on any retained reference fail closed.</p>
 */
public final class Feature3ApplicationLifecycle {

    /** Explicit lifecycle states for Feature 3 startup and shutdown coordination. */
    public enum LifecycleState {
        NOT_STARTED,
        INITIALIZING,
        RUNNING,
        FAILED,
        SHUT_DOWN
    }

    /**
     * Immutable outcome returned by {@link #start(Feature3CompositionRoot.F1AdapterServices, F2ReadAdapter)}.
     *
     * <p>Deliberately omits any direct {@link AdvisoryFacade} reference so
     * {@link Feature3ApplicationLifecycle#getAdvisoryFacade()} remains the single
     * lifecycle-guarded publication point.</p>
     */
    public record StartupResult(
            LifecycleState state,
            RetentionPurgeService.PurgeSummary purgeSummary) {

        public StartupResult {
            if (state != LifecycleState.RUNNING) {
                throw new IllegalArgumentException(
                        "StartupResult state must be RUNNING, got: " + state);
            }
            if (purgeSummary == null) {
                throw new IllegalArgumentException("purgeSummary must not be null.");
            }
        }

        /** @return {@code true} if all three independent retention purge targets succeeded */
        public boolean allPurgesSucceeded() {
            return purgeSummary.allSucceeded();
        }
    }

    /** Non-generic callback for observing startup retention purge outcomes. */
    public interface PurgeOutcomeReporter {
        void report(RetentionPurgeService.PurgeSummary summary);
    }

    /** WP08-05 F-02: the hook used by DEFAULT_FACADE_FACTORY during start(). */
    private static volatile com.errorocc8.smartstudentbudgettracker.advisor.action
            .ActionPlanTriggerIntegration sharedTriggerIntegration;
    /** WP08-05 F-02: the O-3 publication port used during start(). */
    private static volatile AdvisoryFacade.AssessmentPublicationPort
            sharedPublicationPort;

    /** Package-private composition seam allowing isolated test wiring without mutating the composition root. */
    interface FacadeFactory {
        /**
         * The two-arg create is the lambda target (existing tests provide
         * two-parameter lambdas). Implementations that want the CR01-11
         * trigger hook call {@link #create(F1AdapterServices, F2ReadAdapter,
         * ActionPlanTriggerIntegration)} explicitly.
         */
        AdvisoryFacade create(
                Feature3CompositionRoot.F1AdapterServices f1Services,
                F2ReadAdapter f2Adapter);

        /**
         * WP08-05 corrective F-02: three-arg overload for production wiring
         * with the CR01-11 trigger hook (null hook = flow unchanged).
         */
        default AdvisoryFacade create(
                Feature3CompositionRoot.F1AdapterServices f1Services,
                F2ReadAdapter f2Adapter,
                com.errorocc8.smartstudentbudgettracker.advisor.action.ActionPlanTriggerIntegration
                        triggerIntegration) {
            return create(f1Services, f2Adapter);
        }
    }

    private static final FacadeFactory DEFAULT_FACADE_FACTORY =
            (f1Services, f2Adapter) -> new Feature3CompositionRoot().createFacade(
                    f1Services, f2Adapter, sharedPublicationPort,
                    sharedTriggerIntegration);


    private static final PurgeOutcomeReporter DEFAULT_REPORTER = summary -> {
        if (!summary.allSucceeded()) {
            System.err.println(formatNonFatalPurgeWarning(summary));
        }
    };

    private final RetentionPurgeService purgeService;
    private final PurgeOutcomeReporter outcomeReporter;
    private final AssessmentPersistenceStartupService persistenceStartupService;
    private final FacadeFactory facadeFactory;

    private com.errorocc8.smartstudentbudgettracker.advisor.application
            .InsightEvaluationService insightEvaluationService;
    // WP08-05: F3-owned Goal Management and Action Plan services, composed
    // at startup and published only in RUNNING state (same pattern as the
    // insight evaluation service). Plain-array persistence over data/ files.
    private com.errorocc8.smartstudentbudgettracker.advisor.goal.GoalManagementService
            goalManagementService;
    private com.errorocc8.smartstudentbudgettracker.advisor.action.ActionPlanPersistenceAdapter
            actionPlanPersistenceAdapter;
    private com.errorocc8.smartstudentbudgettracker.advisor.action.ActionPlanTriggerIntegration
            actionPlanTriggerIntegration;
    private com.errorocc8.smartstudentbudgettracker.advisor.action.ProductionActionDispatchService
            productionDispatchService;
    private com.errorocc8.smartstudentbudgettracker.advisor.action.F1ExecutorFactory
            f1ExecutorFactory;
    private com.errorocc8.smartstudentbudgettracker.advisor.action.F2ExecutorFactory
            f2ExecutorFactory;
    private final Object stateLock = new Object();
    private LifecycleState state = LifecycleState.NOT_STARTED;
    private boolean shutdownRequested;
    private AdvisoryFacade advisoryFacade;
    private RetentionPurgeService.PurgeSummary lastPurgeSummary;
    private AssessmentPersistenceStartupService.RecoveryOutcome lastPersistenceRecoveryOutcome;

    /**
     * Creates a lifecycle coordinator using default retention paths, default
     * non-snapshot assessment persistence recovery paths, and {@link Feature3CompositionRoot}.
     */
    public Feature3ApplicationLifecycle() {
        this(new RetentionPurgeService(), DEFAULT_REPORTER,
                new AssessmentPersistenceStartupService(), DEFAULT_FACADE_FACTORY, true);
    }

    /**
     * Creates a lifecycle coordinator with an explicit {@link RetentionPurgeService} and
     * optional {@link PurgeOutcomeReporter}, using default non-snapshot assessment
     * persistence recovery paths and {@link Feature3CompositionRoot}.
     *
     * @param purgeService required startup retention purge service
     * @param outcomeReporter optional callback for cleanup summaries; defaults to stderr warnings on partial failure
     */
    public Feature3ApplicationLifecycle(
            RetentionPurgeService purgeService,
            PurgeOutcomeReporter outcomeReporter) {
        this(purgeService, outcomeReporter,
                new AssessmentPersistenceStartupService(), DEFAULT_FACADE_FACTORY, true);
    }

    /**
     * Creates a lifecycle coordinator with explicit retention purge and non-snapshot
     * assessment persistence startup recovery services, composing Feature 3 via
     * {@link Feature3CompositionRoot}.
     *
     * @param purgeService required startup retention purge service
     * @param outcomeReporter optional callback for cleanup summaries; defaults to stderr warnings on partial failure
     * @param persistenceStartupService required non-snapshot startup recovery service
     */
    public Feature3ApplicationLifecycle(
            RetentionPurgeService purgeService,
            PurgeOutcomeReporter outcomeReporter,
            AssessmentPersistenceStartupService persistenceStartupService) {
        this(purgeService, outcomeReporter, persistenceStartupService, DEFAULT_FACADE_FACTORY, true);
    }

    Feature3ApplicationLifecycle(
            RetentionPurgeService purgeService,
            PurgeOutcomeReporter outcomeReporter,
            FacadeFactory facadeFactory) {
        this(purgeService, outcomeReporter, null, facadeFactory, false);
    }

    Feature3ApplicationLifecycle(
            RetentionPurgeService purgeService,
            PurgeOutcomeReporter outcomeReporter,
            AssessmentPersistenceStartupService persistenceStartupService,
            FacadeFactory facadeFactory) {
        this(purgeService, outcomeReporter, persistenceStartupService, facadeFactory, true);
    }

    private Feature3ApplicationLifecycle(
            RetentionPurgeService purgeService,
            PurgeOutcomeReporter outcomeReporter,
            AssessmentPersistenceStartupService persistenceStartupService,
            FacadeFactory facadeFactory,
            boolean requirePersistenceService) {
        if (purgeService == null) {
            throw new IllegalArgumentException("purgeService must not be null.");
        }
        if (requirePersistenceService && persistenceStartupService == null) {
            throw new IllegalArgumentException("persistenceStartupService must not be null.");
        }
        if (facadeFactory == null) {
            throw new IllegalArgumentException("facadeFactory must not be null.");
        }
        this.purgeService = purgeService;
        this.outcomeReporter = outcomeReporter != null ? outcomeReporter : DEFAULT_REPORTER;
        this.persistenceStartupService = persistenceStartupService;
        this.facadeFactory = facadeFactory;
    }

    /**
     * Executes Feature 3 startup initialization synchronously and at most once.
     *
     * <p>The internal state monitor is never held across retention purge file I/O,
     * outcome reporting callbacks, Feature 3 composition, or delegated session shutdown.</p>
     *
     * @param f1Services non-null bundle of ready Feature 1 services
     * @param f2Adapter non-null Feature 2 read adapter
     * @return immutable {@link StartupResult} carrying {@link LifecycleState#RUNNING} and purge summary
     * @throws IllegalArgumentException if {@code f1Services} or {@code f2Adapter} is {@code null}
     * @throws IllegalStateException if startup has already started/completed/failed/shut down,
     *         if shutdown is requested during initialization, or if purge/composition returns {@code null}
     */
    public StartupResult start(
            Feature3CompositionRoot.F1AdapterServices f1Services,
            F2ReadAdapter f2Adapter) {
        if (f1Services == null) {
            throw new IllegalArgumentException("f1Services must not be null.");
        }
        if (f2Adapter == null) {
            throw new IllegalArgumentException("f2Adapter must not be null.");
        }

        synchronized (stateLock) {
            if (state != LifecycleState.NOT_STARTED) {
                throw new IllegalStateException(
                        "Feature 3 lifecycle cannot start from state " + state + ".");
            }
            state = LifecycleState.INITIALIZING;
        }

        RetentionPurgeService.PurgeSummary summary;
        try {
            summary = purgeService.runStartupPurge();
            if (summary == null) {
                throw new IllegalStateException(
                        "RetentionPurgeService.runStartupPurge() returned null.");
            }
        } catch (RuntimeException | Error startupFailure) {
            markFailed();
            throw startupFailure;
        }

        synchronized (stateLock) {
            lastPurgeSummary = summary;
        }

        try {
            outcomeReporter.report(summary);
        } catch (RuntimeException reporterFailure) {
            System.err.println(
                    "Warning: Feature 3 startup purge outcome reporting failed; continuing startup.");
        } catch (Error fatalError) {
            markFailed();
            throw fatalError;
        }

        synchronized (stateLock) {
            if (shutdownRequested) {
                state = LifecycleState.SHUT_DOWN;
                throw new IllegalStateException(
                        "Feature 3 startup aborted because shutdown was requested during initialization.");
            }
        }

        if (persistenceStartupService != null) {
            AssessmentPersistenceStartupService.RecoveryOutcome recoveryOutcome;
            try {
                recoveryOutcome = persistenceStartupService.recoverAndPublishOnStartup();
                if (recoveryOutcome == null) {
                    throw new IllegalStateException(
                            "AssessmentPersistenceStartupService.recoverAndPublishOnStartup() returned null.");
                }
            } catch (RuntimeException | Error recoveryFailure) {
                markFailed();
                throw recoveryFailure;
            }

            synchronized (stateLock) {
                lastPersistenceRecoveryOutcome = recoveryOutcome;
                if (shutdownRequested) {
                    state = LifecycleState.SHUT_DOWN;
                    throw new IllegalStateException(
                            "Feature 3 startup aborted because shutdown was requested during initialization.");
                }
            }
        }

        // WP08-05 corrective F-02: goal/action/trigger services are composed
        // BEFORE the state lock so the facade can carry the CR01-11 hook
        // referencing the integration; a corrupt store fails closed here.
        // Final production readiness programme: the goal service now reads
        // linked balances through the PRODUCTION F1 savings-target adapter
        // (real SavingsService) — F1 remains read-only for F3.
        com.errorocc8.smartstudentbudgettracker.advisor.goal.SavingsTargetBoundary
                savingsBoundary =
                f1Services.savings() != null
                        ? new com.errorocc8.smartstudentbudgettracker.advisor.goal
                                .F1SavingsTargetServiceAdapter(f1Services.savings())
                        : new com.errorocc8.smartstudentbudgettracker.advisor.goal
                                .F1SavingsTargetAdapter();
        try {
            goalManagementService = new com.errorocc8.smartstudentbudgettracker.advisor.goal.GoalManagementService(
                    new com.errorocc8.smartstudentbudgettracker.advisor.goal
                            .GoalFileStore(com.errorocc8.smartstudentbudgettracker.advisor.goal.GoalFileStore.DEFAULT_GOALS_PATH),
                    savingsBoundary);
        } catch (java.io.IOException | com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException goalStartupFailure) {
            throw new IllegalStateException(
                    "Feature 3 startup failed: Goal store could not be"
                    + " loaded safely: " + goalStartupFailure.getMessage(),
                    goalStartupFailure);
        }
        try {
            actionPlanPersistenceAdapter =
                    new com.errorocc8.smartstudentbudgettracker.advisor.action
                            .ActionPlanPersistenceAdapter(
                    new com.errorocc8.smartstudentbudgettracker.advisor.action
                            .ActionPlanFileStore(com.errorocc8.smartstudentbudgettracker.advisor.action
                            .ActionPlanFileStore.DEFAULT_ACTION_PLANS_PATH),
                    new com.errorocc8.smartstudentbudgettracker.advisor.action
                            .ActionIdempotencyRegistry());
        } catch (java.io.IOException | com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException actionStartupFailure) {
            throw new IllegalStateException(
                    "Feature 3 startup failed: Action Plan store could not"
                    + " be loaded safely: " + actionStartupFailure.getMessage(),
                    actionStartupFailure);
        }
        if (actionPlanTriggerIntegration == null) {
            // F-02: only compose when the test-observation seam has not
            // already installed an override integration (the start(f1, f2,
            // integration) overload sets it before this point).
            actionPlanTriggerIntegration =
                    new com.errorocc8.smartstudentbudgettracker.advisor.action
                            .ActionPlanTriggerIntegration(
                    new com.errorocc8.smartstudentbudgettracker.advisor.action
                            .TriggerPolicyEvaluator(),
                    actionPlanPersistenceAdapter);
        }
        AdvisoryFacade composed;
        // WP08-05 corrective F-02: the default factory receives the O-3
        // publication port and the CR01-11 trigger hook through the shared
        // static seam (the FacadeFactory lambda target stays two-arg for
        // existing custom test factories; custom factories construct their
        // own facades and remain responsible for their own wiring).
        sharedPublicationPort = persistenceStartupService == null ? null
                : (result, candidateSnapshot, snapshotPurpose) ->
                        requireRunningPersistenceServiceForPublication()
                                .publishAssessment(result, candidateSnapshot,
                                        snapshotPurpose);
        sharedTriggerIntegration = actionPlanTriggerIntegration;
        try {
            composed = facadeFactory.create(f1Services, f2Adapter);
            if (composed == null) {
                throw new IllegalStateException(
                        "Feature 3 composition returned a null AdvisoryFacade.");
            }
        } catch (RuntimeException | Error compositionFailure) {
            markFailed();
            throw compositionFailure;
        } finally {
            sharedPublicationPort = null;
            sharedTriggerIntegration = null;
        }
        boolean abortedByShutdown = false;
        synchronized (stateLock) {
            if (shutdownRequested) {
                state = LifecycleState.SHUT_DOWN;
                abortedByShutdown = true;
            } else {
                advisoryFacade = composed;
                insightEvaluationService = new InsightEvaluationService(
                        new com.errorocc8.smartstudentbudgettracker.advisor.insight
                                .InsightDetectionOrchestrator(
                        new com.errorocc8.smartstudentbudgettracker.advisor.insight
                                .InsightLifecycleManager(),
                        new com.errorocc8.smartstudentbudgettracker.advisor.insight
                                .InsightPersistenceService()));
                state = LifecycleState.RUNNING;
            }
        }

        if (abortedByShutdown) {
            composed.shutdownGuidanceSessions();
            throw new IllegalStateException(
                    "Feature 3 startup aborted because shutdown was requested during initialization.");
        }

        return new StartupResult(LifecycleState.RUNNING, summary);
    }
    /**
     * WP08-05 corrective F-02 (test-observation seam): starts the lifecycle
     * with an explicit {@link ActionPlanTriggerIntegration} so the
     * production full-assessment flow can be verified to invoke the trigger
     * (spy/observer). The override replaces the composed integration only
     * for the duration of start(); production callers use the two-arg start.
     */
    public StartupResult start(
            Feature3CompositionRoot.F1AdapterServices f1Services,
            F2ReadAdapter f2Adapter,
            com.errorocc8.smartstudentbudgettracker.advisor.action.ActionPlanTriggerIntegration
                    triggerIntegrationOverride) {
        com.errorocc8.smartstudentbudgettracker.advisor.action.ActionPlanTriggerIntegration
                previous = actionPlanTriggerIntegration;
        actionPlanTriggerIntegration = triggerIntegrationOverride;
        try {
            return start(f1Services, f2Adapter);
        } finally {
            actionPlanTriggerIntegration = previous;
        }
    }

    /**
     * Sole publication point for the initialized {@link AdvisoryFacade}.
     *
     * <p>Note: Java cannot revoke an {@link AdvisoryFacade} reference already obtained by
     * a caller prior to {@link #shutdown()}; however, {@link #shutdown()} permanently closes
     * guidance session management and clears RUNNING publication eligibility so new sessions,
     * post-shutdown guidance requests, and post-shutdown {@code publishAssessment(...)} calls
     * on any retained reference fail closed.</p>
     *
     * @return the initialized {@link AdvisoryFacade} while {@link LifecycleState#RUNNING}
     * @throws IllegalStateException in {@code NOT_STARTED}, {@code INITIALIZING},
     *         {@code FAILED}, or {@code SHUT_DOWN}
     */
    public AdvisoryFacade getAdvisoryFacade() {
        synchronized (stateLock) {
            if (state != LifecycleState.RUNNING || advisoryFacade == null) {
                throw new IllegalStateException(
                        "AdvisoryFacade is unavailable in lifecycle state " + state + ".");
            }
            return advisoryFacade;
        }
    }

    /**
     * G03-01: returns the production, evidence-based Financial Insight
     * evaluation service wired to the same orchestrator seam this lifecycle
     * owns (detection → lifecycle → persistence over the F3-owned
     * {@code data/f3_insights.txt} store). Available only while RUNNING.
     *
     * <p>Evidence discipline: callers supply validated F1/F2 evidence
     * (assembled {@code AssessmentInput}, {@code SupplementalEvidence},
     * verified debt events); conversational queries and AI output are never
     * accepted as evidence (spec §4.1, CF-02). Persistence failures are
     * surfaced to the caller (CF-10).</p>
     *
     * @return the evidence-based insight evaluation service while
     *         {@link LifecycleState#RUNNING}
     * @throws IllegalStateException in {@code NOT_STARTED}, {@code
     *         INITIALIZING}, {@code FAILED}, or {@code SHUT_DOWN}
     */
    /**
     * WP08-05 (GM-05): publishes the composed Goal Management service; only
     * available in {@code RUNNING} state (same gating as the facade).
     */
    public com.errorocc8.smartstudentbudgettracker.advisor.goal.GoalManagementService
            getGoalManagementService() {
        synchronized (stateLock) {
            if (state != LifecycleState.RUNNING || goalManagementService == null) {
                throw new IllegalStateException(
                        "Feature 3 Goal Management service is only available while"
                        + " the application lifecycle is RUNNING.");
            }
            return goalManagementService;
        }
    }

    /**
     * WP08-05 (AP-02): publishes the composed Action Plan persistence
     * adapter; only available in {@code RUNNING} state.
     */
    public com.errorocc8.smartstudentbudgettracker.advisor.action.ActionPlanPersistenceAdapter
            getActionPlanPersistenceAdapter() {
        synchronized (stateLock) {
            if (state != LifecycleState.RUNNING || actionPlanPersistenceAdapter == null) {
                throw new IllegalStateException(
                        "Feature 3 Action Plan persistence is only available while"
                        + " the application lifecycle is RUNNING.");
            }
            return actionPlanPersistenceAdapter;
        }
    }

    /**
     * WP08-05 (CR01-11): publishes the trigger integration; only available
     * in {@code RUNNING} state. Automatic Draft generation uses the
     * owner-approved R-01 mappings (DEC-01) with all CR11 gates preserved.
     */
    public com.errorocc8.smartstudentbudgettracker.advisor.action.ActionPlanTriggerIntegration
            getActionPlanTriggerIntegration() {
        synchronized (stateLock) {
            if (state != LifecycleState.RUNNING || actionPlanTriggerIntegration == null) {
                throw new IllegalStateException(
                        "Feature 3 Action Plan trigger integration is only"
                        + " available while the application lifecycle is RUNNING.");
            }
            return actionPlanTriggerIntegration;
        }
    }

    /**
     * Final production readiness programme: publishes the production
     * dispatch boundary (R-05 expiry guard + confirmation gate + stale-state
     * protection + idempotency + owner routing to the real F1/F2 executors).
     * Null executors are permitted — an unconfigured owner is disclosed as
     * UNAVAILABLE, never fabricated. Lazy-composed so the executors bind to
     * the F1/F2 services supplied at start().
     */
    public com.errorocc8.smartstudentbudgettracker.advisor.action.ProductionActionDispatchService
            getProductionActionDispatchService() {
        synchronized (stateLock) {
            if (state != LifecycleState.RUNNING || actionPlanPersistenceAdapter == null) {
                throw new IllegalStateException(
                        "Feature 3 Action dispatch is only available while"
                        + " the application lifecycle is RUNNING.");
            }
            if (productionDispatchService == null) {
                com.errorocc8.smartstudentbudgettracker.advisor.action.F1ActionExecutorPort f1Executor =
                        f1ExecutorFactory != null ? f1ExecutorFactory.create() : null;
                com.errorocc8.smartstudentbudgettracker.advisor.action.F2ActionExecutorPort f2Executor =
                        f2ExecutorFactory != null ? f2ExecutorFactory.create() : null;
                var dispatcher = new com.errorocc8.smartstudentbudgettracker.advisor.action.ProductionOwnerActionDispatcher(
                        f1Executor, f2Executor);
                var planning = new com.errorocc8.smartstudentbudgettracker.advisor.action.ActionPlanningService(
                        new com.errorocc8.smartstudentbudgettracker.advisor.action
                                .ActionIdempotencyRegistry(),
                        dispatcher,
                        () -> String.valueOf(java.time.Instant.now()));
                productionDispatchService = new com.errorocc8.smartstudentbudgettracker.advisor.action.ProductionActionDispatchService(
                        actionPlanPersistenceAdapter, planning);
            }
            return productionDispatchService;
        }
    }

    /**
     * Installs the production F1/F2 executor factories (called by the
     * application bootstrap before start()); each factory supplies one
     * executor bound to the owner's real services. Null clears a factory.
     */
    public void setProductionExecutorFactories(
            com.errorocc8.smartstudentbudgettracker.advisor.action.F1ExecutorFactory
                    f1ExecutorFactory,
            com.errorocc8.smartstudentbudgettracker.advisor.action.F2ExecutorFactory
                    f2ExecutorFactory) {
        synchronized (stateLock) {
            this.f1ExecutorFactory = f1ExecutorFactory;
            this.f2ExecutorFactory = f2ExecutorFactory;
        }
    }

    public InsightEvaluationService getInsightEvaluationService() {
        synchronized (stateLock) {
            if (state != LifecycleState.RUNNING || insightEvaluationService == null) {
                throw new IllegalStateException(
                        "InsightEvaluationService is unavailable in lifecycle state "
                        + state + ".");
            }
            return insightEvaluationService;
        }
    }

    /**
     * WS-E (WP08 full-lifecycle): the lifecycle-owned application-layer
     * entry point for a user-initiated Financial Assessment. The GUI calls
     * exactly this method when the user selects Financial Assessment — it
     * never runs automatically at startup, and the GUI implements no
     * financial calculation, evidence assembly, scoring or eligibility
     * rules.
     *
     * <p>Behaviour:</p>
     * <ul>
     *   <li>Rejects requests unless the lifecycle state is RUNNING and the
     *       composed facade is available (shutdown/init/failed-start guards
     *       preserved).</li>
     *   <li>Reads the facade and insight service under {@code stateLock}
     *       but delegates <strong>outside</strong> the lock — the lock is
     *       never held across assembly, scoring, evaluation or persistence
     *       I/O.</li>
     *   <li>Delegates to the existing
     *       {@link AdvisoryFacade#requestFullAssessment} flow (no duplicate
     *       evaluation path).</li>
     *   <li>Shutdown behaviour: a request that has begun is allowed to
     *       complete — cancellation is NOT implemented; the facade
     *       itself rejects publication after shutdown through its own
     *       lifecycle-gated publication port, so no post-shutdown write can
     *       occur. Concurrent assessment requests serialise naturally on
     *       the underlying stores' read paths; each request produces its
     *       own outcome object.</li>
     *   <li>Failures are surfaced, never swallowed.</li>
     * </ul>
     *
     * @param request the application-level advisory request (caller-owned
     *        month-key discipline preserved)
     * @param detectedAt the assessment detection timestamp (insight records)
     * @param insightId the insight id for this evaluation pass
     * @return the complete outcome (assessment result, statuses, insight
     *         outcome/failure, NCF evidence with period association)
     * @throws IllegalStateException when the lifecycle is not RUNNING
     * @throws IllegalArgumentException on a malformed request (propagated
     *         from the facade boundary)
     */
    public AdvisoryFacade.FullAssessmentOutcome requestFullAssessment(
            AdvisoryRequest request, java.time.Instant detectedAt,
            String insightId) {
        AdvisoryFacade facadeSnapshot;
        InsightEvaluationService insightSnapshot;
        synchronized (stateLock) {
            if (state != LifecycleState.RUNNING || advisoryFacade == null) {
                throw new IllegalStateException(
                        "Financial Assessment is unavailable in lifecycle state "
                                + state + ".");
            }
            facadeSnapshot = advisoryFacade;
            insightSnapshot = insightEvaluationService;
        }
        return facadeSnapshot.requestFullAssessment(request, insightSnapshot,
                detectedAt, insightId);
    }

    /**
     * Explicitly shuts down Feature 3 guidance sessions in an idempotent, non-blocking manner.
     *
     * <p>Delegates session cleanup exclusively to {@link AdvisoryFacade#shutdownGuidanceSessions()}
     * outside the internal state lock. Calling {@code shutdown()} while
     * {@link LifecycleState#INITIALIZING} marks a cooperative abort without blocking or
     * deadlocking; calling {@code shutdown()} in {@link LifecycleState#FAILED} or
     * {@link LifecycleState#SHUT_DOWN} is an idempotent no-op preserving terminal state.</p>
     *
     * <p>Graceful shutdown limitation (Option A): once shutdown begins, new sessions and new
     * guidance requests are rejected immediately, while an already-running {@code AIHelper}
     * HTTP request that has passed entry validation cannot be cancelled and may finish
     * gracefully without mutating the cleared session buffer.</p>
     */
    public void shutdown() {
        AdvisoryFacade facadeToClose = null;
        synchronized (stateLock) {
            if (state == LifecycleState.NOT_STARTED) {
                shutdownRequested = true;
                state = LifecycleState.SHUT_DOWN;
                return;
            }
            if (state == LifecycleState.INITIALIZING) {
                shutdownRequested = true;
                return;
            }
            if (state == LifecycleState.RUNNING) {
                shutdownRequested = true;
                facadeToClose = advisoryFacade;
                advisoryFacade = null;
                insightEvaluationService = null;
                state = LifecycleState.SHUT_DOWN;
            }
            // FAILED and SHUT_DOWN are terminal states: idempotent no-op.
        }
        if (facadeToClose != null) {
            facadeToClose.shutdownGuidanceSessions();
        }
    }

    /** @return current {@link LifecycleState} */
    public LifecycleState getState() {
        synchronized (stateLock) {
            return state;
        }
    }

    /**
     * @return the captured {@link RetentionPurgeService.PurgeSummary} once startup purge
     *         returns, or {@code null} if purge has not completed or failed unexpectedly
     */
    public RetentionPurgeService.PurgeSummary getLastPurgeSummary() {
        synchronized (stateLock) {
            return lastPurgeSummary;
        }
    }

    /**
     * @return the captured non-snapshot assessment persistence startup recovery outcome
     *         once recovery completes, or {@code null} if recovery has not completed,
     *         failed, or was not configured on a test-isolated constructor
     */
    public AssessmentPersistenceStartupService.RecoveryOutcome getLastPersistenceRecoveryOutcome() {
        synchronized (stateLock) {
            return lastPersistenceRecoveryOutcome;
        }
    }

    /**
     * Returns a defensive copy of the recovered and published assessment history records
     * while the lifecycle is {@link LifecycleState#RUNNING}.
     *
     * @return published assessment records in append order
     * @throws IllegalStateException if the lifecycle is not {@code RUNNING} or persistence
     *         startup recovery is not configured
     */
    public PersistedAssessmentRecord[] getPublishedAssessments() {
        AssessmentPersistenceStartupService service = requireRunningPersistenceService();
        return service.getPublishedAssessments();
    }

    /**
     * Finds one published assessment record by AssessmentID while the lifecycle is
     * {@link LifecycleState#RUNNING}.
     *
     * @param assessmentId required non-blank AssessmentID
     * @return matching record, or {@code null} when absent
     * @throws IllegalStateException if the lifecycle is not {@code RUNNING} or persistence
     *         startup recovery is not configured
     * @throws IllegalArgumentException if {@code assessmentId} is null or blank
     */
    public PersistedAssessmentRecord findPublishedAssessmentById(String assessmentId) {
        AssessmentPersistenceStartupService service = requireRunningPersistenceService();
        return service.findPublishedAssessmentById(assessmentId);
    }

    private AssessmentPersistenceStartupService requireRunningPersistenceService() {
        synchronized (stateLock) {
            if (state != LifecycleState.RUNNING || advisoryFacade == null) {
                throw new IllegalStateException(
                        "Published assessment history is unavailable in lifecycle state " + state + ".");
            }
            if (persistenceStartupService == null) {
                throw new IllegalStateException(
                        "Assessment persistence startup service is not configured.");
            }
            return persistenceStartupService;
        }
    }

    private AssessmentPersistenceStartupService requireRunningPersistenceServiceForPublication() {
        synchronized (stateLock) {
            if (state != LifecycleState.RUNNING || advisoryFacade == null) {
                throw new IllegalStateException(
                        "Assessment publication is unavailable in lifecycle state " + state + ".");
            }
            if (persistenceStartupService == null) {
                throw new IllegalStateException(
                        "Assessment persistence startup service is not configured.");
            }
            return persistenceStartupService;
        }
    }

    private void markFailed() {
        synchronized (stateLock) {
            advisoryFacade = null;
            state = LifecycleState.FAILED;
        }
    }

    private static String formatNonFatalPurgeWarning(RetentionPurgeService.PurgeSummary summary) {
        StringBuilder warning = new StringBuilder(
                "Warning: Feature 3 startup retention purge reported non-fatal cleanup failure(s):");
        if (!summary.aiLogSucceeded()) {
            warning.append(" [ai_log.txt: ")
                    .append(summary.aiLogError() != null ? summary.aiLogError() : "cleanup failed")
                    .append("]");
        }
        if (!summary.conversationHistorySucceeded()) {
            warning.append(" [f3_conversation_history.txt: ")
                    .append(summary.conversationHistoryError() != null
                            ? summary.conversationHistoryError()
                            : "cleanup failed")
                    .append("]");
        }
        if (!summary.rejectedRequestsSucceeded()) {
            warning.append(" [f3_rejected_requests.txt: ")
                    .append(summary.rejectedRequestsError() != null
                            ? summary.rejectedRequestsError()
                            : "cleanup failed")
                    .append("]");
        }
        return warning.toString();
    }
}
