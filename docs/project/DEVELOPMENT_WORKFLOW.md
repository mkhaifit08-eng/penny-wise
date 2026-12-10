# DEVELOPMENT WORKFLOW
## Smart Student Budget Tracker

| Metadata | Details |
|---|---|
| Project | Smart Student Budget Tracker |
| Course | WIX1002 — Fundamentals of Programming |
| Institution | Universiti Malaya |
| Document | Development Workflow |
| Version | 1.0 |
| Document Status | APPROVED |
| Usage Readiness | Approved for operational use and implementation reference |
| Authority | Project Development and Collaboration Workflow |

---

## 1. Purpose

This document establishes the standard development workflow for Smart Student Budget Tracker.

It defines how project members:

1. Prepare their development environment.
2. Obtain and maintain the latest project code.
3. Create and manage development branches.
4. Implement assigned tasks.
5. Test their changes.
6. Commit and push changes.
7. Submit Pull Requests.
8. Review and integrate contributions.
9. Handle integration issues.
10. Maintain project consistency.

The workflow applies to all four project members and AI coding agents working under their respective developers.

## 2. Development Principles

All development activities must follow these principles.

### 2.1 Work Within Assigned Responsibilities

Each developer must work within their assigned feature or responsibility.

| Developer | Development Scope |
|---|---|
| Khairul | Feature 3 and backend integration coordination |
| Nizar | Frontend and frontend-to-backend integration |
| Fawwaz | Feature 2 |
| Amzar | Feature 1 and AIHelper implementation contribution |

A developer must not independently modify another feature's business logic without explicit authorisation.

### 2.2 Preserve Approved Requirements

Implementation must follow:

- Approved functional specifications.
- Approved Phase 4 and Phase 5 decisions.
- Approved Phase 6 responsibility allocation.
- Approved integration contracts.
- Approved technical designs, once established.

If an implementation requirement is unclear or contradictory, the developer must identify the issue and seek clarification rather than silently changing the approved baseline.

### 2.3 Java Backend Authority

Java remains authoritative for:

- Business logic.
- Financial calculations.
- Validation.
- Financial state.
- Persistence.
- Exception handling.

The frontend must use the Java backend for processing.

### 2.4 Mandatory WIX1002 Restrictions

Development must preserve the mandatory requirements:

- Plain Java arrays for object storage.
- Separate integer counters.
- Inheritance is mandatory: implement at least one justified level of inheritance.
- Java File I/O.
- TXT persistence.
- GUI-based user interaction.

Polymorphism and application-specific custom exceptions are recommended when justified by the application design. They must not be introduced artificially merely to satisfy a checklist. The AI-specific `AIServiceException` fallback remains mandatory.

Java Collections Framework classes must not be used for object storage.

## 3. Project Directory Boundary

All project development activities must take place within:

`SmartSttudentBudgetTracker/`

This is the only project directory in scope.

Developers and AI agents must not treat other repository-root directories, including `Viva1/`, as project sources or implementation references.

The project structure is governed by the approved Main Project README.

Project-specific files must remain within the project directory.

## 4. Development Environment Preparation

Before implementation, each developer must ensure that their environment is ready.

### 4.1 Required Environment

The confirmed project development environment uses:

- JDK 25 LTS (Eclipse Temurin distribution).
- Maven Wrapper, using the project-configured Maven 3.10.2 distribution.
- Git and GitHub repository access.
- The selected frontend development environment, once its technology has been confirmed.

A separate global Maven installation is not required. Developers must use the Maven Wrapper supplied in the project root so that the project build uses the configured Maven distribution.

### 4.2 Environment Verification

Each developer should verify:

```bash
java -version
javac -version
git --version
```

Run the Maven build through the wrapper:

**Windows PowerShell:**

```powershell
.\mvnw.cmd clean test
```

**macOS / Linux:**

```bash
./mvnw clean test
```

The frontend developer must additionally verify the required frontend tooling after its technology has been selected. A successful Maven lifecycle does not prove that tests were executed; test execution must be reported accurately, including when no test classes exist yet.

### 4.3 Local Configuration

Local configuration files may contain environment-specific values and credentials.

Such files must not be committed if they contain secrets.

API keys must never be included in source code, commits, Pull Requests or the submission ZIP.

## 5. GitHub Workflow

The project uses a branch-based Git workflow.

The `main` branch is the protected integration baseline.

Developers must work on separate branches and submit changes through Pull Requests.

### 5.1 Initial Repository Setup

For a developer who has not cloned the repository:

```bash
git clone <repository-url>
cd <repository-directory>
```

The developer must then navigate to:

```text
SmartSttudentBudgetTracker/
```

All subsequent project work must respect the project directory boundary.

### 5.2 Synchronising the Local Repository

Before starting new work:

