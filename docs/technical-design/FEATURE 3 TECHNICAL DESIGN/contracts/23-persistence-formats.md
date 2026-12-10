# Persistence Formats

**Status:** ACTIVE — schemas and durability behaviour as implemented
**Last verified:** 2026-12-09 @ `eaebd44` against source (production-readiness sync) (`advisor/storage/**`,
`advisor/goal/GoalFileStore.java`, `advisor/action/ActionPlanFileStore.java`,
`advisor/ai/*Store*.java`, `advisor/insight/InsightPersistenceService.java`)
**Authority:** actual source; WIX1002 §4.2 constraints; D-A/D-E decisions; WP04/WP05
foundation records. Per-store differences are stated explicitly — do not assume one
mechanism fits all.

---

## 1. Shared record format (`TxtRecordCodec`)

- UTF-8, pipe-delimited single-line records: `field0|field1|…`.
- Escaping: pipes, backslashes and control characters in field values are escaped;
  `decodeRecord(encodeRecord(fields)) == fields` round-trip holds.
- **Null token `\N`** decodes to Java `null`; empty fields (including trailing) decode as
  empty strings — null and empty are distinct states.
- Headers: `#<ENTITY_NAME>|schemaVersion=<n>`; validated on every open; wrong schema fails
  closed.
- `PersistenceFormatException` on invalid/incomplete escapes, malformed headers, or zero-field
  records.

## 2. Durability and locking pattern (shared)

Stores that append or rewrite use the WP04 pattern: a dedicated `.lock` sidecar file,
`FileChannel.lock()` (dual lock with in-JVM monitors where concurrency requires), a single
`FileChannel` write and **`force(true)` before returning**, header re-validation before every
append/rewrite, and fail-closed behaviour on malformed existing files (no silent repair, no
fabricated values). Full-file rewrites always re-emit the header.

## 3. File inventory (paths as implemented)

| File (owner: F3 unless noted) | Store class | Schema header | Retention |
|---|---|---|---|
| `data/f3_goals.txt` (+`.lock`) | `GoalFileStore` | `#F3_GOALS\|schemaVersion=1` | **None approved — goal history must never be erased (spec §8.2)** |
| `data/f3_action_plans.txt` (+`.lock`) | `ActionPlanFileStore` | `#F3_ACTION_PLANS\|schemaVersion=1` | **RESOLVED (owner Decision B, 2026-12-09): no time-based retention, no automatic purge; records and dispatch-response history retained** |
| `data/f3_conversation_history.txt` (+`.lock`) | `ConversationHistoryStore` | `#F3_CONVERSATION_HISTORY\|schemaVersion=1` (ENTITY_NAME) | **30 days** (D-E; `DEFAULT_RETENTION_DAYS = 30`) |
| `data/f3_rejected_requests.txt` (+`.lock`) | `RejectedRequestLogger` | `#F3_REJECTED_REQUESTS\|schemaVersion=1` | **90 days** (`DEFAULT_RETENTION_DAYS = 90`) |
| `data/f3_insights.txt` | `InsightPersistenceService` | `#F3_INSIGHTS\|schemaVersion=1` (ENTITY_NAME) | **RESOLVED (owner Decision A, 2026-12-09): no time-based retention period, no automatic purge — intentional** |
| `ai_log.txt` (repo root; **F1/AIHelper-owned**) | `AIHelper.logReply` + purge by `RetentionPurgeService` | `[<Instant>]` text blocks (not pipe schema) | **30 days** — Amzar coordination for this shared file: **CONFIRMED / EVIDENCED** (owner-confirmed; see `24-decision-register.md` §Amzar coordination) |
| `data/id_counters.txt` (shared, F3 manager) | `IdCounterManager` | `#ID_COUNTERS\|schemaVersion=1` | Purge never (counters) |
| `data/f3_assessments…` / WAL / lock (paths injected) | `AssessmentHistoryRepository`, `WriteAheadJournal`, snapshot repository | WP04 schemas (history/WAL/snapshot) | Purpose-based retention (CF-11); snapshot/history preserved, source changes marked |
| `config/config.txt` | `AIHelper.loadApiKey` | `ILMU_API_KEY=…` (git-excluded) | n/a — never committed |

## 4. Goal store records (`data/f3_goals.txt`)

- `…|GOAL|goalId|type|title|createdAt|linkedId|targetAmount|baseline` — GOAL record
  (`baseline` reserved column, always `\N` at Level 1).
- `…|STATE|goalId|stateName` — one record per **actually accepted** transition (recorded by
  `GoalManagementService`, never inferred); restart replays them through the model's
  validated `transitionTo`.
