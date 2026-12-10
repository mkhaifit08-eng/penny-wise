# PKG-04.4 — Native Platform Verification Report

**Status:** PARTIALLY COMPLETE — Windows native verification executed; macOS and Linux remain **PENDING NATIVE VERIFICATION**.
**Branch:** `pkg-04.3-user-data-directory` (pre-work verified; commit `a772a9a` present; working tree clean).
**No results are simulated, inferred, or labelled native where they are not.**

## 1. Native runner availability assessment

| Environment | Availability | Evidence |
|---|---|---|
| Windows 11 (build 26300), x64 | **AVAILABLE — used** | Execution host of this session (`MINGW64_NT-10.0-26300`) |
| macOS | **NOT AVAILABLE** | No GitHub Actions runners registered (`gh api .../actions/runners` → `total_count: 0`); no SSH targets configured (`ssh-add` agent unreachable, no identity files); no local macOS machine |
| Linux | **NOT AVAILABLE** | WSL not installed (`wsl.exe -l` → "not installed"); no native runner; GitHub-hosted runners exist but were **not** used (using them would require pushing the branch, which this work order forbids without authorization) |

Per the work order's explicit instruction ("If a native runner or machine is unavailable, report PENDING NATIVE VERIFICATION. Do not fabricate results"), macOS and Linux verification is **not claimed**.

## 2. Windows native verification (executed)

| Item | Result |
|---|---|
| OS | Windows 11, build 26300, x64 (MINGW64/MSYS environment for shell; JVM runs native Windows) |
| JDK | OpenJDK 25.0.5.1 LTS, Eclipse Adoptium (Temurin), `C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot` |
| Command | `mvn test` (full suite) |
| Outcome | **1128 tests, 0 failures, 0 errors** — exit code 0 |
| Covered gates | Root freeze/startup lifecycle; migration lock acquisition, timeout, contention (real `FileChannel.tryLock` semantics on NTFS); legacy migration incl. no-overwrite conflict abort; legacy preservation; `.persistence/` migration + `recover()` replay/rollback/idempotency at migrated root; AI log routing + sibling-lock coordination; F1/F2/F3/AI persistence regression (full suite) |
| Filesystem behaviour | NTFS: ATOMIC_MOVE supported (all tmp→move paths); `FileLock` exclusive and released on JVM exit; 8.3-path/CRLF handling verified incidentally by suite passing under MINGW64 shell |
| Real-directory probe | `LOCALAPPDATA=C:\Users\HP\AppData\Local` resolves; `%LOCALAPPDATA%\PennyWise` base construction verified in unit tests with temp dirs. The real user directory was deliberately **not** written to (no live `data/` write test against the actual user profile — this is the one Windows gate that remains a manual GUI-launch check) |

## 3. macOS verification — **PENDING NATIVE VERIFICATION**

Not executed. All macOS-specific behaviour (`~/Library/Application Support/Penny Wise/` with space, APFS `ATOMIC_MOVE`, BSD file locking) is implemented and unit-tested via simulated inputs only.

## 4. Linux verification — **PENDING NATIVE VERIFICATION**

Not executed. `XDG_DATA_HOME` precedence + `~/.local/share/penny-wise/` fallback implemented and unit-tested via simulated inputs only.

## 5. Platform-specific defects found

None on Windows. No macOS/Linux defect can be claimed either way without native execution.

## 6. Acceptance gates summary

| Gate | Windows | macOS | Linux |
|---|---|---|---|
| Default directory resolution | PASS (unit-level, real env var) | PENDING | PENDING |
| Space-containing path (macOS only) | n/a | PENDING | n/a |
| Root freeze + startup lifecycle | PASS | PENDING | PENDING |
| Migration lock + contention | PASS | PENDING | PENDING |
| Legacy migration + no-overwrite | PASS | PENDING | PENDING |
| `.persistence/` migration + recovery | PASS | PENDING | PENDING |
| AI log routing + locking | PASS | PENDING | PENDING |
| Persistence regression (full suite) | PASS (1128/1128) | PENDING | PENDING |
| GUI launch against real user dir | NOT TESTED (manual) | PENDING | PENDING |

**PKG-04.4 overall: BLOCKED on runner provisioning** (see PKG-05 Part B, §2 — the CI design provides the macOS/Linux runners that close this).

## 7. Recommended native verification procedure (for the runner)

Per runner: install Temurin 25 → clone/checkout `pkg-04.3-user-data-directory` → `mvn test` → record OS version, JDK distro, counts, and any `ATOMIC_MOVENotSupportedException` or `FileLock` anomalies → separately run one manual GUI launch and confirm `%LOCALAPPDATA%\PennyWise` / `~/Library/Application Support/Penny Wise` / `~/.local/share/penny-wise` creation with `data/ config/ logs/`.
