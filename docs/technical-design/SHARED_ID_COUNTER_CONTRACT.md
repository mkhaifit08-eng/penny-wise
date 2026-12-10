# Shared ID Counter Contract — Draft for Khairul Review

| Metadata | Details |
|---|---|
| Project | Smart Student Budget Tracker |
| Status | DRAFT — for backend coordination; not an approved integration contract |
| Prepared by | Amzar, Feature 1 owner, with AI assistance |
| Scope | Shared allocation rules and the proposed Java service boundary |

## 1. Purpose

Propose a shared contract for allocating stable identifiers from the project-wide `id_counters.txt` resource. This draft requires Khairul's review and coordination before implementation depends on it. It does not assign implementation ownership or finalize the file schema.

## 2. Requirements from current project documents

- IDs are unique, stable, and never reused after deletion or deactivation.
- `id_counters.txt` is a shared system-level persistence resource.
- Each feature owns generation of its own record identities; shared conventions and backend-wide consistency are coordinated by Khairul.
- A failed persistent operation must not be reported as successful.
- The concrete counter schema and shared component interface remain technical-design decisions.

## 3. Proposed service boundary

Feature code requests an ID from one shared service and does not edit `id_counters.txt` directly.

Candidate operation, for discussion only:

```java
String allocateNextId(String prefix)
```

The service would validate the prefix, allocate the next value for that prefix, persist the updated counter, and return the formatted ID. A caller must not receive an ID as successfully allocated if the counter update fails.

Known Feature 1 prefixes are `TXN`, `INC-CAT`, and `EXP-CAT`. Khairul should confirm whether other project features need additional prefixes and establish the authoritative prefix registry.

## 4. Proposed identifier rules

- Transaction IDs use `TXN-0001` style formatting.
- Custom Income category IDs use `INC-CAT-0001` style formatting.
- Custom Expense category IDs use `EXP-CAT-0001` style formatting.
- Counters are independent per approved prefix.
- Deleting or archiving a record never decreases or resets its sequence.
- Fixed built-in category IDs do not consume a generated sequence.

Minimum sequence width is four digits; the design should define whether values expand naturally beyond `9999`.

## 5. Persistence and failure questions for review

The integration owners should agree on:

1. The file header and row schema for `id_counters.txt`.
2. Which module owns the shared service implementation and how feature modules call it.
3. The complete approved prefix list and ownership for each prefix.
4. Whether allocation is synchronized for concurrent callers, or explicitly single-threaded.
5. How counter updates participate in each feature's multi-file transaction and recovery process.
6. What happens when the file is missing, malformed, has duplicate prefixes, or contains a counter lower than an existing record ID.
7. Whether allocation reserves an ID immediately or can be staged and committed with the caller's record write.
8. Error reporting when allocation or persistence fails.

## 6. Recommendation

Use one shared service with independent per-prefix sequences and a small validated allocation API. Keep the counter file schema, ownership, synchronization, and commit/recovery semantics open until Khairul confirms the backend-wide contract with the affected feature owners.

## 7. Review status

- Amzar approves the Feature 1 need for `TXN`, `INC-CAT`, and `EXP-CAT` sequences through a shared service.
- Khairul review is required for the shared prefix registry, service interface, file schema, ownership, and update/recovery protocol.
- No shared service API or counter-file schema is approved by this draft.