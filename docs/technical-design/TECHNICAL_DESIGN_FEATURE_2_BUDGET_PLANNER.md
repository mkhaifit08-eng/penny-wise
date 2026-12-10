# TECHNICAL DESIGN — FEATURE 2 BUDGET PLANNER (PROPOSAL)

| Metadata | Details |
|---|---|
| Project | Smart Student Budget Tracker |
| Course | WIX1002 — Fundamentals of Programming |
| Institution | Universiti Malaya |
| Document | Technical Design — Feature 2 Budget Planner |
| Version | 1.0 |
| Document Status | APPROVED |
| Usage Readiness | Approved for operational use and implementation reference |
| Authority Basis | `FEATURE_2_BUDGET_PLANNER.md` v1.0; `INTEGRATION_ARCHITECTURE.md` v1.0; `CROSS_FEATURE_DATA_CONTRACTS.md` v1.0; `PROJECT_OVERVIEW.md` v1.0; `WIX1002_PROJECT_GUIDELINES.md` v1.0; cross-reference: `FEATURE_3_ARCHITECTURE.md` §8 (PR #21) |
| Prepared For | Fawwaz (Feature 2 Owner) |
| Review Required | Fawwaz → Khairul (backend consistency) → Project Leader approval |

> **v1.0 promotion (this version):** promoted from v0.3 DRAFT to v1.0 APPROVED after the
> Feature 2 backend development milestone was merged through PR #23: the four review rounds
> (F1 integration review, two Project Leader design/implementation reviews with verification
> evidence, and the F1 follow-up) were resolved, the backend passes its 89-test suite, and the
> document served as the approved implementation reference for that milestone. Technical
> maturity labels inside the document (PROPOSAL items such as the Balanced Consideration
> weighting, the BOF category-month definition, shared ID counter prefix registry and both
> cross-feature adapters) remain accurate and in force: document approval is distinct from
> their individual joint-contract approvals.
>
> **Prior status (v0.3): DRAFT proposal.** It resolves the deferred technical decisions listed in
> `FEATURE_2_BUDGET_PLANNER.md` §27 for Feature 2 only. Nothing here is approved until it passes
> change control per `DOCUMENT_AUTHORITY_AND_CHANGE_CONTROL.md`. Where it derives from the
> team's earlier code-generation working prompt, all contradictions with the approved baseline
> have been removed (see Appendix A for the reconciliation record).

> **Prototype status:** the earlier Java prototype files (`Features 2/` directory, package
> `budgetplanner2`) were exploratory work created before the approved documentation was
> available. They have been **discarded** and are NOT a production implementation of this
> design. In particular they used `double` money, comma-delimited persistence, fixed-capacity
> arrays and a standalone GUI — all contrary to the approved baseline. Any future Feature 2
> implementation will be written from scratch against this document once it is approved, using
> `BigDecimal`, TR-05 pipe-delimited UTF-8 persistence, dynamic array growth via
> `System.arraycopy()` (TR-03), and the approved backend–frontend boundary. This document must
> not be cited as evidence that those mechanisms are implemented.

---

## 1. Scope

This technical design covers Feature 2 — Budget Planner backend only:

1. Java class architecture (Spec §27 item 1)
2. TXT data schema (§27 item 2)
3. Income allocation algorithm implementation (§27 item 3)
4. Priority Ranking — Balanced Consideration weighting (§27 item 4)
5. Category Mapping history storage (§27 item 5)
6. Revision History structure (§27 item 6)
7. Atomic operations and rollback (§27 item 7)
8. Alert event processing (§27 item 9)
9. Date and time handling (§27 item 10)
10. Error handling (§27 item 11)
11. Persistence recovery (§27 item 12)

Out of scope: backend–frontend contracts (§27 item 8 — owned jointly with Nizar, deferred to a
separate integration design), Feature 1 internals, Feature 3 internals.

## 2. Runtime Architecture (approved constraints honoured)

- **No Spring Boot / REST / JWT.** The application is a single-user local desktop application
  with a mandatory GUI (`PROJECT_OVERVIEW.md` §1.3). Feature 2 exposes plain Java service
  classes invoked in-process by the application shell. Nizar's frontend calls these services
  through the backend–frontend contract once that is designed (Spec §27).
- Package root: `com.errorocc8.smartsttudentbudgettracker.budgetplanner` (Protocol §6).
- Build: Maven Wrapper, JDK 25 LTS, packaging JAR.
- Java is authoritative for all financial calculations; the GUI is display-only.

## 3. Class Architecture

```
budgetplanner/
├── model/            FinancialRecord (abstract) + entities + enums
├── store/            In-memory array stores (plain arrays + int counters)
├── persistence/      TxtReader, TxtWriter, TxtSchema, TxtEscaper, RecoveryService
├── service/          Business-rule services (one per functional area)
├── integration/      F1ReadAdapter (only cross-feature touch point)
└── exception/        Custom exception hierarchy
```

### 3.1 Inheritance (mandatory, justified)

```
abstract class FinancialRecord
    - id: String            (stable, never reused; from id_counters.txt)
    - createdAt: LocalDateTime (Asia/Kuala_Lumpur)
    - updatedAt: LocalDateTime
    - abstract BigDecimal getAmount();
    - abstract String describe();

  └── CategoryBudget extends FinancialRecord      (adds categoryId, budgetPeriodId, carriedForwardAmount)
  └── IncomeAllocation extends FinancialRecord    (adds allocationType, percentage, target, actual)
```

**Justification — genuine shared behaviour, not inheritance for its own sake:**

1. **Shared state genuinely common to all subclasses:** every Feature 2 monetary record has an
   identity (`id` from the shared counter, never reused) and an audit trail (`createdAt`,
   `updatedAt`). Duplicating these fields per class would violate the architecture's
   no-unnecessary-duplication principle (`INTEGRATION_ARCHITECTURE.md` §5.1) and would make
   revision logging (which must capture id + timestamps for *any* entity) impossible to write
   generically.
2. **`getAmount()` is genuinely polymorphic:** TXT serialisation, revision diff records and
   utilisation summaries each need "the monetary value of this record" without knowing the
   concrete type. `CategoryBudget.getAmount()` returns the planned amount;
   `IncomeAllocation.getAmount()` returns the actual allocated amount. The callers
   (`TxtWriter`, revision logging, utilisation builder) operate on `FinancialRecord` references.
3. **`describe()` supports revision history:** the human-readable revision entry format requires
   a per-type description; overriding it is the natural polymorphic mechanism.
4. **Extension, not contrivance:** subclasses add real fields and real behavioural differences;
   the hierarchy is two levels deep (the WIX1002 minimum "at least one justified level"), and no
   subclass exists solely to satisfy the academic requirement. Entities with no monetary value
   or audit needs (e.g. alert threshold state) deliberately do **not** extend `FinancialRecord`.

This satisfies the mandatory inheritance requirement (`WIX1002_PROJECT_GUIDELINES`;
`PROJECT_OVERVIEW.md` §8.2) through genuine shared behaviour.

### 3.2 Entities (plain-array friendly, one TXT file each)

| Entity | Key fields (TXT field order) |
|---|---|
| BudgetCategory | id, name, parentId, type(PARENT/CHILD), active, priorityLevel, createdAt, updatedAt |
| CategoryBudget | id, budgetPeriodId, categoryId, plannedAmount, carriedForwardAmount, createdAt, updatedAt |
| BudgetPeriod | id, yearMonth(YYYY-MM), status(DRAFT/ACTIVE/CLOSED), totalPlannedIncome, createdAt, updatedAt |
| IncomeAllocation | id, budgetPeriodId, categoryId, allocationType(FIXED/PERCENTAGE), rateOrAmount, actualAllocated, createdAt, updatedAt |
| CategoryMapping | id, transactionCategoryId, budgetCategoryId, activeFrom, activeTo, createdAt, updatedAt |
| BudgetAlert | id, budgetPeriodId, categoryId, thresholdPercent, triggeredAt, status(NEW/ACKNOWLEDGED), createdAt |
| AlertThresholdState | id, budgetPeriodId, categoryId, thresholdPercent, triggered(true/false) |
| BudgetRevision | id, entityType, entityId, changeType(CREATE/UPDATE/DELETE/RESTORE), previousValue, newValue, changedAt |

Notes:
- **Parent/Child hierarchy** uses `parentId` within one `BudgetCategory` array (Spec §11.1 —
  two levels only). Parent Budget is always derived: `PB = Σ CB_i` (Spec §20.2), never stored.
- **Zero Spending Budget vs Unbudgeted**: represented distinctly — a `CategoryBudget` row with
  `plannedAmount = 0.00` is a Zero Spending Budget; the *absence* of a `CategoryBudget` row for
  an active category in an ACTIVE period is Unbudgeted. No numeric-zero substitution (Spec §12.3).
- **Derived values are never persisted** as authoritative state: parent budgets, utilisation
  percentages, remaining budget, over-allocated amounts are computed on demand (Spec §27 of the
  earlier proposal preserved; consistent with `CROSS_FEATURE_DATA_CONTRACTS.md` provenance rules).

### 3.3 Stores (mandatory array + counter pattern)

Each entity has `XxxStore` with `Xxx[] array` and `int count`. **Array growth uses
`System.arraycopy()` per the approved TR-03 decision** — a new larger array is allocated and the
existing elements are copied with `System.arraycopy(oldArray, 0, newArray, 0, count)`;
`Arrays.copyOf` is not used for object storage. Lookup by loops. **No Collections Framework
classes for storage** anywhere in Feature 2 (`PROJECT_OVERVIEW.md` §8.3). Allowed `java.util`:
`Arrays.sort`, `java.time.*`, `BigDecimal`, `java.io/nio`, `Comparator` (stateless, for
`Arrays.sort` only).

## 4. Money, Dates, Identifiers

| Area | Decision |
|---|---|
| Monetary type | `BigDecimal`, `setScale(2, RoundingMode.HALF_UP)` on every persisted/computed monetary value (`PROJECT_OVERVIEW.md` §8.4) |
| Currency | MYR; export format `RM 1,234.56` |
| Dates | ISO `YYYY-MM-DD` for transaction/budget dates; month key `YYYY-MM` (`PROJECT_OVERVIEW.md` §8.4) |
| Timestamps | `LocalDateTime.now(ZoneId.of("Asia/Kuala_Lumpur"))`; persisted as `yyyy-MM-dd HH:mm:ss`. Transaction Date and Creation Timestamp are separate fields (Spec §15.12) |
| Identifiers | Stable, never reused, allocated from the shared `id_counters.txt` resource (`INTEGRATION_ARCHITECTURE.md` §10–11). **Prefix registry, counter schema and allocation/recovery semantics are subject to the shared backend contract** — the example prefix `F2CAT-000123` is illustrative only and is NOT an approved identifier format |

## 5. TXT Persistence (Feature 2-owned files)

Encoding UTF-8; delimiter `|`; one record per line; header lines
`#FORMAT=budgetplanner-txt`, `#SCHEMA_VERSION=1`, `#ENTITY=<entity>`, `#FIELDS=...` matching
record order. Escaping: `\|` → literal pipe, `\\` → backslash, `\n` → newline in field;
null = `\N`, empty string = empty field.

Files (one per entity — separate files per entity/type per `INTEGRATION_ARCHITECTURE.md` §11;
owner: Feature 2 only):

```
data/f2_categories.txt
data/f2_category_budgets.txt
data/f2_budget_periods.txt
data/f2_income_allocations.txt
data/f2_category_mappings.txt
data/f2_alerts.txt
data/f2_alert_threshold_state.txt
data/f2_revisions.txt            (append-only)
data/id_counters.txt             (shared app-wide — written ONLY by the shared IdCounter component)
data/recovery/recovery.log       (append-only)
```

Write safety: atomic write `file.tmp` → flush → close → `Files.move(..., ATOMIC_MOVE,
REPLACE_EXISTING)`. Persistence failures are propagated as exceptions; the calling operation is
never reported as successful when its write failed (`INTEGRATION_ARCHITECTURE.md` §9.2).

**Recovery vs first-time initialisation — explicit distinction:**

| Condition | Detection | Behaviour |
|---|---|---|
| **First-time initialisation** | The entity TXT file **does not exist** on disk | Normal startup: create the store empty, write a fresh file with headers on first save. This is the only legitimate path to an empty state. |
| **Recovery failure** | The file **exists** but is corrupted, has an unsupported schema version, or fails parsing | `CorruptedDataFileException` / `UnsupportedSchemaVersionException` — the original is quarantined to `data/recovery/<entity>-<timestamp>.corrupted`, a `RecoveryEvent` is appended to `data/recovery/recovery.log`, and the last known-good copy is restored from `data/backups/` if present. **If no backup exists, the application must NOT start with a silently empty store for that entity**: it starts empty only with an explicit, user-visible warning naming the quarantined file, and requires user acknowledgement before the affected entity is recreated. |
| **Critical entity corrupted** | `f2_budget_periods.txt` or `f2_categories.txt` fails validation | Fail fast: application startup aborts for these entities; no partial load, no overwrite, operator intervention required. |

A corrupted financial data file must therefore never silently produce an empty application state
(`INTEGRATION_ARCHITECTURE.md` §11.4; Contracts §11 failure table).

Revision history: `f2_revisions.txt` is append-only. Revert writes a new `RESTORE` revision;
original entries are never deleted (Spec §17.2–17.3).

## 6. Allocation Algorithm (Spec §5–7)

State per ACTIVE `BudgetPeriod`:
- `target` per category (Income Allocation Target), `actual` per category (Actual Planned
  Allocation), method = FIXED or PERCENTAGE for the whole plan (never mixed, Spec §3.2/5.3).

**Percentage-based** (`PA_i = EI_i × p_i / 100`, Spec §20.1):
1. Validate Σ p_i ≤ 100 on configuration (IA-04); remainder stays Unallocated Income (IA-05).
2. On each eligible income receipt `EI_i` (Regular Income only — BR-02/03; eligibility is
   determined from F1 transaction type via the read adapter):
   allocate `PA_i` per category **incrementally**; never recalculate earlier allocations with
   the new monthly total (IA-06).
3. Per-Income Fixed Allocation is capped at the remaining Monthly Allocation Target before
   Additional Allocation rules apply (IA-08).

**Fixed-amount changes / rate changes** apply only to subsequent income; recorded allocations
are never recalculated (§6.3–6.4, IA-12/13/14).

**Insufficient income** (IA-09): allocation is capped at available eligible income; the user is
asked to allocate-available / retain-target / modify — enforced by the service returning a
decision request to the GUI; the service never allocates beyond received eligible income (BR-04).

**Additional Allocation** (§7): triggered when targets are fulfilled or a fixed amount exceeds
the remaining target. Service computes the additional amount and returns destination options
(custom/new category/unallocated); user decision required (IA-15/16/17); split allocations must
not exceed the available amount. Each decision is recorded in Allocation History.

**Carry Forward** (§10): applies to unfulfilled Income Allocation Targets only (BR-06), never to
unused budgets (CF-07). Per-category user choice full/partial/reset (CF-01–03, CF-09). Carried
amount is fulfilled before the new month's target (BR-07, CF-04); repeats indefinitely (CF-05).
Carry Forward is a planning value — never debt/cash (BR-08, CF-08). New-month creation clones
CategoryBudget rows into a new period; historical periods are never overwritten (§9.2).

**Method change** applies from the next month (IA-11); current month unchanged.

**Multi-file atomicity and the recovery boundary:** preparing all in-memory changes before
writing does **not** by itself guarantee all-or-nothing persistence — a failure between two file
writes could leave the files inconsistent. Feature 2 therefore aligns with the approved
project-wide persistence design as follows:

1. **Single-entity actions** (the majority: add category, change limit, record revision) write
   exactly one file — atomic per §5, so no multi-file window exists.
2. **Linked multi-entity actions** (e.g. a category deactivation that also closes mappings and
   writes a revision group) use the approved staged-write order with a persisted intent marker:
   (a) all in-memory changes are validated first; (b) an intent record (changeGroupId and
   affected files) is appended to `f2_revisions.txt`; (c) affected files are rewritten in a
   fixed order; (d) the intent record is marked completed. On startup, any intent record found
   in the incomplete state triggers reconciliation against the last-known-good backups before
   the stores are exposed — a partially written group is completed or rolled back explicitly,
   never left silent.
3. **Recovery boundary:** if reconciliation itself fails, the affected entities fail fast per
   the recovery table in §5 and operator intervention is required. Feature 2 does not invent a
   private global transaction mechanism; it defers to the approved project-wide staged-write and
   recovery policy (`INTEGRATION_ARCHITECTURE.md` §11.3–11.4). If the project-wide policy
   defines stricter rules at approval time, those rules take precedence.

## 7. Utilisation, Alerts, Priority (Spec §12–16)

**Utilisation** — computed from F1 validated data via `F1ReadAdapter`:
`GE = Σ expenses (mapped categories, period)`, `NE = max(0, GE − R)` (refunds recognised in
period received, BR-13), `BU = NE/MB×100` only when `MB > 0`, `RB = MB − NE`,
`BE = max(0, NE − MB)`, `R_excess = max(0, R − GE)` displayed separately (BR-14), never carried
forward. Zero-budget: no ordinary percentage; special alert only. Unbudgeted: displayed
separately, no alerts. Over-Allocated (allocation vs target) and Over Budget (NE vs MB) are
computed by separate formulas and never conflated (§20.9).

**Alert event processing** (§15): thresholds default 50/75/90/100/>100% per Child Category
(BR-23/24). Evaluation is event-driven: after F1 reports a successfully persisted new expense
(BA-20) — never from historical edits/deletes/mapping changes (BR-25, BA-13/14/15). One
transaction crossing several thresholds → one notification for the highest, all marked
triggered (BA-02/03). Trigger state per month persists in `f2_alert_threshold_state.txt`; resets
at month start (BA-06). Refunds update utilisation without re-triggering (BA-04/05). Disabled
alerts keep monitoring state, send nothing, no delayed notifications on re-enable (BA-09/10).
Budget Exceed Warning is a pre-save evaluation the GUI calls before Feature 1 records the
expense (BA-17–19) — distinct from post-transaction alerts (BR-28).

**Priority Ranking** (§16): global rank over Child Categories, stored as explicit rank values.
**Balanced Consideration weighting — UNAPPROVED PROPOSAL.** No weighting is approved yet; the
following demonstrates intended behaviour only and must pass functional and technical review
before any implementation:

```
suggestionWeight_i = shortfallAmount × (1 / rank_i)
```

Candidates are considered in ascending rank order; essential/protected categories (per
`PriorityRanking.protectedEssential`) are never reduced first. The suggested split is returned
to the GUI as a *proposal* and is never auto-applied (Spec §7.5, §16.6).

**Worked examples** (illustrative, not approved):

*Example 1 — RM300 shortfall, three categories:*

| Child Category | Rank | Weight (300 × 1/rank) | Suggested share |
|---|---:|---:|---:|
| Food | 1 | 300.00 | RM 163.64 |
| Transport | 2 | 150.00 | RM 81.82 |
| Entertainment | 3 | 100.00 | RM 54.54 |

(Weights normalised: 300/550 × 300 = 163.64, etc. All values BigDecimal, 2dp HALF_UP.)

*Example 2 — protected essential category:* if Entertainment (rank 3) is not protected and
Food (rank 1) is protected-essential, the shortfall first fills Food's remaining shortfall in
full before the proportional split applies to the unprotected remainder.

*Example 3 — no shortfall:* if no category has a relevant Budget Shortfall, the system does not
silently allocate; it asks the user how to proceed (Spec §16.6).

This formula must not be implemented as an approved rule until the relevant functional and
technical review is completed.

## 8. Mapping History (Spec §13.9)

Current mapping = `CategoryMapping` rows with `activeTo` empty. A mapping change with scope
FUTURE_ONLY closes the old row (`activeTo = change date`) and opens a new row active from the
change date; historical calculations then read the row valid at each transaction's date.
Scope ALL_HISTORICAL recalculates affected periods using the new mapping without touching F1
records (BR-21/22, CM-04/05/06). The revision log records the change and its scope, keeping
mapping evidence traceable (Contracts §4.5).

## 9. Revision Structure (Spec §17)

`BudgetRevision` rows as per §3.2. Settings Revision History and Allocation History are separate
concerns: settings changes produce revisions; generated allocations are recorded as allocation
records with their own identifiers. Undo/Revert creates a new revision (BR-30). Related changes
from one user action share a `changeGroupId` so Selective Revert can enforce atomic revert of
linked changes (RH-02/04/05); a failed part rolls back the group (RH-06). Undo of a setting
never recalculates recorded allocations (BR-32, RH-07/08).

## 10. Error Handling (§27 item 11)

Custom exceptions (recommended by `WIX1002_PROJECT_GUIDELINES`, justified by meaningful error
conditions):

```
BudgetPlannerException (base)
├── CategoryNotFoundException
├── BudgetPeriodNotFoundException
├── ValidationException                    (invalid amounts, Σ% > 100, empty names)
├── AllocationExceededException            (allocation > eligible income, BR-04)
├── BudgetPeriodClosedException            (edit after CLOSED)
├── MappingConflictException               (transaction category → 2 active budget categories, CM-02)
├── UnsupportedSchemaVersionException
├── CorruptedDataFileException
└── IdCounterUnavailableException          (fail fast — cannot allocate IDs)
```

`AIServiceException` is project-mandatory but belongs to the shared AI boundary — Feature 2
references it only if an AI-assisted suggestion feature (suggested allocation) is approved;
otherwise Feature 2 raises no AI exceptions. Failure behaviour follows
`INTEGRATION_ARCHITECTURE.md` §9: no false success on persistence failure; F2 recalculation
failure never rolls back F1's persisted source transaction (§7.2); missing F1 data is
distinguished from zero (Contracts §2.4).

## 11. F1→F2 Integration Point

`F1ReadAdapter` is Feature 2's single dependency surface. It requires from Feature 1 (per
`CROSS_FEATURE_DATA_CONTRACTS.md` §4.2): transaction id, type (INCOME/EXPENSE/REFUND),
category id, amount, transaction date, **data status** (available / missing / insufficient /
stale / unavailable / not applicable — Contracts §2.4), plus a change-notification callback for
add/edit/delete whose **notification semantics** (synchronous callback vs polling, delivery
guarantees, notification-after-failure behaviour) remain open.

