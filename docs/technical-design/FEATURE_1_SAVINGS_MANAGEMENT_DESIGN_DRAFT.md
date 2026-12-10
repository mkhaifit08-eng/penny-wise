# Feature 1 Savings Management — Design Draft

| Metadata | Details |
|---|---|
| Project | Smart Student Budget Tracker |
| Owner | Amzar — Feature 1 |
| Status | APPROVED by Amzar for Phase A, including target deletion to Unallocated Savings; later phases remain deferred |
| Scope | Savings buckets, custom targets, internal transfers, target deletion and persistence |

## 1. Purpose

This document records the approved Phase A design for Feature 1 Savings Management. The functional rules come from `docs/specifications/FEATURE_1_FINANCIAL_TRACKER.md`, Sections 7 and 9–12. Later phases remain deferred as described below.

## 2. Requirements this design must preserve

- Emergency Savings, Custom Saving Targets and Unallocated Savings are the three savings categories.
- Total Actual Savings is the sum of all current bucket balances.
- The initial allocation is supplied by `OpeningBalance`; later savings activity must not rewrite that locked initial allocation.
- Internal transfers must conserve Total Actual Balance.
- Saving targets have stable identities. Deleting or deactivating a target must not permit its ID to be reused.
- Object storage uses plain Java arrays with separate counters.
- Persistent data uses versioned UTF-8 TXT files. An operation that changes persisted state must not report success if persistence fails.
- Records that affect Available Balance must preserve all-or-nothing behaviour across the affected files.

## 3. Proposed design

### 3.1 State and operations

- `SavingsService` owns validation and business rules.
- A fixed Emergency Savings bucket and a fixed Unallocated Savings bucket are initialized from the opening allocation.
- Custom target definitions are stored in a `SavingsTarget[]` with a separate target count. Each record has a stable ID, name, positive target amount and active state. Deleted targets remain archived in the file so their IDs and movement history stay reserved.
- Savings movements are held in a `SavingsMovement[]` with a separate movement count. Phase A records date, type, source, destination and positive amount for supported internal transfers.
- Current bucket balances are derived from the opening allocation plus valid movements. This keeps internal transfers auditable and allows monthly deposits, withdrawals and interest to be calculated from actual events.
- A single `savings.txt` store contains the target records and movement history in versioned, escaped, pipe-delimited UTF-8 rows. Schema version 2 records the target active state and supports legacy version 1 reads. The store writes a complete replacement through a temporary file before replacing the previous file.
- The savings module receives IDs through an injected allocator. The concrete prefix and shared `id_counters.txt` contract remain open until Khairul reviews `SHARED_ID_COUNTER_CONTRACT_DRAFT.md`.

### 3.2 Implementation phases

**Phase A — Savings-owned operations**

- Load the opening savings allocation and the savings file, or create the initial savings file after explicit confirmation.
- Create custom targets, change their goal amount and archive targets after confirmation. Any remaining target balance moves to Unallocated Savings as part of the same save.
- Transfer amounts between savings-owned buckets, including Unallocated Savings and Custom Saving Targets.
- Validate that a transfer has a positive amount, does not exceed its source balance, and conserves Total Actual Savings.
- Save all affected savings rows as one atomic file replacement; restore the in-memory state if saving fails.
- Calculate current bucket balances, target remaining amounts and achievement percentages.

**Phase B — Operations involving Available Balance**

- Transfer between Available Balance and any savings bucket.
- Custom-target and Emergency Savings withdrawals that return money to Available Balance.
- Recurring savings execution.

These operations update both savings data and Available Balance. They should wait for an approved shared transaction/recovery design that makes the multi-file update all-or-nothing.

**Phase C — Savings Interest and monthly advice**

- Record received interest in both the selected savings bucket and the Income transaction history.
- Calculate emergency-savings performance, monthly shortfalls and provisional targets from eligible monthly Net Expenses.
- Integrate with the approved transaction-role and Financial Summary contracts.

These operations depend on the same multi-file transaction design and on Refund/Savings Interest support in the transaction model.

## 4. Options considered

### Option A — One savings file containing target definitions and movement history (recommended)

**Pros:** One-file atomic replacement for savings-only changes; movements remain auditable; current balances and monthly totals can be recalculated from actual saved records; uses the required arrays and TXT format.

**Cons:** Balances must be calculated when loading or querying; the file grows as movements accumulate; Available Balance transfers still need a separate multi-file transaction design.

### Option B — Save current bucket balances separately from movement history

**Pros:** Current balances can be loaded directly, and the history can be queried separately.

**Cons:** Every operation must keep multiple files in sync; partial writes can make displayed balances disagree with history; recovery is harder.

## 5. Recommendation

Use Option A for savings-owned data. Treat the opening allocation as the initial balance source, and use saved movements as the source for subsequent changes. Keep Available Balance transfers, recurring execution and Savings Interest out of the first implementation phase until their cross-file persistence contracts are approved.

## 6. Deferred decisions for later phases

1. Khairul reviews the shared ID allocator contract and confirms the Savings Target ID prefix before connecting the concrete allocator. Phase A uses an injected ID supplier and does not define that shared schema.
2. The affected backend owners agree on the all-or-nothing write/recovery mechanism for Savings and Available Balance updates before Phase B.
3. Confirm that a confirmed Custom Target or Emergency Savings withdrawal transfers the withdrawn amount to Available Balance; Section 11.2 suggests this, but the withdrawal sections do not state the destination directly.
4. Confirm allowed target-name edits before implementing rename. Deletion behavior is approved: confirm the deletion, move any remaining target balance to Unallocated Savings, and retain the target ID and history as an archived record.
5. Confirm which months count as eligible when calculating the Emergency Savings target and consecutive shortfall before Phase C.

Phase A is approved for implementation. Its operations are limited to savings-owned state and internal savings transfers. The deferred decisions above block only the later phases that depend on them.

## 7. Review checklist

- [x] Amzar approves Phase A design scope.
- [ ] Khairul reviews the shared ID and multi-file transaction boundaries.
- [x] Decisions outside Phase A are explicitly deferred.
- [x] Document status reflects Amzar's Phase A approval.
- [x] Amzar approves target deletion with any remaining balance moved to Unallocated Savings and the ID retained in history.
