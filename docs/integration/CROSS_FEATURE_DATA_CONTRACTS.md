# CROSS-FEATURE DATA CONTRACTS
## Smart Student Budget Tracker

| Metadata | Details |
|---|---|
| Project | Smart Student Budget Tracker |
| Course | WIX1002 — Fundamentals of Programming |
| Institution | Universiti Malaya |
| Document | Cross-Feature Data Contracts |
| Version | 1.0 |
| Document Status | APPROVED |
| Usage Readiness | Approved for operational use and implementation reference |
| Architecture Reference | `INTEGRATION_ARCHITECTURE.md` |
| Authority | Approved Phase 4 and Phase 5 Decisions |

---


## 1. Purpose

This document defines the logical data contracts between:

- Feature 1 — Financial Tracker.
- Feature 2 — Budget Planner.
- Feature 3 — Financial Advisor.

It establishes the information that may be exchanged, the responsibilities of data providers and consumers, and the validation and status requirements governing cross-feature communication.

The objectives are to:

1. Preserve authoritative data ownership.
2. Define the information required by dependent features.
3. Prevent direct cross-feature modification of authoritative records.
4. Establish consistent source and processing status handling.
5. Preserve data provenance and historical integrity.
6. Support reliable recalculation and controlled actions.
7. Provide a foundation for subsequent Java Technical Design.

This document defines logical contracts. It does not finalise Java class names, method signatures, exact DTO structures or implementation mechanisms that remain subject to Technical Design.

## 2. Contract Design Principles

### 2.1 Authoritative Data Ownership

Every authoritative record must have exactly one owning feature.

| Feature | Authoritative Data |
|---|---|
| Feature 1 | Actual transactions, balances, savings, debt and subscription records |
| Feature 2 | Income allocations, monthly budgets, budget categories, mappings and budget history |
| Feature 3 | Financial assessments, insights, advisory records, action plans and financial goals |

A consuming feature may read and interpret validated information without acquiring ownership of the source record.

### 2.2 Provider and Consumer Responsibilities

**Data Provider:**

- Owns the source record.
- Validates its own business rules.
- Supplies information through the agreed contract.
- Identifies relevant source status.
- Does not expose unrestricted authority over its internal records.

**Data Consumer:**

- Uses information only for its intended purpose.
- Respects the provider's source status.
- Does not silently alter source information.
- Preserves source references where required.
- Handles missing, insufficient and stale information explicitly.

### 2.3 No Direct Cross-Feature Mutation

A consuming feature must not directly modify another feature's authoritative data.

Any requested modification must be submitted to the owning feature through the appropriate action contract.

### 2.4 Data Sufficiency

Missing data must not automatically be interpreted as zero.

The following conditions must remain distinguishable:

- Available.
- Missing.
- Insufficient.
- Stale.
- Unavailable.
- Not applicable.

A consumer must not generate an unsupported financial conclusion when required evidence is unavailable.

## 3. Contract Classification

Cross-feature communication is divided into two categories.

### 3.1 Read Contracts

Read contracts allow a consumer to retrieve validated information from an authoritative provider.

Examples:

- Feature 2 reads actual financial transactions from Feature 1.
- Feature 3 reads financial records from Feature 1.
- Feature 3 reads budget and allocation information from Feature 2.

A read operation does not transfer ownership.

### 3.2 Action Contracts

Action contracts allow a feature to request an operation from another feature.

Feature 3 may initiate controlled financial or budget-related actions.

The owning feature must:

1. Validate the request.
2. Verify the relevant source state.
3. Enforce its business rules.
4. Apply required user-confirmation rules.
5. Execute and persist the operation when valid.
6. Return an explicit execution result.

An action request is not proof of successful execution.

## 4. Feature 1 → Feature 2 Data Contracts

### 4.1 Purpose

Feature 1 supplies actual financial information required by Feature 2 to maintain budget performance and related planning calculations.

Feature 2 must use validated actual financial records rather than independently generating or modifying financial transactions.