**Nothing in this section is approved.** The concrete Java interface, method signatures, field
types, status representation and notification mechanism must be agreed with Amzar (Feature 1
side) and Khairul (backend coordination) through the shared backend contract before any
integration. Until that agreement, `F1ReadAdapter` is an interface that Feature 2 code compiles
against, satisfied by a stub in tests — its eventual realisation is owned by the shared
contract, not by this document.

## 12. Testing Plan (maps to spec acceptance criteria)

- Unit tests per service rule: IA-01…IA-18, CF-01…CF-09, CAT-01…CAT-11, CM-01…CM-09,
  BA-01…BA-20, RH-01…RH-10 (Spec §21–26).
- Repository round-trip per TXT file: write → reload → field equality; corruption and
  unsupported-schema tests (no overwrite, quarantine, recovery log).
- ID counter: monotonic across restart, never reused.
- Atomic write: simulated mid-write failure leaves target intact.
- No-Collections reflection scan over `store/`, `persistence/`, `service/`.
- BigDecimal scale/rounding assertions on every money-bearing path.
- Integration tests with a stubbed F1 adapter, then real adapter tests jointly with Amzar
  (Matrix §9: F1-to-F2 integration testing owned by Amzar and Fawwaz).

## 13. Feature 3 Dependency Interface (from `FEATURE_3_ARCHITECTURE.md` §8, PR #21)

