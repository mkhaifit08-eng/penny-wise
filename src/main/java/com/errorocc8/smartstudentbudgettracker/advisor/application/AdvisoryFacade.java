package com.errorocc8.smartstudentbudgettracker.advisor.application;

import com.errorocc8.smartstudentbudgettracker.advisor.ai.AdvisoryGuidanceService;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentInput;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.exception.AdvisoryValidationException;
import com.errorocc8.smartstudentbudgettracker.advisor.exception.StateIntegrityException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.AssessmentSnapshot;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.PersistedAssessmentRecord;

/**
 * The application-facing boundary for the Financial Advisor workflow
 * (ARCHITECTURE §2/§4.3 presentation boundary; WP06-05, FAC-1..FAC-4
 * approved; extended in WP09-03 under FAC-AI-API Option A; extended in
 * WP08-02-CORRECTION-02 under owner decision O-3). A thin boundary layer:
 * for assessment requests it validates the external request, delegates
 * exactly once to {@link EvidenceAssembler}, and translates the outcome into
 * the stable {@link AdvisoryResult} contract; for AI guidance workflows it
 * delegates session lifecycle and guidance requests to
 * {@link AdvisoryGuidanceService}; for post-scoring assessment publication
 * (O-3) it delegates to the internal {@link AssessmentPersistenceStartupService}
 * boundary — no business rules, no status fabrication, no integration or
 * storage-engine internals exposed to GUI consumers.
 *
 * <p>Failure semantics (WP05/WP06 conventions): malformed external requests
 * raise {@link AdvisoryValidationException} at this boundary; assembly-stage
 * failures are returned as failed results with the stage and reason
 * preserved verbatim; evidence insufficiency is NOT a failure (it lives in
 * the input's non-AVAILABLE slot statuses); {@code StateIntegrityException}
 * and every other runtime exception propagate unchanged (no swallowing).</p>
 *
 * <p>C-03 statelessness: the facade holds only its three final injected
 * dependencies ({@link EvidenceAssembler}, {@link AdvisoryGuidanceService},
 * and the immutable {@code AssessmentPublicationPort} binding); it holds no
 * mutable per-request instance state, no synchronization, and no caching.
 * Concurrent-use safety is therefore INHERITED, not guaranteed: it depends
 * on the underlying {@link EvidenceAssembler} (and its F1/F2 dependencies,
 * whose F1 read paths are snapshot-based — concurrent mutation of those
 * services during a request is the caller's concern),
 * {@link AdvisoryGuidanceService} (which owns active guidance session state),
 * and {@link AssessmentPersistenceStartupService} (which serializes
 * recovery/publication under its internal persistence lock).</p>
 *
 * <p>D-3 Option B historical baseline and owner-approved additive extensions:
 * {@link #requestAssessment(AdvisoryRequest)} remains strictly D-3 Option B
 * (evidence assembly only — no scoring, no {@code FinancialAssessmentResult},
 * no coordinator invocation, no snapshot capture, and no persistence writes).
 * AI guidance was additively routed through {@link AdvisoryGuidanceService}
 * in WP09-03 (FAC-AI-API Option A). Post-scoring assessment publication was
 * additively exposed via
 * {@link #publishAssessment(FinancialAssessmentResult, AssessmentSnapshot, String)}
 * in WP08-02-CORRECTION-02 (owner decision O-3), keeping
 * {@link AssessmentPersistenceStartupService} as the internal persistence
 * implementation boundary and preserving lifecycle gating and C-4 fail-closed
 * semantics.</p>
 */
public final class AdvisoryFacade {

    /**
     * Package-private publication seam keeping {@link AssessmentPersistenceStartupService},
     * {@code AssessmentTransactionCoordinator}, repositories, WAL internals, and
     * {@code IdCounterManager} hidden from external/GUI callers while allowing
     * {@link Feature3ApplicationLifecycle} to enforce {@code RUNNING}-only lifecycle gating.
     */
    @FunctionalInterface
    interface AssessmentPublicationPort {
        PersistedAssessmentRecord publishAssessment(
                FinancialAssessmentResult result,
                AssessmentSnapshot candidateSnapshot,
                String snapshotPurpose);
    }

