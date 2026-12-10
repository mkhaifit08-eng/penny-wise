# INTEGRATION ARCHITECTURE
## Smart Student Budget Tracker

| Metadata | Details |
|---|---|
| Project | Smart Student Budget Tracker |
| Course | WIX1002 — Fundamentals of Programming |
| Institution | Universiti Malaya |
| Document | Integration Architecture |
| Version | 1.0 |
| Document Status | APPROVED |
| Usage Readiness | Approved for operational use and implementation reference |
| Architecture Scope | Feature 1, Feature 2 and Feature 3 |
| Authority | Approved Phase 4 and Phase 5 Decisions |

---

## 1. Purpose

This document defines the system-wide integration architecture of Smart Student Budget Tracker.

It establishes how the three independently owned functional features operate together as one integrated Java desktop application.

The architecture aims to ensure:

1. Clear ownership of financial records.
2. Controlled communication between features.
3. Consistent financial calculations and data interpretation.
4. Preservation of approved functional boundaries.
5. Reliable source-data updates and dependent recalculation.
6. Controlled cross-feature actions.
7. Explicit handling of integration failures.
8. Compliance with WIX1002 programming and implementation restrictions.

This document defines architectural responsibilities and integration principles. It does not prescribe unapproved class names, method signatures, GUI frameworks or implementation technologies.

## 2. System Architecture Overview

### 2.1 Integrated Application

Smart Student Budget Tracker is designed as one integrated single-user local desktop application.

The system consists of:

- A Graphical User Interface (GUI).
- A Java backend.
- Three functional feature modules.
- Shared integration and supporting components.
- TXT-based persistent storage.

All official business logic and financial calculations are handled by the Java backend.

The GUI is responsible for presentation and user interaction. It must use the Java backend for processing rather than independently implementing financial business rules.

### 2.2 High-Level Architecture

```text
+------------------------------------------------------+
|                SMART STUDENT BUDGET TRACKER          |
|                                                      |
|  +------------------------------------------------+  |
|  |                 GUI / FRONTEND                 |  |
|  |                                                |  |
|  |  Feature 1 UI | Feature 2 UI | Feature 3 UI    |  |
|  +------------------------+-----------------------+  |
|                           |                          |
|                           v                          |
|  +------------------------------------------------+  |
|  |                  JAVA BACKEND                  |  |
|  |                                                |  |
|  |  +-------------+  +-------------+              |  |
|  |  | Feature 1   |  | Feature 2   |              |  |
|  |  | Financial   |  | Budget      |              |  |
|  |  | Tracker     |  | Planner     |              |  |
|  |  +------+------+  +------+------+              |  |
|  |         |                |                      |  |
|  |         +--------+-------+                      |  |
|  |                  |                              |  |
|  |          +-------v-------+                      |  |
|  |          | Feature 3     |                      |  |
|  |          | Financial     |                      |  |
|  |          | Advisor       |                      |  |
|  |          +---------------+                      |  |
|  |                                                |  |
|  |  Shared Integration and Supporting Components |  |
|  +------------------------+-----------------------+  |
|                           |                          |
|                           v                          |
|  +------------------------------------------------+  |
|  |               TXT PERSISTENCE                  |  |
|  |                                                |  |
|  | Feature 1 Files | Feature 2 Files              |  |
|  | Feature 3 Files | Shared ID Counters           |  |
|  +------------------------------------------------+  |
+------------------------------------------------------+
```

The diagram represents logical responsibilities. It does not imply that the three features must be implemented as separate applications, processes or independently deployed services.

## 3. Feature Ownership and Authority

### 3.1 Feature 1 — Financial Tracker

Feature 1 is the authoritative owner of actual financial records.

Its responsibilities include:

- Actual Income and Expense transactions.
- Account Book and financial balances.
- Financial Summary and Transaction History.
- Refund records and relationships.
- Opening Balances.
- Financial Adjustments.
- Savings records and interest.
- Debt Accounts and related debt records.
- Subscription records.
- Actual financial transaction validation and persistence.

