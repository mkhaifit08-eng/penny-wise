# Decision Register — Consolidated Index

**Status:** ACTIVE — navigable decision index
**Last verified:** 2026-12-09 @ `eaebd44` (production-readiness sync)
**Authority note:** this is an **index**, not a replacement for the original authoritative
decision records. Original registers remain authoritative: `WP09-01_DECISION_REGISTER.md` +
`WP09-01_R1_CORRECTION_LOG.md` (AI decisions, 2026-12-07), the C-4 contract v1.1 + rulings,
`WP08_02_CORRECTION_02_IMPLEMENTATION_REPORT.md` (O-1/O-3), `WP08-01_…REGISTER.md` (G-14),
`WP08-02_BACKEND_VERIFICATION_BASELINE.md` (Option B), and the specification for everything
already decided there.

Statuses are separated deliberately: **Approval** (owner decision evidence) ·
**Implementation** (exists in source) · **Verification** (test evidence) · **Pending**
(owner decision or dependency outstanding).

---

## AI integration decisions (WP09-01, owner-approved 2026-12-07)

| ID | Decision | Approval | Implementation | Verification | Notes |
|---|---|---|---|---|---|
| PROP-ARCH | Five-component architecture (Classifier, RejectedRequestLogger, SessionManager, GuidanceService, Facade) | Approved (Option A) | Implemented | Verified (`aiComponentsHoldNoFinancialServiceReferences`, structural + snapshot isolation tests) | `AdvisoryPromptBuilder` is a supporting component, not a fifth |
| FAC-AI-API | Additive facade guidance API | Approved (Option A) | Implemented | Verified (WP08-03) | `requestAssessment`/`AdvisoryResult` preserved |
| PROP-PROHIB | Mixed safe+prohibited ⇒ whole-request rejection | Approved | Implemented | Verified (corpus zero-miss) | |
| SG-09 Option A | Coherent multi-question handling; independent intents → clarification | Approved | Implemented | Verified | |
| PROP-SESSION | Single active UUID session; replace-on-start; shutdown closes | Approved (Option A) | Implemented | Verified | Graceful-shutdown limitation documented |
| PROP-BOUND | Boundary validation vs policy rejection; 4,000-char rule | Approved (Option A) | Implemented | Verified | |
| SG-12-THRESH | Classification bounds; ≥95% corpus; 0 false rejections; 0 missed prohibited | Approved (Option A) | Implemented | Verified (Sg12CorpusEvaluationTest) | |
| SG-10-BOUND | 6 exchanges / 6,000 chars context bounds | Approved (Option A) | Implemented | Verified | |
| D-B | `AILoggingException extends AIServiceException`, strictly ai_log failures | Approved (Amzar, with comment) | Implemented | Verified (separate catch, no string matching) | |
| D-C | Provider `finish_reason` handling deferred for v1 | Approved (Option A) | Deferred | n/a | Known limitation |
| D-D | Web Search: verify live entitlement first | Approved approach | **NOT IMPLEMENTED** | **NOT VERIFIED** | Pending Khairul + Amzar |
| D-A | Reply-only ai_log; F3 history separate; rejected audit separate | Approved (Option A) | Implemented | Verified | |
| D-E | Retention: ai_log 30d, history 30d, rejected 90d | Approved (Option A) | Implemented (purge) | Verified (purge tests) | Design decision — not an unverified implementation claim |
| D-E-PURGE | Startup automatic purge, safe cleanup | Approved (Option A) | Implemented | Verified | Amzar coordination for `ai_log.txt` purge: **CONFIRMED / EVIDENCED** (owner-confirmed; see §Amzar coordination below) |
| CR01-11 | Evidence-based trigger → Draft-only Action Plans; confirmation gate | Owner conditions recorded | Implemented (gate + DEC-01 mapping active) | Verified (spy test + DEC-01 tests) | R-01 mappings APPROVED and active (see Production-readiness decisions below) |

## C-4 shared ID counter

| Item | Status |
|---|---|
| Contract v1.1 (numeric API, migration, canonical counters) | **APPROVED** |
| Rulings 1–7 (incl. `F3ASM` prefix, formatted-ID removal, registry) | **APPROVED** |
| Implementation & integration (C4-WP02) | **Reported completed** — in production source (`AssessmentPersistenceStartupService` activation) |
| Correction report (installation-state enforcement) | **Submitted for owner review** |
| Final acceptance/closure | **PENDING OWNER ACCEPTANCE** — do not describe C-4 as fully accepted |

