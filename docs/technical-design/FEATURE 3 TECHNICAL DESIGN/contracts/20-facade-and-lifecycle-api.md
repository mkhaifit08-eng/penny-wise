# Facade and Lifecycle API Contract

**Status:** ACTIVE — actual public API reference
**Last verified:** 2026-12-09 @ `eaebd44` against source (production-readiness sync)
(`advisor/application/AdvisoryFacade.java`, `Feature3ApplicationLifecycle.java`,
`InsightEvaluationService.java`)
**Authority:** source signatures; approved decisions O-1/O-3, FAC-AI-API, PROP-SESSION,
G-03-A3. If this document and the source disagree, the source wins and the discrepancy must
be reported.

---

## 1. Rule: acquire the facade only through the lifecycle

Production/GUI code must **never** instantiate `AdvisoryFacade` directly for runtime
workflows. Obtain it exclusively from `Feature3ApplicationLifecycle` after synchronous
startup recovery completes (O-1). Calling accessors before `start()`, after a startup
failure, or after `shutdown()` throws `IllegalStateException`.

## 2. Application lifecycle — `Feature3ApplicationLifecycle`

```java
// Construction (standard data/ paths; overloads exist for isolated test wiring)
Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle();

// Startup — synchronous, at-most-once; state NOT_STARTED → INITIALIZING → RUNNING
Feature3ApplicationLifecycle.StartupResult startup =
        lifecycle.start(f1Services, f2Adapter);        // f1Services: Feature3CompositionRoot.F1AdapterServices
                                                       // f2Adapter: F2ReadAdapter
// Shutdown — idempotent; closes guidance sessions; disables publication
lifecycle.shutdown();
```

- `StartupResult` is a record: `(LifecycleState state, RetentionPurgeService.PurgeSummary
  purgeSummary)`; `state` is always `RUNNING` on success.
- Startup performs retention purge (D-E-PURGE) → assessment recovery
  (`getLastPersistenceRecoveryOutcome()` exposes the outcome) → goal/action/trigger
  composition → facade composition. A corrupt store fails closed with
  `IllegalStateException` (never partially composed).
- A test-observation overload `start(f1Services, f2Adapter, triggerIntegration)` exists for
  verifying the CR01-11 trigger flow; production callers use the two-arg form.

### Published accessors (RUNNING-gated)

| Method (actual signature) | Returns |
|---|---|
| `AdvisoryFacade getAdvisoryFacade()` | The composed facade |
| `InsightEvaluationService getInsightEvaluationService()` | Insight evaluation service |
| `GoalManagementService getGoalManagementService()` | Goal management service (WP08-05) |
| `ActionPlanPersistenceAdapter getActionPlanPersistenceAdapter()` | Action plan persistence (WP08-05) |
| `ActionPlanTriggerIntegration getActionPlanTriggerIntegration()` | CR01-11 trigger gate (WP08-05) |
| `AssessmentPersistenceStartupService.RecoveryOutcome getLastPersistenceRecoveryOutcome()` | Startup recovery outcome |
| `LifecycleState getState()` | `NOT_STARTED / INITIALIZING / RUNNING / FAILED / SHUT_DOWN` |

### Full-assessment entry point (G-03-A3)

```java
AdvisoryFacade.FullAssessmentOutcome outcome = lifecycle.requestFullAssessment(
        request,                                  // AdvisoryRequest(period, f2BudgetPeriodIds function)
        java.time.Instant detectedAt,             // deterministic clock input
        String insightId);                        // insight correlation id
```
This runs assemble → score → insight evaluation → CR01-11 trigger gate in one
lifecycle-owned call (the facade method below with the composed services and hook).

## 3. `AdvisoryFacade` — assessment

```java
// D-3 Option B evidence-assembly request (no scoring, no publication)
public AdvisoryResult requestAssessment(AdvisoryRequest request) throws AdvisoryValidationException

// Full flow: assemble → score → insight evaluation → CR01-11 trigger gate
public FullAssessmentOutcome requestFullAssessment(
        AdvisoryRequest request,
        InsightEvaluationService insightEvaluationService,
        java.time.Instant detectedAt,
        String insightId)
```