Feature 1 is responsible for validating and persisting changes to its authoritative records.

Other features must consume validated information through the agreed integration boundary.

### 3.2 Feature 2 — Budget Planner

Feature 2 is the authoritative owner of financial planning and budget records.

Its responsibilities include:

- Income Allocation Plans.
- Income Allocations.
- Monthly Budgets.
- Budget Categories.
- Category Mappings.
- Budget Utilisation.
- Budget Monitoring and Alerts.
- Priority Ranking.
- Revision History.

Feature 2 consumes relevant actual financial information from Feature 1.

It does not create or execute actual financial transactions.

### 3.3 Feature 3 — Financial Advisor

Feature 3 is responsible for financial assessment, insight detection, guidance, action planning, progress monitoring and Financial Goal Management.

Its responsibilities include:

- Financial Assessment.
- Financial Insights.
- Financial Guidance.
- Financial Action Planning.
- Progress Monitoring.
- Advisory Management.
- Financial Goal Management.
- Controlled cross-feature action requests.

Feature 3 consumes validated information from Feature 1 and Feature 2.

It does not independently overwrite the authoritative financial records owned by those features.

### 3.4 Authority Matrix

| Data or Operation | Authoritative Owner | Other Feature Permissions |
|---|---|---|
| Actual transactions | F1 | F2 and F3 consume validated data |
| Account balances | F1 | F2 and F3 consume validated data |
| Savings records | F1 | F3 consumes validated data |
| Debt records | F1 | F3 consumes validated data |
| Subscription records | F1 | F3 consume relevant validated information |
| Income allocation plans | F2 | F3 consumes relevant validated data |
| Monthly budgets | F2 | F3 consumes relevant validated data |
| Budget category mappings | F2 | F1/F3 consume relevant mapping information |
| Budget utilisation | F2 | F3 consumes calculated results |
| Financial assessments | F3 | F3 owns its assessment records |
| Financial insights | F3 | F3 owns its insight records |
| Financial goals | F3 | F3 owns goal definitions and lifecycle |
| Financial action requests | F3 initiates | Owning feature validates and executes permitted changes |

The authority owner remains responsible for final validation and persistence of its records.

## 4. Cross-Feature Integration Relationships

### 4.1 Feature 1 ↔ Feature 2

Feature 1 provides actual financial information required by Feature 2.

Feature 2 uses validated information to calculate budget utilisation and monitor planned financial allocations.

Examples of exchanged information include:

- Actual Income transactions.
- Eligible Expense transactions.
- Refund information.
- Transaction dates and categories.
- Relevant transaction correction or deletion effects.

Feature 2 must not modify Feature 1's authoritative transaction records.

When a relevant source transaction changes, Feature 2 recalculates its own affected budget results according to the approved recalculation policy.

### 4.2 Feature 1 ↔ Feature 3

Feature 1 provides validated actual financial information to Feature 3.

Examples include:

- Available Balance.
- Income and Expense information.
- Savings information.
- Debt Accounts and Outstanding Debt.
- Debt commitments and payment information.
- Subscription commitments.
- Relevant financial history and source-state information.

Feature 3 uses this information for financial assessment, insight detection, guidance, goal monitoring and action planning.

Feature 3 must not directly modify Feature 1's authoritative records.

Any requested financial change must be routed to Feature 1 for validation and execution.

### 4.3 Feature 2 ↔ Feature 3

Feature 2 provides validated planning and budget information to Feature 3.

Examples include:

- Income Allocation information.
- Monthly Spending Budgets.
- Budget Categories.
- Category Mapping information.
- Budget Utilisation.
- Budget Monitoring results.
- Relevant revision and historical information.

Feature 3 interprets these results for financial assessment, insight detection and guidance.

Feature 3 must not directly modify Feature 2's authoritative planning records.

Any requested budget-related change must be routed to Feature 2 for validation and execution.

### 4.4 Three-Feature Integration

