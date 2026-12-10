# SSBT High-Level UML Class Diagram — Validation Report

**Date:** 2026-12-10
**Diagram:** `SSBT_High_Level_Class_Diagram.puml` / `SSBT_High_Level_Class_Diagram.png`
**Basis:** Direct inspection of Java source under `src/main/java/com/errorocc8/smartstudentbudgettracker/`.
No Java code, configuration, or package structure was modified. No Git operations were performed.

All paths below are relative to `src/main/java/com/errorocc8/smartstudentbudgettracker/`.

---

## 1. Included Classes and Source Paths

### A. Application Entry & Frontend (`frontend/`, root)

| Class | Source path | Evidence |
|---|---|---|
| `SmartStudentBudgetTracker` | `SmartStudentBudgetTracker.java` | `main()` delegates to `AppLauncher.main()` |
| `AppLauncher` | `frontend/AppLauncher.java` | Bootstrap; constructs all backend services in `boot()` |
| `AppLauncher.Backend` (nested) | `frontend/AppLauncher.java:87` | Carrier of every ready service consumed by GUI screens |
| `BudgetTrackerApp` | `frontend/BudgetTrackerApp.java` | `extends Application` (JavaFX); holds `AppLauncher.Backend backend` (line 35) |
| `HomeView`, `TransactionsView`, `SavingsDebtView`, `BudgetView`, `AdvisorView`, `HistoryView` | `frontend/HomeView.java` etc. | Each `extends VBox`; each holds `private final AppLauncher.Backend backend` (e.g. `TransactionsView.java:35`, `AdvisorView.java:45`) |

### B. Feature 1 — Financial Tracker (`service/`, `store/`, `model/`)

| Class | Source path | Role |
|---|---|---|
| `TransactionService` | `service/TransactionService.java` | Transaction management; holds `AccountBookService` (line 25) |
| `AccountBookService` | `service/AccountBookService.java` | Account book / balance authority; created via `OpeningBalanceService.accountBookService()` (AppLauncher.java:292) |
| `FinancialSummaryService` | `service/FinancialSummaryService.java` | Financial summaries; constructed with `accountBook`, `savings`, `adjustments::getAll` (AppLauncher.java:397) |
| `RefundService` | `service/RefundService.java` | Refunds; holds `TransactionStore`, `CategoryStore`, `TransactionFileStore`, id supplier (lines 19–22) |
| `SavingsService` | `service/SavingsService.java` | Savings targets/movements |
| `DebtAccountService` | `service/DebtAccountService.java` | Debt management |
| `TransactionFileStore` | `store/TransactionFileStore.java` | TXT persistence for transactions |
| `SavingsFileStore` | `store/SavingsFileStore.java` | TXT persistence for savings |
| `Transaction / SavingsTarget / DebtAccount` (domain model, shown as one collapsed class) | `model/` | Domain records owned by F1 services |

Deliberately not shown individually: `OpeningBalanceService`, `CategoryService`, `FinancialAdjustmentService`, `DebtCommitmentService`, `DebtPaymentAllocationService`, `PayLaterInstallmentService`, `SubscriptionService`, `QuickAddService/Parser`, their file stores, and most `model/` records — they are second-tier services of the same pattern (Store + FileStore + Service) and add no architectural information at slide scale.

### C. Feature 2 — Budget Planner (`budgetplanner/`)

| Class | Source path | Role |
|---|---|---|
| `BudgetPlannerService` | `budgetplanner/service/BudgetPlannerService.java` | Planning, income allocation, monitoring; owns its 8 stores; holds `IdCounterRepository` and `F1ReadAdapter` (lines 50–58) |
| `F1ReadAdapter` (interface) | `budgetplanner/integration/F1ReadAdapter.java:19` | **Approved read-only boundary** into F1 income/expense data |
| `F1TransactionReadAdapter` | `frontend/F1TransactionReadAdapter.java` | `implements F1ReadAdapter` (line 20); wraps `transactions` + `categories` (constructed in AppLauncher.java:407) |
| `BudgetPlannerRepository` | `budgetplanner/persistence/BudgetPlannerRepository.java` | Multi-file TXT save/load (AppLauncher.java:417–429) |
| `BudgetCategory / BudgetPeriod / CategoryBudget / IncomeAllocation` (collapsed) | `budgetplanner/model/` | F2-owned plan records |

