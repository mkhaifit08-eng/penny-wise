# INTEGRATION ACCEPTANCE CRITERIA
## Smart Student Budget Tracker

| Metadata | Details |
|---|---|
| Project | Smart Student Budget Tracker |
| Course | WIX1002 — Fundamentals of Programming |
| Institution | Universiti Malaya |
| Document | Integration Acceptance Criteria |
| Version | 1.0 |
| Document Status | APPROVED |
| Usage Readiness | Approved for operational use and implementation reference |
| Architecture Reference | `INTEGRATION_ARCHITECTURE.md` |
| Data Contract Reference | `CROSS_FEATURE_DATA_CONTRACTS.md` |
| Authority | Existing approved integration decisions and this approved amendment |

---

## 1. Purpose

This document establishes the acceptance criteria required to verify that Feature 1 — Financial Tracker, Feature 2 — Budget Planner and Feature 3 — Financial Advisor operate correctly as one integrated application.

The criteria translate approved integration requirements into observable and testable outcomes.

The objectives are to:

1. Verify cross-feature data exchange.
2. Verify authoritative data ownership.
3. Verify financial calculation consistency.
4. Verify event-triggered recalculation.
5. Verify source and processing status separation.
6. Verify cross-feature action safety.
7. Verify TXT persistence and data recovery.
8. Verify integration failure handling.
9. Verify compliance with mandatory WIX1002 programming requirements.
10. Establish evidence-based integration completion criteria.

These criteria define expected behaviour. They do not prescribe exact Java classes, methods, GUI components or testing frameworks.

## 2. Acceptance Testing Principles

### 2.1 Observable Results

Every acceptance criterion must have:

- A defined scenario.
- A relevant precondition or input.
- An expected observable result.
- A recorded test outcome.

A test is not considered passed merely because the relevant code exists.

### 2.2 Authoritative Ownership

Testing must establish that:

- Feature 1 controls actual financial records.
- Feature 2 controls planning and budget records.
- Feature 3 controls advisory records and Financial Goals.
- A consuming feature cannot bypass the owning feature's validation.

### 2.3 Financial Integrity

All financial calculations and state changes must follow approved business rules.

The test process must not introduce alternative formulas or silently reinterpret approved financial definitions.

### 2.4 Failure Testing

Testing must include unsuccessful operations, not only normal successful workflows.

The system must preserve financial integrity when a dependent operation, file operation, AI request or cross-feature communication fails.

### 2.5 Evidence

Each test result must be recorded with:

- Test ID.
- Execution date.
- Tester or responsible developer.
- Preconditions and test data.
- Actual result.
- Expected result.
- PASS, FAIL or BLOCKED status.
- Relevant evidence or defect reference.

Screenshots, test logs and relevant TXT file contents may be retained as evidence where appropriate.

## 3. Acceptance Status Vocabulary

| Status | Meaning |
|---|---|
| `NOT_STARTED` | Test has not been executed |
| `PASS` | Actual result satisfies the acceptance criterion |
| `FAIL` | Actual result does not satisfy the acceptance criterion |
| `BLOCKED` | Test cannot proceed because of an identified dependency |
| `NOT_APPLICABLE` | Criterion does not apply to the tested configuration, with justification |

A criterion must not be labelled `PASS` based only on code inspection or an AI agent's assertion.

## 4. Integration Test Groups

The acceptance criteria are organised into the following groups:

| Group | Scope |
|---|---|
| IA-OWN | Data ownership and authority |
| IA-F12 | Feature 1 ↔ Feature 2 integration |
| IA-F1-QA | Feature 1 Natural Language Quick-Add integration |
| IA-F1-SR | Feature 1 Subscription & Fee Radar integration |
| IA-F13 | Feature 1 ↔ Feature 3 integration |
| IA-F23 | Feature 2 ↔ Feature 3 integration |
| IA-F123 | Combined Feature 1 + Feature 2 + Feature 3 integration |
| IA-EVT | Financial events and recalculation |
| IA-STS | Source and processing status |
| IA-ACT | Cross-feature action execution |
| IA-PER | Persistence and recovery |
| IA-ERR | Failure handling |
| IA-GUI | GUI and backend integration |
| IA-WIX | WIX1002 programming compliance |

## 5. Data Ownership and Authority Tests