Some Financial Advisor operations depend on information from both Feature 1 and Feature 2.

For example, Financial Assessment may use actual financial records and budget performance together.

The integration must preserve:

- Original data ownership.
- Data provenance.
- Financial calculation authority.
- Data sufficiency requirements.
- Explicit source and processing status.
- Historical evidence integrity.

The availability of information from one feature must not be interpreted as proof that all required information from another feature is available.

## 5. Integration Architecture Principles

### 5.1 Single Integrated Java Backend

The three features operate within one Java backend.

They are logically separated by responsibility and ownership.

The architecture must avoid unnecessary duplication of business rules.

Each feature remains responsible for its own business logic and authoritative records.

### 5.2 Explicit Ownership Boundaries

A feature may consume validated information from another feature.

However, reading information does not grant ownership of the underlying records.

The owning feature must retain control over:

- Validation.
- Business-rule enforcement.
- Record lifecycle.
- Persistence.
- Final execution status.

### 5.3 Java Financial Authority

Java is authoritative for:

- Financial calculations.
- Input validation.
- Business-rule enforcement.
- Insight detection and severity decisions.
- Goal lifecycle transitions.
- Action validation.
- Execution status.
- Official financial state.

AI must not independently calculate or modify official financial values.

AI is restricted to explanation, education and contextual guidance based on validated information.

### 5.4 No Direct Cross-Feature Data Mutation

A feature must not directly overwrite another feature's authoritative records or persistence files.

Cross-feature requests must be handled through the owning feature's agreed integration boundary.

This restriction applies even when the requested operation appears technically simple.

### 5.5 No Double Counting

The same financial movement must not be counted more than once.

Examples include:

- Refunds versus ordinary Income.
- Savings transfers versus Expenses.
- Debt payments versus their linked actual Expense transactions.
- Subscription commitments versus actual Expense transactions.
- Financial Goal commitments versus budget allocations.

Each feature must preserve the approved financial meaning of the data it consumes.

### 5.6 Missing Data Is Not Zero

Missing, insufficient, stale, unavailable and not-applicable data must remain distinguishable.

A feature must not silently substitute zero for unavailable information.

## 6. Cross-Feature Data Exchange

### 6.1 General Requirements

Data exchanged between features must be:

- Produced by the authoritative owner.
- Validated according to the owner's business rules.
- Clearly associated with its source.
- Interpreted according to its defined meaning.
- Sufficient for the intended dependent operation.
- Protected against duplicate or conflicting execution.

### 6.2 Data Contract Boundary

A cross-feature data contract defines the information that a consuming feature may receive and the conditions under which it may use that information.

The contract must establish, where relevant:

- Source feature.
- Data identity.
- Data meaning.
- Relevant values.
- Validation status.
- Source status.
- Processing status.
- Historical or current-state context.
- Required failure behaviour.

Exact Java interfaces, method signatures, parameter types and class-level representations remain subject to the approved technical design.

### 6.3 Data Exchange Restrictions

Developers must not:

- Assume that a consumer can access another feature's internal implementation.
- Duplicate an authoritative record merely to simplify integration.
- Bypass the owner's validation.
- Infer missing values without an approved rule.
- Treat a requested operation as successfully executed before owner confirmation.

## 7. Financial Event and Recalculation Architecture

### 7.1 Master Financial Event Lifecycle

When an operation affects dependent features, the following sequence applies:

1. The user submits an input or action request.
2. The owning feature validates the request.
3. The owning feature persists the authoritative source change.
4. After successful source persistence, dependent recalculation is triggered.
5. Each dependent feature processes its own derived information.
6. The system records the relevant processing result.
7. The interface reports source-operation status separately from dependent-processing status.

### 7.2 Source Persistence and Recalculation Separation

Source persistence and dependent recalculation are separate operations.

If source persistence fails:

- The source change must not be reported as successful.
- Dependent recalculation must not be treated as completed.

If source persistence succeeds but dependent recalculation fails:

