# SMART STUDENT BUDGET TRACKER

## Main Project README

| Metadata | Details |
|---|---|
| Project | Smart Student Budget Tracker |
| Course | WIX1002 — Fundamentals of Programming |
| Institution | Universiti Malaya |
| Project Weightage | 15% |
| Application Type | Single-User Local Desktop Application |
| Backend | Java |
| Frontend | GUI-based application |
| Data Persistence | TXT Files |
| Currency | MYR |
| Document | Main Project README |
| Version | 1.0 |
| Document Status | APPROVED |
| Usage Readiness | Approved for operational use and implementation reference |

---

## Quick Start: Run Penny Wise as a Windows App (.exe)

**Just want to use it?** Download [`release/PennyWise-windows.zip`](release/PennyWise-windows.zip), unzip it outside OneDrive, and double-click `PennyWise\PennyWise.exe`. Java is not needed.

**To build it yourself,** you only need **JDK 25** (for example Eclipse Temurin 25). Maven is not required.

1. Double-click **`build-exe.cmd`** in the project root. This takes about a minute the first time.
2. Open the **Penny Wise** shortcut the build puts on your Desktop, or run **`dist\PennyWise\PennyWise.exe`**.

The build also creates `PennyWise-windows.zip` and copies it to `release\`. Commit that file to publish a new version. Anyone can unzip it and run `PennyWise.exe` without installing Java, because the app carries its own Java runtime.

- **OneDrive:** if the project folder is inside OneDrive, the app is built to `%USERPROFILE%\PennyWise-app` instead of `dist\`. This stops OneDrive from syncing or locking about 130 MB of runtime files while you use them.
- Your data is saved in `%LOCALAPPDATA%\PennyWise\data`.
- To use the AI Advisor, copy `config\config.txt.example` to `%LOCALAPPDATA%\PennyWise\config\config.txt` and add your API key there.
- Only `release\` is tracked. Other `.exe` and `.zip` files, including `dist\`, stay git-ignored.
- To build an installer (`.msi` or setup `.exe`) for every platform, use the **PKG-05 Cross-Platform Packaging** GitHub Actions workflow.

---

## 1. Project Overview

Smart Student Budget Tracker is a single-user desktop financial management application developed for the WIX1002 Fundamentals of Programming project at Universiti Malaya.

The application is designed to help students:

- Record and manage actual financial transactions.
- Monitor their financial position.
- Allocate income and establish monthly spending budgets.
- Monitor budget utilisation and spending behaviour.
- Manage savings, debt and financial goals.
- Obtain AI-assisted financial insights and guidance.

The system consists of three integrated features supported by a shared Java backend.

Java is the authoritative source for financial calculations, validation, business rules and official financial records.

AI is used as an advisory and explanatory component. It must not independently modify official financial records or replace Java's financial calculations.

## 2. Project Scope & Repository Boundary

### 2.1 Project Directory Boundary

**Only the `SmartSttudentBudgetTracker/` directory is within the scope of this project.**

All developers and AI agents working on Smart Student Budget Tracker must read, use and modify project materials only within this directory, subject to their assigned responsibilities and permissions.

Other directories at the repository root are separate materials and are unrelated to this project.

For example:

- `Viva1/` contains viva and course-learning materials.
- Other repository-root directories may contain unrelated learning or academic materials.

These directories must not be:

- Treated as Smart Student Budget Tracker project documentation.
- Used as sources of project requirements or technical decisions.
- Analysed as part of this project's implementation.
- Modified as part of this project's development work.

The existence of these directories in the same Git repository does not make them part of this project's scope.

### 2.2 Project Root

The project root is:

`SmartSttudentBudgetTracker/`

All project-specific documentation, specifications, source code, tests, data and deliverables must be organised within this directory.

## 3. Main System Features

The application consists of three major features.

### 3.1 Feature 1 — Financial Tracker

**Owner: Amzar**

Financial Tracker is the authoritative owner of actual financial records.

Its responsibilities include:

- Transaction Management.
- Account Book.
- Financial Summary.
- Transaction History.
- Refund Management.
- Opening Balance Management.
- Financial Adjustment.
- Savings Management.
- Savings Interest Management.
- Debt Management.
- Natural Language Quick-Add.
- Subscription & Fee Radar.

Financial Tracker owns actual transactions, balances, savings records and debt records.

Other features must consume its validated data through the agreed integration boundaries.

### 3.2 Feature 2 — Budget Planner

**Owner: Fawwaz**

Budget Planner manages financial planning and allocation.

Its responsibilities include:

- Income Allocation.
- Monthly Budget Management.
- Budget Category Management.
- Category Mapping.
- Budget Utilisation.
- Budget Monitoring and Alerts.
- Priority Ranking.
- Revision History.

Budget Planner manages planned allocations and spending budgets.

It does not execute actual financial transactions.

### 3.3 Feature 3 — Financial Advisor

**Owner: Khairul**

Financial Advisor interprets validated financial information and provides financial assessment, insights and guidance.

Its responsibilities include:

- Financial Assessment.
- Financial Insights.
- Financial Guidance.
- Financial Action Planning.
- Progress Monitoring.
- Advisory Management.
- Financial Goal Management.

Financial Advisor reads validated information from Feature 1 and Feature 2.

It must request changes through the appropriate owning feature rather than directly overwriting another feature's official records.

## 4. Team Responsibilities

The project has four team members.

| Member | Primary Role | Responsibilities |
|---|---|---|
| Khairul | Project Leader; F3 Owner; Backend & Integration Lead | Feature 3 development, backend-to-backend integration coordination, F3 integration and project-level review |
| Nizar | Frontend Owner | GUI development and frontend-to-backend integration |
| Fawwaz | F2 Owner; Report Coordinator | Feature 2 development and report coordination |
| Amzar | F1 Owner; AIHelper Contributor; Presentation & Video Coordinator | Feature 1 development, AIHelper implementation contribution and presentation/video coordination |

### 4.1 Backend-to-Backend Integration

Backend-to-backend integration is handled exclusively by backend developers:

- Khairul
- Fawwaz
- Amzar

Khairul coordinates overall backend integration.

Each feature owner remains responsible for the correctness of their own feature's business logic, interfaces and integration behaviour.

Backend integration coordination does not transfer ownership of another feature's implementation to Khairul.

### 4.2 Frontend-to-Backend Integration

Nizar owns the integration between the frontend and the completed backend.

Nizar is responsible for ensuring that the GUI communicates with the Java backend correctly.

Frontend ownership does not include backend business logic or backend-to-backend integration.

### 4.3 Documentation and Presentation

- Fawwaz coordinates the project report.
- Amzar coordinates presentation and video preparation/editing.
- Nizar prepares relevant GUI documentation and screenshots.
- Each member documents and presents their own implementation.
- Khairul documents his own implementation and reviews/approves project outputs as Project Leader.

## 5. Mandatory Programming Requirements

The implementation must comply with the WIX1002 project requirements.

### 5.1 Java Backend

Java must handle:

- Business logic.
- Financial calculations.
- Data validation.
- Data processing.
- File I/O.
- Exception handling.
- Official financial state.

The frontend must use the Java backend for processing.

### 5.2 Graphical User Interface

A graphical user interface is mandatory.

A console-only implementation is not acceptable.

Genuine user input must be collected through the application's interface. The lecturer's clarification permits GUI-based input; a production console menu using `Scanner` is not required.

### 5.3 Mandatory Java Concepts

The following concepts and restrictions apply:

**Mandatory:**

1. Plain Java arrays for object storage.
2. Separate integer counters for tracking stored objects.
3. Inheritance is mandatory: implement at least one justified level of inheritance.
4. Java File I/O.

**Recommended when justified by the application design:**

- Polymorphism through meaningful overridden behaviour.
- Application-specific custom exception classes for meaningful error conditions.

The AI-specific `AIServiceException` fallback remains mandatory under the AI integration requirements.

**Java Collections Framework classes must not be used for object storage.**

Examples of prohibited object-storage structures include:

- `ArrayList`
- `LinkedList`
- `HashMap`
- Other Java Collections Framework implementations.

Mandatory array-based storage must not be replaced with Java Collections for convenience.

## 6. Financial and Data Standards

The following project-wide standards apply.

| Area | Standard |
|---|---|
| Currency | MYR (Malaysian Ringgit) |
| Monetary representation | `BigDecimal` |
| Monetary precision | 2 decimal places |
| Date representation | ISO `YYYY-MM-DD` |
| Object storage | Plain Java arrays |
| Object counters | Separate integer counters |
| Persistence | TXT files |
| Character encoding | UTF-8 |
| Record delimiter | Pipe `|` |
| Unique identifiers | Stable and never reused |

Java remains authoritative for all official financial calculations.

Derived financial values should be calculated by Java rather than treated as independent authoritative records unless an approved requirement specifies historical snapshots or revision evidence.

## 7. Data Persistence

All persistent application data must be stored in TXT files.

The application must correctly reload persistent data after restarting.

The approved general serialization conventions include:

- UTF-8 encoding.
- Pipe-delimited fields.
- One record per line.
- Explicit file headers identifying format, schema version and entity type.
- Escaping for delimiters and special characters.
- Explicit distinction between empty strings and null values.
- Validation of supported schema versions.

The application must not silently overwrite corrupted or unsupported data.

Data recovery must preserve the original files and follow the approved recovery procedures.

The shared identifier counter file is:

`id_counters.txt`

Feature-specific data files must follow the approved inventory and ownership boundaries.

## 8. AI Integration

AI integration is part of the project, but AI must remain subordinate to Java business logic.

### 8.1 AIHelper

The project uses a central `AIHelper` boundary.

The agreed method signature is:

`String ask(String prompt)`

AIHelper implementation is contributed by Amzar.

Khairul is responsible for integrating AIHelper into Feature 3.

### 8.2 AI Integration Requirements

- API keys must never be hardcoded in Java source files.
- API credentials must not be committed or pushed to GitHub.
- API keys must be loaded from local configuration.
- AI requests must be handled through the approved AIHelper boundary.
- AI unavailability must not disable core financial operations.
- AI must not independently modify official financial records.
- Java remains authoritative for financial calculations and validation.
- AI failures must be handled explicitly.

### 8.3 AI Response Logging

Every AI response shown to the user must first be saved to:

`ai_log.txt`

If logging fails:

- The AI response must not be displayed.
- The application must use an appropriate disclosed fallback.

AI output must not be treated as verified financial data.

## 9. Integration Principles

The three features must operate as one integrated application while preserving their ownership boundaries.

| Data or Operation | Authoritative Owner |
|---|---|
| Actual transactions and balances | Feature 1 |
| Savings and debt records | Feature 1 |
| Income allocation and monthly budgets | Feature 2 |
| Budget utilisation and budget alerts | Feature 2 |
| Financial assessment and insights | Feature 3 |
| Financial guidance and action planning | Feature 3 |
| Financial goals | Feature 3 |

Important integration principles:

1. Feature 1 owns actual financial records.
2. Feature 2 consumes relevant validated transaction data from Feature 1.
3. Feature 3 consumes validated information from Feature 1 and Feature 2.
4. Feature 3 cannot directly overwrite records owned by Feature 1 or Feature 2.
5. Cross-feature actions must follow the approved data contracts and execution rules.
6. Successful source persistence and downstream recalculation are separate outcomes.
7. A downstream recalculation failure must not automatically roll back a successfully persisted source transaction.
8. Missing data must not be silently interpreted as zero.
9. AI failure must not disable core financial functionality.

## 10. Documentation Structure

All working project documentation must use Markdown (`.md`).

This includes:

- Project overview.
- Functional specifications.
- Integration documentation.
- Technical design.
- Development workflow.
- GitHub conventions.
- Responsibility matrices.
- AI agent instructions.
- Change-control documentation.

Final formal project reports may use DOCX and PDF as required by the submission guidelines.

### 10.1 Intended Documentation Directories

| Directory | Purpose |
|---|---|
| `docs/project/` | Project overview, responsibilities and governance |
| `docs/specifications/` | Approved functional specifications and project requirements |
| `docs/integration/` | Integration architecture, contracts and acceptance criteria |
| `docs/technical-design/` | Technical design and implementation decisions |
| `docs/agent-instructions/` | Individual AI agent instructions |
| `reference/human-only/` | Lecturer-provided reference documents and report template |

### 10.2 Document Authority

Project documentation must follow this authority hierarchy:

1. Official WIX1002 Project Guidelines and lecturer clarifications.
2. Approved feature specifications.
3. Approved Phase 4 and Phase 5 decisions.
4. Approved Phase 6 responsibility and workflow documents.
5. Approved technical designs.
6. Individual AI agent instructions.

Source code and test results provide implementation evidence. They do not independently override approved requirements.

### 10.3 Document Status

Working documents may use the following status labels:

- `DRAFT`
- `UNDER_REVIEW`
- `APPROVED`
- `SUPERSEDED`
- `DEFERRED`

Approval of content does not automatically mean that a document is ready for repository deployment.

## 11. Versioning Policy

The project uses the following document versioning convention.

| Version | Meaning |
|---|---|
| `v0.1`, `v0.2`, ... | Drafts and revisions before final release |
| `v1.0` | First approved and deployment-ready release |
| `v1.1`, `v1.2`, ... | Minor revisions after release |
| `v2.0` | Major revision after release |

A document remains at `v0.x` while it is being reviewed, amended, formatted or prepared for deployment.

Only when the document is fully approved, finalised and ready to be placed in the repository may it be released as `v1.0`.

Content approval and release readiness must be tracked separately.

## 12. GitHub Development Workflow

The project uses GitHub for version control and collaboration.

### 12.1 Branching

The `main` branch is the protected integration baseline.

Developers must work on separate branches.

Suggested branch naming conventions:

- `feature/<scope>`
- `fix/<scope>`
- `docs/<scope>`
- `refactor/<scope>`
- `test/<scope>`

Direct commits or pushes to `main` are not permitted under the proposed protected-branch workflow.

### 12.2 Commit Convention

Use the following format:

`<type>(<scope>): <description>`

Suggested commit types:

- `feat`
- `fix`
- `docs`
- `test`
- `refactor`
- `chore`
- `build`

### 12.3 Pull Requests

Pull Requests should include:

- Purpose.
- Scope.
- Related requirements.
- Summary of changes.
- Testing evidence.
- Risks or known limitations.
- Relevant screenshots or other implementation evidence.

Changes must be reviewed and approved before merging.

AI agents must not approve or merge their own changes without explicit authorisation.

Shared components require appropriate review before integration.

## 13. AI Agent Development Rules

AI agents are development assistants, not project authorities.

Every AI agent must:

1. Respect the project directory boundary.
2. Read the project README and relevant approved project documents.
3. Follow its assigned agent instruction file.
4. Preserve approved decisions.
5. Respect feature ownership boundaries.
6. Follow mandatory WIX1002 programming restrictions.
7. Avoid inventing requirements or claiming unverified implementation progress.
8. Identify unresolved technical decisions rather than silently deciding them.
9. Provide implementation and testing evidence.
10. Never expose or commit API credentials.

### 13.1 Universal Reading Protocol

Before starting assigned work, an AI agent must read the relevant documents within `SmartSttudentBudgetTracker/`.

The general reading order is:

1. `README.md`
2. `docs/project/PROJECT_OVERVIEW.md`
3. `docs/project/DEVELOPER_RESPONSIBILITY_MATRIX.md`
4. `docs/project/DEVELOPMENT_WORKFLOW.md`
5. `docs/project/GITHUB_CONVENTIONS.md`
6. `docs/project/DOCUMENT_AUTHORITY_AND_CHANGE_CONTROL.md`
7. Relevant feature specification.
8. Relevant integration and technical-design documents.
9. Its assigned individual agent instruction.

An agent must not use materials outside `SmartSttudentBudgetTracker/` as project references.

## 14. Testing and Completion Criteria

Implementation is not considered complete merely because the code compiles.

Relevant testing must cover:

- Functional correctness.
- Financial calculation accuracy.
- Input validation.
- Exception handling.
- TXT persistence.
- Data reload after restart.
- Integration behaviour.
- Failure handling.
- GUI interaction.
- Compliance with mandatory Java requirements.

Testing evidence must be recorded and made available for review.

A feature is ready for integration when its owner has completed the required implementation, validation and relevant tests, and its integration boundary is documented.

## 15. Repository Structure

The following structure reflects the current repository boundary and the Maven project layout. `Viva1/` is a separate academic directory and is outside the Smart Student Budget Tracker project scope.

```text
Repository Root/
│
├── .gitignore
├── README.md                         # Repository-level README
├── Viva1/                            # Separate viva materials; outside SSBT scope
│
└── SmartSttudentBudgetTracker/       # Smart Student Budget Tracker project root
    │
    ├── .mvn/
    │   └── wrapper/
    │       └── maven-wrapper.properties
    ├── mvnw
    ├── mvnw.cmd
    ├── pom.xml
    ├── README.md                     # Main project README
    │
    ├── reference/
    │   └── human-only/
    │       ├── WIX1002_Hackathon_Project_Instructions.pdf
    │       └── WIX1002_Project_Report_Template.docx
    │
    ├── docs/
    │   ├── project/
    │   │   ├── PROJECT_OVERVIEW.md
    │   │   ├── DEVELOPER_RESPONSIBILITY_MATRIX.md
    │   │   ├── DEVELOPMENT_WORKFLOW.md
    │   │   ├── GITHUB_CONVENTIONS.md
    │   │   └── DOCUMENT_AUTHORITY_AND_CHANGE_CONTROL.md
    │   │
    │   ├── specifications/
    │   │   ├── FEATURE_1_FINANCIAL_TRACKER.md
    │   │   ├── FEATURE_2_BUDGET_PLANNER.md
    │   │   ├── FEATURE_3_FINANCIAL_ADVISOR.md
    │   │   └── WIX1002_PROJECT_GUIDELINES.md
    │   │
    │   ├── integration/
    │   │   ├── INTEGRATION_ARCHITECTURE.md
    │   │   ├── CROSS_FEATURE_DATA_CONTRACTS.md
    │   │   └── INTEGRATION_ACCEPTANCE_CRITERIA.md
    │   │
    │   ├── technical-design/
    │   └── agent-instructions/
    │
    ├── src/
    │   ├── main/
    │   │   ├── java/
    │   │   └── resources/
    │   └── test/
    │       ├── java/
    │       └── resources/
    │
    ├── data/
    └── output/