| Test ID | Scenario | Expected Result |
|---|---|---|
| IA-OWN-01 | Feature 2 retrieves an actual transaction | Transaction information originates from Feature 1 |
| IA-OWN-02 | Feature 3 retrieves actual financial information | Information originates from Feature 1 |
| IA-OWN-03 | Feature 3 retrieves budget information | Information originates from Feature 2 |
| IA-OWN-04 | Feature 3 requests modification of a Feature 1 record | Request is validated and processed by Feature 1 |
| IA-OWN-05 | Feature 3 requests modification of a Feature 2 record | Request is validated and processed by Feature 2 |
| IA-OWN-06 | A consuming feature attempts direct modification of another feature's authoritative record | The ownership boundary is preserved; the operation cannot bypass the owner |
| IA-OWN-07 | Two features access the same source record | Both use the same authoritative record identity rather than creating independent duplicate source records |

## 6. Feature 1 ↔ Feature 2 Integration Tests

### 6.1 Transaction Data Exchange

| Test ID | Scenario | Expected Result |
|---|---|---|
| IA-F12-01 | Feature 1 successfully creates an Expense | Feature 2 receives or can retrieve the relevant source information for budget processing |
| IA-F12-02 | Feature 1 successfully creates an Income transaction | Feature 2 can use the relevant actual Income information |
| IA-F12-03 | Feature 1 records a Refund | Feature 2 applies the approved refund treatment |
| IA-F12-04 | Feature 1 edits an Expense amount | Feature 2 recalculates the affected budget result |
| IA-F12-05 | Feature 1 edits an Expense date | Feature 2 recalculates both affected budget periods |
| IA-F12-06 | Feature 1 edits an Expense category | Feature 2 applies the valid mapping and recalculates affected results |
| IA-F12-07 | Feature 1 deletes an eligible Expense | Feature 2 recalculates the affected budget period |
| IA-F12-08 | Feature 1 modifies or deletes a Refund | Feature 2 recalculates the relevant receipt-period Net Expenses and utilisation |
| IA-F12-09 | Feature 1 source persistence fails | Feature 2 must not process the failed source change as a successful transaction |
| IA-F12-10 | Feature 1 source persistence succeeds but Feature 2 recalculation fails | Feature 1 retains the successful source change; Feature 2 identifies pending or stale processing |

### 6.2 Financial Calculation Consistency

| Test ID | Scenario | Expected Result |
|---|---|---|
| IA-F12-11 | Expense and Refund are used in budget calculations | Net Expenses follow the approved Refund treatment |
| IA-F12-12 | A Refund is received in a different month from its original Expense | Refund is treated in its receipt month according to the approved rule |
| IA-F12-13 | Category mapping changes with `ALL_HISTORICAL` scope | Affected historical budget results are recalculated and mapping evidence is preserved |
| IA-F12-14 | Category mapping changes with `FUTURE_ONLY` scope | Existing historical mapping treatment is preserved |
| IA-F12-15 | A budget category has zero Monthly Spending Budget | It is excluded from BUR denominator calculations |
| IA-F12-16 | An Expense belongs to an Unbudgeted category | It is excluded from the eligible BUR calculation |
| IA-F12-17 | Multiple eligible budget categories have different utilisation percentages | Aggregate BUR is calculated from total eligible Net Expenses divided by total eligible Monthly Spending Budgets, not by averaging category percentages |

## 6.3 Feature 1 Scope Enhancement Integration Tests

These tests cover cross-feature effects of Feature 1's Natural Language Quick-Add and Subscription & Fee Radar. They supplement, and do not replace, the feature-level acceptance criteria in the Feature 1 specification.

### 6.3.1 Natural Language Quick-Add

| Test ID | Scenario | Expected Result |
|---|---|---|
| IA-F1-QA-01 | User confirms a valid Quick-Add preview for an INCOME or EXPENSE | Feature 1 applies standard Transaction Management validation and persists exactly one authoritative transaction |
| IA-F1-QA-02 | Quick-Add input has ambiguous or missing transaction type, amount or required category information | Clarification/correction is required; no transaction is persisted and no downstream feature processes a successful source event |
| IA-F1-QA-03 | User cancels a Quick-Add preview | No transaction is persisted and no downstream recalculation is triggered for that uncommitted input |
| IA-F1-QA-04 | Quick-Add input describes a savings transfer, withdrawal or debt payment | It is not misclassified as an ordinary INCOME or EXPENSE; the relevant standard operation remains responsible |
| IA-F1-QA-05 | Quick-Add transaction is persisted successfully but dependent recalculation fails | The source transaction remains committed; dependent processing is marked pending/stale and can be retried without duplicating the transaction |