```bash
git switch main
git pull origin main
```

This ensures that the local baseline is updated.

If the developer has unfinished work, that work must be preserved before switching branches or synchronising.

### 5.3 Creating a Development Branch

Create a separate branch for the assigned task.

Suggested naming conventions:

| Branch Type | Naming Convention |
|---|---|
| Feature | `feature/<scope>` |
| Bug fix | `fix/<scope>` |
| Documentation | `docs/<scope>` |
| Refactoring | `refactor/<scope>` |
| Testing | `test/<scope>` |

Examples:

```bash
git switch -c feature/financial-tracker
git switch -c feature/budget-planner
git switch -c feature/financial-advisor
git switch -c feature/frontend
```

A branch should have a clear and focused purpose.

### 5.4 Development and Local Changes

During implementation, developers should regularly inspect their changes:

```bash
git status
git diff
```

Only files relevant to the assigned task should be included in a commit.

Developers must avoid committing:

- API keys.
- Passwords.
- Secret configuration files.
- Personal financial data.
- Unrelated files.
- Unnecessary generated build artifacts.

### 5.5 Commit Convention

Use the following commit format:

`<type>(<scope>): <description>`

Supported commit types:

| Type | Purpose |
|---|---|
| `feat` | New functionality |
| `fix` | Bug correction |
| `docs` | Documentation changes |
| `test` | Test additions or modifications |
| `refactor` | Internal code restructuring |
| `chore` | Maintenance tasks |
| `build` | Build-system changes |

Examples:

```bash
git commit -m "feat(financial-tracker): add transaction management"
git commit -m "fix(budget-planner): correct budget utilisation calculation"
git commit -m "docs(project): update development workflow"
git commit -m "test(financial-advisor): add goal lifecycle tests"
```

Commit messages must describe the actual changes.

### 5.6 Pushing a Branch

Push the development branch:

```bash
git push -u origin <branch-name>
```

Developers must not push their unfinished implementation directly to `main`.

## 6. Pull Request Workflow

Changes are integrated into `main` through Pull Requests.

### 6.1 Creating a Pull Request

After completing the assigned changes:

1. Push the development branch.
2. Open a Pull Request against `main`.
3. Provide a clear description of the changes.
4. Identify the relevant feature or task.
5. Include testing evidence.
6. Identify known limitations or risks.

### 6.2 Pull Request Content

Every Pull Request should contain:

| Section | Required Information |
|---|---|
| Purpose | Why the change is necessary |
| Scope | Which components or files are affected |
| Requirements | Relevant approved requirements |
| Changes | Summary of implementation |
| Testing | Tests performed and results |
| Risks | Known issues or limitations |
| Evidence | Relevant screenshots, logs or test output |

### 6.3 Review and Approval

Pull Requests must be reviewed and approved before merging.

Reviewers should verify:

- Correctness of the implementation.
- Compliance with approved requirements.
- Respect for feature ownership.
- Financial calculation accuracy, where relevant.
- Data persistence behaviour.
- Integration compatibility.
- Mandatory WIX1002 compliance.
- Absence of credentials or sensitive data.

AI agents must not approve or merge their own changes without explicit authorisation.

### 6.4 Merging

Only reviewed and approved Pull Requests may be merged into `main`.

The project must preserve a traceable history of integrated changes.

## 7. Feature Development Workflow

Each feature owner follows a consistent implementation process.

### 7.1 Understand the Assigned Requirements

Before coding:

1. Read the relevant approved feature specification.
2. Review applicable approved decisions.
3. Identify the assigned functional scope.
4. Review relevant integration contracts.
5. Identify technical dependencies.
6. Identify unresolved decisions.

Developers must not assume that an unspecified technical choice has already been approved.

### 7.2 Technical Preparation

Before implementing a component:

- Identify its responsibilities.
- Identify its required inputs and outputs.
- Identify its data dependencies.
- Identify its persistence requirements.
- Identify relevant validation rules.
- Identify required exception handling.
- Identify integration boundaries.

Detailed class design and technical implementation must follow the approved technical-design documentation.

### 7.3 Implementation

Implementation should be divided into manageable tasks.

Each task should have:

- A clear objective.
- An assigned owner.
- Defined scope.
- Relevant requirements.
- Expected output.
- Testing criteria.

Developers should implement and validate their own feature components before requesting integration.

### 7.4 Local Testing

Before submitting a Pull Request, the developer must test the relevant implementation.

Testing should cover applicable:

- Normal cases.
- Boundary cases.
- Invalid inputs.
- Exception conditions.
- Persistence operations.
- Data reload behaviour.
- Financial calculations.
- Lifecycle transitions.

A successful compilation alone does not establish functional correctness.

## 8. Backend Development Workflow

