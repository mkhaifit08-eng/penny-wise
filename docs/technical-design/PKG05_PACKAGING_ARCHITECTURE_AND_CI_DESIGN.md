# PKG-05 — Packaging Architecture and CI Design

**Status:** DESIGN — preparation only. No release artifacts, no signing, no publishing.
**Prerequisite baseline:** PKG-04.3 (`ccba8a1`) + PKG-ASSUME-04 VERIFIED (`a772a9a`).

## 1. Packaging architecture

### 1.1 Build approach

The application is **non-modular** (no `module-info.java`) with JavaFX 25.0.1 controls and one entry point (`SmartStudentBudgetTracker`). Chosen toolchain: **Maven build → `jpackage` per-platform** via the `objectbox/jpackage-maven-plugin` (or direct `jpackage` invocations in CI), **without jlink** in the first iteration:

- **jlink is deferred**: the codebase is non-modular, so a jlink runtime image would require adding module descriptors or using `jlink --add-modules` with the automatic module path — a change to build structure that is out of this work order's scope. Phase 1 bundles the full Temurin JRE via `jpackage --runtime-image` or `--jlink` off the automatic module path only if size becomes a requirement; Phase 1 accepts the larger bundle.
- JavaFX platform artifacts (`javafx-controls` win/mac/linux classifiers) are resolved per-runner by Maven — the shared codebase needs no platform branching in source.

### 1.2 What gets installed

```
PennyWise/                      (install dir)
├── PennyWise.exe | PennyWise.app | penny-wise
├── app/                        (app jar + JavaFX jars)
└── runtime/                    (bundled JRE, Phase 1: full Temurin 25)
```

The app reads/writes only the PKG-04 user data directory at runtime (`%LOCALAPPDATA%\PennyWise`, `~/Library/Application Support/Penny Wise`, `$XDG_DATA_HOME/penny-wise`), **never the install directory** — this is what makes user data survive updates and uninstall by construction.

## 2. Native CI runner strategy

| Runner | Purpose | Notes |
|---|---|---|
| `windows-latest` (GitHub-hosted) | MSI/EXE build, Windows `mvn test` gate | Temurin 25 via `actions/setup-java` |
| `macos-14`/`macos-15` (GitHub-hosted) | DMG/PKG build, macOS `mvn test` gate + **PKG-04.4 native verification** | Also closes PKG-04.4 macOS PENDING |
| `ubuntu-24.04` (GitHub-hosted) | DEB/RPM build, Linux `mvn test` gate + **PKG-04.4 native verification** | Also closes PKG-04.4 Linux PENDING |

Workflow skeleton (`.github/workflows/package.yml` — to be created in PKG-05 implementation, not now):

```
on: workflow_dispatch            # manual only; no push/tag trigger until authorized
jobs:
  verify-windows / verify-macos / verify-linux:
    - checkout (this branch), setup-java temurin 25
    - mvn test                      # native regression gate per platform
    - upload surefire reports       # PKG-04.4 evidence
  package-<os> (needs: verify-<os>):
    - mvn -DskipTests package
    - jpackage (type: msi|dmg|pkg|deb|rpm) with per-platform config below
    - smoke-test the installer output: launch bundled app with SSBT_HOME=<tmp>,
      assert data/ config/ logs/ created inside <tmp> — never the install dir
    - upload artifact (nightly-style, NOT a Release)
```

**PKG-04.4 closure:** the `verify-macos`/`verify-linux` jobs *are* the missing native verification runs; their surefire reports become the PKG-04.4 evidence, and the PKG-04.4 report moves those rows from PENDING to PASS/FAIL.

## 3. Maven build & runtime dependency strategy

- Single POM (39 lines today) extended with: `maven-shade-plugin` **or** plain `package` + `jpackage --input` (Phase 1: plain copy of `target/` + JavaFX jars — shade not required since there is no fat-jar need for jpackage).
- Dependencies locked: JavaFX 25.0.1, JUnit 5.11.4 (test scope only, excluded from packaged image).
- `exec.mainClass` already set; `jpackage --main-jar SmartStudentBudgetTracker-<v>.jar --main-class com.errorocc8.smartstudentbudgettracker.SmartStudentBudgetTracker`.

## 4. Installer configuration

