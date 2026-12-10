# FEATURE 2 RESPONSE — Shared ID Counter Contract (WP04-02 D-1)

| Metadata | Details |
|---|---|
| Project | Smart Student Budget Tracker |
| Document | Feature 2 Response to Shared ID Counter Contract Draft |
| Status | RESPONSE — input for Khairul's backend coordination |
| Prepared by | Fawwaz, Feature 2 Owner |
| Responds to | `SHARED_ID_COUNTER_CONTRACT_DRAFT.md` (Amzar, DRAFT) |
| Related | WP04-02 D-1 coordination message; Feature 2 backend (PR #23, merged) |

## 1. Position

**ACCEPTED WITH AMENDMENTS.** Feature 2 accepts a single shared `IdCounterManager`
as the sole allocator (point 1) and one shared `id_counters.txt` (point 2), with
the amendments below drawn from implementation experience: Feature 2 already
operates a counter component (`IdCounterRepository`) that survived four review
rounds, and the shared manager must preserve its correctness behaviours.

## 2. Feature 2's established ID formats (input for the prefix registry)

| Entity | Counter key | Prefix & format |
|---|---|---|
| Budget Category | `category_counter` | `F2CAT-000001` |
| Budget Period | `period_counter` | `F2PRD-000001` |
| Category Budget | `budget_counter` | `F2BUD-000001` |
| Income Allocation | `allocation_counter` | `F2ALC-000001` |
| Category Mapping | `mapping_counter` | `F2MAP-000001` |
| Budget Alert | `alert_counter` | `F2ALR-000001` |
| Revision | `revision_counter` | `F2REV-000001` |

Convention: `F2<ENTITY>-<6-digit zero-padded sequence>`. These are illustrative
of Feature 2's needs, not an approved project-wide convention; Feature 2 will
migrate to whatever prefixes the joint registry defines, provided migration is
monotonic (existing persisted IDs keep resolving).

Compatibility note on Amzar's draft (Section 4): Feature 1 proposes 4-digit
minimum width (`TXN-0001`); Feature 2 uses 6 digits (`F2CAT-000001`). Both are
compatible if the contract defines the width per prefix in the registry rather
than globally. Feature 2 requests the registry store per-prefix width.

## 3. Answers to the draft's review questions (Section 5)

1. **File header and row schema:** keep the approved budgetplanner-txt header
   block (`#FORMAT`, `#SCHEMA_VERSION`, `#ENTITY=id_counter`) and
   `counterName|lastValue|updatedAt` rows (UTF-8, pipe-delimited). Add a
   prefix registry (either as additional rows in this file or a sibling
   registry file — registry rows of the form `prefix|owner|width` proposed).
2. **Module ownership:** one shared `IdCounterManager` owned as a shared
   backend component under Khairul's coordination; all features call it and
   never write `id_counters.txt` directly (INTEGRATION_ARCHITECTURE §11.2).
3. **Prefix list:** Feature 1: `TXN`, `INC-CAT`, `EXP-CAT`. Feature 2: the seven
   prefixes in Section 2. Feature 3: to be declared by Khairul.
4. **Concurrency:** two synchronization layers are required, from reviewed
   implementation: a class-level JVM monitor (prevents
   `OverlappingFileLockException` between threads) plus an OS-level exclusive
   lock file (serialises separate instances), with **reload-before-increment**
   — the counter file is re-read inside the lock on every allocation.
   Allocating without reload caused duplicate-ID risk and was fixed in review.
5. **Multi-file participation:** allocation persists before returning (an
   allocated-but-unpersisted id must throw). A gap in the sequence after a
   failed allocation is acceptable and expected; **reuse is not**. Integration
   with the future Persistence Coordinator is out of scope for the counter
   itself; the counter must simply remain fail-closed.
6. **Missing/malformed/duplicate/lower-value rows:** fail closed at startup or
   allocation — corrupted rows, duplicate counter names, and rows lower than a
   previously observed value must all throw (`IdCounterUnavailable`-class
   error), with the existing file preserved byte-for-byte. The counter must
   never silently recover to an empty state (cannot safely allocate IDs).
7. **Reserve vs staged:** reserve immediately at allocation; do not stage.
   Feature 2's business rules treat an allocated id as consumed even if the
   owning record is later soft-deleted (ids are never reused, BR-33 lineage).
8. **Error reporting:** throw an `IdCounterUnavailable`-class exception; never
   log-and-continue; never report success without persisted increment.

## 4. Additional API amendment

Besides `allocateNextId(String prefix)`, Feature 2 requests a read-only
`latestValue(String counterName)` peek (no lock required) so features can
compare previously captured references against the current value for
stale-evidence detection (used by F2's `getLatestRevisionId` boundary method).

## 5. Constraints the shared implementation must preserve

- Stable, never-reused ids; monotonic across restart (SW-33,
  INTEGRATION_ARCHITECTURE §10.1).
- Only the manager writes the counter file.
- Two-layer concurrency safety (JVM monitor + file lock + reload-before-increment).
- Fail-closed on corruption/duplicates; fail-fast at startup.
- Provenance derivability: counter name and prefix map to the owning feature
  (Contracts §10.2).

## 6. Verification evidence available

Feature 2's counter implementation (the behaviours above) is covered by 9
counter/regression tests within the merged Feature 2 suite (PR #23): cross-JVM
instance uniqueness, 200-thread same-JVM uniqueness, duplicate-key fail-closed
(increasing and decreasing), corrupted-record fail-fast, restart monotonicity,
failed-allocation file preservation, and nested first-run path creation.