The Feature 3 Architecture Proposal (Version 1.0, APPROVED) records three dependencies on
Feature 2. Feature 2 acknowledges them and responds as follows. None of the concrete
mechanisms below is approved; all remain subject to this document's approval and the shared
backend contract.

### 13.1 D4 — BOF "eligible complete category-month" definition (Feature 3 flagged `BLOCKED`)

Feature 3's Budget Overrun Frequency (BOF) indicator needs Feature 2 to define what counts as
an *eligible complete category-month*. **Feature 2 accepts this gap and proposes the following
definition** (proposal — requires review with Khairul before it is treated as agreed):

> A **category-month** is one active Child Budget Category within one calendar-month
> `BudgetPeriod` in status `CLOSED` (or `ACTIVE` with the month elapsed). A category-month is
> **BOF-eligible** when **all** of the following hold:
> 1. It has a **positive** Monthly Budget (`plannedAmount > 0`) — Zero Spending Budget and
>    Unbudgeted category-months are excluded (consistent with BUR eligibility, Contracts §6.3).
> 2. Its **Net Expenses are computable** for the full month — i.e. the mapped F1 expense/refund
>    data for that month was retrieved with status `Available` (Contracts §2.4), not missing,
>    insufficient, stale or unavailable.
> 3. The category was **active for the whole month** — categories activated mid-month are
>    excluded from that month's BOF denominator (their partial period makes an overrun ratio
>    misleading); historical deactivation does not remove a past eligible month.
>
> BOF numerator (consumed by Feature 3): the count of BOF-eligible category-months whose
> Budget Excess `BE = max(0, NE − MB)` is greater than zero. Feature 2 supplies the underlying
> per-category-month values (`NE`, `MB`, `BE`) as authoritative data; **Feature 3 owns the BOF
> calculation and interpretation** (provenance rule, Contracts §10.3).

