# PKG-05 Duplication Review — Disposition Report

**Date:** 10 December 2026, ~22:40 MYT (deadline-driven freeze)
**Owner direction applied:** stop duplicate PKG-05 implementation overlapping PR #13; preserve PKG-04.x and PKG-05.1 foundations; no destructive reverts; no releases/signing.
**Reviewed by:** ILMUCode (assigned agent). PR #13 (Amzar, `feat/windows-exe-launcher`) untouched.

---

## 1. State summary at freeze

- `main` HEAD: `97bf2da` (revert of accidental file deletion) — PKG-04.3/04.4/05.1 foundations intact, working tree clean.
- Run 9b (48561750779) **cancelled** mid-flight per this direction; earlier cancelled runs: 48561379852, 48561571066.
- **Best completed acceptance run: 48558367156** (commit `a4eeaac` lineage) — 8 of 11 jobs PASS.
- PR #13 (Amzar) open, untouched: adds `build-exe.cmd`, `packaging/windows/build-exe.ps1`, `packaging/windows/PennyWise.ico`, README docs (+79 lines) — a *local* portable-EXE build path reusing the PKG-05.1 `jpackage-input` Maven configuration.

## 2. Changes to RETAIN (merged, foundations — not to be reverted)

| Item | Why retained |
|---|---|
| PKG-04.3 user-data directory + migration + persistence safety (`ccba8a1`, `a772a9a`) | Approved owner decision (PKG-DEC-01); PKG-ASSUME-04 VERIFIED |
| PKG-04.4 native verification evidence (`e2826a7`) | All three platforms 1128/1128 |
| PKG-05.1 Maven packaging config (POM: platform-classified JavaFX, Main-Class manifest, `jpackage-input` assembly) | **Explicitly needed by PR #13** (its local build reuses `jpackage-input`); also needed by any future CI packaging |
| `pkg-044-verify-and-package.yml` (R-02 CI) | Active, dispatch-only; provides per-platform regression evidence |
| Owner project report PDF + documentation commits (`b6c5a4c`, `1260f94`) | Owner content, untouched |
| Restored audit files (`97bf2da` revert) | Fixes an accidental deletion of owner files during PKG-05 fix rounds |

## 3. Unmerged changes to ABANDON (redundant with PR #13's direction)

| Item | Disposition |
|---|---|
| Branches `fix-pkg05-run3`, `fix-pkg05-run5`, `fix-pkg05-run6b`, `fix-pkg05-run7`, `fix-pkg05-run8`, `fix-pkg05-xvfb`, `fix-pkg05-retry`, `fix-pkg05-flags` (all merged into `main` already — nothing unmerged to lose) | **No action needed** — merged content stays; history preserved per direction #4 |
| Unmerged branch `pkg-05-packaging` (contains only what was already merged via PR #3/#4/#5) | Safe to delete locally/remotely *after* review; no unique commits |
| **Remaining unmerged PKG-05 acceptance steps** in `pkg-05-packaging.yml` — P-04/P-05 lifecycle job (macOS/windows PASS, linux flaky on headless display), P-03 pkg/rpm smoke strategies, P-07 scan step | **ABANDONED for now**: superseded by PR #13's simpler local-build approach; the acceptance criteria these steps target remain documented in the PKG-05 design for a future consolidated CI pass |
| Branch `fix-pkg05-run6` (empty/replaced by run6b) | Safe to delete |

## 4. Redundant workflow / documentation

- `pkg-05-packaging.yml`: **retain but treat as SUSPENDED** (workflow_dispatch only — it runs nothing unless manually invoked). Its P-01 gate remains useful; its packaging/acceptance jobs duplicate the direction PR #13 now covers for Windows and should not be dispatched until reconciled with PR #13's approach. Recommend a one-line header note after PR #13 merges (NOT done now — PR #13 must not be modified).
- `PKG05_PACKAGING_ARCHITECTURE_AND_CI_DESIGN.md`: retains value as design record; its §2 CI-runner matrix and §9 acceptance criteria remain the reference for a future consolidated pass. No edit now (would churn against PR #13's README).

## 5. Cleanup needed (non-destructive, awaiting review)

1. Delete redundant remote branches **only after PR #13 merges** (they share history with `main`; deletion loses nothing): `pkg-05-packaging`, `fix-pkg05-*`, `pkg-043-user-data-directory`, `pkg-044-ci-workflows` (convention §3.2: deletion optional).
2. Cancelled runs' artifacts (surefire evidence from runs 48543494884/48558367156) should be downloaded and archived to `docs/technical-design/evidence-*` if not already, before GitHub's 30/14-day retention expires — **partially done** (P-01 evidence from PKG-04.4 archived; PKG-05 run-6 artifacts exist only as GitHub artifacts).
3. When PR #13 merges: its `build-exe.cmd`/`build-exe.ps1` and the CI `pkg-05-packaging.yml` packaging jobs should be reconciled in a single follow-up (same `jpackage-input` contract, so both can coexist: CI for cross-platform installers, local script for one-click portable EXE).

## 6. Artifact inventory at freeze (all UNSIGNED INTERNAL BUILDS, run 48558367156)

| Artifact | Size | Status |
|---|---|---|
| installer-windows-msi (`PennyWise-0.1.msi`) | 57.8 MB | **BUILT** |
| installer-windows-exe | 58.0 MB | **BUILT** |
| installer-macos-dmg | 67.2 MB | **BUILT** |
| installer-macos-pkg | 61.7 MB | **BUILT** |
| installer-linux-deb | 48.6 MB | **BUILT** |
| installer-linux-rpm | 60.6 MB | **BUILT** |
| p01-verification-{windows,macos,linux} | — | **PASS ×3** (1128/1128 each) |
| lifecycle-{windows,macos} | — | **PASS** (P-04/P-05) |
| lifecycle-linux | — | FAIL (headless DISPLAY; root-caused, fix designed but not needed under PR #13 scope) |

None are signed/notarized; none published as a Release.

## 7. Honest status vs original PKG-05 acceptance criteria

- P-01: **PASS ×3** · P-02: **PASS (all six formats generated as internal artifacts)** · P-03: **PASS on Windows (local + CI exe), PASS on macOS dmg smoke, deb smoke; NOT VERIFIED for msi-installer-launch, rpm-installed-launch, pkg-installed-launch** (app-image equivalents only) · P-04/P-05: **PASS Windows + macOS; FAIL Linux (root cause: headless DISPLAY; xvfb fix designed)** · P-06 (legacy migration on first packaged launch): **NOT TESTED** · P-07: **PASS (secret scan clean)**.
- Per the deadline rule, nothing above is overstated: the six installer *files* exist; installed-launcher and Linux lifecycle verification remain incomplete and are now covered by the direction to consolidate with PR #13's approach rather than continue this workstream.
