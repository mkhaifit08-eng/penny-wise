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

## 2. Native verification results — ALL PLATFORMS PASS (CI run 48543494884)

Executed via the R-02-authorized GitHub Actions workflow (`.github/workflows/pkg-044-verify-and-package.yml`, `workflow_dispatch` only) on merged `main` at fix commit `a4eeaac`.

| Platform | Runner | OS identity | JDK | `mvn test` | Conclusion |
|---|---|---|---|---|---|
| Windows | `windows-latest` | Windows Server 2025 x64 | Temurin 25.0.5.1 | **1128 tests, 0 failures, 0 errors** | **PASS** |
| macOS | `macos-15` | Darwin 24.6.0 (VMAPPLE arm64) | Temurin 25.0.5.1 | **1128 tests, 0 failures, 0 errors** | **PASS** |
| Linux | `ubuntu-24.04` | Ubuntu 24.04 x64 | Temurin 25.0.5.1 | **1128 tests, 0 failures, 0 errors** | **PASS** |

Evidence artifacts (`verification-windows/macos/linux`) contain Surefire reports, `uname` output, JDK identity, and the mvn outcome; copies of `platform-evidence.md` are preserved in this directory as `evidence-pkg044-{windows,macos,linux}.md`.
Run URLs: windows `.../job/149141432632`, macos `.../job/149141432140`, linux `.../job/149141432421` (run 48543494884).

### 2.1 Native defects found and fixed (initial run 48541467779: WIN PASS, macOS/Linux FAIL)

1. **`WriteAheadJournal` non-normalized lock path (genuine production defect, macOS+Linux).** A lock path containing `..` opened fine on Windows but raced directory creation on POSIX: `FileChannel.open(CREATE)` at the lock channel raised `NoSuchFileException` under concurrent append, failing WAL writes. Fix (`a4eeaac`): constructor canonicalizes both paths (`toAbsolutePath().normalize()`) — lock identity preserved, POSIX-safe.
2. **`Wp04CorrectiveVerificationTest` Windows-only failure injection (test defect).** `File.setWritable(false)` does not block the POSIX write path (sibling temp + rename requires *directory* writability). Fix (`a4eeaac`): make the parent directory read-only, with a file-level fallback.
3. `G19NonSnapshotPersistenceWiringTest` path-equality assertion updated to canonical comparison.

Both fixes verified locally on Windows (1128/1128) before the successful cross-platform re-run.

## 2.2 Historical: local Windows verification (pre-CI)

## 7. Recommended native verification procedure (for the runner)

Per runner: install Temurin 25 → clone/checkout `pkg-04.3-user-data-directory` → `mvn test` → record OS version, JDK distro, counts, and any `ATOMIC_MOVENotSupportedException` or `FileLock` anomalies → separately run one manual GUI launch and confirm `%LOCALAPPDATA%\PennyWise` / `~/Library/Application Support/Penny Wise` / `~/.local/share/penny-wise` creation with `data/ config/ logs/`.
