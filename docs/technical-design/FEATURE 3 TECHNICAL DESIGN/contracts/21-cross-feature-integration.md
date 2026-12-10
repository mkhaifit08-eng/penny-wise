# Cross-Feature Integration Contract

**Status:** ACTIVE — actual contracts and dependency state
**Last verified:** 2026-12-09 @ `eaebd44` against source (production-readiness sync)
**Authority:** `docs/integration/CROSS_FEATURE_DATA_CONTRACTS.md`,
`docs/integration/INTEGRATION_ARCHITECTURE.md`, C-4 contract v1.1 (APPROVED) + rulings,
`WP08_02_CORRECTION_02_IMPLEMENTATION_REPORT.md` (O-1/O-3), actual source. Spec ownership
rules (BR-02..BR-04) always override integration convenience.

---

## 1. Ownership (binding)

- **F1** owns transactions, balances, savings, debt records, and the shared `AIHelper`.
- **F2** owns budgets, categories, allocations, mappings, and its `IdCounterRepository`.
- **F3** owns derived records (assessment snapshots, insights, goals, action plans,
  conversation history, rejected-request audit) and **never writes** F1/F2 stores (verified:
  zero file-write calls in both evidence adapters).
- Cross-module financial mutations are executed **by the owning module** after F3
  coordination (CF-06/CF-07); F3 never applies them itself.

## 2. F1 evidence retrieval — `F1EvidenceAdapter`

Contract-following rule: every value is consumed verbatim; no F1-owned computation is
reproduced; the adapter never calls `loadExisting`/`initializeEmpty`.

| Family | Evidence |
|---|---|
| `F1_TRANSACTIONS` | Month-scoped rows (id, date, description, amount, type, role, categoryId, relatedTransactionId) |
| `F1_PERIOD_SUMMARY` | F1's own `FinancialSummary` (income, gross/refund/net expenses, NCF) for the month; cases: missing / all-pre-boundary / all-savings-interest / available |
| `F1_AVAILABLE_BALANCE` | F1's balance computation; **requires** the adjustments service (CP01-03) — absent service ⇒ UNAVAILABLE, never a fabricated balance |
| `F1_SAVINGS`, `F1_DEBT_*`, `F1_PAYLATER_INSTALLMENTS`, `F1_SUBSCRIPTIONS` | Current-position / entity-level evidence |
| `F1_DEBT_COMMITMENTS` | Frequency is a free string with no authoritative vocabulary ⇒ every commitment `INSUFFICIENT` with raw text preserved (D-1) |
| C-6 readiness() | `READY / UNAVAILABLE / INVALID` probe of mandatory services — never read as zero-valued evidence |

**Documented adapter limitations (preserved, not defects):** no revision/staleness tracking
on F1 records; no authoritative month-completeness mechanism (⇒ AME `INSUFFICIENT`); no
authoritative recurrence indicator (⇒ MNRI `INSUFFICIENT`); no `paymentsCompleteThrough`
(⇒ PAS `INSUFFICIENT_DATA`; no fabricated completeness date).

## 3. F2 evidence retrieval — `F2EvidenceAdapter`

Consumes the frozen `F2ReadAdapter` only: `getMonthlyBudgets`, `getIncomeAllocations`,
`getUtilisation(periodId, categoryId)`, `getAggregateBUR(periodId)`,
`getActiveBudgetCategories`, `resolveBudgetCategory`, change notifications (not consumed —
poll-based currentness). Utilisation/BUR values are F2's own computations, taken verbatim;
`BUDGET_ALERTS` is unsupported until the acknowledged-alert defect is fixed upstream.
BOF/BUR eligibility follows the F2 contract: unbudgeted and zero-budget categories are
never counted, and F3 must not infer category-month eligibility itself.

## 4. Month-key discipline (CR-03 Option A)

- `AdvisoryRequest.period` (`DataPeriod`) and `f2BudgetPeriodIds` (a
  `Function<YearMonth,String>` returning F2 period ids) share one caller-owned month key.
- Single-month enforcement: a multi-month `DataPeriod` with month-scoped F1 families or
  period-scoped F2 families throws `AdvisoryValidationException` before any boundary call.
- The assembler retrieves each month separately and aggregates at the F3 layer; the F2
  budget-period id is looked up per month from the same key.

## 5. Evidence-dependency register (current honest state)

