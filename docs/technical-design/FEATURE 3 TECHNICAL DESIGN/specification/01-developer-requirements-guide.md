# Feature 3 Developer Requirements Guide

**Status:** ACTIVE — developer digest and navigation reference
**Last verified:** 2026-12-09 @ `eaebd44` (production-readiness sync)
**Authoritative source:** `docs/specifications/FEATURE_3_FINANCIAL_ADVISOR.md` v1.0 (APPROVED) — the single source of truth for requirements. This guide is a **digest and navigation reference only**; it never redefines approved requirements. Original requirement identifiers (CF-nn, BR-nn, spec § references) are preserved so developers can trace back.

---

## 1. Purpose and scope (spec §1.3, §2)

Feature 3 — Financial Advisor provides financial assessment, insights, guidance, action
planning, progress monitoring, advisory management and goal management on top of Feature 1
(financial tracker) and Feature 2 (budget planner) data. It never owns financial source
records.

**Functional components (spec §2):** Financial Assessment · Financial Insights · Financial
Guidance · Financial Action Planning · Progress Monitoring · Advisory Management · Financial
Goal Management subsystem · Cross-Cutting Requirements group.

**Out of scope (spec §1.4):** any modification of F1/F2 financial source records and
AI provider plumbing beyond the approved contract. Web Search remains not implemented,
pending D-D external verification.

