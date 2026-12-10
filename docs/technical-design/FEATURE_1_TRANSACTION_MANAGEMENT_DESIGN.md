# Feature 1 Transaction Management — Technical Design Proposal

| Metadata | Details |
|---|---|
| Project | Smart Student Budget Tracker |
| Feature owner | Amzar — Feature 1 |
| Document version | v0.1 |
| Status | DRAFT — proposal for review |
| Scope | Initial Transaction Management design |

## 1. Purpose and status

This document proposes a first technical design for the Transaction Management foundation. It translates the approved Feature 1 functional rules into a candidate Java and TXT design. It is not an approved implementation contract. Class names, file schemas, array sizing and write-recovery details below remain proposals until Amzar and any affected owners approve them.

The first implementation slice should cover creating, viewing, editing and deleting ordinary Income and Expense transactions, including backend validation, category references, stable IDs and persistence. Refunds, Savings Interest, summaries, Account Book calculations, Quick-Add and cross-feature notifications should use this foundation but remain separate implementation slices with their own approved rules.

## 2. Authority and constraints

The design follows the current approved Feature 1 specification and project-wide rules:

- Java is authoritative for transaction validation, financial state and calculations.
- Transaction types are `INCOME` and `EXPENSE`. Refunds and Savings Interest are Income with separate roles and must not be treated as ordinary Income.
- Required fields are transaction ID, date, description, amount, type and category. Payment method and notes are optional.
- Amounts are positive, use `BigDecimal`, and are stored as MYR to two decimal places using the approved input-storage `HALF_UP` rounding. Values must not be constructed from `double`.
- Dates use ISO `YYYY-MM-DD`; historical and current dates are allowed, future dates are rejected by the backend.
- IDs use the `TXN-0001` format, remain stable on edit, are never reused after deletion, and the next-ID counter is persisted independently of the number of stored transactions.
- Object storage uses plain Java arrays with separate integer counters. Java Collections are not used as object storage.
- Persistent records use UTF-8 TXT files and must reload after restart. Shared project conventions require headers, a schema version, an entity type, pipe-delimited records, escaping, explicit null/empty distinction and rejection of unsupported schema versions.
- Multi-record or multi-file operations must be all-or-nothing. Corrupt data must not be silently overwritten.
- Transaction deletion requires user confirmation. The backend still validates all changes. General transaction edits/deletions do not require an audit log under the current specification.

## 3. Proposed logical design

These are responsibility labels, not approved Java class names or method signatures.

| Responsibility | Proposed behaviour |
|---|---|
| Transaction record | Holds the transaction fields and any approved special-role reference data. IDs and category references remain stable. |
| Transaction service | Validates requests and coordinates add, edit and delete operations. It is the backend entry point for the transaction use cases. |
| Transaction store | Keeps transaction objects in a plain array and tracks the number of occupied entries with a separate integer counter. It supports lookup by transaction ID. |
| Category service/store | Keeps Income and Expense categories in separate plain arrays, each with its own integer count. Supplies compatible standard and custom categories. Used custom categories are archived/deactivated instead of destructively deleted. |
| Category model | Uses a shared category base type with standard and custom category variants, since built-in categories cannot be deleted while custom categories can be archived and reactivated. |
| Shared ID counter service | Manages separate next-ID sequences for `TXN`, `INC-CAT` and `EXP-CAT` in `id_counters.txt`. Feature code requests an ID through this shared service instead of editing the shared file directly. Khairul coordinates its cross-feature contract. |
| TXT persistence component | Loads and saves transaction records and the shared ID counter, validates file headers and records, and reports recoverable or invalid data explicitly. |

The selected package is `com.errorocc8.smartsttudentbudgettracker.model`. `Transaction` is immutable and represents ordinary `STANDARD` Income/Expense records. `Category` is an abstract base type with `StandardCategory` and `CustomCategory` variants; this inheritance reflects their different lifecycle rules. The transaction store should expose validated records to other features through approved interfaces; other features must not edit the transaction TXT file directly.