### 4.2 Logical Data Groups

| Data Group | Information Required | Consumer Purpose |
|---|---|---|
| Income Transactions | Relevant actual Income records | Income-related budget planning and allocation analysis |
| Expense Transactions | Relevant actual Expense records | Budget utilisation calculation |
| Refund Information | Refund role and relevant linked transaction information | Correct treatment of refunds and Net Expenses |
| Transaction Categories | Source category identity and classification | Budget Category Mapping |
| Transaction Dates | Relevant transaction dates | Assignment to affected budget periods |
| Transaction Amounts | Validated monetary values | Financial calculations |
| Source References | Stable transaction identifiers | Traceability and recalculation |
| Source Changes | Relevant additions, modifications or deletions | Trigger affected budget recalculation |

The exact fields required by each operation must follow the relevant approved feature specifications.

### 4.3 Expense and Refund Treatment

Feature 2 must preserve the approved financial meaning of Expense and Refund records.

In particular:

- Refunds must not be treated as ordinary Income for calculations that require Net Expenses.
- Refunds must retain their relationship with the original Expense.
- A refund change must trigger the relevant budget recalculation.
- The same financial movement must not be counted twice.

### 4.4 Transaction Modification and Deletion

When a relevant Feature 1 transaction changes:

| Source Change | Feature 2 Responsibility |
|---|---|
| Expense amount edited | Recalculate affected budget results |
| Expense date edited | Recalculate old and new affected budget periods |
| Expense category edited | Apply valid category mapping and recalculate |
| Expense deleted | Recalculate affected budget period |
| Refund added, edited or deleted | Recalculate receipt-period Net Expenses and utilisation |

Feature 1 remains responsible for validating and persisting the source change.

Feature 2 is responsible for its own dependent recalculation.

### 4.5 Historical Mapping

Category Mapping changes must follow the approved mapping-history rules.

Where the approved scope is `ALL_HISTORICAL`, affected historical transactions must be recalculated using the new applicable mapping while preserving original transaction information and mapping evidence.

The mapping revision and its scope must remain traceable.

## 5. Feature 1 → Feature 3 Data Contracts

### 5.1 Purpose

Feature 1 supplies validated actual financial information required by Feature 3.

Feature 3 uses this information for:

- Financial Assessment.
- Financial Insights.
- Financial Guidance.
- Financial Action Planning.
- Progress Monitoring.
- Financial Goal Management.

### 5.2 Logical Data Groups

| Data Group | Information Required | Consumer Purpose |
|---|---|---|
| Transaction Records | Relevant actual Income and Expense records | Financial metrics and evidence |
| Balance Information | Validated available balance | Liquidity and contextual financial stability assessment |
| Savings Records | Savings balances, types and relevant targets | Savings assessment and goal monitoring |
| Savings Activity | Relevant savings contributions and withdrawals | Progress and historical evidence |
| Debt Accounts | Stable debt identity, account status, classification and relevant account information | Determine applicable debt scope and lifecycle |
| Outstanding Debt | Current validated outstanding principal/balance for each applicable debt account, with source reference and as-of date | Mandatory ODTI calculation and debt monitoring |
| Monthly Commitments | Complete current contractual or otherwise identifiable monthly debt commitments, with period and source references | DCRI calculation |
| Payment Allocations | Validated actual payment allocations linked to debt accounts and relevant payment evidence | Determine payment progress and reconcile arrears |
| Payment Arrears Evidence | Due dates, amounts due, amounts paid/allocated, unpaid balances and evidence completeness for relevant obligations | PAS calculation and overdue-risk interpretation |
| Subscription Records | Upcoming recurring commitments and relevant dates | Financial runway and forecast context |
| Source Changes | Relevant additions, modifications, closures, deletions or verification updates to financial evidence | Snapshot and assessment currentness |

Only information required for a particular assessment or operation should be retrieved. The exact field names, Java types and transfer-object signatures remain technical-design matters. Feature 1 remains authoritative for the meaning, validation and lifecycle of its debt records.