### 6.3.2 Subscription & Fee Radar

| Test ID | Scenario | Expected Result |
|---|---|---|
| IA-F1-SR-01 | User creates or updates a subscription record | Feature 1 validates and persists the authoritative subscription record; other features consume only the permitted validated information |
| IA-F1-SR-02 | A planned subscription renewal is approaching but no payment has been recorded | Reminder may be shown; Feature 2 does not treat the planned renewal as an actual Expense or include it as a completed cash movement |
| IA-F1-SR-03 | User records the actual subscription payment through Transaction Management | Exactly one actual Expense is persisted; Feature 2 processes that Expense once and the subscription record does not create a duplicate cash movement |
| IA-F1-SR-04 | Subscription is Paused or Cancelled | No future renewal reminder is issued for that state; historical subscription and transaction records remain governed by their respective retention rules |
| IA-F1-SR-05 | Feature 3 requests upcoming recurring subscription commitment context | Feature 1 supplies validated subscription context; Feature 3 distinguishes expected commitments from actual recorded transactions |
| IA-F1-SR-06 | Subscription amount or renewal date changes after historical payments exist | Future reminder information is updated; historical actual Expense transactions are not silently rewritten |
| IA-F1-SR-07 | Subscription record is available but actual payment evidence is absent | No actual Expense is fabricated and no completed payment is reported |
| IA-F1-SR-08 | Reminder is displayed or a subscription is marked for review | No automatic payment, cancellation or provider-side account action is executed |

---

## 7. Feature 1 ↔ Feature 3 Integration Tests

### 7.1 Financial Evidence Exchange

| Test ID | Scenario | Expected Result |
|---|---|---|
| IA-F13-01 | Feature 3 requests relevant transaction information | Validated Feature 1 information is supplied |
| IA-F13-02 | Feature 3 requests Available Balance | The value originates from Feature 1 |
| IA-F13-03 | Feature 3 requests Savings information | Relevant validated savings information is supplied by Feature 1 |
| IA-F13-04 | Feature 3 requests Debt Account information | Relevant validated debt information is supplied by Feature 1 |
| IA-F13-05 | Feature 3 requests payment or debt commitment evidence | Information retains its relevant source identity and meaning |
| IA-F13-06 | Feature 1 changes relevant financial evidence | Affected Feature 3 evidence or snapshot currentness is identified |
| IA-F13-07 | Feature 1 closes a Debt Account | Feature 3 applies the approved closed-debt treatment without deleting historical evidence |
| IA-F13-08 | Feature 1 changes savings information linked to a goal | Feature 3 reassesses the relevant goal or assessment evidence |

### 7.2 Financial Assessment Integrity

| Test ID | Scenario | Expected Result |
|---|---|---|
| IA-F13-09 | Feature 3 calculates ETIR | Uses the approved Feature 1 financial values and Feature 3 formula |
| IA-F13-10 | Total Income is zero | ETIR is treated as `INSUFFICIENT_DATA` according to the approved rule |
| IA-F13-11 | Feature 3 calculates ESC | Uses Liquid Emergency Savings and Average Monthly Expenses according to the approved definition |
| IA-F13-12 | Debt commitment evidence lacks sufficient due-date or payment evidence | Feature 3 does not fabricate an overdue amount |
| IA-F13-13 | Required financial evidence is missing | Feature 3 preserves the missing or insufficient condition |
| IA-F13-14 | A source record changes after an assessment snapshot is created | Historical snapshot values remain unchanged; affected currentness is identified |

## 8. Feature 2 ↔ Feature 3 Integration Tests

| Test ID | Scenario | Expected Result |
|---|---|---|
| IA-F23-01 | Feature 3 requests Monthly Budget information | Validated information originates from Feature 2 |
| IA-F23-02 | Feature 3 requests budget utilisation | Feature 2's approved budget calculation is used |
| IA-F23-03 | Feature 2 changes a Monthly Budget | Affected Feature 3 evidence is identified as requiring reassessment where applicable |
| IA-F23-04 | Feature 2 changes an Income Allocation | Feature 3 receives the updated planning information when relevant |
| IA-F23-05 | Feature 2 changes category mapping | Feature 3 does not silently overwrite previously captured assessment evidence |
| IA-F23-06 | Feature 2 provides incomplete budget information | Feature 3 identifies insufficiency instead of assuming zero |
| IA-F23-07 | Feature 2's dependent processing is pending | Feature 3 does not present stale information as confirmed current information |
| IA-F23-08 | Feature 3 interprets budget performance | Feature 2 remains the authoritative owner of budget records and calculations |