## Assessment/verification decisions

| ID | Decision | Status |
|---|---|---|
| G-14 (WP08-01) | Option A — full-spec completion of F3 backend + essential cross-feature integration; GUI deferred | RESOLVED (owner, 2026-12-08); GUI deferral is a milestone boundary |
| WP08-02 Option B | The five deleted WP08-01 Rev-1.2 documents accepted as intentional consolidation | RESOLVED (owner, 2026-12-08) |
| O-1 (WP08-02-CORRECTION-02) | Backend API handover boundary (lifecycle-acquired facade) | Approved; implemented |
| O-3 (WP08-02-CORRECTION-02) | Lifecycle-gated `publishAssessment` publication | Approved; implemented, verified |

## Work-package acceptance status (owner corrections — binding)

| Package | Acceptance state |
|---|---|
| WP08-03 (AI integration verification) | **Owner-accepted.** Historical acceptance limitations preserved: at the time of WP08-03 acceptance, live connectivity was NOT VERIFIED (`CONFIG_UNAVAILABLE`); D-D was pending; D-C was deferred; goal mutation isolation was not fully verified in the fixture. Subsequent separate minimal live verification on 2026-12-09 succeeded (real HTTPS round-trip and F3 guidance `OUTCOME=ANSWERED`). This later verification does not retroactively alter the original WP08-03 acceptance evidence. |
| WP08-04 (compliance review) | **Owner-accepted and closed.** Findings were assessed against later WP08-05 evidence — F-C1 resolved (05A), F-C2/F-C3 resolved (05B/C), F-C4 **CLOSED/RESOLVED** (owner Decision A, 2026-12-09), F-C5 **RESOLVED** (confirmed coordination evidence; owner Decision C, 2026-12-09). The original acceptance event is not reopened; later resolutions are separate owner decisions. |
| WP08-05 | Implementation authorised; implementation + corrective round **reported completed**; verification per the 1066 baseline. **Final owner acceptance NOT inferred.** |
| C-4 | Contract approved; implementation completed; **closure pending owner acceptance**. |
| WP09-01 design package | Decisions approved as above; design approval ≠ implementation authorisation — WP09-03/04 were separately implemented under later work orders, implemented and independently verified with limitations (WP09 final independent review). **Formal owner acceptance of WP09-03/04: not evidenced** — Khairul retains final approval/rejection of WP09 closure. |

## Amzar coordination — D-E-PURGE `ai_log.txt` purge (CONFIRMED / EVIDENCED — F-C5 RESOLVED)

Chronology reconstructed from repository evidence plus owner-confirmed coordination:

1. **2026-12-07 — Design approval.** Khairul approved D-E-PURGE Option A: startup automatic
   purge with per-file retention handling, safe failure behaviour, and the requirement that
   implementation of purge for the AIHelper-owned `ai_log.txt` be coordinated with Amzar
   (`WP09-01_DECISION_REGISTER.md`, D-E-PURGE row; authority source: Work Order `WP09-03` §3).
2. **Coordination — Amzar permission.** Amzar (F1 / AIHelper owner) responded:
   **"ooo bolehh2, ikut kesesuaian"**, granting permission for the necessary AIHelper-related
   changes within the agreed integration scope. This is **owner-confirmed coordination
   evidence provided by Khairul; the conversation record is not stored in the repository** —
   no repository path, document ID, or citation is invented for it.
3. **2026-12-07 — Implementation authorisation.** The WP09-03 work order authorised the
   implementation work (register: "WP09-03 AUTHORISED TO START (Khairul, 2026-12-07)").
4. **Implementation completed.** `RetentionPurgeService` implements the startup purge
   including the format-aware `ai_log.txt` cleanup (verified in source and by purge tests).
5. **Verification completed.** Purge behaviour covered by `Wp0903RetentionPurgeServiceTest`
   within the verified baselines.

Status distinctions preserved: design approval (Khairul) and Amzar's permission for the
relevant AIHelper changes are separate from implementation completion and runtime
verification — coordination evidences permission for the change, not implementation
correctness or runtime reliability. Amzar's permission did not approve the Feature 3 system
as a whole or transfer Feature 3 ownership.