### 3.1 Implemented foundation in the local working tree

The initial domain/storage layer is implemented under `src/main/java/com/errorocc8/smartsttudentbudgettracker/`:

- `model/Transaction` is immutable, rounds `BigDecimal` amounts to two places with `HALF_UP`, rejects non-positive stored amounts, and sets the initial role to `STANDARD`.
- `model/Category` has `StandardCategory` and `CustomCategory` subclasses to represent their different lifecycle rules.
- `store/TransactionStore` uses a 100-slot plain array, a separate count, and doubles the array when it fills. It supports lookup, add, replace-with-stable-ID, and low-level removal.
- `store/CategoryStore` uses separate 100-slot Income and Expense arrays with separate counts, seeds the fixed built-in categories, and supports custom category add/archive/reactivation/rename with name uniqueness.
- `service/TransactionValidator` checks date, category type and status, and keeps Savings Interest out of the ordinary Income flow.
- `service/TransactionService` coordinates validated add/edit/delete, requires delete confirmation, and can load/save through the injected `TransactionFileStore`.
- `service/CategoryService` coordinates custom category add/rename/archive and `CategoryFileStore` persistence.
- `store/TransactionFileStore` and `store/CategoryFileStore` implement the provisional TXT header, escaping, null-marker and atomic-replacement format; missing files require explicit initialization confirmation.

The shared ID counter service and cross-file journal recovery remain integration handoff items for Khairul. The services accept injected ID suppliers and keep the shared counter file outside Feature 1 code. The current deletion-confirmation flag is a backend guard; connecting it to the eventual GUI remains outside this slice.

## 4. Transaction record proposal

| Field | Proposed representation | Rule |
|---|---|---|
| Transaction ID | Text | System generated; `TXN-` plus a zero-padded sequential number. |
| Date | `LocalDate` in memory; ISO text in storage | Required; not later than the current date. |
| Description | Text | Required; blank-only input is invalid. |
| Amount | `BigDecimal` in memory; canonical two-decimal text in storage | Required; greater than zero; rounded using `HALF_UP` at input-storage. |
| Type | A constrained value representing `INCOME` or `EXPENSE` | Required; drives category validation. |
| Category reference | Stable category ID | Required; category must exist, be active, and match the transaction type. |
| Payment method | Optional constrained value | Descriptive only; blank and “Prefer Not to Say” remain distinct. |
| Notes | Optional text | Empty and null are distinct in persistence. |
| Transaction role | Constrained value | Required on every transaction. Ordinary Income and Expense use `STANDARD`; Refund and Savings Interest roles are reserved for their later implementation slices. |
| Related record references | Optional stable IDs | Used only where an approved special transaction role requires them; never inferred from description text. |

Editing preserves the ID. Deletion removes the record from the active transaction set but must not lower or rewind the next-ID counter. Use a plain `Transaction[]` that starts with 100 slots and doubles when full, alongside a separate integer count. Amzar approved this policy on 2026-12-02.

### 4.1 Category design decision