- `AdvisoryRequest` = `(DataPeriod period, Function<YearMonth,String> f2BudgetPeriodIds)` —
  the caller owns the month-key discipline (CR-03 Option A rule 2); null/invalid arguments
  throw `AdvisoryValidationException` before any delegation.
- `AdvisoryResult` = `(successful, input, supplemental, failedStage, failureReason,
  aggregateReason)` — evidence insufficiency is **not** a failure.
- `FullAssessmentOutcome` record fields, in order: `result, input, failedStage,
  failureReason, insightFailure, insightOutcome, monthlyNetCashFlow,
  monthlyNetCashFlowPeriods`. A `NOT_PRODUCED` FHS returns `failedStage="scoring"` with the
  NCF arrays still carried and insight evaluation skipped. Trigger failures surface in
  `insightFailure` (never swallowed, assessment not invalidated).

## 4. `AdvisoryFacade` — AI guidance (FAC-AI-API, additive)

```java
public String startGuidanceSession()                          // F3-issued UUID; replaces any active session
public AdvisoryGuidanceResult requestGuidance(AdvisoryGuidanceRequest request)
public void endGuidanceSession(String sessionId)              // closed sessions fail closed on reuse
public void shutdownGuidanceSessions()                        // PROP-SESSION shutdown close
```

- `AdvisoryGuidanceRequest` = `(sessionId, query, educationLevelConsent, educationLevel,
  assessmentContext)`.
- `AdvisoryGuidanceResult` = `(outcome, message, clarificationPrompts, sourceAttributions,
  rejectionReasonCode)`; `GuidanceOutcome` ∈ `ANSWERED / CLARIFICATION_REQUIRED /
  REJECTED_OUT_OF_SCOPE / FALLBACK_AI_UNAVAILABLE / FALLBACK_LOGGING_FAILED`.
- Only `IN_SCOPE` queries reach `AiTransportPort` (rejected/clarified/invalid-session never
  do). Binding rules: PROP-PROHIB (mixed safe+prohibited → whole-request rejection),
  PROP-BOUND (null/blank/control chars → `AdvisoryValidationException`; >4,000 non-blank
  chars → `INPUT_BOUND_EXCEEDED`, no silent truncation), SG-10-BOUND (≤6 exchanges /
  ≤6,000 context chars, oldest complete exchange evicted first).

## 5. `AdvisoryFacade` — assessment publication (O-3)

```java
public PersistedAssessmentRecord publishAssessment(
        FinancialAssessmentResult result,
        AssessmentSnapshot candidateSnapshot,
        String snapshotPurpose)
```
Gating: only from a `RUNNING` lifecycle whose recovery completed cleanly (not unconfigured,
`SHUT_DOWN`, or `DEGRADED_READ_ONLY`); `result` must carry `FhsStatus.ASSESSED` or
`PROVISIONAL` (`NOT_PRODUCED` rejected before any disk write); `candidateSnapshot` required.
Publication goes through the WAL-backed persistence service — never through repository
classes exposed to GUI callers.

## 6. Insight evaluation — `InsightEvaluationService`

```java
public EvaluationOutcome evaluateFromAssessmentResult(
        FinancialAssessmentResult result, AssessmentInput input, DataPeriod period,
        Instant detectedAt, String insightId, BigDecimal[] monthlyNetCashFlow)
public EvaluationOutcome evaluateAll(AssessmentInput input, ...)
public EvaluationOutcome evaluateBudgetPerformanceThreshold(...)
```
- `EvaluationOutcome` = generated `InsightRecord[]` + skipped reasons (`hasGeneratedInsights()`).
- Records are persisted (orchestrator write-before-return) before the outcome returns.
- CR01-11: Java detects from evidence; conversational queries and AI text are structurally
  excluded from trigger evidence.

## 7. Goal and Action Plan accessors (WP08-05)

