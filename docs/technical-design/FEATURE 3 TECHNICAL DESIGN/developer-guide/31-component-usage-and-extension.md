# Component Usage and Extension Guide

**Status:** ACTIVE — examples checked against actual source signatures
**Last verified:** 2026-12-09 @ `eaebd44` (production-readiness sync)
**Companion:** `../contracts/20-facade-and-lifecycle-api.md` (full API contract),
`../contracts/21-cross-feature-integration.md` (pending dependencies),
`../contracts/23-persistence-formats.md` (schemas).

---

## 1. Assessment (evidence assembly + scoring)

```java
Feature3ApplicationLifecycle lifecycle = new Feature3ApplicationLifecycle();
lifecycle.start(f1Services, f2Adapter);                    // f1Services: Feature3CompositionRoot.F1AdapterServices

AdvisoryFacade facade = lifecycle.getAdvisoryFacade();

// Evidence-only request (WP06-05 contract)
AdvisoryResult result = facade.requestAssessment(
        new AdvisoryRequest(new DataPeriod(month, month),
                            ym -> f2PeriodIdFor(ym)));   // caller owns month-key discipline

// Full flow: assemble → score → insights → CR01-11 trigger gate
AdvisoryFacade.FullAssessmentOutcome outcome = lifecycle.requestFullAssessment(
        new AdvisoryRequest(new DataPeriod(start, end), monthKeyFn),
        Instant.now(), "INS-CORR-0001");
```

- Read `outcome.result().getFhsStatus()` (`ASSESSED / PROVISIONAL / NOT_PRODUCED`) and
  per-domain results via `outcome.result().getDomains()`.
- `outcome.monthlyNetCashFlow()` / `monthlyNetCashFlowPeriods()` carry F1-computed per-month
  NCF (oldest→newest) even when the overall FHS is `NOT_PRODUCED`.
- Extension point: adding a new indicator means extending
  `FinancialMetricCalculator` + `ScoringFunctions` + `DomainAssessmentAggregator` — the
  scoring formulas are the approved §27.3 baselines; do not change them without an owner
  decision.

## 2. Insight evaluation

```java
InsightEvaluationService evaluation = lifecycle.getInsightEvaluationService();
InsightEvaluationService.EvaluationOutcome outcome =
        evaluation.evaluateFromAssessmentResult(result, input, period,
                detectedAt, insightId, outcomeNcfArray);   // NCF: FSI trend evidence
for (InsightRecord record : outcome.getGenerated()) { /* lifecycle, persistence done */ }
for (String skip : outcome.getSkippedReasons()) { /* disclosed, never swallowed */ }
```
Insights are **evidence-triggered only** — never from user queries or AI text. The
orchestrator persists records before returning. Severity, family (CII fingerprint) and
recurrence behaviour are handled by `InsightLifecycleManager`.

## 3. Guidance sessions

```java
String sessionId = facade.startGuidanceSession();
AdvisoryGuidanceResult result = facade.requestGuidance(new AdvisoryGuidanceRequest(
        sessionId,
        "Why is my Budget Utilisation Ratio above 100% this month?",
        true,                       // educationLevelConsent — explicit, per-request
        "Undergraduate Year 1",
        assessmentResultOrNull));   // optional AdvisoryResult context
switch (result.outcome()) {
    case ANSWERED -> use(result.message());
    case CLARIFICATION_REQUIRED -> show(result.clarificationPrompts());
    case REJECTED_OUT_OF_SCOPE -> disclose(result.rejectionReasonCode());
    case FALLBACK_AI_UNAVAILABLE, FALLBACK_LOGGING_FAILED -> disclose(result.message());
}
facade.endGuidanceSession(sessionId);
```
Scope rules (classifier), session bounds, consent gating and logging behaviour are contract
matter — see `../contracts/22-ai-integration-contract.md`. Extension point: the classifier's
policy tables are owner-controlled (SG-12-THRESH); do not weaken rules to make requests pass.

## 4. Goal management

```java
GoalManagementService goals = lifecycle.getGoalManagementService();

GoalRecord goal = goals.createGoal(GoalRecord.GoalType.SAVINGS,
        "Emergency fund", new BigDecimal("6000.00"), "F1TGT-0001");  // SAVINGS requires the F1 target id
goals.transitionGoal(goal.getGoalId(), GoalLifecycleState.ACTIVE);
goals.recordProgress(goal.getGoalId(), new BigDecimal("1000.00"),
        Instant.now(), "first deposit");

GoalLifecycleState[] history = goals.getTransitionHistory(goal.getGoalId()); // ACTUAL transitions
BigDecimal linked = goals.readLinkedBalance(goal.getGoalId());               // null = unavailable, never zero
```

- Lifecycle validation and terminal-state restrictions come from the model
  (`GoalLifecycleState.validateTransition`) — invalid transitions throw.
- `readLinkedBalance` reads the real F1 balance through
  `F1SavingsTargetServiceAdapter` (wired by the lifecycle when the F1 `SavingsService` is
  supplied): an actual RM0.00 balance is a valid zero; unknown/blank/inactive/unavailable
  targets return null — never zero-substituted. `F1SavingsTargetAdapter` (null-disclosing)
  remains the fallback when no savings service is supplied.