This definition keeps consistency with the approved rules: Zero Spending Budget and Unbudgeted
are excluded (BR-15, §12), Closed periods are snapshot-frozen (§5), and missing F1 data is
never treated as zero (Contracts §2.4).

### 13.2 D8 — Budget/allocation/mapping change notifications to Feature 3

Feature 2 acknowledges that Feature 3 requires notifications of budget, allocation and mapping
changes for re-evaluation (insights/monitoring). Feature 2's position:

- **What will be provided (logically):** a change event carrying the changed entity type,
  stable identifier, change type (CREATE/UPDATE/DELETE/RESTORE), period reference and the
  revision `changeGroupId` — matching the revision structure in §9 so Feature 3 can detect
  whether previously captured assessment evidence remains current (Contracts §6.5).
- **What remains open (declared unapproved):** dispatch mechanism (synchronous callback vs
  polling), delivery guarantees, ordering, and failure behaviour. These are shared-backend
  contract items to be agreed with Khairul (coordination owner). Feature 2 will not invent a
  private notification mechanism.

### 13.3 D11 — Controlled action requests from Feature 3 to Feature 2

Feature 3 may initiate controlled action requests for budget/allocation changes (contract
fields CONFIRMED in Contracts §9; dispatch mechanism TBD). Feature 2's position as the
**receiving/owning feature**:

