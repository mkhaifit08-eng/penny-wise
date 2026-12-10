# Feature 1 Savings and Available Balance Updates — Design Draft

| Metadata | Details |
|---|---|
| Project | Smart Student Budget Tracker |
| Owner | Amzar — Feature 1 |
| Status | DRAFT — requires Amzar and backend coordination review before implementation |
| Scope | Funded-target deletion destination, savings-to-cash transfers, recurring savings and Savings Interest persistence |

## 1. Purpose

This draft proposes how Feature 1 can keep savings and Available Balance consistent when one user action changes more than one persisted record or file. It does not approve new financial behaviour or replace the approved Feature 1 specification.

The immediate requirement is Section 9.4: when deleting a funded target, the user chooses whether its balance moves to Unallocated Savings or Available Balance. The current Phase A implementation supports the Unallocated Savings choice. The Available Balance choice, other savings-to-cash transfers, recurring savings and Savings Interest allocation need an agreed persistence boundary.

## 2. Requirements to preserve

- A transfer between Available Balance and Savings is an internal movement, not Income or Expense.
- Deleting a funded target requires the user to choose Unallocated Savings or Available Balance.
- A transfer must conserve Total Actual Balance and must not leave Available Balance or a savings bucket negative.
- Savings Interest is counted as Income only when actually received, and its selected destination receives the credited amount.
- Monthly recurring savings is executed at month end, transfers no more than the Available Balance, and does not carry an unpaid remainder forward.
- An operation affecting multiple records or files is all-or-nothing. After a failure or restart, the application must recover one consistent state before loading affected records.
- Existing target identities and audit history remain available after deletion.

## 3. Options

### Option A — Coordinated updates with a recovery journal

Keep the current domain files and add a shared persistence coordinator. Each service prepares complete replacement snapshots. The coordinator saves the originals as recovery copies, records a `PREPARED` journal entry, replaces each affected file, records `COMMITTED`, then removes temporary recovery data. Startup recovery runs before financial files load: a `PREPARED` operation restores the previous snapshots; a `COMMITTED` operation completes cleanup.

**Pros:** Preserves current transaction, savings and adjustment ownership; contains the change in a shared persistence layer; can support deletion to Available Balance, recurring transfers and Savings Interest.

**Cons:** Adds journal, backup and startup-recovery logic; every affected service must use the coordinator; recovery behaviour needs careful failure testing.

### Option B — One canonical financial-event file for cross-bucket movements

Persist each internal transfer or interest allocation once as a typed event. Account Book, Savings and Financial Summary derive their respective balances and totals from that event. The event record becomes the shared source for each affected calculation.

**Pros:** A cross-bucket operation writes one canonical event; avoids partial updates across current domain files; provides a single audit record for the movement.

**Cons:** Requires changes to Account Book, Savings and Financial Summary calculations; requires migration and duplicate-prevention rules; broadens the shared event contract and integration review.

### Option C — Record the cash side as a Financial Adjustment

Use the existing adjustment ledger for the Available Balance side and the savings movement file for the Savings side.

**Pros:** Reuses existing record types and validation for each balance.

**Cons:** A transfer is not a manual correction, so this would mislabel an ordinary internal movement as an adjustment. It also still requires an atomic update across files. Not recommended.

## 4. Recommendation

Prefer Option A for the next implementation stage. It keeps the current record ownership and formulas intact while satisfying the all-or-nothing persistence requirement. Internal transfers must still have a dedicated transfer record or an approved equivalent; they must not be represented as Income, Expense or Financial Adjustment.

Implement the coordinator first with failure-injection tests for failures before replacement, between replacements, during rollback and during restart recovery. Then add the Available Balance destination for funded-target deletion and the remaining savings operations through that boundary.

## 5. Decisions required before implementation

1. Khairul and affected backend owners review the coordinator ownership and recovery protocol because this boundary is shared across Feature 1 services and may affect integration.
2. Confirm whether Option A is accepted or request a revision. Option B remains an alternative if the backend team prefers a canonical event ledger.
3. Confirm the dedicated internal-transfer record shape and how Account Book displays it without classifying it as Income or Expense.
4. Confirm the transaction role, destination fields and edit/delete rules for Savings Interest so the transaction and savings allocation cannot diverge.
5. Confirm startup recovery ordering and how missing or corrupted recovery data is reported without silently overwriting user files.

## 6. Implementation boundary

Until the decisions above are reviewed, the existing savings-only Phase A operations can continue. Do not implement Available Balance transfers, the Available Balance deletion route, recurring execution or Savings Interest allocation through independent sequential file saves.

## 7. Review checklist

- [ ] Amzar reviews the proposed approach.
- [ ] Khairul coordinates review with affected backend owners.
- [ ] The recovery and transfer-record contracts are approved before implementation.
