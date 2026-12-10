# Getting Started — Feature 3 Development

**Status:** ACTIVE — verified against the repository build
**Last verified:** 2026-12-09 @ `eaebd44` (1086 tests / 0 failures / 0 errors / 0 skipped)

---

## 1. Prerequisites (verified from the repository)

- **Java:** `maven.compiler.release=25` (`pom.xml` line 10) — use JDK 25 (preview features
  disabled). The project documents Eclipse Temurin as the target runtime.
- **Build tool:** Maven via the included wrapper (`mvnw` / `mvnw.cmd`) — no local Maven
  install needed.
- **Git:** the shell is Git Bash on Windows; line-ending conversion warnings (LF→CRLF) are
  normal here.
- **AI credentials (optional, only for live AI work):** `config/config.txt` containing
  `ILMU_API_KEY=…` (git-excluded; template `config/config.txt.example`). Without it the AI
  probe reports `CONFIG_UNAVAILABLE`; all other functionality is unaffected.

## 2. Build and test commands

```bash
./mvnw test                      # full suite (baseline: 1086 tests, all green at eaebd44)
./mvnw test "-Dtest=Wp08FullLifecycleTest"          # one class
./mvnw test "-Dtest=GoalManagementVerificationTest+ActionPlanVerificationTest"   # focused set
./mvnw clean test-compile        # clean rebuild (use after branch switches or
                                 # if surefire reports stale-class discovery errors)
git diff --check                 # whitespace check (expected clean)
```

If surefire fails with `TestEngine 'junit-jupiter' failed to discover tests` /
`NoClassDefFoundError`, run `./mvnw clean test-compile` — stale compiled classes are the
known cause (the legacy mistyped test root that caused this was removed in WP08-05A).

## 3. Repository navigation

```
SmartSttudentBudgetTracker/
├── docs/specifications/FEATURE_3_FINANCIAL_ADVISOR.md   # requirements source of truth
├── docs/technical-design/FEATURE 3 TECHNICAL DESIGN/    # this documentation set
│   ├── (root) 67 historical work-package reports (evidence — not needed day-to-day)
│   ├── specification/ architecture/ contracts/ developer-guide/ verification/
├── docs/integration/                                     # cross-feature contracts
├── src/main/java/.../
│   ├── advisor/application    # facade, lifecycle, assembler, insight service, mappers
│   ├── advisor/integration    # F1/F2 evidence adapters + evidence model + transport port
│   ├── advisor/domain         # assessment engine, metric calculator, scoring, aggregator
│   ├── advisor/insight        # detection, lifecycle, persistence, fingerprints
│   ├── advisor/ai             # guidance orchestration, classifier, sessions, logging, purge
│   ├── advisor/goal           # goal service/store/record/lifecycle
│   ├── advisor/action         # planning, idempotency registry, stores, trigger gate, ports
│   ├── advisor/storage        # id (shared counter), persistence, repository, wal, array, codec
│   ├── advisor/exception      # the three F3 exception types
│   ├── service/AIHelper.java  # shared AI transport (F1-owned; do not modify)
│   ├── budgetplanner/integration/  # F1ReadAdapter / F2ReadAdapter (F2-owned read boundaries)
│   └── store/                 # F1-side TXT stores (read-only for F3)
├── src/test/java/...advisor/  # 74 test classes, mirrored by package
└── data/                      # runtime TXT stores (gitignored content)
```

## 4. Coding constraints (binding — WIX1002 §4.2 and project rules)

1. **Plain Java arrays + integer counters** for F3 production object storage; growth via
   `System.arraycopy`. **No Java Collections Framework** in production storage (a standing
   source-scan test enforces this for the AI packages; the same rule applies to goal/action/
   insight packages — verified by grep).
2. **TXT persistence only**, UTF-8, pipe-delimited, `TxtRecordCodec` escaping + null token
   `\N`; per-entity files; header + schema validation; fail-closed loads. See
   `../contracts/23-persistence-formats.md`.
3. **Missing data is never zero** (CF-03) — use the six availability statuses.
4. **No direct F1/F2 store access** — only the read adapters; F3 never writes F1/F2 files.
5. **AI never mutates financial state**; `AIHelper.ask(String)` stays unchanged.
6. **Java 25 release level**, preview features disabled.
7. New stores must reuse `TxtRecordCodec` + the dual-lock/`force(true)` pattern (see
   `../contracts/23-persistence-formats.md` §2).

## 5. Git pre-work protocol (mandatory before any change)

1. `git status` — inspect the working tree before changing branches or files.
2. Switch to the latest `main` branch:
   - `git switch main`
   - `git pull origin main`
3. Create and switch to a new task-specific branch:
   - `git switch -c <task-branch-name>`
4. Verify the active branch:
   - `git branch --show-current` 
   - Confirm that the task-specific branch is active, not `main`.
5. Run `git status` again before starting work.
6. Preserve unrelated uncommitted changes. If the working tree contains changes that cannot safely be carried through the pre-work sequence, stop and obtain owner direction. Never reset, clean, stash, discard, or overwrite unrelated work without explicit authorization.
7. Commit format: `<type>(<scope>): <description>`. Never claim tests passed unless they were actually executed.
8. Git publication (commits, pushes and PRs) must follow the project's established authorization and review process. Contributors and agents must not self-authorise actions that require approval from another designated project owner or reviewer.

## 6. Working with this documentation set

Start at [../specification/00-INDEX.md](../specification/00-INDEX.md) (authority hierarchy +
reading path). Requirements questions → the specification; API questions →
`../contracts/20-facade-and-lifecycle-api.md`; persistence questions →
`../contracts/23-persistence-formats.md`; "is it verified?" →
`../verification/40-verification-and-status.md`.

## 7. Common pitfalls

- **Date-sensitive fixtures:** opening-balance boundaries use the real system clock. Anchor
  fixture transactions to the actual boundary date, not hard-coded dates — a date rollover
  otherwise makes months pre-boundary and silently empties summaries (this caused a real
  test regression; see `../verification/41-operational-notes.md`).
- **Stale compiled classes** after switching branches — run a clean rebuild (see §2).
- **Treating `INSUFFICIENT` as a bug:** AME/MNRI/PAS/DCRI insufficiencies are the approved
  fail-safe behaviour while upstream F1 evidence mechanisms are missing — see
  `../contracts/21-cross-feature-integration.md` §5.