- Feature 2 will validate every action request per Contracts §9.3 (request identity,
  `ActionID` idempotency, owner module, action type, source record existence, expected source
  state, applicable business rules, required user confirmation) before executing anything.
- Budget/allocation changes invoked through an action request remain subject to **all approved
  Feature 2 functional rules** — no action request may bypass BR-04 (allocation cannot exceed
  eligible income), BR-31 (atomic linked changes) or the revision-history requirements (§9).
- The execution result will be returned per Contracts §9.4 (`ResponseCode` + `ExecutionStatus`);
  unknown outcomes are preserved as `UNKNOWN` and reconciled, never reported as success
  (Contracts §9.6).
- Concrete request/response Java types are not defined here — they are shared-contract items
  (Contracts §12, TBD).

### 13.4 Mutual dependency summary

| Dependency | Direction | Status in this document |
|---|---|---|
| D3 (BUR inputs) | F2 provides NE/MB aggregates; F1 provides net expenses | Definitions consistent with Contracts §6.3 — no conflict |
| D4 (BOF eligibility) | F2 defines eligible complete category-month | Proposed in §13.1 — needs review with Khairul |
| D8 (change notifications) | F2 → F3 | Event content defined logically (§13.2); mechanism open |
| D11 (action requests) | F3 → F2 | Receiving-side validation rules committed (§13.3); concrete types open |