- The successful source change remains valid.
- The source change must not be rolled back merely because dependent recalculation failed.
- Affected dependent information must be marked pending, stale or failed as appropriate.
- Recovery or retry must follow the approved processing rules.

### 7.3 Recalculation Ownership

Each feature is responsible for recalculating and maintaining its own derived information.

Examples:

- Feature 2 recalculates affected budget utilisation.
- Feature 3 recalculates affected assessment, insight or goal evidence.
- Feature 1 maintains its own financial balances and debt-related derived information.

A consuming feature must not take over another feature's recalculation responsibility.

### 7.4 Historical Integrity

A source change must not silently rewrite historical evidence.

Where a source modification affects a historical snapshot or assessment:

- Preserve the captured historical values.
- Record or expose the relevant source modification status.
- Apply the approved history and snapshot rules.
- Do not present outdated evidence as current without qualification.

## 8. Controlled Cross-Feature Actions

### 8.1 General Principle

Feature 3 may initiate requests for actions that belong to Feature 1 or Feature 2.

However, Feature 3 is not the authoritative executor of those operations.

The owning feature must validate and execute the requested operation.

### 8.2 Action Execution Sequence

The general controlled action process is:

1. Feature 3 prepares an action request.
2. The system identifies the owning feature.
3. The request includes the necessary source-state and action identity information.
4. The user is presented with the required confirmation.
5. The owning feature validates the request and current source state.
6. The owning feature executes and persists the operation when valid.
7. The owner returns an explicit execution result.
8. Feature 3 reconciles the result and updates its own action history.

### 8.3 Action Safety Requirements

The integration must preserve:

- User confirmation before financial-state changes.
- Owner-side validation.
- Expected source-state validation.
- ActionID-based idempotency.
- Explicit execution statuses.
- Partial execution handling where applicable.
- Reconciliation of uncertain outcomes.
- No false success reporting.

An accepted request is not equivalent to a completed financial operation.

An unknown execution result must not automatically be interpreted as either success or failure.

### 8.4 Financial State Authority

Only the owning feature may confirm that its authoritative financial operation has been successfully executed and persisted.

Feature 3 may record the returned outcome but cannot independently declare another feature's financial operation successful.

## 9. Integration Failure Handling

### 9.1 General Principle

An integration failure must not compromise authoritative financial data or disable unrelated core functions.

Each feature must distinguish:

- Source operation failure.
- Dependent processing failure.
- Missing data.
- Insufficient data.
- Stale data.
- Unavailable data.
- Unknown action execution status.

### 9.2 Failure Scenarios

| Scenario | Required Behaviour |
|---|---|
| Source validation fails | Reject the source operation |
| Source persistence fails | Do not report source success |
| Dependent recalculation fails | Preserve source success and mark dependent processing accordingly |
| Required data is missing | Do not substitute zero automatically |
| Data is insufficient | Disclose insufficiency and avoid unsupported conclusions |
| Data is stale | Identify stale status and avoid presenting it as current |
| Owning feature is unavailable | Do not claim that the requested operation was executed |
| Action execution is unknown | Preserve UNKNOWN status and reconcile before declaring a final outcome |
| AI service fails | Preserve core Java-based financial operations |
| TXT persistence fails | Do not report the affected persistence operation as successful |

### 9.3 Recovery and Retry

Retry behaviour must preserve financial integrity.

In particular:

- Retrying a dependent recalculation must not duplicate the original financial effect.
- Retrying an action must respect ActionID-based idempotency.
- Uncertain execution must be reconciled with the owning feature.
- Historical records must remain protected.

Exact retry intervals, scheduling and technical recovery mechanisms remain subject to technical design.

## 10. Shared System Conventions

The following conventions apply across the integrated application.

