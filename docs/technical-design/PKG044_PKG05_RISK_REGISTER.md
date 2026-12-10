# PKG-04.4 / PKG-05 — Risk Register and Readiness Assessment

**Date:** 2026-12-10 · **Branch:** `pkg-04.3-user-data-directory` · **Head:** `a772a9a`

## 1. Risk register

| ID | Risk | Impact | Likelihood | Mitigation | Status |
|---|---|---|---|---|---|
| R-01 | PKG-04.3 not merged to `main` | Blocked CI/packaging | Certain (was) | R-01 authorized; PR #1 merged as `ab3b510` (convention-compliant, 45 files, full parity) | **CLOSED (2026-12-10)** |
| R-02 | No macOS/Linux native runner today; PKG-04.4 verification incomplete | PKG-05 release gate cannot be met | Certain (was) | R-02 authorized; CI workflow enabled; **native runs PASS on all 3 platforms** (run 48543494884) | **CLOSED (2026-12-10)** |
| R-03 | FileLock/ATOMIC_MOVE behavioural differences on APFS/ext4 | Migration failure on non-Windows | Low–Medium | Two POSIX defects found by the native run and fixed in `a4eeaac`; full suite green on all platforms | **CLOSED — natively verified** |
| R-04 | macOS space in `Penny Wise` path breaks launcher/quoting | Install/launch failure on macOS | Low | Suite green on macOS including spaced-path tests; jpackage smoke test (P-03) still to run at PKG-05 implementation | MITIGATED, packaging-level check pending |
| R-05 | Unsigned installers (no Authenticode / Apple notarization) trigger SmartScreen/Gatekeeper | User friction; possible AV false positives | High (if released unsigned) | Document as known limitation; procure certs before any public release | **OPEN — owner decision (cert purchase)** |
| R-06 | Real `%LOCALAPPDATA%\PennyWise` write never exercised against a live user profile | Latent Windows-only issue possible (permissions, OneDrive-redirected LOCALAPPDATA) | Low | Manual GUI-launch check (PKG-04.4 §2 last row) before first packaged install | **OPEN — manual step** |
| R-07 | Non-modular app forces full-JRE bundling (~80–100 MB installers) | Larger download, no functional risk | Certain | Accepted for Phase 1; jlink/module-info deferred to a separate approved change | ACCEPTED |
| R-08 | JavaFX 25.0.1 vs JRE 25.0.5 minor version skew | None known; both current-line | Low | Pin both in CI setup-java + POM | MITIGATED |
| R-09 | First packaged launch triggers the legacy migration against a user's real legacy tree | Migration CONFLICT/FAILED paths hit with real data | Medium (for existing users) | Fail-closed behaviour already verified (CONFLICT/FAILED → legacy root + warning); no-overwrite guarantees no data loss | MITIGATED-BY-DESIGN |
| R-10 | OneDrive/ roaming-profile redirection of LOCALAPPDATA to a network path | FileLock unreliability during migration | Low | Documented limitation; `ssbt.home` override escape hatch | ACCEPTED |

## 2. Dependency and readiness assessment

| Dependency | Status |
|---|---|
| PKG-04.3 implementation (`ccba8a1`) | ✅ complete on branch |
| PKG-ASSUME-04 (`a772a9a`) | ✅ VERIFIED |
| Windows native verification | ✅ PASS (1128/1128, JDK 25 Temurin) |
| macOS native verification | ⏳ PENDING (needs R-02) |
| Linux native verification | ⏳ PENDING (needs R-02) |
| Merge to `main` | ⏳ BLOCKED on owner authorization (R-01) |
| PKG-05 packaging design | ✅ this document |
| PKG-05 workflow implementation | ✅ `.github/workflows/pkg-044-verify-and-package.yml` merged (PR #2); verification runs PASS ×3; internal packaging job ready (dispatch-gated) |
| Signing certs | ⬜ not procured (R-05) |
| **PKG-05 readiness** | **READY for implementation phase** — R-01/R-02 closed; native verification complete; remaining blockers: signing decision (R-05, deferred by owner) and packaged-GUI smoke test (P-03) |


## 3. PKG-05 disposition addendum (10 Dec 2026, ~22:40 MYT)

Owner direction cancelled the remaining duplicate PKG-05 implementation in
favour of PR #13 (Amzar's local portable-EXE build reusing the PKG-05.1
`jpackage-input` configuration). Full disposition:
`PKG05_DISPOSITION_REPORT.md`. Key entries:

| ID | Risk/update | Status |
|---|---|---|
| R-11 | PKG-05 acceptance workstream duplicated PR #13's Windows deliverable; CI acceptance jobs suspended | CLOSED by owner direction |
| R-12 | Six internal installer artifacts exist (run 48558367156) but installed-launcher verification incomplete for msi/rpm/pkg launch paths and Linux lifecycle (headless DISPLAY) | OPEN — consolidate with PR #13 approach in a follow-up |
| R-13 | PKG-05 CI artifact retention (30/14 days) may expire evidence | OPEN — archive artifacts to docs before expiry |
| R-14 | Commit 55aa201 accidentally deleted three owner audit files; reverted in 97bf2da | RESOLVED |
| PKG-05 readiness | **SUSPENDED** — Windows portable-EXE path proceeds via PR #13; CI installers remain as internal artifacts | — |