Not shown: the eight individual `store/*Store.java` classes (owned internally by the service), `DefaultF2ReadAdapter` (the F3→F2 read boundary — see §5), F2 exceptions.

### D. Feature 3 — Financial Advisor (`advisor/`)

| Class | Source path | Role |
|---|---|---|
| `Feature3ApplicationLifecycle` | `advisor/application/Feature3ApplicationLifecycle.java` | F3 bootstrap/lifecycle gate; constructs insight & action components (lines 409, 555–570) |
| `Feature3CompositionRoot` | `advisor/application/Feature3CompositionRoot.java` | Builds the approved chain F1EvidenceAdapter → F2EvidenceAdapter → EvidenceAssembler → AdvisoryFacade (`createFacade`, lines ~110–120) |
| `AdvisoryFacade` | `advisor/application/AdvisoryFacade.java` | Advisory application boundary; holds `EvidenceAssembler`, `AdvisoryGuidanceService`, action-plan trigger hook (lines 75–82); calls `FinancialAssessmentEngine.assess(...)` (line 269) |
| `EvidenceAssembler` | `advisor/application/EvidenceAssembler.java` | Assembles evidence; holds two `Feature3EvidenceRetriever` ports (lines 78–79) |
| `Feature3EvidenceRetriever` (interface) | `advisor/integration/Feature3EvidenceRetriever.java` | Evidence retrieval contract |
| `F1EvidenceAdapter` | `advisor/integration/F1EvidenceAdapter.java` | `implements Feature3EvidenceRetriever` (line 67); read-only F1 access |
| `F2EvidenceAdapter` | `advisor/integration/F2EvidenceAdapter.java` | `implements Feature3EvidenceRetriever` (line 38); read-only F2 access via `F2ReadAdapter` interface only (line 22) |
| `FinancialAssessmentEngine` | `advisor/domain/assessment/FinancialAssessmentEngine.java` | Static `assess(AssessmentInput, ...)` (line 69); stateless (private constructor) |
| `InsightDetectionOrchestrator` | `advisor/insight/InsightDetectionOrchestrator.java` | Insight lifecycle + persistence (lines 28–29) |
| `GoalManagementService` | `advisor/goal/GoalManagementService.java` | Savings goals; consumed by `AdvisorView` (AdvisorView.java:47) |
| `AdvisoryGuidanceService` | `advisor/ai/AdvisoryGuidanceService.java` | AI guidance; holds `AiTransportPort` (line 36); default constructor wires `AIHelperTransportAdapter` (line 53) |
| `F1ActionExecutorPort` / `F2ActionExecutorPort` (collapsed as "ActionPorts") | `advisor/action/F1ActionExecutorPort.java`, `F2ActionExecutorPort.java` | Owner-authorised mutation ports |
| `F1SavingsActionExecutor` | `advisor/action/F1SavingsActionExecutor.java` | `implements F1ActionExecutorPort` (line 30); bound to `SavingsService` (AppLauncher.java:446) |
| `F2BudgetActionExecutor` | `advisor/action/F2BudgetActionExecutor.java` | `implements F2ActionExecutorPort` (line 27); bound to `BudgetPlannerService` (AppLauncher.java:453) |
| `ActionPlanningService` | `advisor/action/ActionPlanningService.java` | Holds `OwnerActionDispatcher` (line 21); dispatcher holds the two executor ports (ProductionOwnerActionDispatcher.java:22–23) |

Not shown: `advisor/ai/*` internals beyond the guidance service, `advisor/storage/*` persistence (codec, WAL, snapshots), `advisor/goal/GoalFileStore`, `advisor/action/*` remaining classes (registries, policies, request/response records) — infrastructure detail, not architecture.

### E. Shared Infrastructure