Backend development is performed by Khairul, Fawwaz and Amzar within their assigned feature responsibilities.

### 8.1 Feature Ownership

| Backend Developer | Feature |
|---|---|
| Amzar | Financial Tracker |
| Fawwaz | Budget Planner |
| Khairul | Financial Advisor |

Each developer is responsible for their feature's:

- Business logic.
- Data validation.
- Financial rules.
- Persistence.
- Exceptions.
- Functional tests.
- Feature-level integration implementation.

### 8.2 Backend-to-Backend Integration

Backend-to-backend integration is performed exclusively by the backend developers.

Khairul coordinates overall integration.

The relevant feature owners must implement and validate their own side of each integration.

Examples include:

- Financial Tracker providing validated transaction data to Budget Planner.
- Financial Tracker providing validated financial information to Financial Advisor.
- Budget Planner providing validated planning information to Financial Advisor.
- Financial Advisor submitting controlled action requests to the owning feature.

### 8.3 Integration Failure Handling

Integration must follow the approved failure-handling rules.

In particular:

- A source operation must not be reported as successful if persistence failed.
- A downstream recalculation failure must not automatically undo successfully persisted source data.
- Missing data must not be silently treated as zero.
- Failed cross-feature actions must not be reported as completed.
- Repeated processing must not create duplicate financial effects.

## 9. Frontend Development Workflow

Frontend development is owned by Nizar.

### 9.1 GUI Implementation

Nizar develops:

- Application shell.
- Navigation.
- Feature screens.
- Forms and user input.
- Data presentation.
- Reusable GUI components.
- Error and status displays.

The GUI must support the functional requirements of all three features.

### 9.2 Frontend-to-Backend Integration

Nizar integrates the frontend with the Java backend.

The process includes:

1. Reviewing the available backend interfaces.
2. Implementing frontend requests.
3. Handling backend responses.
4. Displaying results.
5. Handling validation feedback.
6. Handling processing failures.
7. Testing the complete interaction.

Backend developers remain responsible for their respective business logic and backend interfaces.

### 9.3 Frontend Integration Constraints

The frontend must not:

- Replace Java financial calculations.
- Independently modify official financial state.
- Implement backend business rules as an alternative authority.
- Bypass the agreed backend interfaces.

## 10. Shared Component Development

Shared components may affect multiple features.

Khairul coordinates backend-wide consistency and integration.

However, shared component coordination does not automatically make Khairul the implementation owner of every shared component.

Before implementation, the responsible developer must be identified.

The following rules apply:

1. Shared component changes must respect all affected feature boundaries.
2. Relevant backend developers must review changes affecting multiple features.
3. Feature owners remain responsible for feature-specific behaviour.
4. Shared contracts must remain consistent with approved integration documentation.
5. Ownership changes must be recorded and approved.

## 11. Testing Workflow

Testing is performed throughout development rather than only at the end.

### 11.1 Feature-Level Testing

| Feature | Responsible Developer |
|---|---|
| Financial Tracker | Amzar |
| Budget Planner | Fawwaz |
| Financial Advisor | Khairul |
| Frontend | Nizar |

Each developer must test their own implementation.

### 11.2 Integration Testing

Integration testing must cover:

- Feature 1 to Feature 2.
- Feature 1 to Feature 3.
- Feature 2 to Feature 3.
- Feature 3 controlled actions to Feature 1.
- Feature 3 controlled actions to Feature 2.
- Frontend to Java backend.

The relevant feature owners must participate in backend integration testing.

Nizar is responsible for frontend-to-backend integration testing.

Khairul coordinates system-wide backend integration testing.

### 11.3 System Testing

Before final completion, all members must participate in system testing.

The system must be tested as one integrated application.

Testing must cover:

- Feature functionality.
- Cross-feature consistency.
- Financial calculations.
- TXT persistence.
- Data reload after restart.
- GUI interaction.
- Error handling.
- AI failure fallback.
- AI response logging.
- Mandatory WIX1002 requirements.

## 12. Documentation Workflow

Each developer must document their own implementation.

| Documentation Responsibility | Owner |
|---|---|
| Feature 1 implementation | Amzar |
| Feature 2 implementation | Fawwaz |
| Feature 3 implementation | Khairul |
| Frontend implementation | Nizar |
| General report coordination | Fawwaz |
| GUI screenshots and evidence | Nizar |
| Presentation coordination | Amzar |
| Video coordination and editing | Amzar |
| Project-level review | Khairul |

Working documentation must use Markdown.

The final formal project report may use DOCX and PDF as required.

Documentation must accurately reflect the actual implementation and testing evidence.

## 13. AI-Assisted Development Workflow

AI coding agents may assist developers with implementation, debugging, testing and documentation.

However, AI agents must operate under human developer supervision.