| Dependency | Effect while unresolved | Source |
|---|---|---|
| F1 month-history completeness | AME `INSUFFICIENT` (a summary or non-empty transactions ≠ complete month) | WP08-05 corrective report |
| F1 recurring-income indicator | MNRI `INSUFFICIENT`, 0 observations (STANDARD role ≠ recurrence) | WP08-05 corrective report |
| F1 `paymentsCompleteThrough` | PAS `INSUFFICIENT_DATA` | F1 adapter CP01 |
| F1 debt-commitment vocabulary | DCRI commitments `INSUFFICIENT` (D-1) | F1 adapter CP01-05 |
| ~~F1 Custom Saving Target read~~ | **RESOLVED:** `F1SavingsTargetServiceAdapter` reads the real `SavingsService` — actual balance returned verbatim (a genuine RM0.00 is a real zero); unknown/blank/inactive/unavailable → null (never zero). Read-only. `F1SavingsTargetAdapter` (null-disclosing) remains the fallback when no savings service is supplied | Production-readiness programme |
| ~~F1/F2 action-execution contracts~~ | **RESOLVED:** production executors implemented — `F1SavingsActionExecutor` (SAVINGS-TRANSFER-PROPOSED, SAVINGS-TARGET-UPDATE-PROPOSED via the real `SavingsService`) and `F2BudgetActionExecutor` (BUDGET-SET-PROPOSED absolute, BUDGET-ADJUST-PROPOSED relative delta with negative-result rejection, SPEND-CAP-PROPOSED via F2's own mapping) routed by `ProductionOwnerActionDispatcher`. F1/F2 validation is authoritative; unsupported types (incl. DEBT-PAYMENT-PROPOSED) disclose `STATUS_UNAVAILABLE`, never simulate success | Production-readiness programme |

These are **PENDING DEPENDENCY** items, not implementation defects; the fail-safe outcomes
are the approved behaviour.

## 6. Shared ID counter (C-4)

- **Contract:** `C-4_SHARED_ID_COUNTER_CONTRACT_AND_MIGRATION_PLAN.md` v1.1 (APPROVED) plus
  seven owner rulings — numeric-only API (`long nextValue(String)` / `latestValue(String)`),
  formatting moved to callers, canonical counters registered once, regression detection,
  explicit migration/recovery for the legacy F2 format. **Final owner acceptance: pending**
  (recorded, not claimed).
- **Implementation (reported completed, in production):** `IdCounterManager` +
  `SharedCounterRegistry` (12 canonical counters; F3 uses `F3_ASSESSMENT`/`F3ASM` and
  `F3_SNAPSHOT`/`F3SNP`, width 6 — Ruling 1), `SharedCounterMigrator` (legacy
  `#FORMAT=budgetplanner-txt` migration + entity-scan reconciliation),
  `F1SharedCounterFactory` / `F2SharedCounterAdapter` (both features integrate over the
  single writer), `InstallationState` (`CONFIRMED_NEW` / existing handling).
- **Activation:** `AssessmentPersistenceStartupService` accepts an `IdCounterManager`
  (C4-WP02); `null` keeps the recovery-only fail-closed coordinator (creation blocked, never
  weakened).
- **Constraint (spec §9.4 baseline discipline):** goal/action identifiers deliberately do
  **not** use the shared counter — F3-local UUIDs (PROP-SESSION); adding counters requires a
  separate owner decision.

## 7. Assessment publication (O-1/O-3)

O-3: `publishAssessment` is lifecycle-gated and rejects incomplete results before any disk
write; the publication port is bound at composition and permanently disabled after
shutdown. O-1: the backend API handover boundary for the GUI is
`../contracts/20-facade-and-lifecycle-api.md` (see also
`WP08_02_FRONTEND_API_HANDOVER_NOTE.md` for the Nizar-facing reference).

## 7b. Production dispatch architecture (production-readiness programme)

- `ProductionOwnerActionDispatcher` routes a confirmed `ActionRequest` by `ownerModule` to
  the owning feature's executor; unknown/unconfigured owners → `STATUS_UNAVAILABLE`.
- `ProductionActionDispatchService.confirmAndDispatch(familyId, period, payloadOverride,
  currentSourceState)`: R-05 expiry guard (cancelIfExpired) → crash-window guard
  (spec §6.4) → CR11-C confirmation recorded on the request → stale-state + idempotency via
  `ActionPlanningService` → owner execution → verbatim outcome persistence
  (SUCCESS→COMPLETED, FAILED/CANCELLED→REJECTED, PENDING/UNKNOWN→IN_PROGRESS).
- Wiring: `Feature3ApplicationLifecycle.setProductionExecutorFactories(F1ExecutorFactory,
  F2ExecutorFactory)` + `getProductionActionDispatchService()`; `AppLauncher` binds
  `F1SavingsActionExecutor(real SavingsService)` and `F2BudgetActionExecutor(real
  BudgetPlannerService)`.
- Persistence semantics: F2 execution mutates the live F2 service stores (authoritative);
  durability relies on the repository save path wired in the application bootstrap — the
  executor does not write F2 files itself.

## 8. Data-status vocabulary crossing the boundary

F1/F2 statuses (`AVAILABLE/MISSING/INSUFFICIENT/STALE/UNAVAILABLE/NOT_APPLICABLE`) map
through `AssessmentStatusMapper` into domain slot statuses without collapsing: UNAVAILABLE →
MISSING-with-reason; reasons preserved verbatim; INSUFFICIENT stays INSUFFICIENT. Missing
data is never zero (CF-03).
