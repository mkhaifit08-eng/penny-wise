# Feature 3 System Architecture

**Status:** ACTIVE — current implementation architecture
**Last verified:** 2026-12-09 @ `eaebd44` (production-readiness sync; 1086 tests green)
**Authoritative sources:** `FEATURE_3_ARCHITECTURE.md` v1.0 (APPROVED baseline — binding),
`WP07-01_COMPOSITION_ROOT_OWNERSHIP_AND_BOOTSTRAP_DESIGN.md` (composition/bootstrap design),
actual source `src/main/java/com/errorocc8/smartsttudentbudgettracker/advisor/**`.
**Note:** the approved architecture baseline was written before implementation; this document
describes the architecture **as implemented**, and flags any point where the implementation
diverged or a decision remained open.

---

## 1. Architectural style

Layered modular monolith (approved TR-01 Option A). Feature 3 is one Maven module
(`SmartSttudentBudgetTracker`) sharing the JVM with F1/F2; integration happens exclusively
through injected read-adapter interfaces, never through direct store access.

## 2. Package map (as implemented, 112 production classes)

| Package (`advisor.*`) | Classes | Responsibility |
|---|---|---|
| `application` | 14 | Application boundary and orchestration: `AdvisoryFacade` (single presentation boundary), `Feature3ApplicationLifecycle` (startup/shutdown, composition owner), `EvidenceAssembler`, `AssessmentStatusMapper`, `InsightEvaluationService`, `AssessmentPersistenceStartupService`, `SupplementalEvidence`, request/result records |
| `integration` | 13 | Cross-feature evidence retrieval: `F1EvidenceAdapter`, `F2EvidenceAdapter`, evidence item/payload/family model, `AiTransportPort` |
| `domain.assessment` | 12 | Assessment domain: `FinancialAssessmentEngine`, `FinancialMetricCalculator`, `ScoringFunctions`, `DomainAssessmentAggregator`, `FinancialHealthScoreAggregator`, `AssessmentInput`, indicator/metric results |
| `domain.common` | (within domain) | `AvailabilityStatus`, `FhsStatus`, `DomainStatus`, `DomainCode`, `IndicatorCode` vocabularies |
| `insight` | 11 | Insight detection (`InsightDetector`), lifecycle (`InsightLifecycleManager`), persistence (`InsightPersistenceService`), `TriggerFingerprint`, `InsightRecord`, `InsightDetectionOrchestrator` |
| `ai` | 13 | AI orchestration: `AdvisoryGuidanceService`, `RequestScopeClassifier`, `AdvisorySessionManager`, `AdvisoryPromptBuilder`, `RejectedRequestLogger`, `ConversationHistoryStore`, `RetentionPurgeService`, `AIHelperTransportAdapter` |
| `action` | 14 | Action planning: `ActionPlanningService`, `ActionIdempotencyRegistry`, `ActionPlanFileStore`, `ActionPlanPersistenceAdapter`, `TriggerPolicyEvaluator`, `ActionPlanTriggerIntegration`, `ActionRequest/Response`, `OwnerActionDispatcher`, executor ports |
| `goal` | 7 | Goal management: `GoalManagementService`, `GoalFileStore`, `GoalRecord`, `GoalLifecycleState`, `GoalProgressCalculator`, `SavingsTargetBoundary`, `F1SavingsTargetAdapter` |
| `storage.id` | 7 | Shared counter: `IdCounterManager`, `SharedCounterRegistry`, `SharedCounterMigrator`, `F1SharedCounterFactory`, `F2SharedCounterAdapter`, `FeatureIdFormatter`, `InstallationState` |
| `storage.persistence` | 4 | `AssessmentSnapshot`, `PersistedAssessmentRecord`, `RelevantValues`, `DataPeriod` |
| `storage.repository`, `storage.wal`, `storage.array`, `storage.codec` | (WP04/WP05 foundation) | Snapshot repository/history, `WriteAheadJournal`, array-store utilities, `TxtRecordCodec` |
| `exception` | 3 | `AdvisoryValidationException`, `StateIntegrityException`, `RejectedRequestLoggingException` |
| `monitoring` | 1 | `ProgressMeasures` |
| `validation` | (empty placeholder) | — |

Shared (outside `advisor`): `service/AIHelper` + `AIServiceException`/`AILoggingException`
(F1-owned shared component, unchanged), `budgetplanner/integration/F1ReadAdapter` +
`F2ReadAdapter`/`DefaultF2ReadAdapter` (F2-owned read boundaries), `store/*` (F3 TXT file
stores for opening balance/transactions/savings/adjustments).

## 3. Composition and lifecycle

`Feature3ApplicationLifecycle` is the sole composition owner and publication point
(WP07-01 design; single-mechanism startup, no second facade route):

1. `new Feature3ApplicationLifecycle()` — standard `data/` paths for retention purge and
   assessment WAL recovery (constructor overloads allow isolated test wiring).
2. `start(f1Services, f2Adapter)` — synchronous, at-most-once:
   retention purge (D-E-PURGE Option A) → persistence recovery
   (`recoverAndPublishOnStartup`) → goal/action/trigger composition → facade composition
   (publication port + CR01-11 trigger hook) → `RUNNING`. Any corrupt store fails closed
   (`IllegalStateException`, startup aborted).
   - Composition inputs: `Feature3CompositionRoot.F1AdapterServices` (4 required + 6
     optional F1 services) and an `F2ReadAdapter`.