| Class | Source path | Verified multi-feature usage |
|---|---|---|
| `IdCounterManager` | `advisor/storage/id/IdCounterManager.java` | Created once in `AppLauncher.boot()` (AppLauncher.java:281–283) and registered via `SharedCounterRegistry.registerAll()`. Used by F1 (`F1SharedCounterFactory` → transaction/category IDs), F2 (`F2SharedCounterAdapter` → `IdCounterRepository`), and F3 (`AdvisoryFacade` / `AssessmentPersistenceStartupService` reference it). This is genuinely shared — verified by construction site and consumers. |
| `AIHelper` | `service/AIHelper.java` | Central AI transport. Reached from F3 via `AIHelperTransportAdapter implements AiTransportPort` (advisor/ai/AIHelperTransportAdapter.java:9, "delegating directly to central AIHelper.ask"). Only Feature 3 uses it — it is shown under Shared because it is a central cross-cutting utility living outside all feature packages; usage is documented as F3-only. |

**Not classified as shared (verified):** every F1 `store/*` class is used only by F1 services; all F2 stores are owned by `BudgetPlannerService`; the advisor `storage/` packages serve only F3. No component was marked shared on name alone.

---

## 2. Relationships and Source Evidence

### Startup & frontend

| Relationship | Type | Evidence |
|---|---|---|
| `SmartStudentBudgetTracker` → `AppLauncher` | Dependency | `SmartStudentBudgetTracker.java:16` calls `AppLauncher.main(args)` |
| `AppLauncher` → `BudgetTrackerApp` | Dependency | `AppLauncher.main()` calls `Application.launch(BudgetTrackerApp.class, args)` (AppLauncher.java:237) |
| `BudgetTrackerApp` ◇— `AppLauncher.Backend` | Composition | `frontend/BudgetTrackerApp.java:35` field `AppLauncher.Backend backend` |
| `AppLauncher` → `Backend` | Dependency (constructs) | `AppLauncher.boot()` returns `new Backend(...)` (AppLauncher.java:468) |
| Each `*View` → `Backend` | Dependency | Fields in every view, e.g. `TransactionsView.java:35`, `AdvisorView.java:45`, `BudgetView.java:32` |
| `TransactionsView` → `TransactionService`, `SavingsDebtView` → `SavingsService`/`DebtAccountService`, `BudgetView` → `BudgetPlannerService`, `AdvisorView` → `AdvisoryFacade`/`GoalManagementService`, `HistoryView` → `FinancialSummaryService` | Dependency | Service usage through `backend.*` fields in each view's source |

### Feature 1 internal

| Relationship | Type | Evidence |
|---|---|---|
| `TransactionService` → `AccountBookService` | Dependency/association | `TransactionService.java:25` `private final AccountBookService accountBookService` |
| `FinancialSummaryService` → `AccountBookService`, `SavingsService` | Dependency | Constructor args (AppLauncher.java:397) |
| `RefundService` → `TransactionFileStore` | Association | `RefundService.java:21` `private final TransactionFileStore file` |
| `TransactionService` → `TransactionFileStore` | Association | Constructor arg `transactionFile` (AppLauncher.java:364–366) |
| `SavingsService` → `SavingsFileStore` | Association | Constructor args (AppLauncher.java:305) |
| F1 services → domain model | Association (ownership of records) | Field/usage of `Transaction`, `SavingsTarget`, `DebtAccount` records throughout `service/` |

### Feature 2 internal & F1 integration

| Relationship | Type | Evidence |
|---|---|---|
| `F1TransactionReadAdapter` ⇑|> `F1ReadAdapter` | **Realization** | `F1TransactionReadAdapter.java:20` `implements F1ReadAdapter` |
| `BudgetPlannerService` → `F1ReadAdapter` | Association (read-only) | `BudgetPlannerService.java:58` `private final F1ReadAdapter f1` |
| `F1TransactionReadAdapter` → `TransactionService`, `CategoryService`/balance source | Dependency (read-only) | Constructed with `(transactions, categories)` at AppLauncher.java:407 |
| `BudgetPlannerService` ◇— F2 domain records | Composition | Service owns its 8 stores (`BudgetPlannerService.java:50–57`), which hold the plan records |
| `AppLauncher.Backend` → `BudgetPlannerRepository` | Dependency (save) | `Backend.saveBudgetPlanner()` → `bpRepository.saveAll(...)` (AppLauncher.java:117–119, 428) |
| `BudgetPlannerService` → `BudgetPlannerRepository` | Dependency (load/save) | Repository constructed around the service's own stores and calls `loadAll` (AppLauncher.java:408–422) |

### Feature 3 internal