Amzar approved on 2026-12-02 that Income and Expense categories use separate plain Java arrays, each with its own integer count. Every category has a stable ID, name, standard/custom status and active/archive status. A transaction stores the category ID, not only the displayed name. Built-in categories use permanent descriptive fixed IDs, such as `STD-INCOME-ALLOWANCE` and `STD-EXPENSE-FOOD`. Amzar approved this ID format on 2026-12-02. Built-in IDs stay fixed if their displayed category name changes. The built-in IDs are: `STD-INCOME-ALLOWANCE`, `STD-INCOME-SCHOLARSHIP`, `STD-INCOME-PART-TIME-JOB`, `STD-INCOME-FREELANCE`, `STD-INCOME-BUSINESS`, `STD-INCOME-GIFT`, `STD-INCOME-SAVINGS-INTEREST`, `STD-INCOME-OTHER`, `STD-EXPENSE-FOOD-BEVERAGES`, `STD-EXPENSE-TRANSPORTATION`, `STD-EXPENSE-EDUCATION`, `STD-EXPENSE-ACCOMMODATION`, `STD-EXPENSE-UTILITIES`, `STD-EXPENSE-HEALTHCARE`, `STD-EXPENSE-ENTERTAINMENT`, `STD-EXPENSE-SHOPPING`, `STD-EXPENSE-PERSONAL-CARE`, and `STD-EXPENSE-OTHER`. Custom Income categories use an `INC-CAT-0001` sequence and custom Expense categories use an `EXP-CAT-0001` sequence, with separate counters in the shared `id_counters.txt`. Only custom categories are stored together in one `categories.txt` file with an explicit transaction type field, then loaded into their respective arrays. Built-in categories are recreated from the fixed code-defined list at startup. The exact counter-file schema and category row/header schema remain open; the shared counter design must be coordinated with Khairul.

The initial transaction slice creates only `STANDARD` records. The model includes a role field so later Refund and Savings Interest work can be represented distinctly; their required links, source details and allocation details will be added only with those slices.

## 5. Proposed operation flow

### 5.1 Add

1. Receive a transaction request from the application layer.
2. Validate required fields, amount, date, type, category and any role-specific rules.
3. Request the next `TXN` ID from the shared ID counter service; the sequence must never reuse a previously allocated ID.
4. Prepare the new transaction and the updated transaction/counter persistence state.
5. Persist the operation using the approved all-or-nothing write procedure.
6. Only after persistence succeeds, expose the new transaction as saved and notify the owning feature logic that the source record changed.

If validation or persistence fails, do not report success or leave a partial transaction/counter update.

### 5.2 Edit

1. Find the transaction by ID; reject an unknown ID.
2. Validate the complete proposed replacement, including constraints from linked records.
3. Preserve the existing ID.
4. Persist the change all-or-nothing; publish the updated record only after successful persistence.
5. Recalculate affected Feature 1 values and notify dependent feature owners through approved contracts. A downstream failure must not undo a successfully persisted Feature 1 source edit.

### 5.3 Delete

1. The application obtains user confirmation before requesting deletion.
2. The backend finds the record and checks linked-record restrictions, including Refund links.
3. Persist deletion and any related state atomically; do not reuse the deleted ID.
4. Recalculate affected Feature 1 values and notify dependent feature owners through approved contracts.

## 6. Proposed persistence boundary

The candidate files are `transactions.txt` for Feature 1 transaction records, `categories.txt` for custom category records, and the project-wide `id_counters.txt` for next-ID counters. The project should use one shared ID counter service with separate per-prefix sequences for `TXN`, `INC-CAT` and `EXP-CAT`; feature code should not edit `id_counters.txt` directly. The transaction and category file names are proposals and must be checked against the current shared file inventory before implementation.

Each TXT file should follow the project header convention and identify its format, schema version and entity type. Transaction rows should be UTF-8, one record per line, pipe-delimited, and escaped according to the approved serialization convention. Loading must validate the header, supported schema version, field count, enums, IDs, dates, amounts and category references before making records available.

On startup, valid records are loaded into arrays with separate counters. If a file is missing or invalid, use the approved backup/recovery process; preserve corrupted files, report failure, and ask before creating a new empty file. Do not silently interpret missing data as zero or as an empty valid history.

For the local Feature 1 draft, Amzar approved UTF-8 text, a header with file/schema/entity identity, pipe-delimited records, escaped special characters, and a distinct null marker (2026-12-02). Khairul may align this provisional format with shared conventions during integration. The exact header, field order, escaping/null markers and backup naming are not established by this proposal. Amzar approved a journal-and-backup approach for Feature 1 operations that update both transaction data and the shared ID counter (2026-12-02), subject to Khairul's review of the shared counter boundary. Candidate recovery flow: write staged files, preserve backups, record a prepared operation in a journal, replace the target files, mark the operation committed, and clean up. On restart, an incomplete prepared operation restores the backups before data is loaded. The exact journal schema and recovery steps must be agreed with the owners of the shared ID-counter file and persistence service before code relies on them.

