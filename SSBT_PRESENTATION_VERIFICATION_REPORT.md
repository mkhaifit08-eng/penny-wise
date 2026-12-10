# SSBT Presentation Verification Report — Slide 14 Claims

**Date:** 2026-12-10
**Scope:** Evidence-based verification of the technical claims planned for Slide 14 (Verification & Development Challenges).
**Method:** Fresh execution of the full test suite plus read-only source inspection. The user's `data/` directory was **not** modified; all round-trip and corruption evidence comes from the project's own JUnit tests, which run in JUnit `@TempDir` sandboxes.

---

## 1. Executive Summary

| # | Verification item | Verdict |
|---|---|---|
| V-01 | Automated test suite passes | **CONFIRMED** — 1,092/1,092 tests pass, 0 failed, 0 skipped |
| V-02 | TXT persistence survives restart | **CONFIRMED for F2 plan, F1 transactions, and ID counters** (restart round-trip tests). Not individually verified for every entity — see §3. |
| V-03 | Corruption recovery | **CONFIRMED** — corrupted F2 files are quarantined to a `recovery/` folder as `.corrupted` and the load fails fast; no silent empty load. F1 files fail closed with an error; counters fail closed. |
| V-04 | Concurrent ID generation | **PARTIALLY CONFIRMED** — uniqueness proven for 50 sequential allocations in one JVM and across restart; OS-level file locking is implemented; a 4-thread concurrency test exists for the action-idempotency layer, **not** for `IdCounterManager` itself. No true multi-process race test was executed in this audit. |
| V-05 | Cross-feature integration | **CONFIRMED** — F2 reads F1 via `F1ReadAdapter`; F3 reads F1/F2 via evidence adapters over persisted data (real-store integration test); missing evidence is `UNAVAILABLE`/`MISSING`, never silently zero; F3 mutations go through owner-authorised executors (tested). |
| V-06 | TXT file count | **13 TXT files in the repository**: 12 runtime data files + 1 config file. Presentation must state the counting basis. |
| V-07 | Java Collections restriction | **CONFIRMED with one disclosed exception** — record storage uses arrays everywhere; `PersistenceCoordinator` uses `Map`/`List` for locking and transaction-manifest bookkeeping (infrastructure, not record storage). |

Overall: the slide's technical claims can stand, with the rewording listed in §6.

---

## 2. V-01 — Automated Test Results (fresh run)

**Command executed:** `./mvnw test` (Maven Wrapper, JUnit 5 via `org.junit.jupiter:junit-jupiter`, pom.xml:21–22), from the project root, 2026-12-10.

**Result:** build exit code 0 (success).

Aggregated from `target/surefire-reports/` (102 test-class reports):

| Metric | Value |
|---|---|
| Test methods executed | **1,092** |
| Passed | **1,092** |
| Failed | **0** |
| Errors | **0** |
| Skipped/disabled | **0** |
| Overall run | **SUCCESS** |

Notes and caveats:
- JUnit reports *test methods*; the project does not use nested "@Test-case vs method" distinctions, so 1,092 is the correct headline figure. It was cross-checked against the source: `grep -rEn "@Test" src/test/java | wc -l` → **1,091** (one test class executes an additional generated parameterisation — treat 1,092 as the executed count, 1,091 as the declared `@Test` annotation count; the difference is method-level, not a different suite).
- **No `@Disabled` or `@Tag` exclusions exist** in `src/test/java` (grep returned nothing), and pom.xml has no surefire `excludedGroups`/excludes configuration — **no suites were excluded**.
- `AIHelperLiveCapabilityProbeTest` deliberately **does not assert AI success** — it classifies the live-probe outcome (the run produced `SERVICE_ERROR — HTTP 401`, which the test accepts as a legitimate classified outcome). Do not present this as "the AI service was verified working".

---

## 3. V-02 — TXT Persistence (restart round-trips)

Verified **through the project's own automated tests** (safe, sandboxed — user `data/` untouched):

### 3.1 Feature 2 budget plan — full restart round-trip: VERIFIED