## Appendix A — Reconciliation record from the earlier working prompt

| Working prompt item | Disposition |
|---|---|
| Spring Boot/REST/JWT/OpenAPI stack | **Removed** — contradicts desktop-GUI baseline (`PROJECT_OVERVIEW.md` §1.3, §4) |
| Package `com.example.budgetplanner` | Replaced with `com.errorocc8.smartsttudentbudgettracker.budgetplanner` (Protocol §6) |
| UUID identifiers | Replaced with shared `id_counters.txt` counters (`INTEGRATION_ARCHITECTURE.md` §10–11) |
| REST endpoints `/api/v1/...` | Replaced with in-process service API; backend–frontend contract remains deferred (Spec §27) |
| Instant/UTC timestamps | Replaced with MYT `LocalDateTime`; Transaction Date vs Creation Timestamp separated (Spec §15.12) |
| TXT conventions (headers, escaping, atomic write, quarantine, per-entity files) | **Kept** — consistent with approved baseline |
| `FinancialRecord` inheritance + exception tree | **Kept**, trimmed to Feature 2 scope; AI exceptions conditional |
| Malaysian default categories | **Kept as proposal** (seed on first run, user-editable) |
| Derived values not persisted | **Kept** — consistent with provenance rules |

## Appendix B — Open items for review