| Area | Approved Convention |
|---|---|
| Currency | MYR |
| Monetary precision | `BigDecimal`, 2 decimal places |
| Date representation | ISO `YYYY-MM-DD` |
| Object storage | Plain Java arrays |
| Object counters | Separate integer counters |
| Persistent storage | TXT files |
| Character encoding | UTF-8 |
| Record identity | Stable unique IDs; IDs must not be reused |
| ID counters | Shared `id_counters.txt` |
| Java authority | Official calculations and validation remain in Java |
| Collections Framework | Must not be used for object storage |

The exact record schemas and Java class-level representations are defined in the relevant technical design documents.

## 11. Persistence Architecture

### 11.1 Feature-Owned Persistence

Each feature owns its designated persistent data files.

Feature 1, Feature 2 and Feature 3 must not independently overwrite one another's files.

### 11.2 Shared ID Counter

`id_counters.txt` is a shared system-level persistence resource.

Its use must preserve unique, stable and non-reused identifiers.

### 11.3 Multi-File Operations

Operations involving multiple files must follow the approved staged-write and recovery policy.

The integration architecture does not assume a global database transaction across all three features.

The approved persistence policy distinguishes:

- Feature 1 multi-file financial operations.
- Feature 2 linked revision operations.
- Feature 3 owner-module actions.
- Cross-feature recalculation.
- Cross-feature action reconciliation.

### 11.4 Persistence Failure

A feature must not report a successful persistent operation when the required write has failed.

Recovery must follow the approved backup, validation and recovery procedures.

## 12. Integration and Development Responsibilities

Integration implementation must follow the approved developer responsibility matrix.

| Responsibility | Assigned Developer |
|---|---|
| Feature 1 business logic and integration correctness | Amzar |
| Feature 2 business logic and integration correctness | Fawwaz |
| Feature 3 business logic and integration correctness | Khairul |
| Backend-to-backend integration coordination | Khairul |
| Frontend implementation | Nizar |
| Frontend-to-backend integration | Nizar |
| AIHelper implementation contribution | Amzar |

Backend-to-backend integration work is restricted to the backend developers.

Khairul coordinates overall backend integration but does not automatically assume ownership of Feature 1, Feature 2 or every shared component.

Each feature owner remains responsible for the correctness of their feature's integration behaviour.

Nizar owns frontend-to-backend integration and does not take responsibility for backend-to-backend integration or backend business logic.

## 13. Technical Decisions Outside This Document

This document intentionally does not establish unapproved implementation details.

The following matters must be resolved in the appropriate technical design documents:

- Exact Java class architecture.
- Exact interfaces and method signatures.
- Feature-to-feature invocation mechanisms.
- Shared component implementation ownership.
- GUI technology and frontend framework.
- Exact DTO or data-transfer representations.
- Event notification implementation.
- Retry scheduling and recovery implementation.
- Detailed concurrency and file-access strategy.
- Exact TXT schemas beyond already approved shared conventions.

A technical proposal must not be treated as approved until it has undergone the required review and approval process.

## 14. Integration Invariants

The following rules are mandatory:

1. The three features form one integrated Java desktop application.
2. Each feature retains ownership of its authoritative records.
3. Feature 1 owns actual financial records.
4. Feature 2 owns financial planning and budget records.
5. Feature 3 owns advisory and Financial Goal records.
6. Java remains authoritative for official calculations, validation and financial state.
7. No feature directly overwrites another feature's authoritative records.
8. Cross-feature data exchange follows explicit contracts.
9. Source persistence and dependent recalculation remain separate.
10. Recalculation failure does not automatically roll back successful source persistence.
11. Missing data must not be treated as zero.
12. Historical evidence must not be silently overwritten.
13. Cross-feature financial actions require owner validation and user confirmation.
14. Action execution must be idempotent and explicitly reconciled.
15. No operation may be reported successful without authoritative confirmation.
16. AI must not independently modify official financial records.
17. Integration failure must not disable unrelated core functionality.
18. All implementation must comply with WIX1002 programming restrictions.

---

# End of Document

**Version:** 1.0
**Status:** APPROVED — FINAL
**Deployment:** Approved for repository deployment
