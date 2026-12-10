# Verification and Status

**Status:** ACTIVE — current verified state
**Last verified:** 2026-12-09 @ `eaebd44` (production-readiness sync)
**Baseline:** **1086 tests / 0 failures / 0 errors / 0 skipped — BUILD SUCCESS** (full Maven
suite executed at commit `eaebd44`). Historical baselines: 1066 (pre-production-readiness),
683 (WP09 fresh run). This baseline proves the tested behaviours work; it does
**not** prove every specification requirement is implemented or owner-accepted — use the
capability matrix below for that distinction.

---

## 1. Verification strategy

- Layered tests mirror the production packages (74 test classes): unit (mapper/scoring
  boundaries), focused verification suites per subsystem, and end-to-end lifecycle tests
  through the production composition.
- Mandatory scoring tests (spec §3.9): boundary/extreme/monotonicity/missing-data suites over
  `ScoringFunctions`.
- Detection quality (spec §4.7): curated SG-12 corpus with approved thresholds.
- Deterministic external boundaries: local HTTP server for AI transport; fixed clocks and
  temp-dir stores for persistence; no live provider calls in automated tests.
- A passing suite is necessary evidence, never acceptance — see §7.

## 2. Test organisation

| Area | Suites (examples) |
|---|---|
| Application/assembly | `Wp0604EvidenceAssemblyTest` (36), `Wp0605AdvisoryFacadeTest`, composition/lifecycle suites (`Wp0702/03`, `Wp0904B`), `G03InsightIntegrationTest`, `G19*`, `O3AdvisoryFacadePublicationTest` |
| Integration/adapters | `Wp0602B/C` retrieval suites, `Wp0602CF2EvidenceAdapterTest` (35), `Wp0603F1EvidenceAdapterTest` (29), `Wp0903R1F1EvidenceContractTest` |
| Domain/assessment | `ScoringFunctions*` (4), `ScoringMissingDataTest`, `G02Cr01/Cr02`, `FinancialAssessmentRegressionTest`, `AssessmentInputTest`, `MnriResultTest` |
| AI | `Wp0903*` (classifier/session/logger/guidance/purge), `Sg12CorpusEvaluationTest`, `ConversationHistory*`, `Wp0904AAiLogFileLockTest`, `AIHelperTest`, `Wp0803AiIntegrationVerificationTest` (12) |
| Goal/Action (WP08-05) | `GoalManagementVerificationTest` (11), `ActionPlanVerificationTest` (14), `ActionPlanningTest`, `ActionIdempotencyConcurrencyTest` |
| Lifecycle/E2E | `Wp08FullLifecycleTest` (8), `Wp08ReadinessAndNcfLifecycleTest` (8), `IntegratedEvidenceFlowTest`, `Wp0805TriggerInvocationTest` (2) |
| Storage/counter | `Wp04*` durability/coordinator suites, `IdCounterRepositoryTest`, `CrossFeatureCounterIntegrationTest`, `G20WriteAheadJournalLockingTest` |

## 3. Implemented and verified capabilities

- Evidence retrieval (F1/F2 adapters), assembly (B01–B07), assessment pipeline, scoring,
  four-domain FHS with 2-of-4 eligibility, `NOT_PRODUCED`/`PROVISIONAL`/`ASSESSED`
  behaviour.
- `AdvisoryFacade` (assessment + guidance + publication gating), lifecycle composition and
  fail-closed startup, RUNNING-gated accessors.
- AI integration: scope classification (SG-12 thresholds), five-component pipeline,
  PROP-PROHIB whole-request rejection, session bounds (SG-10-BOUND), consent gating,
  log-before-display on both boundaries, D-B exception split, rejected-request audit
  (4-column schema), retention purge (30/30/90), graceful degradation (CF-10).
- Insight detection/lifecycle/persistence from assessment evidence; production NCF flow;
  monthly NCF ordering and period association.
- Goal management: CRUD, actual transition history persistence + replay, terminal
  restrictions, progress history, linked-target rules (null-never-zero), fail-closed loads.
- Action plan: store with full 8+4 field round-trips, identity-key duplicate suppression
  across restart, PENDING-before-dispatch crash recovery (UNKNOWN never re-dispatched),
  append-only response history, idempotency (reserve/replay/release), confirmation gate,
  stale-state conflict.
- Persistence foundation: codec round-trips, dual-lock durability, WAL locking, counter
  migration, cross-feature counter integration.

## 4. Implemented but incompletely verified

- CR01-11 production trigger invocation: verified via spy through the production flow AND
  with the DEC-01 mapping active (mapped Draft generation verified end-to-end through the
  trigger integration).