    private final EvidenceAssembler assembler;
    private final AdvisoryGuidanceService guidanceService;
    private final AssessmentPublicationPort publicationPort;
    // WP08-05 corrective F-02: the CR01-11 automatic Draft-generation hook,
    // invoked by the full-assessment flow AFTER the insight evaluation
    // returns persisted Insight records. Nullable — when absent the flow is
    // unchanged. Accepts an InsightRecord[] ONLY (CR11-A: no query/AI path).
    private final java.util.function.BiFunction<com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightRecord[], com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod, String[]> actionPlanTriggerHook;

    /**
     * @param assembler the fully wired evidence assembler (D-4 wiring is
     *        external and out of scope)
     */
    public AdvisoryFacade(EvidenceAssembler assembler) {
        this(assembler, new AdvisoryGuidanceService(), unconfiguredPublicationPort());
    }

    /**
     * @param assembler the fully wired evidence assembler
     * @param guidanceService the Feature 3 AI guidance orchestrator (FAC-AI-API Option A)
     */
    public AdvisoryFacade(EvidenceAssembler assembler, AdvisoryGuidanceService guidanceService) {
        this(assembler, guidanceService, unconfiguredPublicationPort());
    }

    /**
     * Package-private additive constructor wiring an explicit
     * {@link AssessmentPersistenceStartupService} without exposing internal
     * persistence wiring as a public constructor to external/GUI callers.
     */
    AdvisoryFacade(
            EvidenceAssembler assembler,
            AdvisoryGuidanceService guidanceService,
            AssessmentPersistenceStartupService persistenceStartupService) {
        this(assembler, guidanceService,
                requirePersistenceService(persistenceStartupService)::publishAssessment);
    }

    /**
     * Package-private canonical constructor used by {@link Feature3CompositionRoot}
     * and {@link Feature3ApplicationLifecycle} to bind lifecycle-gated assessment
     * publication.
     */
    AdvisoryFacade(
            EvidenceAssembler assembler,
            AdvisoryGuidanceService guidanceService,
            AssessmentPublicationPort publicationPort) {
        this(assembler, guidanceService, publicationPort, null);
    }

    /**
     * WP08-05 corrective F-02: composition seam wiring the CR01-11 trigger
     * hook. The hook is invoked only after insight evaluation returns
     * persisted records; it may be null (flow unchanged).
     */
    AdvisoryFacade(
            EvidenceAssembler assembler,
            AdvisoryGuidanceService guidanceService,
            AssessmentPublicationPort publicationPort,
            java.util.function.BiFunction<com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightRecord[],
                    com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod, String[]> actionPlanTriggerHook) {
        if (assembler == null) {
            throw new IllegalArgumentException(
                    "EvidenceAssembler is required (composition root, D-4).");
        }
        if (guidanceService == null) {
            throw new IllegalArgumentException(
                    "AdvisoryGuidanceService is required (FAC-AI-API).");
        }
        if (publicationPort == null) {
            throw new IllegalArgumentException(
                    "AssessmentPublicationPort is required (O-3).");
        }
        this.assembler = assembler;
        this.guidanceService = guidanceService;
        this.publicationPort = publicationPort;
        this.actionPlanTriggerHook = actionPlanTriggerHook;
    }

    /**
     * WP08-05 corrective F-02: no-port variant used by composition paths
     * whose publishAssessment must fail closed (O-3 gate lives in
     * publishAssessment/unconfiguredPublicationPort, not in composition).
     * The CR01-11 trigger hook is still wired.
     */
    AdvisoryFacade(
            EvidenceAssembler assembler,
            AdvisoryGuidanceService guidanceService,
            java.util.function.BiFunction<com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightRecord[],
                    com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod, String[]> actionPlanTriggerHook) {
        this(assembler, guidanceService, unconfiguredPublicationPort(),
                actionPlanTriggerHook);
    }