## Retention decisions (owner, 2026-12-09 — CLOSED / RESOLVED)

| ID | Decision | Scope |
|---|---|---|
| **Decision A (F-C4 closed)** | `data/f3_insights.txt`: **no time-based retention period is defined; no automatic time-based purge is applied — this absence is intentional and is the owner's decision.** Do not introduce a retention period or automatic purge behaviour. | Insight persistence file only |
| **Decision B (independent of F-C4)** | `data/f3_action_plans.txt`: **no retention period defined; no time-based retention; no automatic purge. Existing Action Plan records and dispatch-response history are retained.** Independent decision — not classified under F-C4. | Action Plan persistence file only |

These two no-purge decisions are file-specific and do **not** establish a universal
retention policy for every Feature 3 file (the 30/30/90-day D-E windows for `ai_log.txt`,
conversation history, and rejected requests remain in force).

## Production-readiness decisions (owner-approved 2026-12-09 — IMPLEMENTED)

| ID | Decision | Approval | Implementation | Verification | Notes |
|---|---|---|---|---|---|
| DEC-01 (R-01) | Category→Action mapping APPROVED and active: BPI→`BUDGET-ADJUST-PROPOSED` (F2), SPI→`SAVINGS-TRANSFER-PROPOSED` (F1), DPPI→`DEBT-PAYMENT-PROPOSED` (F1), SBI→`SPEND-CAP-PROPOSED` (F2); FSI/UFAI→`NO-AUTO-ACTION` (advisory only — no Draft generated); FGI excluded (CR11-E) | Approved (Khairul) | Implemented in `TriggerPolicyEvaluator.mappedActionType` + `ActionPlanTriggerIntegration.draftRequestFor` | `ActionPlanVerificationTest` (eligible categories, advisory-only, mapped Draft end-to-end, CR11-H suppression) | CR11-B/C preserved: Drafts remain unconfirmed; dispatch requires explicit user confirmation. **Approval ≠ executability**: `DEBT-PAYMENT-PROPOSED` has no supported F1 executor and dispatches as `STATUS_UNAVAILABLE` — never simulated |
| DEC-02 (R-05) | Draft expiry: 30 days after generation; expired DRAFT → CANCELLED with disclosed reason; evaluated during restore and before dispatch; identity key released for recurrence; original ActionID preserved (never consumed/reused) | Approved (Khairul) | Implemented: `DraftExpiryPolicy` (injectable `Clock`), `ActionPlanPersistenceAdapter` restore/dispatch guards, `ActionPlanFileStore.loadAllGeneratedAt` + clock-injectable record timestamps | `ProductionExecutionTest.expiredDraftIsCancelledOnRestoreAndCannotBeDispatched`, `.freshDraftSurvivesRestoreAndDispatchGuardAllowsIt` | Expiry applies to DRAFT only; reviewed plans follow their own lifecycle |
| DEC-03 (R-03) | One-active-plan-per-key (CR11-H) retained as the final policy — no multi-plan support | Approved (Khairul) | Existing CR11-H unchanged | `ProductionExecutionTest.oneActivePlanPerKeyRemainsEnforced` + trigger-integration suppression test | |

## Open items (pending owner decision or dependency)

| Item | Type | Where recorded |
|---|---|---|

| WP09-03/WP09-04 formal owner acceptance | Owner decision | WP09 final review is an independent verification, not owner acceptance |
| F1 debt-payment execution (DEBT-PAYMENT-PROPOSED) | Dependency (owner decision): no safe generic F1 debt-payment mutation service exists; dispatch discloses `STATUS_UNAVAILABLE` | Production-readiness programme |
| D-D Web Search live verification | Dependency (Khairul + Amzar) | WP09-01 register |
| Live ILMU provider connectivity | **RESOLVED (2026-12-09): live HTTPS verification succeeded; F3 live guidance returned ANSWERED (minimal verification, not an integrated campaign)** | WP08-03 limitations superseded |
| GUI + application bootstrap | **IMPLEMENTED**: JavaFX app (PR #37) wires F1/F2/F3 services via `AppLauncher`; Advisor tab consumes F3 stores; production dispatch flow live in the GUI | WP08-01 gap register superseded |