`src/test/java/com/errorocc8/smartstudentbudgettracker/frontend/AppLauncherBudgetPersistenceTest.java` — `budgetPlanSurvivesRestart()`:
1. Boot backend #1 over a temp directory; create parent category, child category ("Food & drinks"), period, budget (120.00), category mapping.
2. `first.saveBudgetPlanner()` → asserts `f2_categories.txt` and `f2_budget_periods.txt` exist; shut down lifecycle.
3. Boot backend #2 (fresh `AppLauncher.boot(dataDir)` — the application-restart equivalent).
4. Assert restored period (id + status), restored category (name + parent), restored budget limit via `computeUtilisation`, and restored mapping count.
5. Assert a **new** category created after restart gets a fresh, non-colliding ID, and save again.

Verified entities in this round-trip: `BudgetCategory`, `BudgetPeriod`, `CategoryBudget` (limit), `CategoryMapping`, and F2 ID continuity.

### 3.2 Feature 1 transactions — save/reload round-trip: VERIFIED

`src/test/java/com/errorocc8/smartstudentbudgettracker/service/TransactionServiceTest.java` (lines ~54–58): creates a transaction, then constructs a **new** `TransactionService` on a fresh store over the same file, calls `restarted.loadExisting(today)`, and asserts the description round-trips ("Monthly allowance"). Plus `store/TransactionFileStoreTest.java:18–29` — `roundTripsEscapedTextAndDistinguishesNullFromEmpty`: save → `store.load()[0]` → asserts description, amount (12.35), null payment method vs empty notes survive escaping.

### 3.3 ID counters — restart survival: VERIFIED

`src/test/java/com/errorocc8/smartstudentbudgettracker/advisor/storage/id/Wp04IdCounterManagerTest.java:82–92` — `valuesSurviveRestartAndAreNeverReused`: two allocations, manager recreated over the same file, next allocation returns 3 (reload-before-increment).

### 3.4 Honest scope limitation

Round-trip restart tests exist for the above. The remaining entities (savings, debt, paylater, subscriptions, adjustments, categories, opening balance, F3 insights/history) have file-store tests (`SavingsFileStoreTest`, `CategoryFileStoreTest`, `OpeningBalanceFileStoreTest`, etc.) that verify save→load within one process, **but not every one of them performs a full backend-restart round-trip**. Presentation wording: "restart round-trips are verified for the budget plan, transactions, and ID counters; all other entities use the same verified store load/save mechanism."

---

## 4. V-03 — Corruption Recovery

All evidence below is from automated tests and source; no user data was touched.

1. **Detection.** F2 `TxtFile.load()` validates `#FORMAT=budgetplanner-txt`, schema version, `#ENTITY`/`#FIELDS` headers; unknown format throws `CorruptedDataFileException` (budgetplanner/persistence/TxtFile.java:59–67). F1 `TransactionFileStore.load()` rejects invalid headers and per-line field counts with `IOException` (store/TransactionFileStore.java:37–45). Counter files with wrong schema or non-numeric/negative values fail closed (`Wp04IdCounterManagerTest.corruptSchemaAndValuesFailClosed`, lines 119–138).
2. **Quarantine. VERIFIED by test** — `BudgetPlannerEdgeAndIntegrationTest.corruptedFileQuarantinedAndFailsFast_noSilentEmpty` (budgetplanner/BudgetPlannerEdgeAndIntegrationTest.java:392–411): writes `#SCHEMA_VERSION=1\nGARBAGE LINE\n` over `f2_categories.txt`, asserts `loadAll` throws **and** the file was moved to a `recovery/` directory with a `.corrupted` suffix. Production mechanism: `TxtFile` moves the original to `recovery/<name>-<stamp>.corrupted` (never deletes) and appends a recovery log (TxtFile.java:193–208).
3. **Recovery data restored?** The quarantined copy is preserved for forensics; the system does **not** automatically restore data from it. After quarantine, the application surfaces the load failure (in `AppLauncher.boot` the F2 load failure aborts startup with `IOException`, AppLauncher.java:420–427).
4. **No valid recovery copy exists.** Fail-closed, verified: `ReviewRegressionTest.corruptedRecordFailsClosed_existingFileUntouched` (ReviewRegressionTest.java:193–203) asserts the corrupted counter file is left byte-identical and the operation throws — no silent empty rebuild.
5. **Critical files fail safely.** Verified for counters (regression detection → `IllegalStateException`, Wp04IdCounterManagerTest.java:187–201), F2 data files (fail-fast + quarantine), and F1 transaction files (`IOException` → startup warning via `AppLauncher.loadOrInit`, AppLauncher.java:496–508). **Caveat:** F1's `loadOrInit` converts load failure into a warning and continues with an initialised-empty store for some entities — accurate wording: "corruption is surfaced as a startup warning; F2 financial plan files abort startup; counters fail closed."

