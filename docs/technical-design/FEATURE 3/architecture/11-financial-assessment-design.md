# Financial Assessment Design — as implemented

**Status:** ACTIVE — current assessment architecture and behaviour
**Last verified:** 2026-12-09 @ `eaebd44` (covered by the 1086-test baseline, including the
spec §3.9 mandatory scoring tests)
**Authoritative sources:** `FEATURE_3_FINANCIAL_ASSESSMENT_DESIGN.md` (F3-TD-01, APPROVED —
design baseline), spec §3/§19/§27, actual source `advisor/domain/assessment/**` and
`advisor/application/EvidenceAssembler.java`.
**Superseded material:** any five-domain or 3-of-5 wording in historical documents is
superseded evidence — the current model is four domains with 2-of-4 eligibility.

---

## 1. Domains and indicators

Four FHS domains; eleven indicators (seven calibrated, four context-only):

| Domain | Calibrated | Context-only | Domain eligibility |
|---|---|---|---|
| Spending Management | ETIR | Spending Trend | ASSESSED when ETIR scored |
| Budget Performance | BUR, BOF | — | ASSESSED when both scored; PROVISIONAL when exactly one |
| Savings Health | ESC | Emergency Savings Achievement | ASSESSED when ESC scored |
| Debt Management | DCRI, PAS, ODTI | — | ODTI **mandatory**; incomplete evidence → INSUFFICIENT_DATA |

Implementation: `FinancialMetricCalculator` (`etir/bur/bof/esc/dcri/odti/pas` — each
returns a `MetricResult` with value + availability + exclusion reason), domain assembly in
`DomainAssessmentAggregator` (`spending/budget/savings/debt`).

## 2. Assessment pipeline

```
EvidenceAssembler (B01–B07) ─→ AssessmentInput (Builder, checked slots)
      FinancialAssessmentEngine.assess(input, supplemental, boolean, detectedAt)
            ├─ FinancialMetricCalculator → MetricResult per indicator
            ├─ ScoringFunctions.etir/bur/bof/esc/dcri/odti/pasSeverityScore → 0–100 scores
            ├─ DomainAssessmentAggregator → AssessmentDomainResult × 4
            └─ FinancialHealthScoreAggregator.aggregate → FhsOutcome
```

- **Input slots** carry `(value, AvailabilityStatus)` pairs; non-AVAILABLE slots are null
  (`checked()` contract). Missing ≠ zero is enforced at the slot level.
- **Evidence gaps that fail safe (WP08-05 corrective round):** AME requires a F1 month-
  completeness mechanism and MNRI an authoritative recurrence indicator — neither exists,
  so both slots are `INSUFFICIENT` and ESC/DCRI/ODTI consequently cannot score. This is the
  current honest state, not a defect.

## 3. Scoring functions (spec §27.3 baselines)

`ScoringFunctions` (all project-defined calibration baselines, §3.3):

| Function | Mapping |
|---|---|
| `etirScore` | spec §27.3 ETIR mapping |
| `burScore` | binary: ≤100% → 100, else 0 |
| `bofScore` | linear `100 − BOF` |
| `escScore` | `min(100, ESC/6 × 100)`, capped |
| `dcriScore` | piecewise: 100 / 100−2(x−20) / 60−3(x−40) / 0 |
| `odtiScore` | piecewise: 100 / 100−2(x−25) / 50−2(x−50) / 0 |
| `pasSeverityScore` | DPD bands: 0→100, 1–30→80, 31–60→60, 61–90→30, >90→0 |
| `clamp` | bounds scores to 0–100 |

PAS requires complete due-date/payment evidence; `pas()` is currently
`INSUFFICIENT_DATA` in production because F1 exposes no `paymentsCompleteThrough` evidence
(recorded dependency, not a defect).

## 4. FHS aggregation and 2-of-4 eligibility

`FinancialHealthScoreAggregator.aggregate`:
- Eligible domain = status `ASSESSED` **or** `PROVISIONAL`.
- <2 eligible → `NOT_PRODUCED`, no value. 2–3 eligible → `PROVISIONAL`. 4 → `ASSESSED`.
- FHS value = equal-weight arithmetic mean of eligible domain scores
  (`DIVISION_CONTEXT = MathContext.DECIMAL128`); no value is manufactured.
- Domain mean: equal-weight mean of scored indicators (e.g., BUDGET = mean of BUR and BOF
  when both scored).

## 5. Data sufficiency and status propagation

- Six retrieval states (`AVAILABLE/MISSING/INSUFFICIENT/STALE/NOT_APPLICABLE/UNAVAILABLE`)
  map through `AssessmentStatusMapper.fromSourceAvailability` — UNAVAILABLE maps to
  MISSING-with-reason; reasons are preserved verbatim; INSUFFICIENT never collapses.
- `MNRIResult` invariants: AVAILABLE requires 3–6 observations; absent/zero MNRI makes
  DCRI/ODTI `INSUFFICIENT_DATA` downstream (never a zero ratio).
- Exclusion reasons surface in domain results so the GUI can disclose *why* a domain is not
  scored.

## 6. Snapshot and lifecycle

A completed assessment is packaged as an `AssessmentSnapshot` (five evidence groups, 14
fields — WP04 layout) with `RelevantValues`; publication through
`AdvisoryFacade.publishAssessment` is lifecycle-gated (O-3: only from a `RUNNING` lifecycle
with completed recovery; `NOT_PRODUCED` results rejected before any disk write). Persistence
uses the WP04 history + WAL + transaction coordinator (see
`../contracts/23-persistence-formats.md` §5).

## 7. Key classes and tests

| Concern | Production | Tests |
|---|---|---|
| Metrics | `FinancialMetricCalculator` | `ScoringMissingDataTest`, `G02Cr01CorrectiveTest` |
| Scoring | `ScoringFunctions` | `ScoringFunctionsBoundaryTest`, `…ExtremeValueTest`, `…MonotonicityTest` (§3.9 mandatory scoring tests) |
| Domains/FHS | `DomainAssessmentAggregator`, `FinancialHealthScoreAggregator`, `FinancialAssessmentEngine` | `G02Cr02PrecisionAndApiTest`, `FinancialAssessmentRegressionTest` |
| Assembly/input | `EvidenceAssembler`, `AssessmentStatusMapper`, `AssessmentInput` | `Wp0604EvidenceAssemblyTest` (36 tests incl. AME/MNRI fail-safe matrix) |
| End-to-end | — | `Wp08FullLifecycleTest` (PROVISIONAL from 2 eligible domains over 3 completed months) |