```

The `technical-design/` directory may remain empty until its design documents are prepared. The `agent-instructions/` directory contains the approved Universal AI Agent Onboarding Protocol and the individual AI agent instructions. The `src/` tree follows Maven's standard directory layout. Generated build output such as `target/` is not part of the source documentation baseline.

The existing `Viva1/` directory must remain separate and must not be modified as part of Smart Student Budget Tracker development, except for changes explicitly authorised by the user.

## 16. Human-Only Reference Documents

The following documents are intended for human developers and report preparers:

| Document | Purpose |
|---|---|
| `WIX1002_Hackathon_Project_Instructions.pdf` | Lecturer-provided project instructions |
| `WIX1002_Project_Report_Template.docx` | Original project report template |

AI agents do not need to read these files.

Requirements relevant to implementation and AI agents must be represented in the appropriate Markdown project documentation.

The original contents of the lecturer-provided PDF and report template must be preserved when applying the approved filename changes.

## 17. Final Deliverables

All final project deliverables must be placed in:

`SmartSttudentBudgetTracker/output/`

Expected deliverables include:

- Final project report in DOCX.
- Final project report in PDF.
- Final source-code submission ZIP.
- Required supporting submission files.
- Final presentation and demonstration video, where applicable.

The final submission ZIP must not contain:

- `.git` repository metadata.
- API keys or credentials.
- Secret-bearing `config.txt` files.
- Personal financial data.
- Unnecessary build artifacts.

The final submission must be checked against the official WIX1002 requirements before delivery.

## 18. Project Phase Status

The project has completed the following preparation phases:

| Phase | Description | Status |
|---|---|---|
| Phase 1 | Initial Functional Planning | COMPLETED |
| Phase 2 | Functional Analysis and Development | COMPLETED |
| Phase 3 | Functional Specification Finalisation | COMPLETED |
| Phase 4 | System-wide Functional Review and Hardening | CLOSED |
| Phase 5 | Integration & Development Criteria | CLOSED |
| Phase 6 | Task Redistribution | CLOSED |
| Phase 7 | Agentic Engineering | IN PROGRESS |

Phase 7 is the development execution phase.

Its proposed work structure includes documentation deployment, AI agent onboarding, technical design, backend foundation, feature development, frontend development, integration, testing and final hardening.

The detailed execution sequence is governed by the relevant approved project documents.

---

## 19. Governing Principles

The following principles govern Smart Student Budget Tracker development:

1. Approved project requirements take precedence over generic implementation preferences.
2. Feature ownership boundaries must be preserved.
3. Java remains authoritative for financial logic and official financial state.
4. AI must remain advisory and must not independently modify official financial records.
5. Mandatory WIX1002 programming restrictions must be followed.
6. Persistent data must be stored in TXT files and correctly reloaded.
7. Integration must preserve financial consistency and data ownership.
8. Project documentation and implementation evidence must remain traceable.
9. Developers and AI agents must respect the project directory boundary.
10. No unapproved change may silently override the established project baseline.

**The project scope is `SmartSttudentBudgetTracker/` only. Materials outside this directory are not part of this project's development context.**

---

**END OF DOCUMENT**