### 5.3 Financial Assessment Data

Feature 3 may use validated Feature 1 data to calculate relevant financial indicators.

| Indicator | Relevant Source Information |
|---|---|
| Expense-to-Income Ratio (ETIR) | Total Income and Net Expenses |
| Emergency Savings Coverage (ESC) | Liquid Emergency Savings and Average Monthly Expenses |
| Debt Commitment-to-Regular-Income Ratio (DCRI) | Complete relevant monthly debt commitments and Monthly Normalised Recurring Income |
| Payment Arrears Score (PAS) | Current overdue obligations, due dates, payment allocations, unpaid balances and completeness evidence |
| Outstanding Debt-to-Income Ratio (ODTI) | Validated outstanding principal/balance by applicable debt account, account status, classification, as-of date and Monthly Normalised Recurring Income |
| Net Cash Flow (NCF) | Feature 1 authoritative Net Cash Flow |
| Available Balance Coverage (ABC) | Available Balance and relevant expense information |

The approved formulas, eligibility requirements and scoring restrictions in Feature 3 remain authoritative. Feature 3 must not invent substitute values when required source information is missing or insufficient.

For ODTI, Feature 3 requires an authoritative current outstanding-debt amount; it must not substitute the sum of future instalments or infer outstanding principal by subtracting payment amounts from a prior balance. Closed debt accounts are excluded from current outstanding debt and current commitments in accordance with the Feature 1 lifecycle rules; historical records remain available as history. The debt classification and inclusion rules for each debt type must be confirmed by Feature 1 before ODTI is implemented. If the required debt amount, account status/classification, as-of date or income evidence is incomplete, Feature 3 must not calculate a partial ODTI.

### 5.4 Debt Management Integration

Feature 1 is the authoritative owner of Debt Management. Feature 3 consumes validated debt information for assessment, insight detection and Financial Goal Management.

The following distinctions must be preserved:

- Debt Account and its lifecycle/status.
- Monthly Commitment, which represents an obligation and is not interchangeable with an actual payment.
- Payment Allocation, which links an actual payment to one or more debt accounts.
- Outstanding Debt, which is the current validated outstanding principal/balance and is not automatically equal to future instalments.
- Payment Arrears, which represents overdue amounts supported by due-date and payment evidence.
- Debt History, which preserves historical information without making closed accounts current.

A debt record represents one independently identifiable account or debt facility. Feature 3 must not independently create, overwrite or deactivate Feature 1 debt records.

For the Feature 3 assessment contract:

1. DCRI requires complete relevant monthly commitments and valid Monthly Normalised Recurring Income. Actual payments alone do not establish all commitments.
2. ODTI requires complete validated outstanding-debt information for all applicable active debt accounts and valid Monthly Normalised Recurring Income. Partial account coverage must not be presented as a complete ratio.
3. PAS requires complete due-date and payment evidence for every relevant current obligation. Absence of a payment record alone is not proof of arrears when the underlying evidence is incomplete.
4. A partial payment does not clear an obligation while an overdue unpaid balance remains. Paid-late obligations are historical evidence, not current arrears.
5. Informal debt without an established due date must not be asserted as overdue solely for PAS.
6. Feature 3 must preserve source references and evidence dates used for each assessment snapshot.

### 5.5 Financial Goal Evidence

Financial Goal Management belongs to Feature 3.

However, some goal types depend on evidence owned by Feature 1.

Examples include:

- Savings-related goals.
- Debt repayment goals.
- Financial behaviour goals supported by transaction evidence.

Feature 3 owns goal definitions and lifecycle decisions.

Feature 1 remains authoritative for the underlying financial evidence.

A goal's progress or completion status must not be treated as proof that a corresponding financial transaction occurred unless the required evidence has been validated.

## 6. Feature 2 → Feature 3 Data Contracts

### 6.1 Purpose

Feature 2 supplies validated financial planning and budget information required by Feature 3.

