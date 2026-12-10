# SSBT Core Programming Concepts Implementation Audit

**Date:** 2026-12-10
**Method:** Direct read-only inspection of `src/main/java/com/errorocc8/smartstudentbudgettracker/`. No Java files, configuration or Git state were modified. All snippets are copied verbatim from the cited files.

---

## 1. Executive Summary

All four WIX1002 requirements are implemented and verifiable in source, but **not uniformly**:

- **Arrays + integer counters:** all three features use plain arrays with a separate `int` count; F1 uses per-entity typed arrays with `Arrays.copyOf` growth, F2 uses one generic `Object[]` store per entity, and F3 additionally uses `System.arraycopy` in its assessment history store.
- **Custom exceptions:** F2 has the richest custom hierarchy (9 exceptions under one `BudgetPlannerException` base). F1 mostly throws standard `IllegalArgumentException`/`IOException` — a genuine limitation to disclose. F3 has two custom runtime exceptions plus a checked `PersistenceFormatException`.
- **File I/O:** all three features persist to UTF-8 TXT files. F1 uses temp-file + `ATOMIC_MOVE` writes with header validation on load. F2 adds schema headers and quarantine of corrupted files. F3 goes further with a CRC32C write-ahead journal — clearly distinct from the ordinary TXT stores.
- **Integrated workflow:** a complete, GUI-connected workflow exists for adding a transaction (F1) and for budget operations (F2): input → validation → exception → catch in the view → `Fx.showError` dialog → invalid data never persisted.

---

## 2. Audit A — Arrays and Integer Counters

**Important:** the three features use *different* array patterns. Do not claim one uniform mechanism.

### A1. Feature 1 — `TransactionStore` (typed array + count) — STRONGEST EXAMPLE

**Source:** `src/main/java/com/errorocc8/smartstudentbudgettracker/store/TransactionStore.java`

| Evidence | Code |
|---|---|
| Array declaration (line 11) | `private Transaction[] transactions = new Transaction[INITIAL_CAPACITY];` |
| Counter declaration (line 12) | `private int transactionCount;` |
| Insertion (lines 52–53) | `transactions[transactionCount] = transaction;` then `transactionCount++;` |
| Expansion (lines 98–101) | `private void ensureCapacity() { if (transactionCount == transactions.length) { transactions = Arrays.copyOf(transactions, transactions.length * 2); } }` |
| Removal (lines 78–81) | shift-left loop `for (int current = index; current < transactionCount - 1; current++)` then `transactions[--transactionCount] = null` — manual element shifting |

Why it demonstrates the requirement: a typed object array whose valid length is tracked by an independent integer, doubling capacity when full, with defensive copies returned via `Arrays.copyOf(transactions, transactionCount)` (line 24).

**Same pattern, different entity:** `store/CategoryStore.java:15–16` uses two parallel typed arrays:
```java
private Category[] incomeCategories  = new Category[INITIAL_CAPACITY];
private Category[] expenseCategories = new Category[INITIAL_CAPACITY];
```
(each with its own count field — a meaningful difference: F1 partitions by transaction type).

### A2. Feature 2 — generic `Object[]` store

**Source:** `src/main/java/com/errorocc8/smartstudentbudgettracker/budgetplanner/store/ObjectStore.java`

| Evidence | Code |
|---|---|
| Array declaration (line 14) | `private Object[] items = new Object[10];` |
| Counter (line 15) | `private int count = 0;` |
| Expansion (lines 63–64) | `private void grow() { Object[] bigger = new Object[items.length * 2]; ... }` |
| Typed snapshot (lines 71–72) | `T[] copy = (T[]) java.lang.reflect.Array.newInstance(sample.getClass().getComponentType(), count);` |