| Relationship | Type | Evidence |
|---|---|---|
| `Feature3ApplicationLifecycle` → `Feature3CompositionRoot` | Dependency | Lifecycle composes facade via composition root (lifecycle source, facade factory) |
| `Feature3ApplicationLifecycle` → `InsightDetectionOrchestrator`, `ActionPlanningService` | Dependency (constructs) | Feature3ApplicationLifecycle.java:409, 558–565 |
| `Feature3CompositionRoot` → `AdvisoryFacade` | Dependency (builds) | `createFacade()` returns `new AdvisoryFacade(assembler)` (Feature3CompositionRoot.java ~line 116) |
| `AdvisoryFacade` → `EvidenceAssembler` | Association | `AdvisoryFacade.java:75` |
| `AdvisoryFacade` → `AdvisoryGuidanceService` | Association | `AdvisoryFacade.java:76` |
| `AdvisoryFacade` → `FinancialAssessmentEngine` | Dependency (static call) | `AdvisoryFacade.java:269` `FinancialAssessmentEngine.assess(...)` |
| `AdvisoryFacade` → `ActionPlanningService` (via trigger hook) | Dependency | `actionPlanTriggerHook` field (AdvisoryFacade.java:82) accepting `InsightRecord[]` and delegating to the lifecycle-built planning service |
| `EvidenceAssembler` → `Feature3EvidenceRetriever` ×2 | Association | `EvidenceAssembler.java:78–79` (`f1`, `f2` retriever ports) |
| `F1EvidenceAdapter`, `F2EvidenceAdapter` ⇑|> `Feature3EvidenceRetriever` | **Realization** | `F1EvidenceAdapter.java:67`, `F2EvidenceAdapter.java:38` |
| `F1SavingsActionExecutor`, `F2BudgetActionExecutor` ⇑|> `F1ActionExecutorPort`/`F2ActionExecutorPort` | **Realization** | `F1SavingsActionExecutor.java:30`, `F2BudgetActionExecutor.java:27` |
| `ActionPlanningService` → dispatcher → executor ports | Association | `ActionPlanningService.java:21`; `ProductionOwnerActionDispatcher.java:22–23` |

### Cross-feature integration boundaries

| Boundary | Type | Evidence |
|---|---|---|
| F2 → F1: `F1EvidenceAdapter`... rather `BudgetPlannerService` reads F1 via `F1ReadAdapter` | Dependency, **read-only** | `BudgetPlannerService.java:58`; adapter reads transactions/balances only |
| F3 → F1 (evidence): `F1EvidenceAdapter` → `TransactionService`, `FinancialSummaryService` | Dependency, **read-only** | Adapter fields (F1EvidenceAdapter.java:69–70); adapter never mutates |
| F3 → F2 (evidence): `F2EvidenceAdapter` → `BudgetPlannerService` (through `F2ReadAdapter`) | Dependency, **read-only** | "The adapter holds the F2ReadAdapter interface only" (F2EvidenceAdapter.java:22); wired via `DefaultF2ReadAdapter(budgetPlanner)` (AppLauncher.java:437) |
| F3 → F1 mutation: `F1SavingsActionExecutor` → `SavingsService` | Dependency, **owner-authorised mutation** | Executor bound to `savings` in AppLauncher.java:446; comment: "owner services remain the sole mutation authorities" |
| F3 → F2 mutation: `F2BudgetActionExecutor` → `BudgetPlannerService` | Dependency, **owner-authorised mutation** | AppLauncher.java:453 |

**Ownership statement:** Feature 3 does **not** own or persist F1/F2 financial records. Its only write path is the two action executors, which delegate to the F1/F2 owner services. The diagram draws evidence access as read-only dependencies and the executor path separately.

### Shared infrastructure

| Relationship | Type | Evidence |
|---|---|---|
| `AppLauncher` → `IdCounterManager` | Dependency (creates, registers) | AppLauncher.java:281–283 |
| `IdCounterManager` → `TransactionService` | Dependency (ID supplier) | `f1Counters.transactionIdSupplier()` (AppLauncher.java:364–365) |
| `IdCounterManager` → `BudgetPlannerService` | Dependency (IDs via `F2SharedCounterAdapter`/`IdCounterRepository`) | AppLauncher.java:405–408 |
| `IdCounterManager` → F3 services | Dependency | Referenced in `AdvisoryFacade`, `AssessmentPersistenceStartupService` (grep-verified) |
| `AdvisoryGuidanceService` → `AIHelper` | Dependency (transport) | `AIHelperTransportAdapter implements AiTransportPort` delegating to `AIHelper.ask` (AIHelperTransportAdapter.java:9; default wiring AdvisoryGuidanceService.java:53) |