| Platform | Primary | Secondary | Key jpackage flags |
|---|---|---|---|
| Windows | **MSI** (`--type msi`) | EXE (`--type exe`; needs WiX toolset on runner) | `--win-menu --win-dir-chooser --win-per-user-install` (per-user install avoids UAC and aligns with per-user data dir) |
| macOS | **DMG** (`--type dmg`) | PKG (`--type pkg`) | `--mac-package-name "Penny Wise"`; app dir name keeps the space |
| Linux | **DEB** (`--type deb`) | RPM (`--type rpm`) | `--linux-deb-maintainer`, `--linux-category Office`, `--linux-menu-group Office` |

Install-scope decision: **per-user installs everywhere** (Windows `--win-per-user-install`; macOS/Linux install into `~/Applications` / `/usr` but data always per-user). This guarantees "user data survives uninstall" because uninstall removes only the install dir, never `%LOCALAPPDATA%\PennyWise` / `~/Library/Application Support/Penny Wise` / `~/.local/share/penny-wise`.

## 5. Launcher and runtime bundling

- `jpackage` generates the native launcher (exe/app/Elf binary) that starts the bundled JRE with `--main-class` — no custom launcher scripts required.
- The bundled JRE is Temurin 25 (the version the suite is verified against); `java.util.prefs`/file-lock behaviour identical across platforms by construction of JDK.
- Launcher environment: no CWD assumptions — PKG-04's `AppPaths` never uses CWD except as the legacy tier-4 migration fallback, and `ssbt.home`/`SSBT_HOME` remain the escape hatch for portable installs.

## 6. Versioning and artifact naming

```
PennyWise-<semver>-<platform>-<arch>.<ext>
PennyWise-1.0.0-windows-x64.msi
PennyWise-1.0.0-windows-x64.exe
PennyWise-1.0.0-macos-aarch64.dmg | .pkg
PennyWise-1.0.0-linux-x64.deb | .rpm
```

- Semver `MAJOR.MINOR.PATCH`; POM `<version>` moves off `0.1-SNAPSHOT` at first release build.
- CI adds build metadata: `PennyWise-1.0.0+build.<run_number>-windows-x64.msi`.

## 7. GitHub Release assembly workflow

- Releases are **assembled, not published**, until authorized: the workflow uploads per-platform artifacts to the run; a separate manual `release.yml` job (gated by an environment approval) would collect them into a GitHub Release.
- Release notes generated from the decision register + verification reports.

## 8. Signing and notarization requirements

| Platform | Requirement | Status |
|---|---|---|
| Windows | Authenticode code-signing cert (EV/OV); `jpackage --win-sign` or `signtool` post-step | **NOT DONE — do not claim** |
| macOS | Apple Developer ID Application cert + `codesign --deep --options runtime` + notarization (`notarytool`), stapled | **NOT DONE — do not claim** |
| Linux | No signing mandatory; optional GPG-sign the .deb/.rpm repo metadata | **NOT DONE** |

Unsigned builds will trigger SmartScreen/Gatekeeper warnings — documented as a known distribution limitation until certs are procured (owner decision + Apple Developer Program enrollment required).

## 9. Packaging test and acceptance criteria

| ID | Criterion |
|---|---|
| P-01 | `mvn test` passes natively on each packaging runner before packaging |
| P-02 | Installer builds without error on all three platforms from the same commit |
| P-03 | Installed app launches; creates `data/ config/ logs/` under the PKG-DEC-01 user directory, never the install dir (verified with `SSBT_HOME` pointed at a temp dir during automated smoke tests) |
| P-04 | Upgrade-in-place: install v(n+1) over v(n); user data intact (data dir untouched by installer) |
| P-05 | Uninstall: install dir removed; user data directory **not** removed |
| P-06 | Migrated legacy data visible after install (legacy tree in the old location is adopted via the Phase-0 migration on first packaged launch) |
| P-07 | No secrets (config API key) in any installer payload or CI log |

## 10. Packaging dependencies (acceptance gates for any release build)

| Gate | Status |
|---|---|
| PKG-04.3 integrated | ✅ on this branch (`ccba8a1`); ⚠️ **not merged to main** — must merge before CI workflows can reference it |
| PKG-ASSUME-04 | ✅ VERIFIED (`a772a9a`) |
| Native macOS/Linux verification | ⏳ BLOCKED — closed by the CI runner jobs in §2 |
| Runtime data-path consistency | ✅ verified (PKG-04.3 + ASSUME-04) |
| User data survives update/uninstall | ✅ by construction (per-user data dir separate from install dir); installer-level proof = P-04/P-05 at implementation |