    /**
     * Runs one advisory assessment-evidence request.
     *
     * @param request the application-level request
     * @return the stable outcome; never null
     * @throws AdvisoryValidationException when the request is malformed
     *         (null request, null period, null month-key function, invalid
     *         period) — validation happens at this boundary, before any
     *         delegation
     * @throws com.errorocc8.smartstudentbudgettracker.advisor.exception
     *         .StateIntegrityException propagated unchanged when a wired F1/F2
     *         service fails its integrity during assembly
     */
    public AdvisoryResult requestAssessment(AdvisoryRequest request) {
        // (1) external-request validation at the boundary (WP05 convention)
        if (request == null) {
            throw new AdvisoryValidationException("request must not be null.");
        }
        if (request.period() == null) {
            throw new AdvisoryValidationException(
                    "request.period must not be null.");
        }
        if (request.f2BudgetPeriodIds() == null) {
            throw new AdvisoryValidationException(
                    "request.f2BudgetPeriodIds must not be null (the caller "
                    + "owns the month-key discipline, CR-03 Option A rule 2).");
        }
        DataPeriod period = request.period();
        if (period.getEndPeriod().isBefore(period.getStartPeriod())) {
            throw new AdvisoryValidationException(
                    "request.period is invalid: end before start.");
        }

        // (2) delegate exactly once — no retrieval, mapping, aggregation or
        // validation already performed by the assembler is repeated here
        EvidenceAssembler.AssemblyOutcome outcome =
                assembler.assemble(period, request.f2BudgetPeriodIds());

        // (3) translate: payloads preserved BY IDENTITY; stages and reasons
        // verbatim; aggregate disclosures preserved (C-02: the WP06-04
        // AssemblyOutcome carries non-fatal aggregate disclosures in its
        // failureReason position with a null failedStage — mapped here into
        // the advisory result's aggregateReason position; the approved
        // 4-field record is NOT modified)
        if (outcome.isSuccess()) {
            String nonFatal = outcome.failureReason() != null
                    ? outcome.failureReason() : null;
            return new AdvisoryResult(true, outcome.input(),
                    outcome.supplemental(), null, null, nonFatal);
        }
        return new AdvisoryResult(false, null, null, outcome.failedStage(),
                outcome.failureReason(), null);
    }