## 7. Validation responsibilities

The Java backend must independently enforce at least:

- Required ID, date, description, amount, type and category values.
- A valid `INCOME`/`EXPENSE` type and a category compatible with that type.
- Positive amount and approved two-decimal `HALF_UP` storage rounding.
- ISO date validity and rejection of future dates.
- Unique ID allocation and preservation of the ID on edit.
- Stable category references; standard categories cannot be removed, and used custom categories cannot be destructively deleted.
- Special-role constraints for Refund and Savings Interest when those slices are implemented.
- Linked-record restrictions before edits/deletes.
- No successful result if source persistence fails.

Frontend checks may improve usability but do not replace backend validation.

## 8. Open decisions for review

The functional rules do not settle these implementation details. Keep them open until approved:

1. **Array capacity — RESOLVED:** Amzar approved a plain `Transaction[]` starting with 100 slots and doubling when full, with a separate integer count (2026-12-02).
2. **Category reference design — PARTIALLY RESOLVED:** Amzar approved separate Income and Expense arrays with separate counts, stable category IDs, standard/custom and active/archive status, transaction references by category ID, fixed IDs for built-in categories, separate `INC-CAT-0001` and `EXP-CAT-0001` sequences for custom categories, and one `categories.txt` file with an explicit type field (2026-12-02). The descriptive fixed-ID format is resolved; the shared counter-file schema and category row/header schema remain open.
3. **Shared ID counter contract — PARTIALLY RESOLVED:** Amzar approved a shared ID counter service with separate `TXN`, `INC-CAT` and `EXP-CAT` sequences; Feature 1 code requests IDs and does not edit `id_counters.txt` directly (2026-12-02). Khairul must coordinate the cross-feature service contract. The exact file schema and update protocol remain open.
4. **Atomic persistence — PARTIALLY RESOLVED:** Amzar approved a journal-and-backup approach for updating `transactions.txt` with `id_counters.txt` (2026-12-02), pending Khairul's review of the shared counter boundary. Exact staged-write steps, journal schema, recovery rules and backup naming remain open.
5. **Transaction roles — PARTIALLY RESOLVED:** The base transaction has an explicit role; the initial slice creates `STANDARD` transactions only. Refund and Savings Interest role values and their required references remain for their later feature slices.
6. **Change notifications:** the approved Feature 1 interface/event shape for dependent recalculation, with Feature 2 and Feature 3 owners.
7. **File names and serialization details:** confirm the project-wide inventory, header format, escaping rules and null marker before writing files.

No unresolved choice in this section should be silently converted into an approved API, schema or business rule.

## 9. Proposed first implementation boundary

After the open decisions required for the first slice are reviewed, implement ordinary Income/Expense add, lookup/list, edit and delete with backend validation, category references, ID allocation and TXT reload. Keep Refunds, Savings Interest allocation, Quick-Add, summaries, Account Book, GUI work and dependent-feature integration outside that first slice unless separately scheduled with their owners.

Acceptance evidence should later cover valid and invalid adds, amount rounding and boundaries, future dates, stable and non-reused IDs, edit/delete rules, category status/type checks, save-and-reload, corrupted/unsupported files, and persistence failure without partial state. Tests are not included in this draft and have not been run.

## 10. Review and approval

This proposal should be reviewed by Amzar as Feature 1 owner. Decisions affecting the shared ID counter or cross-feature notifications require coordination with Khairul and/or the other affected feature owner. Once reviewed, update this document to record the approved choices before implementation depends on them.