---

## 3. Uncertain / Inferred Relationships

1. **`AdvisorView` → `GoalManagementService`** — verified as a view-level dependency (AdvisorView.java:47), but the diagram groups it under "AdvisorView uses Backend". The arrow drawn to `GoalManagementService` is accurate in direction.
2. **F2EvidenceAdapter → BudgetPlannerService** — the dependency is *indirect*: the adapter holds only the `F2ReadAdapter` interface, satisfied at runtime by `DefaultF2ReadAdapter` (which wraps `BudgetPlannerService`, AppLauncher.java:437). The diagram draws the arrow to `BudgetPlannerService` for readability; the interface hop is documented here and omitted from the diagram (`DefaultF2ReadAdapter` was excluded as a minor pass-through).
3. **`AdvisoryFacade` → `ActionPlanningService`** — the link is a `BiFunction` hook field (AdvisoryFacade.java:82), not a direct field; it is wired to the lifecycle-built planning service. Drawn as a dependency, which matches actual coupling strength.
4. **`FinancialSummaryService` → `SavingsService`** — injected as a constructor dependency (AppLauncher.java:397); drawn as a read dependency, matching the summary use case.
5. **Domain-model collapsed classes** (`F1Domain`, `F2Domain`) are presentation groupings, not single classes; each member exists at the cited package.

## 4. Architectural Boundaries Explained

- **Frontend never persists or calculates** (`AppLauncher` javadoc, spec §15/§6.2): views only consume ready services from `Backend`.
- **F2 reads F1 through one interface** (`F1ReadAdapter`): enforced by construction — `BudgetPlannerService` has no reference to any concrete F1 class.
- **F3 reads F1/F2 through evidence adapters** implementing `Feature3EvidenceRetriever`; `F2EvidenceAdapter` is further restricted to the `F2ReadAdapter` interface, so no F3 class compiles against concrete F1/F2 classes except through composition-root wiring.
- **Mutation sovereignty:** only F1/F2 owner services mutate financial records. F3's action executors are explicitly "owner-authorised" adapters (AppLauncher.java:438–455), dispatched via `OwnerActionDispatcher`.
- **Shared counters:** one `IdCounterManager` over `data/id_counters.txt` serves all three features with per-feature adapters (`F1SharedCounterFactory`, `F2SharedCounterAdapter`); the rest of F1 uses session-local counters (AppLauncher.java:481–484).

## 5. Deliberately Excluded Classes (with reasons)

- **~30 second-tier F1 services/stores** (OpeningBalance, Category, Adjustments, DebtCommitment/PaymentAllocation, PayLater, Subscription, QuickAdd + their FileStores): same repeating Store/FileStore/Service pattern; showing one representative set keeps the slide readable.
- **F2's 8 store classes and 9 model classes** (except the collapsed domain note): internally owned by the service.
- **`DefaultF2ReadAdapter`**: trivial pass-through satisfying `F2ReadAdapter`; documented in §3.2 instead.
- **`advisor/storage/**`** (codec, persistence, repository, WAL, array): F3-internal persistence plumbing (~40 classes).
- **`advisor/ai/*`** beyond `AdvisoryGuidanceService` (classifier, session manager, prompt builder, history store, purge service, etc.): internals of the guidance pipeline.
- **`advisor/action/*`** beyond the two executors, two ports and planning service (registries, factories, policies, request/response records): detail.
- **`advisor/exception/*`, `advisor/monitoring`, enums and records** across packages: no architectural edges.
- **Frontend utilities** (`Fx`, `Icons`, `Appearance`, `TxCards`, `AppearanceView`): presentation helpers with no backend edges.

## 6. PlantUML Rendering

Rendered successfully with PlantUML 1.2024.8 (`java -jar plantuml.jar -tpng`) → `SSBT_High_Level_Class_Diagram.png`. No syntax errors were reported. (Re-rendered after the focused validation pass in §7.)

