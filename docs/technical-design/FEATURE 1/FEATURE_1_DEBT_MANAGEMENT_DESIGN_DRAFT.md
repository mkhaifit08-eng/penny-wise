# Feature 1 Debt Management — Design Draft

| Metadata | Details |
|---|---|
| Owner | Amzar — Feature 1 |
| Status | Approved by Amzar for Debt Account foundation; integration decisions remain open |
| Scope | Debt Accounts, Monthly Commitments, payment-allocation links, account history, BNPL instalments, instalment-level payment references, and evidence-gated arrears assessment |

## 1. Purpose

Define safe first implementation slices for Feature 1 Debt Management, based on Sections 22.1–22.8 of the approved Financial Tracker specification. Payment allocation, arrears, and debt-balance reduction remain deferred.

## 2. Requirements preserved

- Feature 1 owns debt records; Feature 3 may consume validated data but does not edit the source records directly.
- Supported categories are Education Loan, Personal Loan, Credit Card, PayLater/BNPL, Informal Debt, and Other Debt.
- Account lifecycle supports OPEN, CLOSED, and ARCHIVED. Closing or archiving does not erase history or silently change the outstanding amount.
- No payment amount is assumed to reduce principal.
- Debt IDs are stable and never reused. The shared ID prefix and counter contract remain subject to Khairul's review.

## 3. Proposed Debt Account foundation

### 3.1 Account fields

Each account stores:

- stable account ID, allocated through an injected ID supplier;
- required debt category;
- required user-provided account name or creditor/provider label;
- optional user-provided notes;
- lifecycle state: OPEN, CLOSED, or ARCHIVED;
- optional baseline and current outstanding amounts, each represented as money and updated only through explicit user confirmation;
- creation date and last-updated date.

No automatic outstanding-balance change is inferred from a transaction. Account closure does not require the amount to be zero in this first slice; closure checks require product confirmation before being enforced.

### 3.2 Storage and object model

- Use plain arrays and explicit counters, consistent with the project storage restriction.
- Store account snapshots in one versioned UTF-8 `debts.txt` file, using escaped pipe-delimited records and an atomic temporary-file replacement.
- Load must reject malformed records and missing files; an empty file is created only after explicit confirmation.
- Persistence failure restores the previous in-memory snapshot.
- Keep future commitments, payment allocations, arrears evidence, and history as separate record types rather than embedding them as account fields.

### 3.3 Monthly Commitment slice

- A commitment has its own injected stable ID, owning Debt Account ID, positive expected amount, frequency text, optional due date, and effective start/end dates.
- Due date may be absent when the obligation has no established due date. Missing due-date information is not evidence of arrears.
- Commitments are stored in a separate versioned `debt_commitments.txt` file and refer to the Debt Account by its existing ID.
- Add/edit operations never create a cash transaction or change outstanding debt.
- Only OPEN accounts accept new commitments. Previously recorded commitments remain available if the account is later closed.
- Frequency is retained as supplied; normalization and DCRI calculation are deferred until the supported frequency vocabulary is approved.

### 3.4 Payment Allocation slice

- Each allocation has an injected stable ID, an existing standard Expense transaction ID, a Debt Account ID, and a positive allocated amount.
- Multiple allocations may refer to one Expense for split payments. Their combined amount may be less than or equal to the recorded Expense; it must never exceed it.
- Allocation data is stored separately in versioned `debt_payment_allocations.txt`.
- Allocations do not create another transaction and do not automatically reduce Outstanding Debt.
- Creating an allocation requires an existing Expense and an OPEN debt account. Previously recorded allocations may remain linked to a closed account.
- Reload validates both references and the allocation total. Invalid/orphan links are reported as invalid stored data.

### 3.5 Debt History

- Each create, detail edit, confirmed outstanding-balance update, and lifecycle change adds an immutable full account snapshot with a per-account sequence and action label.
- Current account rows and history rows share `debts.txt`, so state and history are replaced atomically together.
- Version 2 reads version 1 account-only files and writes version 2 mixed rows after the next successful update.

### 3.6 PayLater/BNPL instalments

- Each instalment is a separate record linked to a `PAYLATER_BNPL` debt account, with positive instalment amount, required due date, verified outstanding amount, and verification note.
- Outstanding amount must be between zero and the original instalment amount.
- Records are saved in a separate versioned `paylater_installments.txt` file.
- Creating and changing outstanding values requires explicit confirmation. Payment allocations do not automatically update instalments.
- Reload verifies that every instalment refers to an existing PayLater/BNPL account.
- Payment allocations may optionally reference a specific instalment. The instalment must belong to the same debt account; total allocations may not exceed either the source Expense or the instalment's original amount.
- Instalment-level allocation remains payment evidence only; it does not automatically change the explicitly verified outstanding amount.
- Arrears assessment is initially limited to BNPL instalments. It returns INSUFFICIENT_EVIDENCE unless outstanding value was verified on the assessment date and the user confirms payment records are complete through that date. A positive verified balance after the due date is ARREARS; otherwise the result is NO_ARREARS.
- Version 2 stores the verification date; version 1 records load without one and therefore cannot produce a positive arrears finding until reverified.

## 4. Options considered

### Option A — Start with Debt Account records only (recommended)

**Pros:** Establishes ownership, stable IDs, categories, lifecycle, and persistence without inventing payment behavior. Can be implemented and tested independently from transaction linkage.

**Cons:** Does not yet provide repayment schedules, payment allocation, current arrears, or debt reduction workflows.

### Option B — Implement accounts, commitments, allocations, and history together

**Pros:** Delivers a broader end-to-end debt workflow.

**Cons:** Requires technical schemas for several linked record types, an approved way to link one actual transaction to multiple debt allocations, and rules for outstanding-balance verification. The specification reserves those details for technical and integration design.

## 5. Recommendation and phase boundary

Implement Option A, the separately stored Monthly Commitment slice, and the payment-allocation link slice. Use injected IDs without selecting a prefix or modifying the shared counter file. Keep arrears, DCRI, and debt history as later slices.

## 6. Decisions deferred

1. Khairul confirms the Debt Account and Commitment ID prefixes and shared counter service.
2. Product/backend confirms whether account name is required for every category and which account fields are mandatory by category.
3. Product/backend confirms whether OPEN accounts may omit outstanding amount and what evidence qualifies a user-confirmed update.
4. Product/backend defines closure eligibility and required historical debt-state retention.
5. Backend owners define payment-link and split-allocation contracts before implementing actual payment allocations.

## 7. Review checklist

- [x] Amzar approves the Debt Account foundation and proposed fields.
- [x] Amzar approves separate Monthly Commitment records with optional due dates.
- [x] Amzar approves allocations linked by existing Expense transaction ID.
- [x] Amzar approves immutable account history stored with current account records.
- [x] Amzar approves explicit BNPL instalment balances that payment records do not change automatically.
- [x] Amzar approves optional instalment links on payment allocations with transaction and instalment amount limits.
- [x] Amzar approves evidence-gated arrears assessment for BNPL instalments.
- [ ] Khairul reviews the shared ID boundary before concrete ID integration.
- [ ] Category-specific required fields and closure rules are confirmed or explicitly deferred.
- [ ] Payment allocation remains out of scope until the transaction-link contract is agreed.