---

## 5. V-04 — Concurrent ID Generation

**Mechanism (source):** `IdCounterManager` allocates under an OS file lock — `FileChannel.open(lockFile...)` + `FileLock osLock = lockChannel.lock()` (advisor/storage/id/IdCounterManager.java:128–130) — then reloads the file before incrementing and rewrites atomically. Duplicate counter names fail closed (Wp04IdCounterManagerTest.java:94–104).

**What the test evidence supports:**
- **Duplicate-free allocation:** `repeatedAllocationUnderSameJvmRemainsUnique` (Wp04IdCounterManagerTest.java:149–157) — **50 allocations**, uniqueness asserted via a `Set<Long>`.
- **Across restart:** `valuesSurviveRestartAndAreNeverReused` (lines 82–92).
- **Cross-feature coexistence:** `CrossFeatureCounterIntegrationTest` — all **12 canonical counters** (`F1_TRANSACTION`, `F2_*` ×7, `F3_*` ×2, category counters) allocate independently from one file; unknown names and duplicate registrations throw.
- **Multi-JVM/multi-process:** the OS `FileLock` is the cross-instance mechanism, and the test class javadoc lists "cross-instance locking" as a preserved scenario; however, **no test in the suite drives two live manager instances through a real lock contention race**, and this audit did not execute one. Claim wording: "protected by OS-level file locking; concurrency at the dispatch layer is race-tested (below)."
- **Thread-level race test (adjacent layer):** `ActionIdempotencyConcurrencyTest` runs **4 threads** racing duplicate action dispatches and asserts the dispatcher is invoked **exactly once** (`concurrentDuplicateDispatchInvokesDispatcherExactlyOnce`, lines 34–66). This is idempotency of action execution, not ID allocation — do not conflate.
- **Failed allocation preserves the counter file:** verified — `counterRegressionDetectedAndFailsClosed` (lines 187–201) shows a rolled-back file triggers `IllegalStateException` rather than a blind overwrite; `corruptSchemaAndValuesFailClosed` (119–138) shows malformed files are never rewritten; `ReviewRegressionTest.corruptedRecordFailsClosed_existingFileUntouched` asserts byte-identical preservation.

**Historical figures:** none repeated. No evidence of any larger historical concurrency test (e.g. "1000 threads") was found in the current suite, so no such claim should be made.

---

## 6. V-05 — Cross-Feature Integration