**GUI milestone clarification:** GUI implementation was deferred under the original
G-14 milestone boundary during WP08-01. The GUI and application bootstrap have since
been implemented through the JavaFX application (`frontend/AppLauncher`, PR #37),
including production F1/F2/F3 wiring and the Advisor interface. This historical
milestone decision does not mean that GUI implementation remains deferred.
Outstanding GUI limitations are recorded in `40-verification-and-status.md`.

## 2. Component responsibilities (spec §2.1, §16.1)

| Component | Owner | Summary responsibility |
|---|---|---|
| Financial state | **Feature 1** (Amzar) | Transactions, balances, savings, debt records — authoritative |
| Budget state | **Feature 2** (Fawwaz) | Income allocations, budgets, budget categories, mappings — authoritative |
| Assessment | F3 | Four-domain FHS pipeline (§3) |
| Insights | F3 | Detection, lifecycle, severity (§4) |
| Guidance | F3 | Session-based AI advisory (§5, §9, §20) |
| Action planning | F3 | Draft/confirmation/dispatch coordination (§6, §17) |
| Monitoring | F3 | Progress measures (§7) |
| Goals | F3 | Goal records, lifecycle, progress (§8) |
| AI | Shared `AIHelper` (F1-owned) | Transport only; advisory-only (BR-05) |

## 3. Financial Assessment (spec §3, §27)

- **Four FHS domains:** Spending Management, Budget Performance, Savings Health, Debt
  Management. Eleven indicators — seven calibrated (ETIR, BUR, BOF, ESC, DCRI, PAS, ODTI) and
  four context-only (Spending Trend, ABC, ESA, NCF) (§3.1–3.2).
- **FHS eligibility:** produced only when **at least two of the four domains** are available
  (BR-07, §3.5). Two or three eligible domains → `PROVISIONAL`; four → `ASSESSED`; fewer than
  two → `NOT_PRODUCED`.
- **Debt Management:** DCRI, PAS and ODTI; **ODTI is mandatory** for the domain (§3.4).
  Incomplete evidence → whole-indicator `INSUFFICIENT_DATA`.
- **Data sufficiency (CF-03/BR-06):** missing, insufficient, stale and not-applicable data
  are distinct states; **missing data is never zero**.
- **Scoring:** project-defined calibrated baselines (§3.3, §27.3) — not universal industry
  standards; two-level equal weighting (§3.6); adaptive metrics and risk indicators (§3.7);
  score versioning (§3.8); mandatory scoring tests (§3.9).
- Key formulas live in spec §19.1 and §27; monetary precision in §27.7.

## 4. Financial Insights (spec §4, §13)

- **Detection authority:** Java detects; a user query is never trigger evidence.
- **Seven category labels (§4.2):** SBI, BPI, SPI, FSI, FGI, UFAI, DPPI.
- **Composite Insight Identity (§13):** category alone is insufficient — trigger type,
  definition, affected entity and metric/condition form the fingerprint; family IDs link
  recurrence.
- **Lifecycle (§4.5, §18.1):** severity history is appended; RESOLVED is terminal for the
  record; qualifying recurrence creates a new record linked to the same family; dismissed
  conditions are not hidden by deletion.
- **Detection ≠ notification (§4.6).** Detection quality tests §4.7.

## 5. Financial Guidance & Advisory Management (spec §5, §9, §20)

- **AI is advisory-only (CF-02/BR-05):** it explains and educates; it never establishes
  financial facts or executes changes.
- **Centralised access (§20.1):** all AI calls go through shared `AIHelper.ask(String)`;
  `ask` is unchanged for F1 compatibility.
- **Minimum context (§9):** Java selects the minimum relevant financial context; no full
  database access.
- **Session memory (§9):** active-session only; new sessions inherit nothing.
- **Consent (CF-04, §20.2):** education level is used only with explicit consent.
- **Log-before-display (§20.4):** every displayed response is written to `ai_log.txt` first;
  if logging fails the response is not displayed and a disclosed fallback is used.
- **Graceful failure (CF-10, §20.5):** AI failure never disables core F1/F2/F3 operations.
- **Separate controls (§9):** Conversation History deletion and AI Log deletion are separate.
- **Web Search (DR-08, §20.3):** required in MVP **subject to D-D external verification** —
  not implemented and not to be represented as implemented.

## 6. Financial Action Planning (spec §6, §17)

- **Lifecycle (§6.2, §18.2):** `DRAFT → PROPOSED → ACCEPTED → IN_PROGRESS → COMPLETED`
  with `REJECTED/CANCELLED/SUPERSEDED`; terminal states are final.
- **Execution status is separate (§6.3, §18.3):** accepted ≠ success; `UNKNOWN` is not
  failure; execution must be verified (CF-09).
- **Confirmation gate (CF-05, §6.4):** no financial execution before explicit user
  confirmation in the owning module (CA-21 Option C). Automatically generated Drafts are not
  accepted actions.
- **Minimum request contract (§17.1):** eight fields (actionId, ownerModule, actionType,
  sourceReference, expectedState, proposedChange, userConfirmation, impactSummary).
- **Response contract (§17.2):** `ResponseCode` (processing) is distinct from
  `ExecutionStatus` (outcome). **Recovery (§17.3, §6.5):** reversals are new actions;
  one ActionID = one execution; do not create a new action because a response was lost.

## 7. Financial Goal Management (spec §8)

- **Five goal types (§8.1):** SAVINGS, DEBT_REPAYMENT, SPENDING_REDUCTION, CASH_FLOW,
  FINANCIAL_HABIT — each with its own measurement principle.
- **Lifecycle (§8.2, §18.4):** `DRAFT → ACTIVE ⇄ PAUSED → COMPLETED | CANCELLED`;
  COMPLETED/CANCELLED are terminal; user controls transitions; history is never erased.
- **Integration (§8.3):** a SAVINGS goal integrates one-to-one with a Feature 1 Custom
  Saving Target; F3 reads the linked balance and never owns or duplicates it. Emergency and
  Unallocated Savings are not ordinary custom goals.
- **Feasibility (§8.2, DR-04):** POTENTIALLY_ACHIEVABLE / POTENTIALLY_UNREALISTIC /
  INSUFFICIENT_DATA — never guarantees.

## 8. Progress Monitoring (spec §7)

Progress measures compare current state against baselines and goals; they support insights
and goals but are not a separate FHS input. See spec §7 and the monitoring component.

## 9. Cross-cutting requirements (spec §10 — CF-01..CF-12)

| ID | Rule |
|---|---|
| CF-01 | Java owns official calculations, validation, trigger decisions, execution state |
| CF-02 | AI explains/guides; cannot override facts or execute changes |
| CF-03 | Missing data is not zero; sufficiency explicit |
| CF-04 | Purpose-limited, consent-aware personal data use |
| CF-05 | Explicit user confirmation for data-changing actions |
| CF-06 | Owning module controls source records and final validation |
| CF-07 | Cross-module actions use contracts, source-state validation, Action IDs |
| CF-08 | No double counting of money movements |
| CF-09 | Accepted ≠ success; unknown ≠ failure; verify execution |
| CF-10 | AI failure does not stop core operations |
| CF-11 | Snapshot/history integrity under purpose-based retention |
| CF-12 | Feedback changes presentation, not facts |

Core business rules BR-01..BR-24 are in spec §26; the most load-bearing are BR-02/03/04
(ownership), BR-05 (AI advisory-only), BR-06 (data statuses), BR-07 (2-of-4 FHS).

## 10. Implementation Boundaries, Pending Dependencies and Owner Decisions

| Item | State | Reference |
|---|---|---|
| GUI and GUI-dependent integration | IMPLEMENTED — JavaFX application and production bootstrap (PR #37); outstanding GUI limitations remain | Production-readiness programme; `40-verification-and-status.md` |
| Web Search (DR-08) | NOT IMPLEMENTED — pending D-D external verification | spec §5.1/§20.3; WP09-01 register |
| F1 Custom Saving Target read for goals | **IMPLEMENTED** — `F1SavingsTargetServiceAdapter` reads the real F1 `SavingsService` (zero vs unavailable distinguished; read-only) | Production-readiness programme |
| F1/F2 action-execution contracts | **IMPLEMENTED** — `F1SavingsActionExecutor` / `F2BudgetActionExecutor` over the real owner services; unsupported operations disclose unavailability | Production-readiness programme |
| Provider `finish_reason` handling | DEFERRED (D-C, v1) | WP09-01 register |
| Insight-file retention (`f3_insights.txt`) | RESOLVED — owner decision (2026-12-09): no time-based retention period, no automatic purge; intentional | `contracts/24-decision-register.md` (Decision A; F-C4 closed) |
| Action Plan retention (`f3_action_plans.txt`) | RESOLVED — owner decision (2026-12-09): no time-based retention, no automatic purge; records and dispatch-response history retained; independent of F-C4 | `contracts/24-decision-register.md` (Decision B) |
| CR01-11 category→Action mappings | **IMPLEMENTED** — DEC-01 approved (2026-12-09): BPI/SPI/DPPI/SBI generate Drafts (executable categories; DPPI execution discloses STATUS_UNAVAILABLE — no F1 debt-payment executor); FSI/UFAI advisory-only; FGI excluded. CR11 gates preserved | `contracts/24-decision-register.md` (DEC-01) |
| Draft expiry (R-05) | **IMPLEMENTED** — DEC-02 approved: 30-day Draft expiry, restore + pre-dispatch evaluation, DRAFT→CANCELLED disclosed, key released, ActionID preserved | `contracts/24-decision-register.md` (DEC-02) |
| One-active-plan-per-key (R-03) | **CONFIRMED** — DEC-03: CR11-H retained as final policy | `contracts/24-decision-register.md` (DEC-03) |

## 11. Reading next

Implementation structure: `../architecture/10-system-architecture.md`.
Binding contracts: `../contracts/20-facade-and-lifecycle-api.md` and siblings.
Verified state: `../verification/40-verification-and-status.md`.