Feature 3 uses this information to assess budget performance and provide contextual guidance.

### 6.2 Logical Data Groups

| Data Group | Information Required | Consumer Purpose |
|---|---|---|
| Income Allocation Plans | Relevant plan identity and planning information | Financial planning assessment |
| Income Allocations | Validated allocation information | Financial capacity and planning context |
| Monthly Budgets | Eligible category budgets and periods | Budget Performance assessment |
| Budget Categories | Category identity and relevant classification | Interpretation of budget performance |
| Category Mappings | Current applicable mapping information | Correct transaction-to-budget interpretation |
| Budget Utilisation | Validated utilisation results | Financial Assessment and Insights |
| Budget Monitoring | Relevant alerts and monitoring results | Financial Insights and Guidance |
| Priority Ranking | Relevant prioritisation information | Contextual planning guidance |
| Revision History | Relevant changes to planning records | Historical interpretation and evidence |

The exact fields and retrieval scope remain subject to the approved Feature 2 specification and subsequent Technical Design.

### 6.3 Budget Utilisation Ratio

Feature 3 must use the approved aggregate Budget Utilisation Ratio (BUR) definition:

\[
BUR =
\frac{\sum \text{Eligible Net Expenses}}
{\sum \text{Eligible Monthly Spending Budgets}}
\times 100\%
\]

The calculation must:

- Exclude Unbudgeted categories.
- Exclude zero-budget categories.
- Aggregate eligible amounts before calculating the percentage.
- Avoid averaging individual category percentages.

Feature 2 remains responsible for its authoritative budget calculations.

Feature 3 must not independently replace the approved definition.

### 6.4 Budget Data Sufficiency

Feature 3 must preserve distinctions between:

- No applicable budget.
- Missing budget information.
- Insufficient historical information.
- Stale budget information.
- Valid budget information.

An absent budget must not automatically be interpreted as a zero spending budget.

The approved Feature 3 assessment eligibility rules determine whether the information can be used for scoring or contextual interpretation.

### 6.5 Budget Revision and Historical Evidence

When Feature 2 changes a budget, allocation or mapping:

- The change must remain traceable.
- Relevant historical information must follow the approved revision rules.
- Feature 3 must identify whether previously captured assessment evidence remains current.
- Historical snapshots must not be silently overwritten.

Feature 3 remains responsible for its own assessment and insight history.

## 7. Combined Feature 1 + Feature 2 → Feature 3

### 7.1 Purpose

Some Financial Advisor operations require validated information from both Feature 1 and Feature 2.

The combined contract allows Feature 3 to interpret actual financial performance together with planned financial allocations.

### 7.2 Combined Data Requirements

| Assessment Area | Feature 1 Input | Feature 2 Input |
|---|---|---|
| Spending Management | Income and Expense transactions | Relevant budget context where required |
| Budget Performance | Actual eligible Net Expenses | Monthly Spending Budgets and Budget Utilisation |
| Savings Health | Liquid Emergency Savings and actual savings evidence | Relevant planning context where applicable |
| Debt Management | Debt Accounts, commitments and payment evidence | Relevant allocation context where applicable |
| Contextual financial position | Net Cash Flow and Available Balance (context only; not an FHS domain) | Relevant planning information where applicable |
| Financial Goals | Actual financial evidence | Relevant budget and allocation evidence where applicable |

This table describes logical dependencies, not a requirement that every operation must retrieve all available data.

### 7.3 Combined Data Validation

Before using combined information, Feature 3 must:

1. Identify the authoritative owner of each source.
2. Retrieve the minimum required information.
3. Validate source existence and identity.
4. Check source status and processing status.
5. Determine data sufficiency.
6. Identify stale or modified source evidence.
7. Apply approved Java calculations and rules.
8. Preserve relevant source references.

If one required source is unavailable, Feature 3 must not silently substitute another source or fabricate a combined result.

### 7.4 Assessment Coverage