    /**
     * G-03-A3 lifecycle integration (WP08 consolidated batch): the production
     * insight-evaluation seam. Runs the complete assessment flow over
     * assembler-produced evidence only — no caller-supplied financial
     * evidence enters this path:
     * <ol>
     *   <li>assemble ({@code EvidenceAssembler.assemble} — the SAME outcome
     *       {@link #requestAssessment} uses, including the F1-computed
     *       per-month Net Cash Flow arrays);</li>
     *   <li>score ({@code FinancialAssessmentEngine.assess} — the G-02
     *       engine, Java authoritative);</li>
     *   <li>evaluate insights through the EXACT existing
     *       {@code InsightEvaluationService.evaluateFromAssessmentResult}
     *       signature, passing the assembler-produced monthly NCF arrays
     *       (values and periods preserved verbatim; incomplete months are
     *       never fabricated or zeroed — the FSI trigger's own eligibility
     *       and skip-reason rules apply unchanged).</li>
     * </ol>
     * AI is advisory-only and never consulted here; a scoring or insight
     * failure does not corrupt the assessment evidence and is surfaced, not
     * swallowed. Insight evaluation requires a wired evaluation service
     * (lifecycle-owned); without one the flow still assembles and scores,
     * reporting insights as unavailable in the outcome.
     */
    public FullAssessmentOutcome requestFullAssessment(AdvisoryRequest request,
            InsightEvaluationService insightEvaluationService,
            java.time.Instant detectedAt, String insightId) {
        // (1) boundary validation identical to requestAssessment
        AdvisoryValidationException validationFailure = validateRequest(request);
        if (validationFailure != null) {
            throw validationFailure;
        }
        DataPeriod period = request.period();

        // (2) assemble — production evidence only
        EvidenceAssembler.AssemblyOutcome outcome =
                assembler.assemble(period, request.f2BudgetPeriodIds());
        if (!outcome.isSuccess()) {
            return new FullAssessmentOutcome(null, null, outcome.failedStage(),
                    outcome.failureReason(), null, null, null, null);
        }

        // (3) score — G-02 engine over the assembled input
        com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                .FinancialAssessmentResult result =
                com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                        .FinancialAssessmentEngine.assess(outcome.input(),
                        outcome.supplemental(), false,
                        detectedAt == null
                                ? java.time.Instant.now().toString()
                                : detectedAt.toString());
        if (result.getFhsStatus() == null
                || result.getFhsStatus() == com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus.NOT_PRODUCED) {
            // Failed/incomplete assessments are never evaluated or published
            return new FullAssessmentOutcome(result, outcome.input(), "scoring",
                    "Assessment incomplete: no overall FHS produced; insight"
                            + " evaluation skipped", null, null,
                    outcome.monthlyNetCashFlow(), outcome.monthlyNetCashFlowPeriods());
        }

        // (4) evaluate — the EXISTING signature and argument order; the
        // assembler-produced monthly NCF (values + periods) is the ONLY
        // source of FSI trend evidence here.
        InsightEvaluationService.EvaluationOutcome insightOutcome = null;
        String insightFailure = null;
        if (insightEvaluationService != null) {
            try {
                insightOutcome = insightEvaluationService
                        .evaluateFromAssessmentResult(result, outcome.input(),
                                period, detectedAt, insightId,
                                outcome.monthlyNetCashFlow());
            } catch (java.io.IOException | com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException
                    | RuntimeException insightFailureEx) {
                // A failure in insight detection must not corrupt or invalidate
                // the otherwise-valid assessment: surfaced, never swallowed.
                insightFailure = "insight evaluation failed: "
                        + insightFailureEx.getMessage();
            }
        } else {
            insightFailure = "insight evaluation unavailable: no evaluation"
                    + " service wired";
        }

        // WP08-05 corrective F-02: CR01-11 automatic Draft-generation gate.
        // Invoked ONLY after the insight evaluation returned (the
        // orchestrator's write-before-return ordering guarantees every
        // generated InsightRecord is persisted). The hook accepts persisted
        // InsightRecord[] only — no conversational-query or AI-generated
        // path exists into it (CR11-A). Failures are surfaced in the same
        // insightFailure disclosure channel (never swallowed); the
        // assessment itself is not invalidated by a trigger failure.
        String triggerFailure = null;
        if (actionPlanTriggerHook != null && insightOutcome != null) {
            try {
                actionPlanTriggerHook.apply(insightOutcome.getGenerated(),
                        period);
            } catch (RuntimeException triggerFailureEx) {
                // The hook contract is unchecked (the composition-root
                // wrapper converts persistence failures into
                // IllegalStateException before they reach this seam).
                triggerFailure = "action plan trigger evaluation failed: "
                        + triggerFailureEx.getMessage();
            }
        }

        return new FullAssessmentOutcome(result, outcome.input(), null,
                outcome.failureReason(),
                insightOutcome == null
                        ? insightFailure : (triggerFailure != null
                                ? triggerFailure : null),
                insightOutcome, outcome.monthlyNetCashFlow(),
                outcome.monthlyNetCashFlowPeriods());
    }

    /** Shared boundary validation; returns the exception to throw, or null. */
    private AdvisoryValidationException validateRequest(AdvisoryRequest request) {
        if (request == null) {
            return new AdvisoryValidationException("request must not be null.");
        }
        if (request.period() == null) {
            return new AdvisoryValidationException(
                    "request.period must not be null.");
        }
        if (request.f2BudgetPeriodIds() == null) {
            return new AdvisoryValidationException(
                    "request.f2BudgetPeriodIds must not be null (the caller "
                    + "owns the month-key discipline, CR-03 Option A rule 2).");
        }
        if (request.period().getEndPeriod()
                .isBefore(request.period().getStartPeriod())) {
            return new AdvisoryValidationException(
                    "request.period is invalid: end before start.");
        }
        return null;
    }