- Goal linked-balance reads and action dispatch: now verified against the REAL F1/F2
  services (`ProductionExecutionTest`: F1 transfer/goal-update over the real
  `SavingsService` incl. rejection-without-mutation; F2 set/adjust/spend-cap over the real
  `BudgetPlannerService`; R-05 expiry/cancel-on-restore; R-03 CR11-H; savings-target
  adapter zero-vs-unavailable). F1/F2 persistence round-trip with restart recovery verified
  in `Ws02RealF1F2PersistedEvidenceTest`.
- GUI integration: onboarding savings semantics (goal vs opening allocation) verified by
  `AppLauncherOnboardingSemanticsTest`; GUI production dispatch flow is implemented but
  covered structurally (no headless GUI regression yet).
- Runtime durability/concurrency beyond executed lock/purge unit tests (no multi-process
  runtime evidence).

## 5. Pending dependencies (blocking verification, not defects)

| Dependency | Blocks | Owner |
|---|---|---|
| F1 debt-payment execution (DEBT-PAYMENT-PROPOSED) | Debt-payment dispatch (currently disclosed `STATUS_UNAVAILABLE`) | Khairul/owner decision |
| D-D Web Search entitlement | Web Search implementation/verification | Khairul + Amzar |
| Dedicated headless GUI regression (goal-creation dialog) | GUI-flow verification | future work |
| WP09-03/WP09-04 formal owner acceptance | Governance (independent verification exists; owner acceptance not evidenced) | Khairul |

## 6. Not implemented (deliberately)

- Web Search (DR-08) — pending D-D; no surface exists.
- Debt-payment action execution — no supported F1 executor; dispatch discloses
  `STATUS_UNAVAILABLE` (never simulated).
- Provider `finish_reason` handling — deferred (D-C).
- Full integrated live testing Scenarios A–J — NOT performed (explicitly excluded from the
  production-readiness programme; remains a separate future workflow).

**Resolved during the production-readiness programme (previously "not implemented"):**
GUI + application bootstrap (JavaFX app, PR #37) and automatic Action Plan generation
(DEC-01 mapping active; Draft-only, CR11-B/C preserved).

## 7. Owner acceptance status (corrected per owner instructions)

| Package | State |
|---|---|
| WP08-03 AI integration verification | **Owner-accepted.** Historical acceptance limitations preserved: at the time of WP08-03 acceptance, live connectivity was NOT VERIFIED (`CONFIG_UNAVAILABLE`), D-D was pending, D-C was deferred, and goal mutation isolation was not fully verified in the fixture. Subsequent separate minimal live verification on 2026-12-09 succeeded (real HTTPS round-trip and F3 guidance `OUTCOME=ANSWERED`). This later verification does not retroactively alter the original acceptance evidence. |
| WP08-04 compliance review | **Owner-accepted and closed** (historical acceptance preserved); later finding resolutions are separate owner decisions — F-C1–F-C3 resolved (WP08-05), F-C4 **CLOSED/RESOLVED** and F-C5 **RESOLVED** (owner decisions, 2026-12-09) |
| WP08-05 implementation + corrective round | Implemented; verification reported; **final owner acceptance not yet given** |
| C-4 implementation/closure | **Pending owner acceptance** (contract approved; implementation live) |
| WP09-03/WP09-04 | Implemented and independently verified with limitations (WP09 final review: PASS WITH ACCEPTED LIMITATIONS, 683-test fresh run). **Formal owner acceptance not evidenced** — Khairul retains final approval/rejection of WP09 closure. |
| Production-readiness programme (DEC-01/02/03, F1/F2 executors, production dispatch, GAP-001) | Implemented and development-verified (1086/0/0/0 at `eaebd44`); live AI minimally verified (provider round-trip + F3 guidance ANSWERED). **Full integrated live testing NOT performed — no production acceptance claim.** |
| WP06/WP07 work packages | Completed and verified historically; submitted-for-review status preserved in the historical records |

## 8. Historical evidence index (the 67 root documents)

All 67 work-package reports remain in this directory's root, untouched, as development
history. The most useful entry points: WP08-01 inventory + gap register (readiness baseline),
WP08-05 implementation + corrective reports (current state), WP08-04 set (compliance),
WP08-03 (AI verification), WP09 final review (acceptance with limitations). Everything else
is superseded detail — none of it is needed to understand the current system (see
`../specification/00-INDEX.md`).

## 9. Regression discipline

Focused suites first, then the full suite; record actual counts. Known environmental trap:
stale compiled classes after branch switches (`clean test-compile` fixes discovery errors).
Known fixture trap: date-rollover vs opening-boundary dates
(`../verification/41-operational-notes.md` §4).