1. Approve/adjust the Balanced Consideration weighting (§7) — currently an unapproved proposal
   with worked examples; requires functional and technical review before implementation.
2. Approve/adjust the Malaysian default category seed list.
3. **ID counter shared contract:** confirm the prefix registry, counter schema and
   allocation/recovery semantics for `id_counters.txt` with the shared-component owner
   (Khairul coordinates shared consistency — Matrix §7). Example prefixes in this document are
   illustrative only.
4. Finalise the F1ReadAdapter concrete interface, data-status representation and notification
   semantics with Amzar (F1 side) and Khairul (coordination) through the shared backend
   contract before integration.
5. Backend–frontend contract to be designed jointly with Nizar (separate document).
6. Confirm the project-wide multi-file staged-write/recovery policy; §6's recovery boundary
   defers to it where stricter rules exist.
7. Review the proposed BOF eligible-complete-category-month definition (§13.1) with Khairul to
   unblock Feature 3's BOF indicator (`BLOCKED` in `FEATURE_3_ARCHITECTURE.md` §8 D4).
8. Agree the D8 notification dispatch mechanism and D11 action-request dispatch mechanism
   through the shared backend contract (§13.2, §13.3).

## Appendix C — v0.2 change summary

Responding to the review of PR #20 (Changes Required, accepted scope correction):