Difference from F1: F2 reuses **one generic store class** instantiated eight times (one per entity type: `BudgetCategoryStore`, `CategoryBudgetStore`, `IncomeAllocationStore`, …) instead of one hand-written store per entity. The 8 concrete stores in `budgetplanner/store/` are thin typed wrappers around this pattern. The reflective snapshot is above first-year level; present the `Object[]` + count + `grow()` core.

### A3. Feature 3 — `AssessmentHistoryStore` with `System.arraycopy`

**Source:** `src/main/java/com/errorocc8/smartstudentbudgettracker/advisor/storage/array/AssessmentHistoryStore.java`

| Evidence | Code |
|---|---|
| Declarations (lines 32–33) | `private FinancialAssessmentResult[] results;` `private int count;` |
| Append (lines 71–72) | `results[count] = result; count++;` |
| Growth via `System.arraycopy` (lines 98–99) | `FinancialAssessmentResult[] grown = new FinancialAssessmentResult[(int) candidate]; System.arraycopy(results, 0, grown, 0, count);` |
| Defensive copy (lines 130–131) | `FinancialAssessmentResult[] copy = new FinancialAssessmentResult[count]; System.arraycopy(results, 0, copy, 0, count);` |

Difference from F1/F2: this is the only store using `System.arraycopy` for growth **and** for defensive copies; F1's `TransactionStore` uses `Arrays.copyOf` and a manual shift-loop for removal.

### A4. Alternative patterns to distinguish (do not conflate with object storage)

- `String[]` bookkeeping arrays: `BudgetPlannerService.ChangeGroup.revisionIds` (BudgetPlannerService.java:137–149) grows a `String[]` with `System.arraycopy` — ID bookkeeping, not record storage.
- Primitive counters not paired with arrays: the shared `IdCounterManager` (`advisor/storage/id/IdCounterManager.java`) persists ID integers to `data/id_counters.txt` — ID generation, not record storage.
- `AppLauncher.localCounter` (AppLauncher.java:481–484) — an in-session `int` counter behind a `Supplier<String>` for F1 entities outside the shared registry.

---

## 3. Audit B — Custom Exceptions

### B1. Inventory of custom exception classes