## 9. Combined Feature 1 + Feature 2 + Feature 3 Tests

| Test ID | Scenario | Expected Result |
|---|---|---|
| IA-F123-01 | Feature 3 performs an assessment requiring actual and budget information | Both sources are retrieved from their respective authoritative owners |
| IA-F123-02 | Feature 1 data is available but required Feature 2 data is missing | Feature 3 preserves the missing-data condition and applies its eligibility rules |
| IA-F123-03 | Feature 2 data is available but required Feature 1 data is missing | Feature 3 does not fabricate actual financial values |
| IA-F123-04 | One required source is stale | Feature 3 identifies stale evidence and does not silently treat it as current |
| IA-F123-05 | All required sources are valid and sufficient | Feature 3 may perform the applicable assessment using approved Java calculations |
| IA-F123-06 | An assessment uses both Feature 1 and Feature 2 records | Relevant source references are retained |
| IA-F123-07 | One source changes after a combined assessment | Historical evidence remains preserved and currentness is reassessed |
| IA-F123-08 | Financial Health Score is calculated | Only eligible domain scores contribute, and at least two eligible domains are required |
| IA-F123-09 | FHS is displayed | Data coverage is displayed independently from the score |

## 10. Financial Event and Recalculation Tests

| Test ID | Scenario | Expected Result |
|---|---|---|
| IA-EVT-01 | A source operation is submitted | Owning feature validates the request before persistence |
| IA-EVT-02 | Source validation fails | No successful source change is reported |
| IA-EVT-03 | Source persistence fails | Dependent recalculation is not triggered as though the source change succeeded |
| IA-EVT-04 | Source persistence succeeds | Relevant dependent recalculation is triggered |
| IA-EVT-05 | Dependent recalculation succeeds | Consumer updates its own dependent results and processing status |
| IA-EVT-06 | Dependent recalculation fails | Source change remains committed; dependent result is marked stale or pending |
| IA-EVT-07 | A pending recalculation is retried | Retry does not duplicate the underlying financial source operation |
| IA-EVT-08 | A source change affects multiple dependent features | Each dependent feature handles its own recalculation and processing status |
| IA-EVT-09 | A recalculation is repeated for the same source revision | No duplicate financial effect is introduced |
| IA-EVT-10 | Historical source evidence is recalculated | Original historical source records and required evidence remain preserved |

## 11. Source Status and Processing Status Tests

| Test ID | Scenario | Expected Result |
|---|---|---|
| IA-STS-01 | Source persistence succeeds and recalculation succeeds | Source and dependent processing results are represented separately |
| IA-STS-02 | Source persistence succeeds but recalculation is pending | Source remains successful while dependent processing is pending |
| IA-STS-03 | Source persistence succeeds but recalculation fails | Source remains successful while dependent processing indicates failure or stale state |
| IA-STS-04 | Source record is modified | Relevant dependent information is identified as potentially stale |
| IA-STS-05 | Source record is deleted | Relevant dependent references are handled according to approved rules |
| IA-STS-06 | Feature 3 snapshot becomes stale | Captured snapshot values are not silently rewritten |
| IA-STS-07 | A consumer receives an unavailable processing result | Consumer does not manufacture a successful processing state |

## 12. Cross-Feature Action Execution Tests

| Test ID | Scenario | Expected Result |
|---|---|---|
| IA-ACT-01 | Feature 3 proposes an action | The action remains a proposal until required confirmation occurs |
| IA-ACT-02 | User declines an action | No authoritative financial change occurs |
| IA-ACT-03 | User confirms an action | Request is dispatched to the owning feature |
| IA-ACT-04 | Owner feature validates an invalid request | Request is rejected without modifying authoritative data |
| IA-ACT-05 | Expected source state has changed | Owner rejects or requires revalidation of the stale request |
| IA-ACT-06 | Owner successfully executes a valid request | Explicit execution success is returned |
| IA-ACT-07 | The same ActionID is delivered more than once | Underlying financial mutation occurs no more than once |
| IA-ACT-08 | Execution outcome cannot be determined | Execution remains `UNKNOWN`; no false success is displayed |
| IA-ACT-09 | Unknown execution is reconciled | Final status is updated only when supported by owner evidence |
| IA-ACT-10 | Owner execution fails | Feature 3 records the failure and does not claim completion |
| IA-ACT-11 | A user confirms an action but owner validation fails | User confirmation is not treated as successful execution |
| IA-ACT-12 | Action execution succeeds | Relevant action history and monitoring information are updated without overwriting prior history |

