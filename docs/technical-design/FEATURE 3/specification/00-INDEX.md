# Feature 3 Documentation — Index

**Project:** Smart Student Budget Tracker — Feature 3 (Financial Advisor)
**Course:** WIX1002 — Fundamentals of Programming
**Maintained for:** Khairul (Project Leader, Feature 3 Owner) and Feature 3 developers
**Status:** ACTIVE — developer documentation set
**Last verified:** 2026-12-09 against repository state @ `eaebd44` (1086 tests / 0 failures / 0 errors / 0 skipped; production-readiness sync)
**Authoring authorisation:** WP08-06-R3 (documentation authoring only; the 67 historical reports in this directory remain untouched pending the approved decommissioning plan)

---

## 1. Purpose

This documentation set explains Feature 3 — Financial Advisor to developers without
requiring them to read the feature's historical work-package reports. It answers, in order:
what Feature 3 must do, how it is structured, which contracts and decisions bind it, how to
work with it, and what has actually been verified.

**Core principle:** a developer should not need to read the development history to
understand, develop, maintain, or integrate Feature 3.

## 2. Authority hierarchy

When documents disagree, resolve by this order (highest first). Conflicts that cannot be
resolved from evidence are recorded in `../verification/40-verification-and-status.md`,
never silently reconciled.

1. **Approved specifications** — `docs/specifications/FEATURE_3_FINANCIAL_ADVISOR.md` v1.0
   (APPROVED) is the single source of truth for requirements. Do not treat the digest in
   `01-developer-requirements-guide.md` as authoritative; it navigates and digests only.
2. **Applicable owner-approved decisions** — a later applicable owner decision governs
   approved clarifications, exceptions, and changes over an earlier design statement.
   Indexed in `contracts/24-decision-register.md`; original decision records remain
   authoritative.
3. **Approved architecture and contracts** — `FEATURE_3_ARCHITECTURE.md` v1.0 (APPROVED),
   `FEATURE_3_FINANCIAL_ASSESSMENT_DESIGN.md` (F3-TD-01, APPROVED), the C-4 shared ID
   counter contract v1.1 (APPROVED), and the approved WP09-01 technical design set.
4. **Actual source code** — establishes current implementation behaviour
   (`src/main/java/com/errorocc8/smartsttudentbudgettracker/advisor/**`).
5. **Verification and acceptance records** — establish what has been tested and formally
   accepted (see `verification/40-verification-and-status.md` for the current acceptance
   state; work-package owner acceptance is **not** universal — see that document).
6. **Historical reports** — the 67 work-package documents in this directory's root are
   development history and supporting evidence, not current instructions.

## 3. Navigation

| Document | Answers |
|---|---|
| [01-developer-requirements-guide.md](01-developer-requirements-guide.md) | What must Feature 3 do? Requirements digest with spec references. |
| [../architecture/10-system-architecture.md](../architecture/10-system-architecture.md) | How is Feature 3 structured? Packages, composition, lifecycle, data flow. |
| [../architecture/11-financial-assessment-design.md](../architecture/11-financial-assessment-design.md) | How does the assessment/FHS pipeline work? |
| [../contracts/20-facade-and-lifecycle-api.md](../contracts/20-facade-and-lifecycle-api.md) | Which APIs do I call? Actual signatures and gating rules. |
| [../contracts/21-cross-feature-integration.md](../contracts/21-cross-feature-integration.md) | How does F3 integrate with F1/F2 and the shared counter? |
| [../contracts/22-ai-integration-contract.md](../contracts/22-ai-integration-contract.md) | How does AI integration work and what are its limits? |
| [../contracts/23-persistence-formats.md](../contracts/23-persistence-formats.md) | What files does F3 write and in what format? |
| [../contracts/24-decision-register.md](../contracts/24-decision-register.md) | Which decisions bind the implementation? |
| [../developer-guide/30-getting-started.md](../developer-guide/30-getting-started.md) | How do I build, test, and navigate the code? |
| [../developer-guide/31-component-usage-and-extension.md](../developer-guide/31-component-usage-and-extension.md) | How do I use and extend the components? |
| [../verification/40-verification-and-status.md](../verification/40-verification-and-status.md) | What is verified, what is pending, what is not implemented? |
| [../verification/41-operational-notes.md](../verification/41-operational-notes.md) | How does it behave in operation? Failures, retention, credentials. |

## 4. Developer reading path

1. **First (30–45 min):** this index → `01-developer-requirements-guide.md` — know what F3
   does and its invariants.
2. **Before implementing:** `10-system-architecture.md` → `11-financial-assessment-design.md`.
3. **Before calling/integrating APIs:** `20-facade-and-lifecycle-api.md`, then
   `21-cross-feature-integration.md` (F1/F2 work) or `22-ai-integration-contract.md` (AI work).
4. **Before touching persistence:** `23-persistence-formats.md`.
5. **During development:** `31-component-usage-and-extension.md`; consult
   `24-decision-register.md` for any design question.
6. **Before claiming anything works:** `40-verification-and-status.md` — what is verified,
   what is pending, what is deliberately not implemented.
7. **Never required:** the 67 historical work-package reports (development history only).

## 5. Status conventions

- **APPROVED** — owner-approved design/contract; binding.
- **Owner decision** — recorded owner ruling with date; binding within its scope.
- **Implemented** — exists in current source; does **not** imply owner acceptance of any
  work package.
- **Verified** — covered by the executed test baseline; still not acceptance.
- **Owner-accepted** — only where explicit owner acceptance evidence exists
  (currently: WP08-03 and WP08-04 only — see `40-verification-and-status.md` §7).
- **PENDING DEPENDENCY** — blocked on an external owner contract (F1/F2).
- **PENDING OWNER DECISION** — requires Khairul; do not invent.
- **DEFERRED** — deliberately postponed (e.g., D-C provider `finish_reason` handling).
- **PENDING DEPENDENCY** — blocked on an external verification or owner dependency
  (e.g., D-D Web Search).
- **NOT VERIFIED** — no execution evidence exists.

## 6. Authoritative links

- Specification: `docs/specifications/FEATURE_3_FINANCIAL_ADVISOR.md`
- Cross-feature contracts: `docs/integration/CROSS_FEATURE_DATA_CONTRACTS.md`,
  `docs/integration/INTEGRATION_ARCHITECTURE.md`,
  `docs/integration/INTEGRATION_ACCEPTANCE_CRITERIA.md`
- Project guidelines: `docs/specifications/WIX1002_PROJECT_GUIDELINES.md`
- Governance: `docs/project/DEVELOPMENT_WORKFLOW.md`, `docs/project/GITHUB_CONVENTIONS.md`,
  `docs/project/DOCUMENT_AUTHORITY_AND_CHANGE_CONTROL.md`
- Historical evidence: the 67 work-package reports in this directory's root (see
  `40-verification-and-status.md` §8 for the index of which report covers what).