3. `getAdvisoryFacade()` / `getInsightEvaluationService()` / `getGoalManagementService()` /
   `getActionPlanPersistenceAdapter()` / `getActionPlanTriggerIntegration()` — published
   only while `RUNNING`.
4. `shutdown()` — idempotent; closes active AI guidance sessions; permanently disables
   publication on any retained facade reference.
- **Application bootstrap and GUI:** implemented. The original G-14 milestone
  deferred GUI implementation at that stage; the JavaFX application
  (`frontend/AppLauncher`) has since become the production bootstrap and wires
  F1/F2/F3 services (PR #37). Outstanding GUI limitations are documented in
  `40-verification-and-status.md`.

## 4. Assessment data flow

```
F1 services ─→ F1EvidenceAdapter ─┐
                                  ├─→ EvidenceAssembler ─→ FinancialAssessmentEngine
F2ReadAdapter ─→ F2EvidenceAdapter┘        (B01–B07 rules)        │
                                                            FinancialAssessmentResult
                                                                  │
                                    AdvisoryFacade.requestFullAssessment ─→ snapshot publication (O-3 gate)
```

- Month-scoped F1 families (period summary, transactions) are retrieved per month; F2
  aggregate families once and `BUDGET_UTILISATION` per month (WS-A3); aggregation is
  F3-layer (CR-03 Option A: the caller owns the month-key discipline via
  `f2BudgetPeriodIds`).
- The assembler maps retrieval states through `AssessmentStatusMapper` (six states stay
  distinct; missing ≠ zero). NCF per month flows from F1's own summaries into
  `AssemblyOutcome.monthlyNetCashFlow` for the FSI insight path — never caller-supplied.
- **Known dependency boundary:** AME requires a F1 month-completeness mechanism and MNRI an
  authoritative recurrence indicator; neither exists, so both fail safe `INSUFFICIENT`
  (WP08-05 corrective round).

## 5. Insight → Action Plan flow

```
requestFullAssessment ─→ InsightEvaluationService.evaluateFromAssessmentResult
        (records persisted before return — write-before-return ordering)
      ─→ ActionPlanTriggerIntegration (CR01-11 gate: allowlist BPI/SPI/FSI/DPPI/UFAI/SBI,
         FGI excluded; DEC-01 mapping ACTIVE — Draft-only generation for
         BPI/SPI/DPPI/SBI; FSI/UFAI advisory-only)
      ─→ Draft Action Plan persisted under identity key (InsightFamilyID, assessment period)
```
Dispatch (after explicit confirmation + stale-state revalidation) coordinates through
`ProductionOwnerActionDispatcher`; F1/F2 execute their own mutations through the
production executors (`F1SavingsActionExecutor` / `F2BudgetActionExecutor`).

## 6. Advisory (AI) flow

`AdvisoryFacade.requestGuidance` → `AdvisorySessionManager.requireActiveSession` →
`RequestScopeClassifier.classify` → IN_SCOPE only: prompt build (bounded history + consent +
minimal assessment context) → `AiTransportPort` (`AIHelperTransportAdapter` →
`AIHelper.ask`) → response handling (D-B exception split; log-before-display on both
`ai_log.txt` and `f3_conversation_history.txt`) → outcome. Rejected/clarification/
invalid-session requests never reach transport.

## 7. Dependency injection and ports

- Constructor injection throughout; no service locator.
- Ports: `SavingsTargetBoundary` — production adapter `F1SavingsTargetServiceAdapter` over
  the real F1 `SavingsService` (null-disclosing `F1SavingsTargetAdapter` remains the
  fallback when no service is supplied),
  adapter reports unavailable), `F1ActionExecutorPort` / `F2ActionExecutorPort`
  `AiTransportPort` (production adapter over unchanged `AIHelper`),
  `OwnerActionDispatcher` (owner-side execution seam).
- Test-only seams: `FacadeFactory` (two-arg lambda target preserved), retention-purge and
  persistence-service constructor overloads.

## 8. Ownership boundaries

F1 owns financial source records; F2 owns budget source records; F3 owns its own derived
records (assessment snapshots, insight records, goal records, action plans, conversation
history, rejected-request audit) and never writes F1/F2 stores (grep-verified: zero file
writes in both evidence adapters). AI never mutates financial state. Cross-module actions
use Action IDs, source-state validation and the owning module's final validation (CF-06/07).

## 9. Persistence architecture

Per-entity TXT files with a shared codec, dual-lock + `force(true)` durability, header
validation and fail-closed loading; snapshots additionally use a WAL + transaction
coordinator (WP04 foundation). Details and every schema: `../contracts/23-persistence-formats.md`.

## 10. Implementation status snapshot

| Area | State |
|---|---|
| Assessment pipeline, scoring, FHS, snapshots/WAL | Implemented, verified |
| Evidence adapters (F1/F2), assembly | Implemented, verified |
| AI guidance, scope validation, logging, purge | Implemented, verified (WP08-03 owner-accepted, with limitations) |
| Insight detection/lifecycle/persistence | Implemented, verified |
| Goal management (service/store/boundary) | Implemented, verified; F1 target read via production adapter |
| Action plan (store/registry/policy/integration) | Implemented, verified; F1/F2 production executors + R-05 expiry live |
| GUI, application bootstrap | Implemented (JavaFX, PR #37); Web Search | Deferred / pending D-D |