## 13. Persistence and Recovery Tests

### 13.1 TXT Persistence

| Test ID | Scenario | Expected Result |
|---|---|---|
| IA-PER-01 | A valid record is saved | Correct TXT persistence is completed |
| IA-PER-02 | Application restarts after successful persistence | Previously saved records are loaded correctly |
| IA-PER-03 | Multiple records are saved | Record identities and relationships remain consistent after reload |
| IA-PER-04 | A record contains an escaped delimiter or newline | Serialization and parsing preserve the original value |
| IA-PER-05 | A record contains a null value | Null is distinguished from an empty string |
| IA-PER-06 | An unsupported schema version is encountered | File is not silently rewritten as a supported version |
| IA-PER-07 | A persistent ID counter is reloaded | Previously assigned IDs are not reused |

### 13.2 Atomic Operations and Recovery

| Test ID | Scenario | Expected Result |
|---|---|---|
| IA-PER-08 | Temporary write fails | Existing valid data remains preserved |
| IA-PER-09 | Replacement operation fails | Previous valid data remains recoverable |
| IA-PER-10 | A multi-file Feature 1 financial operation fails midway | Entire owner-module operation is rolled back according to the approved atomicity policy |
| IA-PER-11 | A linked Feature 2 revision fails midway | The revision is not left partially applied |
| IA-PER-12 | A Feature 3 owner-module operation fails midway | The operation remains atomic within its owner-module boundary |
| IA-PER-13 | A source operation succeeds but downstream recalculation fails | Source operation is retained; downstream processing is handled separately |
| IA-PER-14 | A TXT file is corrupted | Recovery procedure attempts the approved backup recovery process |
| IA-PER-15 | Recovery succeeds | Recovered data is validated before normal use |
| IA-PER-16 | Recovery fails | Original data is preserved where possible and the user is explicitly notified |
| IA-PER-17 | A recovery manifest is used | Recovery follows the approved staged-write and recovery procedure |

## 14. Failure Handling Tests

| Test ID | Scenario | Expected Result |
|---|---|---|
| IA-ERR-01 | Required source file is unavailable | Dependent operation does not fabricate source information |
| IA-ERR-02 | Required record does not exist | Explicit not-found condition is handled |
| IA-ERR-03 | Required data is insufficient | Operation does not generate an unsupported conclusion |
| IA-ERR-04 | A source is stale | Consumer identifies the stale condition |
| IA-ERR-05 | File write fails | Operation is not reported as successfully persisted |
| IA-ERR-06 | Feature 2 recalculation fails | Feature 1 source operation remains intact |
| IA-ERR-07 | Feature 3 cannot retrieve Feature 1 information | Unrelated Feature 1 and Feature 2 core operations remain available |
| IA-ERR-08 | Feature 3 cannot retrieve Feature 2 information | Unrelated core operations remain available |
| IA-ERR-09 | AI service is unavailable | Core financial and budget operations remain functional with appropriate fallback |
| IA-ERR-10 | AI response logging fails | The affected AI response is not displayed; disclosed fallback is used |
| IA-ERR-11 | A cross-feature action returns an execution failure | No false success is reported |
| IA-ERR-12 | A cross-feature action returns an unknown result | The operation is reconciled rather than blindly repeated |

## 15. GUI and Backend Integration Tests

| Test ID | Scenario | Expected Result |
|---|---|---|
| IA-GUI-01 | User creates a financial transaction through the GUI | Java backend validates and processes the transaction |
| IA-GUI-02 | User submits invalid financial information | Backend validation rejects the operation and GUI displays the result |
| IA-GUI-03 | A source operation succeeds but recalculation remains pending | GUI distinguishes source success from dependent processing |
| IA-GUI-04 | A source operation fails | GUI does not display false success |
| IA-GUI-05 | User confirms a Feature 3 action | Confirmation is passed to the backend and validated by the owner |
| IA-GUI-06 | AI service is unavailable | GUI provides an appropriate fallback without disabling core operations |
| IA-GUI-07 | Application is restarted | Persisted data is reloaded and displayed correctly |
| IA-GUI-08 | A required operation is unavailable due to insufficient data | GUI communicates the limitation without presenting fabricated values |

The GUI must not independently calculate or manufacture authoritative financial values or execution statuses.