    /**
     * The production full-assessment outcome (G-03-A3): scoring result,
     * assembled input, optional failure disclosure, the insight evaluation
     * outcome (null when evaluation did not run), and the assembler-produced
     * monthly NCF evidence with its period association preserved.
     */
    public record FullAssessmentOutcome(
            com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                    .FinancialAssessmentResult result,
            AssessmentInput input,
            String failedStage,
            String failureReason,
            String insightFailure,
            InsightEvaluationService.EvaluationOutcome insightOutcome,
            java.math.BigDecimal[] monthlyNetCashFlow,
            java.time.YearMonth[] monthlyNetCashFlowPeriods) {

        /** @return true when assembly and scoring completed successfully */
        public boolean isScored() {
            return result != null && input != null;
        }
    }

    /**
     * Starts a new Feature 3-owned AI guidance session using a generated UUID.
     * Any previous active session on this instance is closed and replaced (PROP-SESSION Option A).
     *
     * @return the newly active F3-issued UUID {@code sessionId}
     */
    public String startGuidanceSession() {
        return guidanceService.startGuidanceSession();
    }

    /**
     * Explicitly closes the active guidance session matching {@code sessionId} and
     * clears its historical turn buffer so it can never be reused (PROP-SESSION Option A).
     *
     * @param sessionId F3-issued active UUID session identifier
     * @throws AdvisoryValidationException if {@code sessionId} is null, blank, unknown,
     *         already closed, or superseded
     */
    public void endGuidanceSession(String sessionId) {
        guidanceService.endGuidanceSession(sessionId);
    }

    /**
     * Executes one free-form AI guidance request through deterministic scope validation,
     * fail-closed rejected-request audit logging, bounded active-session context, and
     * central {@code AIHelper} transport (FAC-AI-API Option A).
     *
     * @param request guidance request carrying an F3-issued active {@code sessionId}
     * @return immutable guidance result; never null
     */
    public AdvisoryGuidanceResult requestGuidance(AdvisoryGuidanceRequest request) {
        return guidanceService.requestGuidance(request);
    }

    /** Closes any active guidance session cleanly during application shutdown. */
    public void shutdownGuidanceSessions() {
        guidanceService.closeOnShutdown();
    }

