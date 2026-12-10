# PKG-04.4 / PKG-05 — Risk Register and Readiness Assessment

**Date:** 2026-12-10 · **Branch:** `pkg-04.3-user-data-directory` · **Head:** `a772a9a`

## 1. Risk register

| ID | Risk | Impact | Likelihood | Mitigation | Status |
|---|---|---|---|---|---|
| R-01 | PKG-04.3 not merged to `main`; CI workflows and packaging cannot reference the implementation until it lands | Blocks PKG-05 CI setup; risks divergence if `main` moves | Certain (current state) | Owner authorizes merge of `pkg-04.3-user-data-directory` → `main` after reviewing `ccba8a1` + `a772a9a` | **OPEN — owner action** |
| R-02 | No macOS/Linux native runner today; PKG-04.4 verification incomplete | PKG-05 release gate cannot be met ("native macOS and Linux verification must pass") | Certain (current state) | Enable GitHub-hosted macOS/Linux runners via the PKG-05 §2 workflow; the `verify-*` jobs double as PKG-04.4 evidence | **OPEN — closed by PKG-05 implementation** |
| R-03 | FileLock/ATOMIC_MOVE behavioural differences on APFS (macOS) and ext4 (Linux) | Possible migration failure on non-Windows platforms | Low–Medium | `LegacyMigrationService` already falls back from ATOMIC_MOVE; MigrationLock polls rather than blocks; native runner runs will confirm | **MITIGATED-BY-DESIGN, awaiting native evidence** |
| R-04 | macOS space in `Penny Wise` path breaks jpackage launcher or shell quoting | Install/launch failure on macOS | Low | Unit tests cover spaced-path resolve/lock-sibling/atomic-move; smoke test P-03 exercises the real path | MITIGATED-BY-DESIGN, awaiting native evidence |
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
| PKG-05 workflow implementation | ⬜ not started (requires R-01 merge first) |
| Signing certs | ⬜ not procured (R-05) |
| **PKG-05 readiness** | **CONDITIONAL** — design ready; implementation may start on this branch but release builds are gated on R-01 (merge), R-02 (native runners), R-05 (signing decision) |