| Feature | Class | Extends | Path |
|---|---|---|---|
| F2 | `BudgetPlannerException` | `RuntimeException` | budgetplanner/exception/BudgetPlannerException.java:9 |
| F2 | `ValidationException`, `CategoryNotFoundException`, `BudgetPeriodNotFoundException`, `BudgetPeriodClosedException`, `AllocationExceededException`, `MappingConflictException`, `CorruptedDataFileException`, `IdCounterUnavailableException`, `UnsupportedSchemaVersionException` | all `extends BudgetPlannerException` | budgetplanner/exception/*.java |
| F3 | `AdvisoryValidationException` | `IllegalArgumentException` | advisor/exception/AdvisoryValidationException.java:24 |
| F3 | `StateIntegrityException` | `IllegalStateException` | advisor/exception/StateIntegrityException.java:22 |
| F3 | `RejectedRequestLoggingException` | `RuntimeException` | advisor/exception/RejectedRequestLoggingException.java:11 |
| F3 | `PersistenceFormatException` | `Exception` (checked) | advisor/storage/codec/PersistenceFormatException.java:13 |
| Shared | `AIServiceException` | `Exception` (checked) | service/AIServiceException.java:6 |
| Shared | `AILoggingException` | `AIServiceException` | service/AILoggingException.java:12 |

**Honest limitation:** Feature 1 has **no custom exception classes of its own**. F1 services throw standard JDK exceptions: `TransactionValidator` throws `IllegalArgumentException` (TransactionValidator.java:22,35,39,48,53), `TransactionService.persistOrRollback` throws `IllegalStateException`, file stores throw `IOException`. Do not claim "custom exceptions across all features".

### B2. Strong end-to-end example 1 — F2 budget creation, GUI-connected

1. **Trigger:** user creates a budget for an amount that is null/negative, an inactive category, or a closed period.
2. **Throw:** `BudgetPlannerService.java:312–323`:
```java
throw new BudgetPeriodClosedException(periodId);          // line 312
throw new ValidationException("Cannot budget an inactive category.");   // line 320
throw new ValidationException("Budget amount cannot be null or negative."); // line 323
```
3. **Catch:** `frontend/BudgetView.java:318–326`:
```java
try {
    BudgetPeriod period = backend.budgetPlanner.createPeriod(month.toString());
    backend.budgetPlanner.activatePeriod(period.getId());
    app.refreshAll();
} catch (Exception failure) {
    Fx.showError("The budget could not be created: " + failure.getMessage(), failure);
}
```
(similar catch blocks at BudgetView.java:146, 325, 389–391, 424–426; the app-level save guard is `BudgetTrackerApp.java:428`).
4. **User-visible behaviour:** an error dialog with the exception's message (e.g. "Budget amount cannot be null or negative.").
5. **Persistence protection:** the exception propagates out of the service **before** the plan is saved; F2 saves only via `Backend.saveBudgetPlanner()` after successful operations, so the rejected change is never written to TXT.

### B3. Strong end-to-end example 2 — F1 add transaction, GUI-connected (standard exceptions + validation chain)

1. **Trigger:** user submits a transaction with a bad amount, future date, or inactive category.
2. **Throw:** `TransactionService.java:99/107` calls `TransactionValidator.validateNew(candidate, category, today)`; `TransactionValidator.java:48`:
```java
throw new IllegalArgumentException("Future-dated transactions are not allowed.");
```
3. **Catch:** `frontend/TransactionsView.java:354–358`:
```java
} catch (NumberFormatException bad) {
    Fx.showError("Please enter the amount as a number, e.g. 12.50.", bad);
} catch (Exception failure) {
    Fx.showError("The transaction was not saved: " + failure.getMessage(), failure);
}
```
4. **User-visible behaviour:** error dialog; the specific `NumberFormatException` arm shows a friendlier message — a two-level catch, worth showing.
5. **Persistence protection:** two layers — validation runs before the store is touched, and `persistOrRollback` (TransactionService.java:177–183) rolls back the in-memory store if the file write fails:
```java
private void persistOrRollback(Runnable rollback) {
    try { fileStore.save(transactionStore.getAll()); }
    catch (IOException ex) { rollback.run(); throw new IllegalStateException("Transaction could not be saved.", ex); }
}
```

### B4. Checked-exception example — AI integration (shared)

`AIHelper.java:61,85,99,109,122` throw the checked `AIServiceException` (e.g. `"The AI service returned HTTP status " + status + "."`); callers such as `AdvisoryGuidanceService` handle/convert it, and `AILoggingException extends AIServiceException` shows a two-level checked hierarchy.

### B5. Weak examples to avoid

- `IllegalArgumentException`/`IllegalStateException` throws across F1/F3 are standard-library exceptions — fine to mention as "validation throws", not as "custom exceptions".
- Some F3 persistence failures are converted to `IOException` with messages at `AppLauncher.java:423–427, 464–466` rather than shown in a dialog — startup warnings, not GUI feedback.

---

## 4. Audit C — File I/O and TXT Persistence

### C1. Three distinct persistence mechanisms — do not claim they are identical

**F1 — `TransactionFileStore` (plain TXT, atomic temp-then-move write):**
`store/TransactionFileStore.java`
- Read (lines 32–36): `Files.readString(file, StandardCharsets.UTF_8).split("\\R", -1)`, header check `"Transaction file header or schema version is invalid."`, per-line field-count validation.
- Decode (lines 51–60): `splitEscaped(line)` → `new Transaction(fields[0], LocalDate.parse(fields[1]), ..., new BigDecimal(fields[3]), TransactionType.valueOf(fields[4]), ...)`.
- Write (lines 77–81):
```java
Files.createDirectories(parent);
Files.writeString(temp, String.join(System.lineSeparator(), lines) + ..., StandardCharsets.UTF_8);
try { Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
catch (AtomicMoveNotSupportedException ex) { Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING); }
```
→ **atomic write with graceful fallback**, plus UTF-8 encoding and directory creation. An escaping scheme (`\N` for null, `splitEscaped`) prevents delimiter collisions.

**F2 — `TxtFile` (schema headers + corruption quarantine):**
`budgetplanner/persistence/TxtFile.java`
- Format: `#FORMAT=budgetplanner-txt` / `#SCHEMA_VERSION=` / `#ENTITY=` / `#FIELDS=` headers (lines 59–67); unknown `#FORMAT` throws `CorruptedDataFileException` (line ~63).
- Write: buffered writer to `tmp`, then `Files.move(tmp, path, ATOMIC_MOVE, REPLACE_EXISTING)` (lines 158, 182); `Files.createDirectories(parent)` (line 155).
- Recovery (lines 193–208): a corrupted file is **moved** (never deleted) to a recovery directory as `"<name>-<stamp>.corrupted"` and a recovery event log is appended:
```java
Path target = recoveryDir.resolve(path.getFileName() + "-" + stamp + ".corrupted");
Files.move(path, target, StandardCopyOption.ATOMIC_MOVE);
```

**F3 — `WriteAheadJournal` (advanced, clearly distinct):**
`advisor/storage/wal/WriteAheadJournal.java`
- Append-only journal with record framing `F3WAL|1|sequence|transactionID|recordType|payloadByteLength|CRC32C|payload` (class javadoc, lines 16–19).
- `CRC32C` checksum per record; torn/corrupted tail is preserved and the journal enters **read-only degraded mode** (no silent truncation). This is a write-ahead log, not an ordinary TXT rewrite — present it as an optional "advanced" bullet, not core evidence.

**Shared ID counters:** `IdCounterManager` persists allocation counters to `data/id_counters.txt` with a lock file (`AppLauncher.java:274–283`).

### C2. Complete persistence workflow (F1 transaction) — verified end to end

```
Transaction object (TransactionService.java:95–105)
  → transactionStore.add(transaction)               [in-memory array + count]
  → persistOrRollback(...) → fileStore.save(transactionStore.getAll())
  → TransactionFileStore.save(): escape fields → join lines → UTF-8
    Files.writeString(temp, ...)                    [encode + write]
  → Files.move(temp → transactions.txt, ATOMIC_MOVE) [durable replace]
  → on next startup: AppLauncher.boot → transactions.loadExisting()
  → TransactionFileStore.load(): readString UTF-8 → split lines
    → header + field-count checks → splitEscaped → valueOf/parse
    → new Transaction(...) reconstructed → transactionStore.add()
  → restored record (transactionCount incremented)
```
Decoding happens in `TransactionFileStore.load()` lines 51–60 (cited in §C1). Corruption of any line raises `IOException("Invalid transaction at line N")`, which `AppLauncher.loadOrInit` (AppLauncher.java:496–508) converts into a startup warning shown to the user instead of silent data loss.

---

## 5. Audit D — Integrated Error-Handling Workflow

**Best single workflow (GUI-connected, all stages): F2 "create budget"**

| Stage | Implementation | Evidence |
|---|---|---|
| User input | Month/category/amount form in `BudgetView` | frontend/BudgetView.java |
| Validation | `BudgetPlannerService` checks (period closed, inactive category, non-positive amount) | BudgetPlannerService.java:312–323 |
| Custom exception | `BudgetPeriodClosedException` / `ValidationException` (extends `BudgetPlannerException` extends `RuntimeException`) | budgetplanner/exception/*.java |
| Catch / handling | `catch (Exception failure)` in the view | BudgetView.java:325 |
| User feedback | `Fx.showError("The budget could not be created: " + failure.getMessage(), failure)` | BudgetView.java:326 |
| Persistence protection | Exception aborts before `saveBudgetPlanner()`; plan TXT untouched | AppLauncher.java:117–119, 428 |

**Second workflow (F1)**: add transaction — `TransactionValidator.validateNew` throws → two-arm `catch` in `TransactionsView.java:354–358` → `Fx.showError` → store untouched; plus `persistOrRollback` protecting against a failed file write (§B3).

**Missing connections (be explicit in the presentation):**
- F1's validation exceptions are *standard* `IllegalArgumentException`, not custom classes.
- Several error paths are handled internally without dialogs (e.g. startup warnings accumulated by `AppLauncher.loadOrInit`; F3 rejected-request logging via `RejectedRequestLogger`).
- `BudgetView`/`TransactionsView` catch broad `Exception` rather than the specific custom types — acceptable, but do not claim precise type-based GUI handling.

---

## 6. Evidence Tables

### Arrays & counters
| Class | Path | Array | Counter | Growth |
|---|---|---|---|---|
| `TransactionStore` | store/TransactionStore.java:11–12 | `Transaction[]` | `int transactionCount` | `Arrays.copyOf` ×2 (line 99) |
| `CategoryStore` | store/CategoryStore.java:15–16 | `Category[]` ×2 | per-array count | copy on insert |
| `ObjectStore<T>` | budgetplanner/store/ObjectStore.java:14–15 | `Object[]` | `int count` | `grow()` ×2 (line 64) |
| `AssessmentHistoryStore` | advisor/storage/array/AssessmentHistoryStore.java:32–33 | `FinancialAssessmentResult[]` | `int count` | `System.arraycopy` (line 99) |

### Custom exceptions
| Item | Evidence |
|---|---|
| F2 base class | `BudgetPlannerException extends RuntimeException` (BudgetPlannerException.java:9) |
| F2 subclass family | 9 subclasses, budgetplanner/exception/ |
| F2 throw sites | BudgetPlannerService.java:197,200,238,264,274,312,316,320,323,352 |
| F3 custom | `AdvisoryValidationException extends IllegalArgumentException`; `StateIntegrityException extends IllegalStateException` |
| Checked hierarchy | `AIServiceException extends Exception`; `AILoggingException extends AIServiceException` |
| GUI catch sites | TransactionsView.java:354–358; BudgetView.java:318–326; BudgetTrackerApp.java:428 |
| Persistence rollback | TransactionService.java:177–183 |

### File I/O
| Mechanism | Path | Key lines |
|---|---|---|
| F1 TXT store | store/TransactionFileStore.java | read 32–36; decode 51–60; atomic write 77–81 |
| F2 TXT framework | budgetplanner/persistence/TxtFile.java | headers 59–67; write 154–182; quarantine 193–208 |
| F3 WAL | advisor/storage/wal/WriteAheadJournal.java | framing + CRC32C (javadoc 16–19) |
| Startup load/upgrade | frontend/AppLauncher.java | loadOrInit 496–508; F2 repo wiring 417–429 |

---

## 7. Claims to Avoid in the Presentation

1. **"Every feature uses the same array storage pattern."** False — F1 uses hand-written typed stores, F2 one generic `Object[]` store, F3 adds `System.arraycopy`-based stores.
2. **"All validation failures throw custom exceptions."** False — F1 throws standard `IllegalArgumentException`/`IOException`; only F2 (and parts of F3) define custom classes.
3. **"Every file write is crash-safe."** F1/F2 writes are atomic temp-then-move *with a fallback* when `ATOMIC_MOVE` is unsupported (TransactionFileStore.java:80–81); F3's journal adds CRC checks. Ordinary "write the whole file" claims are fine; universal durability claims are not.
4. **"Every error is shown to the user."** Startup failures become warning strings (AppLauncher.java:496–508); F3 logs some rejections internally.
5. **"All records persist through one mechanism."** Three different mechanisms exist (plain store, schema-header store, WAL), plus a separate ID-counter file.
6. Do not claim F1 has custom exception classes — it does not.

---

## 8. Recommended Slide Content

Two slides are warranted (arrays/file-I/O and exceptions/workflow) if time allows; otherwise one slide using the items marked ★.

**Slide 1 — "Core Programming Implementation (1): Arrays & File I/O"**
- ★ Arrays + counters: `Transaction[] transactions` + `int transactionCount` — capacity doubles when full (`Arrays.copyOf`), insertion at `transactions[transactionCount++]`.
- Counter-typed arrays holding both `StandardCategory` and `CustomCategory` (`Category[]`) — links to the OOP slide.
- ★ TXT persistence: UTF-8 read/write with `Files.readString` / `Files.writeString`, temp file + `ATOMIC_MOVE`, header + field-count validation on load.
- Advanced (one bullet, optional): corrupted F2 files quarantined as `.corrupted`; F3 uses a CRC32C write-ahead journal.

**Slide 2 — "Core Programming Implementation (2): Exceptions & Integration"**
- ★ Custom exception hierarchy: `BudgetPlannerException` (RuntimeException) with 9 subclasses (`ValidationException`, `BudgetPeriodClosedException`, …).
- ★ End-to-end flow diagram: form input → `BudgetPlannerService` validation → `throw new ValidationException(...)` → `catch` in `BudgetView` → `Fx.showError` dialog → invalid data never saved.
- Persist-then-rollback guard: `persistOrRollback` reverts the in-memory array if the file write fails.

**Snippet shortlist (pick 3–5):**
1. `TransactionStore.java:11–12` — array + counter declaration.
2. `TransactionStore.java:98–101` — capacity doubling.
3. `TransactionFileStore.java:79–81` — UTF-8 write + atomic move.
4. `BudgetPlannerService.java:323` — `throw new ValidationException("Budget amount cannot be null or negative.");`
5. `TransactionsView.java:354–358` — two-level catch with `Fx.showError`.

**First-year-friendly explanations (for slide footnotes):**
- *Array + counter:* "the array is the warehouse; the int is the sign at the door saying how many boxes are really inside."
- *Doubling capacity:* "when the warehouse is full we build one twice as big next door and move everything."
- *Atomic write:* "we write a new file first, then swap it in — the real file is never half-written."
- *Custom exception:* "a mistake type with our own name, so the GUI can show our message, not Java's."

---

## 9. Presenter Script (~40 seconds)

> "Our data lives in plain arrays with a separate integer counter — for example `TransactionStore` keeps a `Transaction[]` and an `int` count; inserting is just `transactions[count++]`, and when the array is full we double its size with `Arrays.copyOf`. Everything is saved as UTF-8 text: we write a temporary file first, then atomically move it over the real one, so a crash can never leave a half-written file. For errors, Feature 2 defines its own exception family — `BudgetPlannerException` with nine subclasses like `ValidationException`. When a user enters, say, a negative budget, the service throws, the view catches it, and the user sees a clear error dialog — and because the exception fires before saving, invalid data never reaches the file. Same idea in transactions: if the file write ever fails, `persistOrRollback` undoes the change in memory."

---

## 10. Unresolved Findings and Limitations

1. **F1 custom exceptions:** none exist; the presentation must say "validation throws standard exceptions; Feature 2 defines custom classes."
2. **Generic vs typed stores:** F2's `ObjectStore` uses reflection (`Array.newInstance`) for typed snapshots — implemented, but not first-year presentable; show only the array/count/growth core.
3. **F3 WAL** is genuinely advanced (CRC32C, degraded mode); recommend one optional bullet, not core evidence.
4. GUI catches are broad (`catch (Exception)`), so the slide flow diagram should phrase the catch step as "view catches the failure" rather than "catches ValidationException specifically".
5. Line numbers cited reflect the source on 2026-12-10 and may shift with future edits.