    /**
     * Publishes a completed post-scoring {@link FinancialAssessmentResult} and its
     * paired candidate {@link AssessmentSnapshot} through the internal Feature 3
     * write-ahead journal persistence boundary (owner decision O-3; G-19(b)).
     *
     * <p><strong>Preconditions for application / GUI callers:</strong></p>
     * <ul>
     *   <li>This {@link AdvisoryFacade} must be obtained from a {@code RUNNING}
     *       {@link Feature3ApplicationLifecycle#getAdvisoryFacade()} instance whose
     *       startup persistence recovery completed cleanly (not unconfigured, not
     *       shut down, and not in {@code DEGRADED_READ_ONLY} journal mode).</li>
     *   <li>{@code result} must be non-null and carry a produced overall Financial
     *       Health Score status ({@link FhsStatus#ASSESSED} or
     *       {@link FhsStatus#PROVISIONAL}); incomplete assessments with
     *       {@link FhsStatus#NOT_PRODUCED} are rejected before any disk write.</li>
     *   <li>{@code candidateSnapshot} must be non-null and carry valid snapshot
     *       provenance/source metadata; {@code snapshotPurpose} is optional:
     *       {@code null} means the candidate snapshot's own existing purpose
     *       is used, while any supplied value must be non-blank (validated only
     *       after the C-4 gate has been passed; see the validation order below).</li>
     * </ul>
     *
     * <p><strong>Current C-4 external dependency limitation:</strong> until the
     * shared {@code data/id_counters.txt} contract ({@code F3_ASSESSMENT} and
     * {@code F3_SNAPSHOT}) is jointly approved and wired into production, this
     * method fails closed with {@link IllegalStateException} citing C-4 and writes
     * zero partial WAL, history, snapshot, or counter state.</p>
     *
     * <p><strong>Coordinator validation order</strong> (after the lifecycle and
     * startup-recovery checks and the null/incomplete-result checks above):</p>
     * <ol>
     *   <li>C-4 availability gate ({@link IllegalStateException} while no approved
     *       {@code IdCounterManager} is wired).</li>
     *   <li>Effective snapshot purpose resolution and validation
     *       ({@link IllegalArgumentException} when blank).</li>
     *   <li>Journal health check.</li>
     *   <li>ID allocation.</li>
     *   <li>WAL and persistence transaction.</li>
     * </ol>
     * <p>Consequently, blank-purpose {@link IllegalArgumentException} validation
     * occurs only once the C-4 gate has been passed. While C-4 is unresolved, the
     * C-4 {@link IllegalStateException} takes precedence, even for a blank purpose.
     * In every case, no ID counter is incremented and no WAL, history, or snapshot
     * write occurs before the purpose is validated.</p>
     *
     * @param result completed domain assessment result with a produced overall FHS
     * @param candidateSnapshot non-null candidate snapshot carrying source provenance
     *        (allocated {@code assessmentId} and {@code snapshotId} are assigned by
     *        the persistence coordinator during transaction preparation)
     * @param snapshotPurpose purpose label for the paired snapshot; {@code null}
     *        selects the candidate snapshot's existing purpose, otherwise the value
     *        must be non-blank (empty or whitespace-only is rejected before any ID
     *        allocation or write, but only after the C-4 gate has been passed)
     * @return immutable {@link PersistedAssessmentRecord} pairing the allocated
     *         {@code assessmentId}, allocated {@code snapshotId}, and {@code result}
     * @throws IllegalArgumentException if {@code result} or {@code candidateSnapshot}
     *         is {@code null}, if {@code result.getFhsStatus()} is {@code null} or
     *         {@link FhsStatus#NOT_PRODUCED}, or if the effective
     *         {@code snapshotPurpose} (supplied value, or the candidate's own purpose
     *         when {@code null}) is blank, once the C-4 gate has been passed (while
     *         C-4 is unresolved, the C-4 {@link IllegalStateException} takes
     *         precedence); rejection occurs before any ID counter
     *         increment, WAL write, history write, or snapshot write
     * @throws IllegalStateException if called on a standalone facade not wired by
     *         {@link Feature3ApplicationLifecycle}, if called on a retained facade
     *         reference after {@link Feature3ApplicationLifecycle#shutdown()}, if the
     *         C-4 shared ID counter contract is not yet wired, or if a post-commit
     *         destination persistence write fails
     * @throws StateIntegrityException if startup persistence recovery has not completed
     *         or if the write-ahead journal is in {@code DEGRADED_READ_ONLY} mode
     */
    public PersistedAssessmentRecord publishAssessment(
            FinancialAssessmentResult result,
            AssessmentSnapshot candidateSnapshot,
            String snapshotPurpose) {
        return publicationPort.publishAssessment(result, candidateSnapshot, snapshotPurpose);
    }

    private static AssessmentPersistenceStartupService requirePersistenceService(
            AssessmentPersistenceStartupService persistenceStartupService) {
        if (persistenceStartupService == null) {
            throw new IllegalArgumentException(
                    "AssessmentPersistenceStartupService is required (O-3).");
        }
        return persistenceStartupService;
    }

    private static AssessmentPublicationPort unconfiguredPublicationPort() {
        return (result, candidateSnapshot, snapshotPurpose) -> {
            throw new IllegalStateException(
                    "Assessment publication is not configured on this standalone"
                            + " AdvisoryFacade; obtain the RUNNING facade from"
                            + " Feature3ApplicationLifecycle.");
        };
    }

    // Suppress unused-import warning risks: AssessmentInput is referenced
    // only through the result type's signature documentation.
    static { AssessmentInput.class.getName(); }
}