1. Array growth aligned to TR-03: `System.arraycopy()` replaces `Arrays.copyOf` (§3.3).
2. Recovery vs first-time initialisation explicitly distinguished; corrupted files can never
   silently produce an empty state (§5 recovery table).
3. Multi-file atomicity: staged-write with persisted intent marker and startup reconciliation;
   boundary explicitly defers to the project-wide persistence policy (§6).
4. Balanced Consideration weighting marked UNAPPROVED with worked examples (§7).
5. Shared ID counter: prefix registry/schema/semantics declared subject to the shared backend
   contract; example prefixes marked illustrative (§4, Appendix B).
6. F1ReadAdapter: data status and notification semantics declared open; concrete interface
   subject to agreement with F1 owner and backend coordination (§11).
7. Inheritance justification expanded to demonstrate genuine shared behaviour (§3.1).
8. Prototype status clause added; earlier Java prototype files explicitly declared discarded
   and non-representative (header note).

## Appendix D — v0.3 change summary

1. New §13 — Feature 3 dependency interface responding to `FEATURE_3_ARCHITECTURE.md` §8
   (PR #21): proposed BOF eligible-complete-category-month definition (unblocks F3's D4),
   D8 change-notification content, D11 receiving-side action-request validation rules, and a
   mutual dependency summary.
2. Appendix B updated with the two new open items (BOF definition review; D8/D11 dispatch
   mechanisms).
3. Authority Basis cross-references `FEATURE_3_ARCHITECTURE.md` §8.