Financial Health Score must follow the Feature 3 assessment eligibility rules.

The proposed revised FHS model contains four domains: Spending Management, Budget Performance, Savings Health and Debt Management. Financial Stability remains contextual and does not contribute to FHS.

At least two of the four FHS domains must be eligible before an overall score is produced. Exactly two or three eligible domains produce a PROVISIONAL FHS; four eligible domains produce an ASSESSED FHS. Fewer than two eligible domains means no overall FHS.

Debt Management has its own eligibility rule: ODTI is mandatory and at least two of DCRI, PAS and ODTI must be eligible. The detailed Feature 3 specification governs indicator-level calculation and domain aggregation.

Data coverage must be displayed independently from the Financial Health Score. Missing or insufficient evidence must not be converted into an artificial zero score.

## 8. Shared Source and Processing Status Contract

### 8.1 Purpose

SW-34 establishes that Source Status and Processing Status are separate status groups.

A valid source record may exist while dependent processing remains pending or failed.

These statuses must not be collapsed into one status field with ambiguous meaning.

### 8.2 Source Status

Source Status describes the state of an authoritative source record.

Its exact enum values and representation must follow the owning feature's approved lifecycle rules.

A consumer must not independently change the source status.

### 8.3 Processing Status

Processing Status describes the result of dependent processing performed by a consuming feature.

It must indicate whether the relevant dependent processing is current, pending or unsuccessful according to the approved processing policy.

Exact enum values and persistence representation remain subject to Technical Design unless already defined by an approved feature contract.

### 8.4 Status Independence

The following conditions are valid:

| Source Status | Processing Status | Interpretation |
|---|---|---|
| Current | Completed | Source and dependent processing are current |
| Current | Pending | Source is valid; dependent processing has not completed |
| Current | Failed | Source remains valid; dependent processing failed |
| Modified | Pending | Source changed; dependent processing requires update |
| Deleted | Pending | Source was deleted; dependent information requires handling |

The table illustrates status independence. It does not establish new authoritative enum values.

### 8.5 Historical Evidence

A source modification or deletion may invalidate the currentness of an existing Feature 3 snapshot.

The captured historical values must remain unchanged.

The system must identify the relevant source modification rather than silently rewriting the historical snapshot.

## 9. Cross-Feature Action Request Contract

### 9.1 Purpose

Feature 3 may initiate a controlled action request to Feature 1 or Feature 2.

The receiving feature remains responsible for validating and executing the requested operation.

### 9.2 Minimum Request Information

Every cross-module mutation request must identify, at minimum:

| Field | Requirement |
|---|---|
| `ActionID` | Stable unique identifier for one intended execution |
| `OwnerModule` | Module responsible for validating and applying the change |
| `ActionType` | Owner-recognised operation type |
| `SourceReference` | Relevant source record identifier or identifiers |
| `ExpectedState` | Previous value or revision expected by the requester |
| `ProposedChange` | Requested new value or operation |
| `UserConfirmation` | Evidence that the required confirmation occurred |
| `ImpactSummary` | User-readable explanation of the expected effect |

The exact Java class names, field types, serialisation format and method signatures are `TBD — TECHNICAL DESIGN`.

### 9.3 Request Validation

The receiving feature must validate:

- Request identity.
- Owner module.
- Supported action type.
- Source record existence.
- Expected source state.
- Proposed change.
- Applicable business rules.
- Required user confirmation.
- Idempotency requirements.

An invalid or stale request must not be executed.

### 9.4 Response Contract

The response separates request processing from execution outcome.

**ResponseCode**

- `SUCCESS`
- `VALIDATION_ERROR`
- `NOT_FOUND`
- `INSUFFICIENT_DATA`
- `PERMISSION_OR_CONSENT_REQUIRED`
- `STALE_STATE_CONFLICT`
- `EXECUTION_FAILED`
- `STATUS_UNAVAILABLE`

**ExecutionStatus**

- `PENDING`
- `SUCCESS`
- `FAILED`
- `CANCELLED`
- `UNKNOWN`

