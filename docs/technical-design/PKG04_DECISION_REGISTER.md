# PKG-04 — Decision & Assumption Register

**Status after PKG-04.3 implementation.** This register reflects actual
implemented behaviour, distinguished from owner-approved decisions,
test-verified behaviour, and items still pending.

## 1. Approved owner decisions (binding)

| ID | Decision | Source |
|---|---|---|
| PKG-DEC-01 | Application data relocates to the OS-standard user data directory: Windows `%LOCALAPPDATA%\PennyWise\`, macOS `~/Library/Application Support/Penny Wise/` (space intentional), Linux `$XDG_DATA_HOME/penny-wise/` falling back to `~/.local/share/penny-wise/`. Structure: `data/`, `config/`, `logs/`. | PKG-04.2 Rev 3, owner work order §2.1 |
| Root precedence | `ssbt.home` system property → `SSBT_HOME` env var → OS default. Overrides suppress legacy migration. | Work order §2.2 |
| Migration behaviour | Freeze-once root elected before `AppLauncher.main()`; no mixed roots; `FileChannel.tryLock()` polled every 250 ms with a 30 s deadline; interruption-safe; lock file never deleted; destination files never overwritten; legacy tree never deleted/modified; secrets never logged; unsafe concurrent startup refused. | Work order §2.3 |
| SharedCounterMigrator policy | Relative scan-target paths resolve beside the counter file; absolute paths inside the data root accepted; absolute paths outside or traversal rejected; journal format unchanged. | Work order §2.4 |

## 2. Implemented behaviour (this branch, `pkg-04.3-user-data-directory`)

| Item | Implementation |
|---|---|
| Root resolution | `service/AppPaths` freeze-once holder. Accessors fail fast with `IllegalStateException` before freeze. `defaultUserDataBase()` implements the three-OS chain; `legacyAppRoot()` retains the PKG-04.1 walk-up for migration preflight. `logs(String)` added; `root(String)` deprecated with original semantics. |
| Phase 0 | `SmartStudentBudgetTracker.main` calls `BootstrapRootSelector.electAndFreeze()` before `AppLauncher.main`. `BootstrapFailure` exits with code 2 and no persistence construction. |
| Eager static removal | `AppLauncher.DATA_DIR`, `AIHelper.DEFAULT_CONFIG_PATH/DEFAULT_LOG_PATH`, `RetentionPurgeService.DEFAULT_AI_LOG_PATH`, `ConversationHistoryStore.DEFAULT_HISTORY_PATH`, `RejectedRequestLogger.DEFAULT_LOG_PATH`, `GoalFileStore.DEFAULT_GOALS_PATH`, `InsightPersistenceService.DEFAULT_INSIGHTS_PATH`, `ActionPlanFileStore.DEFAULT_ACTION_PLANS_PATH`, `Appearance.FILE`, and `AssessmentPersistenceStartupService.DEFAULT_*_FILE` all converted to lazy accessors (B-01 verified hazard: class-load order). |
| Migration engine | `bootstrap/LegacyMigrationService`: F-02 payload classification (fresh / config-only / log-only / full), F-06 no-overwrite conflict rule, F-07 inventory (records, journals incl. `.persistence/`, recovery metadata, locks recreated empty, temp skipped, migration metadata copied, unknown preserved), SHA-256 manifest + verification before COMPLETED. |
| Migration lock | `bootstrap/MigrationLock`: `tryLock()` polling, 250 ms interval, 30 s deadline, interruption-safe, non-deleting, same-JVM overlap polls to deadline (fail closed). |
| AI log routing | `AIHelper` and `RetentionPurgeService` both resolve `logs/ai_log.txt`; `AILogFileLock` sibling-lock coordination unchanged (single change-set, work order §4). |
| Counter path policy | `SharedCounterMigrator.resolveEntityScanPath` implements the B-06 four-case rule at both former `Path.of(parts[2])` sites. |

## 3. Test-verified behaviour

Verified by `mvn test` on this branch: **1126 tests, 0 failures, 0 errors**
(includes 34 new PKG-04.3 tests):

- Freeze-once contract, pre-freeze fail-fast, second-freeze refusal
  (`AppPathsFreezeAndMigrationLockTest`).
- MigrationLock acquisition/timeout/interruption/non-deletion/contention.
- Migration: fresh NOT_NEEDED, config-only and log-only detection, full copy
  (data + config + AI log), lock recreation empty, manifest without secrets,
  legacy preservation, conflict abort without overwrite, temp skip, resume on
  hash-match, idempotent re-run (`LegacyMigrationServiceTest`,
  `ConcurrentStartupGuardTest`).
- B-06 four-case path policy (`SharedCounterMigratorPathPolicyTest`).
- AI dual-writer co-location on `logs/ai_log.txt` with sibling lock
  (`AiLogRoutingTest`).

## 4. Platform verification status

**PKG-04.4 (2026-12-10, FINAL):** native verification COMPLETE on all three platforms via the R-02-authorized CI workflow (run 48543494884, commit `a4eeaac`): Windows/macOS/Linux each **1128 tests, 0 failures** on Temurin 25.0.5.1 — see `PKG044_NATIVE_VERIFICATION_REPORT.md` and `evidence-pkg044-*.md`. Two POSIX defects found and fixed (`a4eeaac`): WAL non-normalized lock path (production) and Windows-only test failure-injection (test). The GUI-launch gate belongs to PKG-05 acceptance (P-03).

| Platform | Status |
|---|---|
| Windows 11 (JDK 25, Adoptium) | **PASS** — full suite executed natively on this machine. `%LOCALAPPDATA%\PennyWise` resolution logic unit-tested with temp dirs; real `LOCALAPPDATA` write not exercised by tests (real user directory deliberately untouched). |
| macOS | **PENDING NATIVE VERIFICATION** — resolution logic implemented and unit-tested via simulated inputs; spaced path `Penny Wise` covered in unit tests only. |
| Linux | **PENDING NATIVE VERIFICATION** — `XDG_DATA_HOME` handling implemented and unit-tested via simulated inputs; native fork/lock behaviour not exercised. |

## 5. Remaining assumptions and limitations

| ID | Item | Status |
|---|---|---|
| PKG-ASSUME-04 | `.persistence/` is copied wholesale so `recover()` replays at the new root. **VERIFIED** by `store/PersistenceRecoveryAtMigratedRootTest` (2 scenarios, Windows/JDK 25): genuine PREPARED and COMMITTED pending operations prepared via the real coordinator failure hooks, migrated by the real `LegacyMigrationService` under the legacy coordinator lock, then recovered at the destination with a fresh coordinator — replay/rollback correct, operation journals cleaned up, second recovery idempotent, legacy tree untouched throughout. Manifest records `.persistence` entries; no production change was required. Platform distinction: verified on Windows natively; macOS/Linux remain PENDING NATIVE VERIFICATION. | VERIFIED (2026-12-10) |
| PKG-ASSUME-06 | Quiescence probe cannot *prove* no legacy F1 writer exists (per-operation lock holding); verification backstop (post-copy hash) is the compensating control. | Accepted risk |
| F1 writer exclusion | No protocol exists for F1 stores; migration relies on the precondition "close other instances" + verification backstop (approved B-03). | Documented precondition |
| Network drives | `FileLock` semantics on SMB/NFS destinations are unreliable; out of scope. | Known limitation |
| macOS/AV interference | Antivirus/indexer may transiently hold destination files during copy; copy uses sibling temp + ATOMIC_MOVE, failures surface as FAILED (fail closed, retryable). | Known limitation |

## 6. Rationale notes

- The macOS directory name contains a space by explicit owner decision; do
  not normalize it.
- `AppPaths.root(String)` is deprecated but keeps application-root semantics;
  AI-log callers were moved to `AppPaths.logs(String)` explicitly (F-05).
- Same-JVM re-entrant migration-lock acquisition polls to the deadline and
  fails closed rather than granting a duplicate lock (verified JVM semantics:
  `tryLock()` throws `OverlappingFileLockException` for same-JVM overlap;
  cross-process contention returns null and polls normally).