```java
// GoalManagementService (obtained from the lifecycle)
GoalRecord createGoal(GoalType type, String title, BigDecimal targetAmount, String linkedF1TargetId)
GoalRecord[] getAllGoals();  GoalRecord findGoal(String goalId);
GoalRecord transitionGoal(String goalId, GoalLifecycleState to);   // model-validated, terminal-restricted
GoalRecord recordProgress(String goalId, BigDecimal value, Instant at, String note);
BigDecimal readLinkedBalance(String goalId);                        // null = unavailable, never zero
GoalLifecycleState[] getTransitionHistory(String goalId);           // actual recorded transitions

// ActionPlanPersistenceAdapter
void registerDraft(String insightFamilyId, String assessmentPeriod, ActionRequest draftRequest);
void recordDispatchAttempt(String insightFamilyId, String assessmentPeriod);  // PENDING persisted BEFORE dispatch
void recordOutcome(String insightFamilyId, String assessmentPeriod, ActionResponse outcome,
        ActionPlanLifecycle resultingLifecycle);
boolean hasActivePlan(...); boolean isDispatchUnresolved(...);
ActionRequest findRequest(...); ActionResponse findLatestResponse(...);
```
Dispatch for Draft plans runs through the production boundary
`ProductionActionDispatchService.confirmAndDispatch(familyId, period, payloadOverride,
currentSourceState)` (R-05 expiry guard → crash-window guard → CR11-C confirmation →
`ActionPlanningService.dispatch` with confirmation gate, stale-state conflict and
idempotency reservation → verbatim outcome persistence). Direct
`ActionPlanningService.dispatch(ActionRequest)` remains available for pre-confirmed
requests. F1/F2 execution is **PRODUCTION**: `ProductionOwnerActionDispatcher` routes to
`F1SavingsActionExecutor` (SAVINGS-TRANSFER-PROPOSED, SAVINGS-TARGET-UPDATE-PROPOSED via
the real `SavingsService`) and `F2BudgetActionExecutor` (BUDGET-SET-PROPOSED,
BUDGET-ADJUST-PROPOSED, SPEND-CAP-PROPOSED via the real `BudgetPlannerService`), installed
via `Feature3ApplicationLifecycle.setProductionExecutorFactories(F1ExecutorFactory,
F2ExecutorFactory)`. Owner validation is authoritative; unsupported action types
(including DEBT-PAYMENT-PROPOSED) return `STATUS_UNAVAILABLE` — no simulated outcomes.
`readLinkedBalance` reads the real F1 balance via `F1SavingsTargetServiceAdapter` when the
F1 service is wired (null remains the unavailable/unknown disclosure, never zero).

## 8. Exceptions and failure contract

| Exception | Meaning / handling |
|---|---|
| `AdvisoryValidationException` (`IllegalArgumentException`) | Malformed external input at the facade/classifier boundary |
| `StateIntegrityException` (`IllegalStateException`) | A wired F1/F2 service failed integrity during retrieval; propagates unchanged |
| `RejectedRequestLoggingException` (`RuntimeException`) | Rejected-request audit write failed; thrown before transport (fail closed) |
| `AIServiceException` | AI service could not produce a safe logged response |
| `AILoggingException extends AIServiceException` | Strictly `ai_log.txt` response-logging failure; caught separately, never by string matching |
| `PersistenceFormatException` | Codec/header/record corruption — fail-closed load |
| `IllegalStateException` at startup | Corrupt goal/action store — startup aborted (fail closed) |

## 9. Lifecycle constraints summary

- One active guidance session per application instance; closed/unknown/superseded sessions
  fail closed; application shutdown closes the active session.
- `requestFullAssessment` on a non-`RUNNING` lifecycle throws `IllegalStateException`.
- `publishAssessment` after shutdown permanently fails on retained references.
- Insight evaluation and publication never run for an incomplete (`NOT_PRODUCED`)
  assessment — but the assembler's NCF evidence is still disclosed in the outcome.