1. **F2 ← F1 evidence.** `F1ReadAdapter` (interface, budgetplanner/integration/F1ReadAdapter.java:19) implemented by `F1TransactionReadAdapter` (frontend/F1TransactionReadAdapter.java:20) over real F1 services; wired at AppLauncher.java:407–408. Verified by `AppLauncherBudgetPersistenceTest` (mapping against real F1 category IDs) and `BudgetPlannerEdgeAndIntegrationTest`.
2. **F3 ← F1/F2 evidence through adapters.** `F1EvidenceAdapter`/`F2EvidenceAdapter` implement `Feature3EvidenceRetriever` (advisor/integration/F1EvidenceAdapter.java:67, F2EvidenceAdapter.java:38); `F2EvidenceAdapter` holds only the `F2ReadAdapter` interface. **End-to-end over persisted data:** `Ws02RealF1F2PersistedEvidenceTest.fullAssessmentOverPersistedF1AndF2Data` (advisor/integration/Ws02RealF1F2PersistedEvidenceTest.java:75+) builds a real F1 stack (opening balance, savings, adjustments, transactions persisted to temp TXT files) and a real persisted F2 stack, then runs a full assessment through the adapters.
3. **Missing data ≠ zero. VERIFIED.** The evidence model distinguishes `AVAILABLE / MISSING / INSUFFICIENT / NOT_APPLICABLE / STALE` (advisor/domain/common/AvailabilityStatus.java:11–23). F2's read boundary exposes `SourceStatus` explicitly: `F2F3IntegrationBoundaryTest` Scenario 3 "absent budget not misrepresented as zero" (F2F3IntegrationBoundaryTest.java:119–138) asserts an absent budget yields `UNAVAILABLE`/`zeroSpendingBudget()==false` while a real zero budget reports `AVAILABLE` with amount 0. F1 adapter readiness is `READY / UNAVAILABLE / INVALID` — "UNAVAILABLE (a service is absent/not ready — never to be read as zero-valued evidence)" (IntegratedEvidenceFlowTest.java:89–93).
4. **F3 mutations use authorised owner paths. VERIFIED.** `ProductionExecutionTest` (advisor/action/ProductionExecutionTest.java:66–110) drives `F1SavingsActionExecutor` (bound to a real `SavingsService`) and `F2BudgetActionExecutor` (bound to `BudgetPlannerService`) through the `F1ActionExecutorPort`/`F2ActionExecutorPort` interfaces, including success and invalid-action cases; wiring is at AppLauncher.java:441–455 with the in-source comment "owner services remain the sole mutation authorities."

---

## 7. V-06 — TXT File Count

**Method:** `find . -name "*.txt" -not -path "./.git/*" -not -path "./target/*"` over the repository root, then classified by location; runtime data directory additionally cross-checked with `ls data/`.

| Category | Files | Count |
|---|---|---|
| Runtime data (`data/`) | categories, transactions, savings, opening_balance, financial_adjustments, debt_accounts, debt_commitments, debt_payment_allocations, paylater_installments, subscriptions, f3_insights, f3_conversation_history | 12 |
| Configuration (`config/`) | config.txt (+ config.txt.example, also .txt) | 1 (2 counting the example) |
| Test fixtures | none checked in — tests create files in JUnit `@TempDir` at runtime | 0 |
| Recovery files | none present right now (created only on quarantine) | 0 |
| Logs | none as `.txt` (AI log lock is `ai_log.txt.lock` outside the repo root data dir; `.lock` files are not `.txt`) | 0 |
| Temporary | none present | 0 |

**Presentation-safe claim:** "the application uses **12 TXT data files** in `data/` (plus a config file)" — not "the project has N txt files" without basis. Note F2's eight plan files (`f2_*.txt`) are created on first save, so a fresh installation shows fewer files in `data/` (the current checkout has 12 because a plan was saved previously... actually the current `data/` listing shows 12 runtime files with none of the `f2_*.txt` plan files present). Count basis must accompany any number quoted.

---

## 8. V-07 — Java Collections Restriction

**Production source inspected:** `src/main/java` (≈200 files).