The receiving feature must return an outcome consistent with the actual operation state.

### 9.5 Idempotency

Repeated delivery of the same `ActionID` must not repeat the underlying financial mutation.

The owning feature must recognise an already-processed request and return an appropriate existing execution result.

### 9.6 Unknown Execution

If the execution result is uncertain:

- Preserve `UNKNOWN`.
- Do not report success.
- Do not blindly execute the same operation again.
- Reconcile the request with the owning feature.
- Update the final execution status only when supported by authoritative evidence.

## 10. Data Identity and Provenance

### 10.1 Stable Record Identity

SW-33 establishes stable record identity.

IDs must not be reused after deletion or deactivation.

Each feature must retain ownership of its own record identity generation.

The shared ID counter resource is `id_counters.txt`.

### 10.2 Source References

Where a consumer stores derived information or historical evidence, relevant source references must be retained.

This allows the system to identify:

- Which source records were used.
- Which feature owns those records.
- Whether the source was modified or deleted.
- Which dependent calculation or assessment used the source.
- Whether the captured evidence remains current.

### 10.3 Provenance Integrity

A derived result must not be presented as an authoritative source record.

For example:

- Budget Utilisation is owned by Feature 2.
- Financial Health Score is owned by Feature 3.
- Available Balance is owned by Feature 1.

A consuming feature may display or interpret these results without acquiring ownership.

## 11. Failure Handling Requirements

| Failure Scenario | Required Contract Behaviour |
|---|---|
| Source record not found | Return or preserve an explicit not-found condition |
| Required data missing | Identify missing data; do not substitute zero |
| Data insufficient | Mark insufficiency and avoid unsupported conclusions |
| Source data stale | Identify stale evidence and apply the approved currentness rules |
| Source persistence fails | Do not report source success |
| Dependent recalculation fails | Preserve source success; mark dependent processing accordingly |
| Action validation fails | Reject the action with an explicit response |
| Expected state changed | Return stale-state conflict; require revalidation |
| Action result unavailable | Preserve UNKNOWN and reconcile |
| Duplicate ActionID | Prevent repeated financial mutation |
| TXT persistence fails | Do not report the affected persistent operation as successful |

Failure handling must preserve the authority of the source owner and must not disable unrelated core operations.

## 12. Technical Details Deferred to Technical Design

The following matters are not finalised by this logical contract document:

| Technical Detail | Status |
|---|---|
| Java DTO or transfer-object classes | TBD |
| Exact field data types | TBD |
| Exact Java interfaces and method signatures | TBD |
| Contract implementation mechanism | TBD |
| Source revision representation | TBD |
| Exact status enum implementation | TBD |
| Data retrieval and notification mechanism | TBD |
| ActionID generation and persistence mechanism | TBD |
| Contract validation implementation | TBD |
| Integration test implementation | TBD |

These items must be resolved without contradicting the approved logical contracts.

## 13. Contract Invariants

1. Each authoritative record has one owning feature.
2. Feature 1 owns actual financial records.
3. Feature 2 owns planning and budget records.
4. Feature 3 owns advisory and Financial Goal records.
5. Read access does not transfer data ownership.
6. Cross-feature mutation requires an explicit action contract.
7. The receiving feature validates its own operations.
8. Missing data is not zero.
9. Source Status and Processing Status remain separate.
10. Source persistence and dependent recalculation remain separate.
11. Historical evidence must not be silently overwritten.
12. IDs must remain stable and must not be reused.
13. Derived information must retain relevant source provenance.
14. ActionID-based idempotency must prevent duplicate financial effects.
15. Unknown execution status must not be reported as success.
16. Java remains authoritative for financial calculations and validation.
17. AI cannot independently modify official financial records.
18. All contracts must comply with approved feature specifications and WIX1002 restrictions.

---

# End of Document

**Version:** 1.0
**Status:** APPROVED — FINAL
**Deployment:** Approved for repository deployment