- `…|PROGRESS|goalId|value|recordedAt|note` — append-only progress history (never erased).
- Update strategy: full-file rewrite under the dual lock (header always re-emitted).
- Fail-closed: unknown type/state, invalid transition, missing history, wrong field count.

## 5. Action-plan store records (`data/f3_action_plans.txt`)

- `…|IDENTITY|insightFamilyId|assessmentPeriod|lifecycleState` — the logical identity key
  (F-05: `(InsightFamilyID, assessmentPeriod)`).
- `…|REQUEST|familyId|period|actionId|ownerModule|actionType|sourceReference|expectedState|
  proposedChange|userConfirmation|impactSummary` — **all eight** `ActionRequest` fields.
- `…|RESPONSE|familyId|period|responseCode|executionStatus|knownResultRef|detail` — **all
  four** `ActionResponse` fields, **append-only per dispatch attempt** (F-04: every attempt
  retained across rewrites and restart).
- Restart reconstruction: the registry's ActionIDs, fingerprints, completed responses and
  unresolved (PENDING/UNKNOWN) markers are rebuilt; completed responses replay verbatim;
  unresolved attempts stay in-flight and are never silently re-dispatched (F-02).
- R-05 Draft expiry (DEC-02): the IDENTITY record's leading timestamp is the generation
  instant, read back via `ActionPlanFileStore.loadAllGeneratedAt()` (positional with
  `loadAll()`); `DraftExpiryPolicy` (injectable `Clock`, 30 days) cancels expired DRAFT
  plans during restore and before dispatch. Record write timestamps come from an
  injectable `Clock` (`ActionPlanFileStore(path, clock)`), enabling deterministic tests.
- Reversals are new Actions with new ActionIDs; execution history is never mutated.

## 6. Assessment persistence (WP04 foundation)

`AssessmentSnapshot` (five evidence groups / 14 fields per §19.3) is persisted via the
snapshot repository (append-only register, duplicate SnapshotID rejected) with history +
WAL coordination in `AssessmentTransactionCoordinator`: recovery scans the journal,
publishes candidates, and blocks creation until the shared counter is supplied when running
without one (fail-closed, C-4). Durability: WAL append with `force(true)` inside the dual
lock (G-20 verified locking).

## 7. Shared counter format (`data/id_counters.txt`)

`#ID_COUNTERS|schemaVersion=1`, rows `counterName|lastUsedValue`. Managed by
`IdCounterManager` (numeric API per the approved C-4 contract); 12 canonical counters
registered once via `SharedCounterRegistry` (F3: `F3_ASSESSMENT`/`F3ASM`,
`F3_SNAPSHOT`/`F3SNP`, width 6). Legacy F2 format (`#FORMAT=budgetplanner-txt`,
`#ENTITY=id_counter`) is migrated by `SharedCounterMigrator` with entity-scan
reconciliation. Installation gating via `InstallationState` (`CONFIRMED_NEW` / existing).
**Final owner acceptance of C-4 implementation: pending** — do not represent it as closed.

## 8. AI-related stores (D-A separation)

- `ai_log.txt`: reply-only, timestamped text blocks written by `AIHelper` before return;
  F3 never writes it. Purge is format-aware and fail-safe; the D-E-PURGE requirement for
  Amzar coordination before implementing this shared-file purge is **CONFIRMED /
  EVIDENCED** (owner-confirmed; chronology in `24-decision-register.md` §Amzar coordination).
- `data/f3_conversation_history.txt`: query+reply transcripts (user-visible), 4-column
  codec records keyed by session; retention 30 days.
- `data/f3_rejected_requests.txt`: exactly the approved four columns
  `eventTimestamp|eventType|rejectionReasonCode|validatorRuleVersion` — minimal audit only
  (no question text, no personal data); 90 days; same-channel single-`FileChannel` write +
  `force(true)` under dual lock; 0-byte/corrupt handling fails closed.

## 9. Coding rules for persistence work

- Plain arrays + integer counters for in-memory object storage — **no Java Collections**
  (WIX1002 §4.2; enforced by a standing source-scan test for the AI packages and verified by
  grep for goal/action/insight packages).
- New stores must reuse `TxtRecordCodec`, the dual-lock + `force(true)` pattern, header
  validation, and fail-closed loading — do not invent a new persistence mechanism.
- Every new file needs an owner-approved schema header and an explicitly
  documented retention policy. When time-based retention is applied, its
  retention window must be owner-approved. An explicit owner decision not
  to apply time-based retention is also a valid retention policy and must
  be recorded as such. Never introduce a default retention period without
  owner approval.