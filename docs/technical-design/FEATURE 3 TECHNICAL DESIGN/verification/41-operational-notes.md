# Operational Notes

**Status:** ACTIVE — concise operational reference
**Last verified:** 2026-12-09 @ `eaebd44` (production-readiness sync)

---

## 1. Startup and fail-closed behaviour

`Feature3ApplicationLifecycle.start(...)` runs retention purge → persistence recovery →
goal/action/trigger composition → facade composition. A corrupt or malformed
`data/f3_goals.txt` / `data/f3_action_plans.txt` aborts startup with
`IllegalStateException` (fail closed — the store is never auto-repaired or fabricated).
Recovery of the assessment WAL/snapshot path is reported through
`getLastPersistenceRecoveryOutcome()`. Startup is at-most-once; re-`start` throws.

## 2. Configuration and credentials

- `config/config.txt` with `ILMU_API_KEY=…` enables live AI transport. Without it, AI
  requests return `FALLBACK_AI_UNAVAILABLE` and the capability probe reports
  `CONFIG_UNAVAILABLE` — everything else works. The file is git-excluded; the template is
  `config/config.txt.example`. Never hardcode, print, or commit the key.
- Runtime TXT stores live under `data/` (repo working directory): goal, action-plan,
  conversation-history, rejected-request, insight, counter, WAL/history files.

## 3. Logging

- `ai_log.txt` (repo root, AIHelper-owned): reply-only, written before `ask()` returns.
- `data/f3_conversation_history.txt`: user-visible query+reply transcripts.
- `data/f3_rejected_requests.txt`: four-column audit of rejected requests.
- Log write failures withhold the affected reply (log-before-display) and surface
  `FALLBACK_LOGGING_FAILED` — by design, never bypassed.

## 4. Known fixture/date-sensitivity issue (for test authors)

Opening-balance boundaries are created with the **real system clock**. A test that anchors
its transactions to a hard-coded date will silently break when the calendar moves past that
date (the boundary excludes the rows, the month summary becomes MISSING, and NCF/ETIR
evidence disappears). Anchor fixture transactions to
`openingSvc.getOpeningBalance().getStartDate()` instead — this exact issue caused a
post-rollover regression in `Wp08ReadinessAndNcfLifecycleTest` (fixed 2026-12-09).

## 5. Retention and purge

Startup purge (`RetentionPurgeService`): `ai_log.txt` 30 days ·
`data/f3_conversation_history.txt` 30 days · `data/f3_rejected_requests.txt` 90 days.
Purge is fail-safe (never leaves 0-byte/corrupt files; failures never disrupt core
operations). Amzar coordination for the shared `ai_log.txt` purge is **CONFIRMED /
EVIDENCED** (owner-confirmed; chronology in `../contracts/24-decision-register.md` §Amzar
coordination).

**Owner decisions (2026-12-09, file-specific — not a universal retention policy):**
`data/f3_insights.txt` (Decision A, closing F-C4) and `data/f3_action_plans.txt`
(Decision B) have **no time-based retention period and no automatic purge** — the absence
of retention is intentional. Action Plan records and dispatch-response history are
retained. Goal history is also never purged (spec §8.2). The 30/30/90-day windows above
remain unchanged for their own files.

## 6. Failure handling summary

| Failure | Behaviour |
|---|---|
| AI provider/network/timeout/malformed | `FALLBACK_AI_UNAVAILABLE`; core F1/F2/F3 operations unaffected (CF-10) |
| `ai_log.txt` write failure | `AILoggingException`; reply withheld |
| F3 history write failure | `FALLBACK_LOGGING_FAILED`; session completion skipped |
| Rejected-request audit write failure | `RejectedRequestLoggingException` thrown; AI transport unreachable |
| F1/F2 service integrity fault during retrieval | `StateIntegrityException` propagated; never read as zero-valued evidence |
| Persistence write failure (goals/actions) | In-memory state rolled back to the durable snapshot; exception surfaced |
| Corrupt TXT store at startup | Startup aborted (fail closed) |
| Dispatch attempt on an expired Draft | Refused before execution (`R-05 expiry` disclosure); Draft durably CANCELLED |
| Dispatch to an unsupported/unconfigured owner module | `STATUS_UNAVAILABLE` disclosed (e.g. DEBT-PAYMENT-PROPOSED) — never simulated success |

## 7. Recovery considerations

- Assessment WAL/snapshot recovery runs automatically at startup and publishes recovered
  candidates; the outcome is inspectable via `getLastPersistenceRecoveryOutcome()`.
- Action-plan crash window: a dispatch persisted as PENDING but unresolved (process died
  between owner execution and local persistence) restores as in-flight `UNKNOWN` after
  restart — the outcome is resolved through the owning module, never by re-dispatching.
- Goal/action stores rebuild state from their records on restart (transition replay through
  the validated model API; registry/idempotency restoration).
- R-05 Draft expiry runs at restore: a DRAFT plan older than 30 days is transitioned to
  CANCELLED (disclosed reason persisted) and its identity key released — a fresh recurrence
  can generate a new Draft; the original ActionID remains reserved for audit.

## 8. Concurrency

Stores use dual locking (sidecar lock file + in-JVM monitor) with single-channel
`force(true)` writes; the idempotency registry serialises reservation/complete/release in
one critical section (concurrent duplicate dispatch returns `IN_FLIGHT`). Multi-process
runtime behaviour beyond these mechanisms is untested.