## 7. Focused Final Validation Pass (2026-12-10)

A second pass verified every displayed class/interface name against the source. Corrections applied to the **existing** `.puml` (no redesign, no scope change):

1. **`AdvisoryFacade.generateAdvice()` — INCORRECT, removed.** No `generateAdvice` method exists anywhere in the source (grep across `src/main/java` returns nothing). The facade's actual high-level API is `requestAssessment(AdvisoryRequest)` (AdvisoryFacade.java:182), `requestFullAssessment(...)` (:247), and `requestGuidance(AdvisoryGuidanceRequest)` (:412). The diagram now shows `+requestAssessment()` as the single facade operation, per the high-level scope.
2. **`F1EvidenceAdapter` — verified.** `public final class F1EvidenceAdapter implements Feature3EvidenceRetriever` (F1EvidenceAdapter.java:67); holds 4 required F1 services (`TransactionService`, `FinancialSummaryService`, `AccountBookService`, `FinancialAdjustmentService`) plus 6 optional — read-only by construction. No change needed.
3. **`F2EvidenceAdapter` — verified.** `public final class F2EvidenceAdapter implements Feature3EvidenceRetriever` (F2EvidenceAdapter.java:38); holds `private final F2ReadAdapter f2` (line 45) — the F2 read boundary only. No change needed.
4. **`F2ReadAdapter` — verified.** `public interface F2ReadAdapter` (budgetplanner/integration/F2ReadAdapter.java:31), implemented by `DefaultF2ReadAdapter` (line 24), which wraps `BudgetPlannerService`. Interface retained on the diagram; implementation excluded per §5.
5. **`AiTransportPort` — verified.** `public interface AiTransportPort` with `String ask(String prompt)` (AiTransportPort.java:9–12); production implementation is `AIHelperTransportAdapter` delegating to `AIHelper.ask(String)` (AIHelper.java:59). Diagram edge label updated to "AI transport (via AIHelperTransportAdapter)".
6. **`AIHelper` — verified correct.** Exact class name is `AIHelper` (`public class AIHelper`, service/AIHelper.java:20) — no renaming needed. (The sketch spelling "AI Helper" does not appear in source and was not used.)
7. **UML line semantics corrected.** Field-backed associations switched from dashed dependency arrows (`..>`) to solid association lines (`-->`): `TransactionService→AccountBookService`, `FinancialSummaryService→AccountBookService/SavingsService`, all service→FileStore edges, service→domain-model ownership edges, `BudgetPlannerService→F1ReadAdapter`, adapter→F1-service reads, `BudgetPlannerService→BudgetPlannerRepository`, `AdvisoryFacade→EvidenceAssembler/AdvisoryGuidanceService`, `EvidenceAssembler→Feature3EvidenceRetriever`, and `AdvisoryGuidanceService→AIHelper`. Dashed arrows are now reserved for true dependencies: construction (`AppLauncher..>Backend`, lifecycle `constructs`), static calls (`AdvisoryFacade..>FinancialAssessmentEngine`), hook-based coupling (`AdvisoryFacade..>ActionPlanningService`), and temporary usage.
8. **Read-only boundaries labeled.** Cross-feature evidence edges now carry explicit labels: "read-only evidence (F1 → F3 boundary)" ×2 and "read-only evidence (F2 → F3 boundary)". The F2→F1 edge already read "reads F1 income/expenses (read-only boundary)".
9. **Layout.** The existing package layout was preserved; routing/spacing improved only via the corrected line styles and existing `nodesep`/`ranksep` settings. No classes added or removed; no attributes or method signatures added beyond the one facade operation.

All items re-verified by grep/read of the source immediately before editing. No Java source, configuration, or Git state was modified.

## 7. Documentation vs Implementation Differences Noted

- The `AppLauncher` javadoc says it "opens the Swing main window", but the actual GUI is **JavaFX** (`BudgetTrackerApp extends Application`, `Application.launch`). The diagram follows the implementation.
- Documentation-level cross-feature contracts mention "no direct mutation path"; the implementation does contain one sanctioned mutation path (the action executors), explicitly approved as owner-authorised. The diagram labels it accordingly rather than hiding it.