### 13.1 Before Starting

Each AI agent must:

1. Read the Main Project README.
2. Read the relevant project overview.
3. Read the developer responsibility matrix.
4. Read the development workflow.
5. Read the GitHub conventions.
6. Read the document authority and change-control rules.
7. Read the relevant feature specification.
8. Read relevant integration or technical-design documents.
9. Read its assigned agent instruction.

All reading must remain within `SmartSttudentBudgetTracker/`.

### 13.2 During Development

AI agents must:

- Follow the assigned developer's scope.
- Preserve approved decisions.
- Respect feature ownership.
- Follow mandatory Java restrictions.
- Avoid unapproved changes.
- Ask the responsible developer for clarification before proceeding with any affected implementation when a requirement is unclear, ambiguous, incomplete or conflicting.
- Avoid silently guessing or inventing requirements. Independent work not affected by the unresolved question may continue.
- Implement mandatory requirements meaningfully, without artificial or unjustified design choices.
- Adopt recommended practices only when they provide a justified benefit to the application.
- Explain significant implementation choices.
- Provide testing evidence.

### 13.3 Human Accountability

The assigned human developer remains responsible for:

- Reviewing AI-generated code.
- Validating financial calculations.
- Running tests.
- Reviewing file changes.
- Committing and submitting contributions.
- Ensuring compliance with project requirements.

AI-generated code must not be accepted solely because it compiles.

## 14. Handling Conflicts and Integration Issues

When a development conflict occurs:

1. Stop the affected change if it risks corrupting another feature or approved requirement.
2. Identify the affected files, features and contracts.
3. Determine the responsible feature owners.
4. Review the relevant approved documentation.
5. Discuss the technical consequences.
6. Obtain the required decision or approval.
7. Implement the agreed resolution.
8. Test the affected functionality.
9. Update documentation when necessary.

Examples of issues requiring coordination include:

- Conflicting backend interfaces.
- Changes to shared data contracts.
- Duplicate financial effects.
- Persistence inconsistencies.
- Ownership conflicts.
- Changes affecting approved financial rules.

A developer must not silently resolve a cross-feature conflict by changing another feature's business logic.

## 15. Definition of Done

A task may be considered complete when the applicable criteria have been satisfied.

### 15.1 Implementation

- Assigned functionality has been implemented.
- Implementation follows approved requirements.
- Ownership boundaries are respected.
- Mandatory programming restrictions are satisfied.

### 15.2 Testing

- Relevant tests have been executed.
- Expected behaviour has been verified.
- Known limitations have been documented.
- Relevant integration behaviour has been tested.

### 15.3 Persistence

Where applicable:

- Data is saved correctly.
- Data can be reloaded after restarting.
- File errors are handled explicitly.
- Data integrity is preserved.

### 15.4 Documentation

- Relevant implementation documentation is updated.
- Testing evidence is recorded.
- Relevant technical decisions are documented.

### 15.5 Integration

Where applicable:

- Required interfaces are implemented.
- Integration tests pass.
- Failure handling follows approved rules.
- No unapproved ownership or contract changes are introduced.

### 15.6 GitHub

- Changes are committed with appropriate messages.
- The development branch is pushed.
- A Pull Request is submitted.
- Required review and approval are obtained.
- The changes are merged through the approved workflow.

A task must not be declared complete merely because code has been written.

## 16. Workflow Summary

The standard development cycle is:

```text
Read Approved Requirements
          |
          v
Identify Assigned Task
          |
          v
Review Dependencies
          |
          v
Create Development Branch
          |
          v
Implement Assigned Changes
          |
          v
Run Local Tests
          |
          v
Review Changes
          |
          v
Commit and Push Branch
          |
          v
Create Pull Request
          |
          v
Code Review and Approval
          |
          v
Merge into Main
          |
          v
Integration and Regression Testing
```

This workflow applies to both human developers and AI-assisted development activities, with the human developer retaining accountability for submitted changes.

---

## 17. Governing Rules

1. Developers must work within their assigned responsibilities.
2. All project work must remain within `SmartSttudentBudgetTracker/`.
3. `main` is the protected integration baseline.
4. Developers must use separate development branches.
5. Changes must be reviewed before merging.
6. Backend-to-backend integration is performed only by backend developers.
7. Khairul coordinates overall backend integration.
8. Nizar owns frontend-to-backend integration.
9. Feature owners remain accountable for their own business logic.
10. Shared component coordination does not mean Khairul implements every shared component.
11. All persistent data must follow approved TXT conventions.
12. Mandatory WIX1002 programming restrictions must be followed.
13. AI agents must operate within assigned responsibilities.
14. Testing and documentation are part of implementation, not optional activities.
15. Approved project requirements must not be silently overridden.

---

**END OF DOCUMENT**