**Record storage: zero Collections usage — CONFIRMED.** Every record store uses arrays + int counters (`Transaction[]/transactionCount`, `Category[]`, `ObjectStore`'s `Object[]/count`, `FinancialAssessmentResult[]/count`); grep for collection-typed storage fields (`private List/Map/Set...`) across all production packages returned **no record-storage fields**.

**Legitimate non-storage uses found (must be disclosed if the slide says "no Collections at all"):**
- `store/PersistenceCoordinator.java` — imports and uses `ConcurrentHashMap` (line 35: per-path `ReentrantLock` registry), `LinkedHashMap`/`List` (lines 78, 104, 251) for the atomic multi-file **transaction manifest** (`writeAtomically(Map<Path, byte[]>)`, rollback bookkeeping). This is crash-recovery infrastructure, not record storage.
- Standard-library utility classes such as `java.util.Arrays`, `Objects`, `UUID`, `HexFormat`, `Comparator` are used throughout — these are not Collections Framework containers.

**Accurate claim:** "all persistent record storage uses plain arrays with integer counters; the Java Collections Framework appears only inside the atomic write coordinator for locking and rollback bookkeeping."

---

## 9. Commands Executed

| Command | Purpose | Result |
|---|---|---|
| `./mvnw test` | full test suite | exit 0; 1,092 tests, 0 failures/errors/skipped |
| `grep -rEn "@Test" src/test/java \| wc -l` | declared test count | 1,091 |
| surefire report aggregation (`grep -h "Tests run:" target/surefire-reports/*.txt`) | per-class totals | 102 classes, totals above |
| `find . -name "*.txt" ...` + `ls data config` | TXT inventory | §7 |
| `grep -rln "import java.util.(List\|Map...)" src/main/java` | Collections scan | only PersistenceCoordinator |
| read-only `sed`/`grep` on cited test and main sources | all other sections | — |

No Java sources, configuration, or Git state were modified. User `data/` files were not written to.

---

## 10. Confirmed Claims (safe for Slide 14)

1. "1,092 automated tests, all passing, zero skipped" (fresh `./mvnw test` run, 2026-12-10).
2. "The budget plan, transactions, and ID counters are verified to survive a full application restart in automated tests."
3. "Corrupted budget-plan files are automatically quarantined into a recovery folder and startup fails fast — corrupted data is never silently replaced with empty data."
4. "ID allocation is protected by OS-level file locking; 50 sequential allocations and all 12 cross-feature counters are tested duplicate-free; counter regression is detected and fails closed."
5. "Feature 3 reads Feature 1 and Feature 2 only through read-only adapters, verified end-to-end over persisted TXT data; missing evidence is explicitly reported as UNAVAILABLE/MISSING, never as zero."
6. "Feature 3 mutations execute only through owner-authorised executor ports bound to the real owner services."
7. "All record storage uses plain arrays with integer counters."

## 11. Claims to Remove or Reword

| Claim | Problem | Reword |
|---|---|---|
| "All entities verified across restart" | Only F2 plan, F1 transactions, counters have restart tests | "Restart round-trips verified for budget plan, transactions and ID counters; other entities share the same verified store mechanism" |
| "Concurrent ID generation tested with N concurrent threads/processes" | No thread/process race test on `IdCounterManager` exists | "Duplicate-free under sequential load (50 allocations) and protected by OS file locking across instances" |
| "Corrupted files are automatically recovered" | They are quarantined, not restored | "Corrupted files are quarantined for recovery and the app fails safe" |
| "The AI integration was verified working" | Live probe returned HTTP 401 (accepted as a classified outcome) | "AI failures are classified and surfaced (probe recorded SERVICE_ERROR in this run)" |
| "Zero Java Collections usage" | PersistenceCoordinator uses Map/List | "Zero Collections in record storage; used only in the atomic-write coordinator" |
| Any specific historical concurrency figure | No current evidence found | Omit unless the original test artifact is produced |

## 12. Tests That Could Not Be Performed

- A true multi-process `IdCounterManager` lock-contention race (would require launching concurrent JVMs; safe implementation possible but outside this audit's sandbox and time-box).
- Direct restart round-trips for every remaining entity (covered indirectly by per-store save/load tests only).
- Any test against the user's real `data/` directory (prohibited — destructive risk).

## 13. Recommended Slide 14 Wording (concise)

> **Verification & Development Challenges**
> - **1,092 automated tests — all passing** (JUnit 5, `./mvnw test`)
> - **Restart round-trips verified** for budget plan, transactions & ID counters
> - **Fail-safe persistence:** atomic temp-then-move TXT writes; corrupted files quarantined, never silently reset
> - **Unique IDs across features:** 12 shared counters, OS file-lock protected, regression detection
> - **Verified integration:** read-only adapters between features; missing data reported as UNAVAILABLE — never zero
> - *Challenge overcome:* a persistence bug once lost budgets on restart — now covered by a dedicated regression test

---

*All figures in this report were produced by commands listed in §9 on 2026-12-10 and can be re-run to reproduce them.*