- Persistence (`GoalFileStore`) records the actual transition history; restart replays it
  through the validated model API. Progress history is append-only.

## 5. Action Plan lifecycle

```java
ActionPlanPersistenceAdapter plans = lifecycle.getActionPlanPersistenceAdapter();

// CR01-11: Drafts are created only from persisted Insight evidence via
// ActionPlanTriggerIntegration (invoked by the full-assessment flow) using the
// DEC-01 approved mapping (BPI/SPI/DPPI/SBI generate Drafts; FSI/UFAI are
// advisory-only; FGI excluded) — see ../contracts/24-decision-register.md.

// Dispatch coordination (after explicit user confirmation):
ActionRequest request = new ActionRequest(
        actionId, "F1", "ADJUST_SAVINGS_TARGET", "F1TGT-0001",
        "rev-1",                      // expectedState — revalidated before dispatch
        "amount=2500.00",
        true,                         // userConfirmation (CA-21 Option C)
        "Adjust emergency savings target to RM2,500.");
ActionResponse response = new ActionPlanningService(registry, dispatcher, stateSupplier)
        .dispatch(request);
// ResponseCode (processing) ≠ ExecutionStatus (outcome); UNKNOWN carries
// knownResultReference — resolve via the owner, never by re-dispatching.
```
- Idempotency: one ActionID = one execution; same-ID replay returns the recorded response;
  same-ID different-content is rejected. Crash-window attempts restore as in-flight
  (`UNKNOWN`), never silently re-dispatched.
- **Production dispatch (DEC-01/02):** dispatch a Draft through the production boundary:
```java
ActionResponse response = lifecycle.getProductionActionDispatchService()
        .confirmAndDispatch(familyId, assessmentPeriod, payloadOverrideOrNull, null);
```
  `ProductionOwnerActionDispatcher` routes by ownerModule to `F1SavingsActionExecutor`
  (real `SavingsService`) / `F2BudgetActionExecutor` (real `BudgetPlannerService`);
  `DEBT-PAYMENT-PROPOSED` has no supported executor and returns `STATUS_UNAVAILABLE` —
  never simulate success. R-05: expired Drafts are cancelled and refused (30 days,
  `DraftExpiryPolicy`).
- Trigger-policy extension: `TriggerPolicyEvaluator.mappedActionType` is the approved
  DEC-01 table — changing it requires a new owner decision.

## 6. Persistence extension

Reuse the established store pattern (see `../contracts/23-persistence-formats.md`): inject a
`Path`, sidecar `.lock`, header `#<ENTITY>|schemaVersion=1`, `TxtRecordCodec` records, dual
lock + single-`FileChannel` + `force(true)`, header re-validation on rewrite, fail-closed
load. Reference implementations: `GoalFileStore` (transition history replay),
`ActionPlanFileStore` (identity key + append-only response history),
`ConversationHistoryStore` (retention purge). An owner-approved schema header and retention
window are prerequisites for any new retained file.

## 7. Testing new functionality

- Mirror the package: `src/test/java/.../advisor/<package>/`.
- Reuse the established fixture patterns: temp-dir stores, fixed clocks
  (`Clock.fixed(...)`), stub retrievers implementing the same interfaces as production.
- Date rule: anchor fixture transactions to the actual opening-balance start date — never
  hard-code a date that a calendar rollover invalidates (see
  `../verification/41-operational-notes.md` §4).
- Reference suites for patterns: `GoalManagementVerificationTest` (round-trip + fail-closed),
  `ActionPlanVerificationTest` (F-01/F-02/F-05 conditions), `Wp08FullLifecycleTest`
  (end-to-end FHS over 3 completed months), `Wp0805TriggerInvocationTest` (production
  trigger invocation via spy).
- Run focused tests first, then the full suite; record real counts — never report a test as
  passing unless executed.

## 8. Diagnosis quick reference

| Symptom | Likely cause / check |
|---|---|
| `IllegalStateException` at startup mentioning Goal/Action store | Corrupt `data/f3_goals.txt` / `data/f3_action_plans.txt` — fail-closed by design; inspect the file, never hand-edit blindly |
| `AdvisoryValidationException` on a guidance request | Blank query, control characters, or no active session — see session rules |
| `FALLBACK_AI_UNAVAILABLE` | No `config/config.txt`, network/provider failure, or empty reply — expected offline |
| `FALLBACK_LOGGING_FAILED` | `ai_log.txt` or history write failed — reply withheld by design |
| `STALE_STATE_CONFLICT` | `expectedState` doesn't match current source state — refresh + reconfirm |
| `PERMISSION_OR_CONSENT_REQUIRED` | Dispatch attempted without explicit confirmation (CA-21 Option C) |
| AME/MNRI/PAS `INSUFFICIENT_DATA` | Approved fail-safe while F1 mechanisms are missing — see `../contracts/21-cross-feature-integration.md` §5 |