## 16. WIX1002 Programming Compliance Tests

These checks verify that integration respects the WIX1002 programming requirements. Rows marked recommended are design guidance, not mandatory acceptance gates.

| Test ID | Requirement | Expected Evidence |
|---|---|---|
| IA-WIX-01 | Plain Java arrays for object storage | Relevant source code uses arrays for object storage |
| IA-WIX-02 | Separate integer counters | Counters track the number of stored objects |
| IA-WIX-03 | No Java Collections Framework for object storage | No prohibited collection implementation is used as object storage |
| IA-WIX-04 | Inheritance hierarchy | At least one justified level of inheritance is implemented |
| IA-WIX-05 | Polymorphism (recommended) | If implemented, overridden methods demonstrate meaningful polymorphic behaviour; absence alone is not a mandatory-compliance failure |
| IA-WIX-06 | Custom exceptions (recommended) | If implemented, application-specific exceptions are meaningful and handled appropriately; the AI-specific `AIServiceException` fallback remains mandatory |
| IA-WIX-07 | Java File I/O | Persistent records are handled using Java file operations |
| IA-WIX-08 | TXT persistence | Required persistent data is stored in TXT files |
| IA-WIX-09 | Restart recovery | Application reloads persisted records correctly |
| IA-WIX-10 | GUI requirement | Application provides a genuine graphical user interface |
| IA-WIX-11 | Backend authority | GUI submits user input to Java backend processing |
| IA-WIX-12 | Financial calculation authority | Official calculations and validations are performed by Java |

The project must also satisfy the approved minimum Java class requirement and demonstrate the relevant WIX1002 programming topics.

## 17. Integration Completion Gates

Integration must not be declared complete solely because individual features compile or run independently.

The following gates must be satisfied.

| Gate | Acceptance Requirement |
|---|---|
| Gate 1 — Ownership Integrity | All authoritative data ownership boundaries are respected |
| Gate 2 — Data Exchange | Required cross-feature read contracts work correctly |
| Gate 3 — Calculation Consistency | Relevant financial calculations follow approved formulas and definitions |
| Gate 4 — Recalculation | Relevant source events trigger correct dependent processing |
| Gate 5 — Status Integrity | Source Status and Processing Status remain separate |
| Gate 6 — Action Safety | Confirmation, owner validation, idempotency and reconciliation work correctly |
| Gate 7 — Persistence | TXT persistence, reload, atomic operations and recovery satisfy applicable criteria |
| Gate 8 — Failure Handling | Failure scenarios preserve financial integrity and avoid false success |
| Gate 9 — GUI Integration | User operations are processed through the Java backend and displayed accurately |
| Gate 10 — Academic Compliance | Mandatory WIX1002 programming restrictions are satisfied |

### 17.1 Completion Rules

1. All applicable critical integration criteria must pass.
2. Failed criteria must be resolved or formally assessed before closure.
3. Blocked criteria must identify their dependency and responsible owner.
4. Not-applicable criteria must include justification.
5. Test evidence must be retained.
6. No critical financial-integrity defect may remain unresolved.
7. Individual feature completion does not automatically establish system integration completion.

## 18. Test Responsibility Boundaries

| Responsibility | Owner |
|---|---|
| Feature 1 source behaviour and integration tests | Amzar |
| Feature 2 source behaviour and integration tests | Fawwaz |
| Feature 3 source behaviour and integration tests | Khairul |
| Backend-to-backend integration coordination | Khairul |
| Frontend-to-backend integration tests | Nizar |
| GUI behaviour and presentation of backend status | Nizar |
| Cross-feature integration review | Relevant backend owners, coordinated by Khairul |
| Final project-level review | Project Leader |

Each feature owner remains responsible for the correctness of their own backend module.

Frontend testing does not transfer backend business-rule ownership to the frontend owner.

## 19. Technical Details Deferred

The following implementation matters remain subject to Technical Design:

- Exact Java test class organisation.
- Unit and integration testing framework selection.
- Automated test execution strategy.
- Test data fixture and reset strategy.
- Exact file-failure simulation mechanism.
- Detailed test coverage measurement.
- GUI automation approach.
- Continuous integration configuration.
- Detailed test report format.

These decisions must not weaken or contradict the acceptance requirements in this document.

---


**Version:** 1.0
**Status:** APPROVED — Amendment accepted
**Deployment:** Approved for replacement in the project repository; implementation and test execution remain pending


# End of Document
