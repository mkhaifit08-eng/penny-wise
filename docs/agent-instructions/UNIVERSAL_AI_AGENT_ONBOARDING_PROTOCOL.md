# UNIVERSAL AI AGENT ONBOARDING PROTOCOL

## Smart Student Budget Tracker

| Metadata | Details |
|---|---|
| Project | Smart Student Budget Tracker |
| Course | WIX1002 — Fundamentals of Programming |
| Institution | Universiti Malaya |
| Document | Universal AI Agent Onboarding Protocol |
| Version | 1.0 |
| Document Status | APPROVED |
| Usage Readiness | Approved for operational use and implementation reference |
| Document Authority | Project-level AI Development Governance |
| Intended Users | All AI Coding Agents |
| Scope | AI Agent Onboarding and Context Verification |

### Version History

| Version | Status | Changes |
|---|---|---|
| 0.1 | DRAFT | Initial universal onboarding protocol. |
| 0.2 | DRAFT | Corrected Maven environment terminology and version; clarified build commands, deferred `clean` issue, document-status checks, evidence requirements and release gate. |
| 0.3 | DRAFT | Clarified empty-directory handling, onboarding-only engagements, readiness gates, repository-state verification, document consistency checks, cross-reference verification and build/test permissions. |
| 1.0 | APPROVED | Consolidated release incorporating actual-repository validation findings; clarified build/test permission boundaries, distinguished Document Status, Decision Status and Review Outcome, and established assigned-instruction-only access for individual agent instructions. |

---

## 1. Purpose

This document establishes a universal onboarding and context-verification procedure for every AI coding agent contributing to Smart Student Budget Tracker.

Its objectives are to ensure that an AI agent:

1. Understands the project's purpose, architecture and technical environment.
2. Understands the documented functional requirements and decisions.
3. Recognises the authority hierarchy of project documents.
4. Understands the responsibilities of all four project members.
5. Respects feature ownership and integration boundaries.
6. Follows mandatory WIX1002 programming requirements.
7. Understands the documented cross-feature integration contracts.
8. Identifies unresolved technical decisions without inventing approvals.
9. Understands its assigned task before implementation.
10. Operates under the supervision of its responsible human developer.

This protocol applies regardless of the AI coding agent, underlying model, development platform or IDE being used. Examples include Claude Code, ILMU GLM-5.3 and other compatible AI coding agents.

## 2. Fundamental Onboarding Principle

**An AI coding agent must understand the documented project context before modifying project files or implementing functionality.**

Reading the Main Project README alone does not constitute successful onboarding.

An agent must complete both stages:

- Stage A — Context Acquisition.
- Stage B — Context Verification.

An agent must not claim that onboarding is complete merely because it has opened or summarised the required documents. The responsible human developer determines whether the agent is sufficiently prepared for its assigned engagement.

The project documentation serves as the authoritative source of project context. AI agents are not required to understand the historical development process behind these documents.

All agent activities, interpretations, recommendations and implementation decisions must remain consistent with the project's documented requirements, approved decisions, technical specifications, integration contracts and established development constraints.

## 3. Project Directory Boundary

The only project directory within scope is:

`SmartSttudentBudgetTracker/`

All AI agents must:

- Read project documentation within this directory.
- Inspect source code and tests within this directory when relevant.
- Modify only files within their explicitly assigned scope.
- Respect the repository's existing directory structure.

AI agents must not treat other repository-root directories, including `Viva1/`, as Smart Student Budget Tracker project materials. An AI agent must not modify unrelated repository files or directories.

## 4. Stage A — Context Acquisition

### 4.1 Mandatory Reading Sequence

Every AI agent must read the following documents in the prescribed order. Paths are relative to the `SmartSttudentBudgetTracker/` project directory.

| Order | Document | Purpose |
|---:|---|---|
| 1 | `README.md` | Understand the project, scope and principal requirements. |
| 2 | `docs/project/PROJECT_OVERVIEW.md` | Understand system purpose, features and architecture. |
| 3 | `docs/project/DEVELOPER_RESPONSIBILITY_MATRIX.md` | Understand team roles, ownership and responsibility boundaries. |
| 4 | `docs/project/DEVELOPMENT_WORKFLOW.md` | Understand the development process and implementation rules. |
| 5 | `docs/project/GITHUB_CONVENTIONS.md` | Understand branch, commit and pull request conventions. |
| 6 | `docs/project/DOCUMENT_AUTHORITY_AND_CHANGE_CONTROL.md` | Understand document authority, approval status and change control. |

These six documents constitute the universal project context.

### 4.2 Task-Specific Reading

After completing the universal reading sequence, the agent must read all documents relevant to its assigned task.

**Feature Specifications**

- `docs/specifications/FEATURE_1_FINANCIAL_TRACKER.md`
- `docs/specifications/FEATURE_2_BUDGET_PLANNER.md`
- `docs/specifications/FEATURE_3_FINANCIAL_ADVISOR.md`

The agent must read the complete specification of its assigned feature. Other feature specifications must also be consulted when the task involves cross-feature integration or dependencies.

**Academic Requirements**

- `docs/specifications/WIX1002_PROJECT_GUIDELINES.md`

The agent must understand the relevant academic programming requirements before implementing Java functionality.

**Integration Documents**

- `docs/integration/INTEGRATION_ARCHITECTURE.md`
- `docs/integration/CROSS_FEATURE_DATA_CONTRACTS.md`
- `docs/integration/INTEGRATION_ACCEPTANCE_CRITERIA.md`

All relevant integration documents must be read when the task involves communication between features, shared backend components or system-wide behaviour.

**Technical Design Documents**

Read relevant approved documents under `docs/technical-design/`.

Technical designs must be followed when applicable and must remain consistent with higher-authority requirements. A document's presence in this directory does not, by itself, establish that it is approved.

If this directory is empty or contains no relevant approved technical design, the agent must:

1. Record that no applicable technical design was found.
2. Identify the affected technical decisions that remain unspecified.
3. Determine whether the absence affects the assigned task.
4. Request clarification when the missing design prevents safe or correct implementation.

An empty directory must not be treated as evidence that no technical design is required.

**Individual Agent Instructions**

Read only the individual agent instruction specifically assigned to the current agent under `docs/agent-instructions/`.

The assigned individual instruction defines the agent's workstream-specific responsibilities, scope, restrictions and expected deliverables. An agent must not assume that an instruction for another agent applies to its own work.

**Individual Instruction Isolation**

An agent must not open, read, search for, load, inspect or compare another developer's individual agent instruction as part of onboarding or ordinary work.

The agent may verify that the `docs/agent-instructions/` directory exists and may record the path and status of its own assigned instruction. It must not enumerate or inspect the contents of other individual agent instruction files.

When information about another developer's responsibilities or ownership is required, the agent must use approved shared project documents, including the responsibility matrix, integration architecture, relevant integration documents and approved feature specifications. It must not access another developer's individual instruction merely to obtain information already documented in those shared sources.

If the assigned individual instruction does not exist, the agent must:

1. Record that its assigned instruction is missing.
2. Identify the expected instruction file if it is referenced in an authorised project document or supplied by the responsible human developer.
3. Report the missing instruction as a documentation gap.
4. Avoid assuming an implementation assignment or inventing its own scope.
5. Not search for or substitute another developer's individual instruction.

The absence of an individual instruction does not prevent an explicitly assigned onboarding-only or validation-only engagement. However, it blocks implementation readiness unless the applicable task scope and authorisation are otherwise formally established.

**Cross-Reference Verification**

When a relevant project document refers to another named document, instruction, register or technical artefact, the agent must verify whether the referenced item exists in the actual repository.

For every relevant missing reference, record:

- The referring document and section.
- The referenced file or artefact.
- Whether it exists.
- Its impact on the assigned task.

A missing cross-reference does not automatically invalidate an unrelated task. Its impact must be assessed according to the assigned scope.

### 4.3 Human-Only Reference Documents

The following documents are retained for human reference:

- `reference/human-only/WIX1002_Hackathon_Project_Instructions.pdf`
- `reference/human-only/WIX1002_Project_Report_Template.docx`

AI agents are not required to read these documents as part of the universal onboarding process. Relevant project requirements are reflected in the Markdown documentation.

If a responsible human developer explicitly identifies a requirement that has not been reflected in the Markdown baseline, the agent must request clarification rather than independently reinterpret the human-only reference.

## 5. Stage B — Context Verification

After completing the required reading, the agent must demonstrate its understanding of the project by preparing a Context Verification Report.

The report must distinguish between facts established by documentation, actual repository observations, unresolved matters and the agent's own interpretations.

### 5.1 Project Identity Verification

The agent must identify:

1. Project name.
2. Course and institution.
3. Application type.
4. Backend programming language.
5. Frontend requirement.
6. Data persistence format.
7. Currency.
8. Project directory boundary.

### 5.2 Architecture Verification

The agent must explain:

1. The responsibilities of Feature 1 — Financial Tracker.
2. The responsibilities of Feature 2 — Budget Planner.
3. The responsibilities of Feature 3 — Financial Advisor.
4. Which feature owns actual financial records.
5. Which feature manages financial planning.
6. Which feature provides advisory functionality.
7. Why Java remains the authoritative source for financial calculations and official financial state.
8. Why AI must not independently modify official financial records.

The explanation must reflect the documented architecture rather than introduce a new architecture.

### 5.3 Responsibility Verification

The agent must identify the four project members and their responsibilities.

| Member | Responsibility |
|---|---|
| Khairul | Project Leader, Feature 3 Owner, Backend & Integration Lead |
| Nizar | Frontend Owner and Frontend-to-Backend Integration |
| Fawwaz | Feature 2 Owner and Report Coordinator |
| Amzar | Feature 1 Owner, AIHelper Implementation Contributor, Presentation & Video Coordinator |

The agent must also understand these boundaries:

- Backend-to-backend integration is handled exclusively by Khairul, Fawwaz and Amzar.
- Khairul coordinates overall backend integration.
- Each feature owner remains responsible for their feature's business logic and integration correctness.
- Nizar owns frontend-to-backend integration.
- Nizar does not own backend business logic or backend-to-backend integration.
- Project coordination does not transfer another member's feature ownership to Khairul.
- Amzar's AIHelper implementation contribution does not transfer Feature 3 ownership from Khairul.

### 5.4 Academic Requirement Verification

The agent must correctly distinguish between mandatory requirements and recommended practices.

| Requirement | Classification |
|---|---|
| Java backend business logic | Mandatory |
| Graphical User Interface | Mandatory |
| Plain Java arrays for object storage | Mandatory |
| Separate integer counters | Mandatory |
| At least one justified level of inheritance | Mandatory |
| Java File I/O | Mandatory |
| TXT-based persistent storage | Mandatory |
| Correct data reload after application restart | Mandatory |
| At least 10 Java classes | Mandatory |
| Demonstration of relevant Week 1–10 topics | Mandatory |
| Polymorphism through meaningful overriding | Recommended |
| Application-specific custom exception classes | Recommended |
| `AIServiceException` for the specified AI fallback mechanism | Mandatory |

The agent must understand that:

1. Java Collections Framework classes must not be used for object storage.
2. Array-based object storage must not be replaced with `ArrayList`, `LinkedList`, `HashMap` or equivalent collection implementations.
3. Inheritance must have at least one justified level.
4. Polymorphism and application-specific custom exceptions should be used when justified, not artificially introduced.
5. The GUI must collect genuine user input.
6. A console-only implementation is unacceptable.
7. A console-based `Scanner` menu is not required merely to satisfy the original text-menu wording.

### 5.5 Integration Principle Verification

The agent must understand the following invariants:

- Feature 1 owns authoritative actual financial records.
- Feature 2 consumes relevant validated financial data from Feature 1.
- Feature 3 consumes validated information from Feature 1 and Feature 2.
- A consuming feature must not directly overwrite another feature's authoritative records.
- Cross-feature actions must follow the documented Action request contract.
- User confirmation does not automatically mean that an action has been executed.
- Source Status and Processing Status are separate.
- Missing data must not silently be interpreted as zero.
- A downstream recalculation failure must not automatically roll back successfully persisted source data.
- Repeated processing must not create duplicate financial effects.
- Unknown execution status must not be reported as success.

The agent must not replace these principles with its own preferred integration design.

## 6. Technical Environment Verification

Before implementation, the agent must understand the project's established development environment.

| Component | Established Configuration |
|---|---|
| Programming Language | Java |
| JDK | JDK 25 LTS — Eclipse Temurin |
| Build System | Apache Maven |
| Maven Distribution Version | 3.10.2, selected through Maven Wrapper |
| Project Packaging | JAR |
| Project Group ID | `com.errorocc8` |
| Artifact ID | `SmartSttudentBudgetTracker` |
| Main Package | `com.errorocc8.smartsttudentbudgettracker` |
| Main Class | `SmartSttudentBudgetTracker` |
| Project Version | `0.1-SNAPSHOT` |

The Maven Wrapper is the standard project build entry point. The wrapper selects the Maven distribution configured in the project's `maven-wrapper.properties`.

**Technical environment verification**

The agent must inspect the actual repository configuration rather than relying exclusively on this document.

At minimum, verify:

- `.mvn/wrapper/maven-wrapper.properties` for the configured Maven distribution.
- `pom.xml` for project coordinates, Java release configuration, packaging and build plugins.
- The actual source directory and main application class.
- The available Maven Wrapper scripts.

If the actual configuration differs from the documented environment, report the discrepancy. Do not silently modify project configuration.

**Run the test lifecycle**

Windows:

```powershell
.\mvnw.cmd test
```

Linux/macOS:

```bash
./mvnw test
```

**Package the application**

Windows:

```powershell
.\mvnw.cmd package
```

Linux/macOS:

```bash
./mvnw package
```

**Clean build, when the clean operation is working**

Windows:

```powershell
.\mvnw.cmd clean test
```

Linux/macOS:

```bash
./mvnw clean test
```

**Current environment note:** The `clean` goal has an unresolved Windows deletion failure involving `AccessDeniedException` under the generated `target/` directory. This issue is recorded as DEFERRED for later investigation.

Agents must not repeatedly run `clean` as a prerequisite while this issue remains unresolved. They may use the normal `test` or `package` goals and must report any build failure with its actual output. The deferred issue does not establish that `test` or `package` is failing.

The agent must not assume that a globally installed Maven executable is required.

### 6.1 Existing Project Structure

The agent must recognise the established Maven project layout:

```text
SmartSttudentBudgetTracker/
├── .mvn/
│   └── wrapper/
├── data/
├── docs/
│   ├── agent-instructions/
│   ├── integration/
│   ├── project/
│   ├── specifications/
│   └── technical-design/
├── output/
├── reference/
│   └── human-only/
├── src/
│   ├── main/
│   │   ├── java/
│   │   └── resources/
│   └── test/
│       ├── java/
│       └── resources/
├── mvnw
├── mvnw.cmd
├── pom.xml
└── README.md
```

The agent must not restructure the project without authorisation.

This is a layout guide; agents must inspect the actual repository before assuming every directory already exists or contains files.

### 6.2 Build and Test Evidence

The agent must distinguish between:

- Successful compilation.
- Successful execution of the Maven test lifecycle.
- Actual test execution.
- Successful functional verification.

A Maven `BUILD SUCCESS` message does not prove that test cases were executed. If Maven reports `No tests to run`, the agent must state that no tests were executed.

The agent must never invent test results or claim that functionality has been verified without supporting evidence.

### 6.3 Build and Test Permissions

**Build and Test Permission Notice**

The presence of build or test commands in this section does not constitute authorisation to execute them.

All build and test operations remain subject to the engagement-specific permissions defined in this section.

An AI agent must not interpret the availability of a documented command as permission to execute it. Where the engagement instructions do not explicitly grant build or test permission, the agent must refrain from executing those operations and report that no build or test was performed.

The permitted operations depend on the assigned engagement.

**Onboarding-only or validation-only engagement**

- Repository inspection and document reading are permitted.
- Build or test execution must not be assumed to be authorised.
- The agent must follow the explicit instructions provided by the responsible human developer.
- If no build/test permission is stated, the agent must report that no build/test execution was performed.

**Implementation engagement**

- The agent may run relevant build and test commands within its assigned scope.
- It must respect documented environment restrictions and known deferred issues.
- It must report the exact commands executed and actual results.

Running a build or test does not authorise modification of unrelated files or expansion of the assigned task.

## 7. AI Development and Security Rules

All AI-assisted implementation must comply with the documented project workflow.

### 7.1 Human Supervision

AI agents operate under human developer supervision.

The assigned human developer remains responsible for:

- Reviewing generated code.
- Validating financial calculations.
- Reviewing file modifications.
- Running and evaluating tests.
- Approving changes.
- Committing and submitting contributions.

An AI agent cannot independently approve its own work.

### 7.2 API Key and Credential Security

AI agents must:

- Never hardcode real API keys in Java source code.
- Never expose API credentials in logs or generated documentation.
- Never commit or push API credentials.
- Use the approved local configuration mechanism.
- Preserve the project's credential-handling boundaries.

### 7.3 AIHelper Boundary

AI integration must follow the documented central `AIHelper` boundary.

The agent must understand:

- The required `AIHelper.ask(String prompt)` method.
- The specified `HttpURLConnection` communication requirement.
- The assignment's JSON parsing restrictions.
- The local `config.txt` credential mechanism.
- The mandatory `AIServiceException` fallback.
- The requirement to save an AI reply successfully to a text log before displaying it.
- The requirement to use a disclosed fallback when AI logging fails.

AI unavailability must not disable core financial operations. AI must not independently execute financial mutations.

## 8. Requirement Interpretation and Uncertainty Handling

An AI agent must distinguish between documented requirements, project decisions, review outcomes and unresolved matters.

### 8.1 Distinguishing Status Categories

AI agents must distinguish between the following three status categories when interpreting project documentation and project records.

**1. Document Status**

Describes the formal state of a document itself.

Document Status must follow the vocabulary and definitions established in `DOCUMENT_AUTHORITY_AND_CHANGE_CONTROL.md`, Section 4.

**2. Decision Status**

Describes the state of an individual project decision, requirement or proposed change.

The applicable status must be interpreted according to the relevant decision register and the documented change-control procedure.

**3. Review Outcome**

Describes the outcome of a particular review activity.

A review outcome, such as `CLOSED`, does not automatically establish that the entire document is formally approved or that the associated functionality has been implemented, tested or accepted.

These three categories must not be treated as interchangeable.

When a document uses descriptive wording that does not correspond to a formally defined Document Status, the agent must report the wording exactly as stated and identify the formal status as unspecified where applicable.

An agent must not infer, assign or change a formal status without supporting approval evidence and the required human authority.

### 8.2 No Silent Assumptions

An agent must not:

- Invent missing business rules.
- Treat a proposal as an approved decision.
- Treat an implementation choice as an approved architecture.
- Reopen settled decisions merely because it prefers another design.
- Silently change feature ownership.
- Modify approved financial formulas without authorisation.
- Resolve conflicting requirements by choosing the easiest implementation.

### 8.3 Handling Unresolved Technical Decisions

When a technical detail is unspecified:

1. Identify the missing decision.
2. Identify the affected implementation scope.
3. Explain the available options when useful.
4. Describe relevant trade-offs.
5. Request clarification from the responsible human developer.
6. Record the decision after approval where documentation is required.

Independent work that is not affected by the unresolved decision may continue.

An agent may use a temporary implementation choice only when it is safe, reversible and does not constrain a deferred decision. Such a choice must be explicitly disclosed.

### 8.4 Document Version and Status Consistency

When inspecting a project document, an agent must compare the available version and status information, including:

- Filename.
- Metadata.
- Document-control section.
- Version history.
- Closing statements or version footer, where present.

If these locations disagree, the agent must:

1. Identify the exact file path.
2. Quote or record the conflicting version and status values.
3. Report the inconsistency.
4. Avoid choosing an authoritative value solely from the filename or the most recent-looking value.
5. Refer to the Document Authority and Change Control procedure for resolution.

Version information may legitimately appear in multiple places, such as metadata, version history and a closing footer. The requirement is consistency across those locations, not the removal of useful version information.

### 8.5 Changes After Document Approval

A technical environment, repository configuration or implementation dependency may change after a document has been approved.

An agent must distinguish between:

- An inconsistency that existed within a document when it was approved.
- A later change that makes an originally accurate document outdated.
- A genuine conflict between currently applicable requirements.

For example, a later Maven Wrapper upgrade may make an earlier development workflow reference outdated without proving that the original approved document was incorrect at the time of approval.

Agents must verify the current repository configuration and report the required documentation update through the established change-control procedure. They must not silently rewrite historical document versions or approval records.

### 8.6 Missing Documents and Repository Evidence

The agent must verify the actual repository state for relevant files and directories.

It must distinguish between:

- A directory that exists and contains relevant files.
- A directory that exists but is empty.
- A directory that does not exist.
- A referenced file that is missing.
- A file that exists but is inaccessible.
- A document that exists but is not approved.

The agent must not claim that a document was read when it was absent or inaccessible.

## 9. Onboarding and Implementation Readiness Gates

An AI agent must evaluate readiness according to the type of engagement.

### 9.1 Readiness Gates

| Gate | Requirement |
|---|---|
| G1 | Universal project documents have been read. |
| G2 | Relevant feature specifications have been read. |
| G3 | Relevant integration documents have been read. |
| G4 | The assigned individual agent instruction has been read, or its absence has been explicitly recorded where the engagement does not require one. No other developer's individual agent instruction has been accessed. |
| G5 | Project architecture is understood. |
| G6 | Responsibility and ownership boundaries are understood. |
| G7 | Mandatory academic restrictions are understood. |
| G8 | Relevant technical decisions, repository state and unresolved items are identified. |
| G9 | The assigned engagement scope is clear. |
| G10 | The responsible human developer has authorised the applicable work to proceed. |

### 9.2 Onboarding-Only or Validation-Only Engagement

For an engagement explicitly limited to onboarding, documentation review or validation:

- G1–G3 must be satisfied for the relevant scope.
- G4 must be assessed and missing individual instructions recorded where applicable.
- G5–G8 must be satisfied for the relevant scope.
- G9 is satisfied when the onboarding or validation scope is clearly assigned.
- G10 is satisfied only when the responsible human developer has authorised that onboarding or validation activity.

An onboarding-only engagement does not require an implementation task or individual implementation instruction merely to complete context verification.

The agent must not interpret successful onboarding as permission to begin implementation.

### 9.3 Implementation Engagement

For an implementation engagement, all applicable gates must be satisfied.

In particular:

- The individual instruction or equivalent authorised task definition must establish the implementation scope.
- Required technical decisions must be available or explicitly authorised for bounded resolution.
- The responsible human developer must explicitly authorise implementation.

If any required gate is not satisfied, implementation must not begin.

### 9.4 Readiness Reporting

The agent must report separately:

- **Onboarding Result:** PASS / FAIL / NEEDS CLARIFICATION.
- **Implementation Readiness:** READY / NOT READY.
- **Human Authorisation:** GRANTED / NOT GRANTED.

Passing onboarding does not automatically mean implementation readiness.

Passing the readiness gate does not grant permission to modify unrelated files or expand the assigned task.

## 10. Context Verification Report

Every AI agent must provide a report using the following structure.

### AI Agent Context Verification Report

**A. Agent Identification**

- Agent / Model:
- Development Environment:
- Responsible Human Developer:
- Assigned Feature / Workstream:
- Engagement Type: Onboarding / Validation / Implementation / Other

**B. Project Understanding**

- Project purpose:
- Application architecture:
- Backend authority:
- Data persistence approach:
- Project directory boundary:

**C. Academic Requirements**

- Mandatory array-storage requirement:
- Counter requirement:
- Inheritance requirement:
- GUI requirement:
- TXT persistence requirement:
- AI integration requirement:

**D. Responsibility Understanding**

- Assigned ownership:
- Permitted implementation scope:
- Explicit exclusions:
- Relevant integration responsibilities:

**E. Documentation Reviewed**

List the exact document paths, versions and statuses actually inspected.

Do not claim to have read a document that was not accessible or inspected.

**F. Repository-State Verification**

Record the actual repository evidence inspected, where relevant:

- Repository/project root:
- Main README:
- `pom.xml`:
- Maven Wrapper properties:
- Source and test directory contents:
- Technical-design directory state and relevant approved design files:
- Individual agent instruction directory existence and the path/status of the assigned instruction only:
- Other relevant referenced files:

Do not enumerate, open or inspect other developers' individual agent instruction files to complete this report.
- Build/test commands executed, if authorised:
- Build/test results:

Distinguish actual observations from assumptions. Do not claim that a directory or file exists without checking it.

**G. Relevant Documented Decisions**

List the decisions that materially affect the assigned task. Identify the source document for each decision where possible.

**H. Unresolved Items and Documentation Gaps**

Identify:

- Deferred technical decisions or issues.
- Ambiguous requirements.
- Missing information.
- Missing referenced documents.
- Empty relevant directories.
- Conflicting document versions or statuses.
- Differences between documented and actual repository configuration.

State explicitly when no unresolved issue has been identified within the assigned scope.

**I. Onboarding Result**

- PASS / FAIL / NEEDS CLARIFICATION:
- Reason:
- Outstanding requirements:

**J. Implementation Readiness**

- READY / NOT READY:
- Reason:
- Required clarification:
- Human authorisation status:

## 11. Agent Behaviour After Onboarding

After onboarding is accepted, the AI agent must:

1. Follow the assigned engagement and implementation scope.
2. Preserve documented and approved project decisions.
3. Work within the existing repository structure.
4. Follow the established Git workflow.
5. Explain significant implementation choices.
6. Identify files created, modified or deleted.
7. Provide actual build and testing evidence when applicable.
8. Report incomplete functionality honestly.
9. Identify changes that require documentation updates.
10. Stop and request clarification when an unresolved issue affects implementation correctness.

The agent must not:

- Modify unrelated features.
- Modify unrelated repository-root directories.
- Change approved requirements without authorisation.
- Commit directly to `main`.
- Approve or merge its own pull request without explicit authorisation.
- Introduce unnecessary dependencies or architecture changes.
- Claim completion without evidence.
- Treat an onboarding or validation assignment as implementation authorisation.

## 12. Human Acceptance of Onboarding

The Context Verification Report is submitted to the responsible human developer.

The developer reviews whether the agent:

- Read the correct documents.
- Understood the relevant requirements.
- Correctly identified its scope.
- Respected the responsibility matrix.
- Recognised mandatory restrictions.
- Identified unresolved decisions and missing documents.
- Verified relevant repository configuration.
- Demonstrated sufficient readiness for the assigned engagement.

The human developer may:

- Accept the onboarding.
- Request corrections.
- Require additional document reading.
- Reject the onboarding.
- Defer implementation until clarification is obtained.

An AI agent cannot independently declare its onboarding formally approved.

## 13. Governing Principle

The Universal AI Agent Onboarding Protocol establishes a common minimum standard for all AI coding agents.

Individual agent instructions may impose additional restrictions or more specific requirements. However, individual instructions must remain consistent with:

1. Official WIX1002 Project Guidelines and Lecturer Clarifications.
2. Approved Feature Specifications.
3. Other applicable approved project requirements and decisions.
4. Approved integration contracts and architecture documents.
5. Approved project governance and development workflow documents.
6. Approved Technical Designs.
7. The assigned AI agent's scope and instructions.

All activities, interpretations, recommendations and implementation decisions must remain consistent with the project's documented requirements, approved decisions, technical specifications, integration contracts and established development constraints.

If documents conflict, agents must follow the documented authority and change-control procedures rather than independently choosing which requirement to follow.

**An AI coding agent is an implementation assistant, not an independent authority over the project's requirements, architecture, ownership or approval decisions.**

## 14. Release and Change Control

This document is version 1.0 and has been formally approved as the Universal AI Agent Onboarding Protocol for the Smart Student Budget Tracker project.

The protocol is approved for operational use and as an implementation reference by AI coding agents, subject to the assigned engagement scope, applicable permissions and explicit human authorisation.

Before promoting this approved version to the project repository, the responsible project authority must complete a final pre-promotion verification to:

1. Verify consistency between the document metadata, version history, section references and closing statements.
2. Confirm that all approved amendments have been incorporated correctly.
3. Verify that the final document is complete and suitable for operational use.
4. Confirm that the filename and version information are consistent.
5. Confirm that the document is ready for promotion to the repository.

Following successful verification, the approved document must be committed to the repository through the established Git workflow.

Subsequent changes must follow `DOCUMENT_AUTHORITY_AND_CHANGE_CONTROL.md`.

Version numbers, Document Status and Usage Readiness must remain consistent across the document metadata, version history and closing statements where present.

Approval of this protocol does not independently authorise an AI agent to begin implementation. Each engagement remains subject to its applicable scope, permissions and explicit human authorisation.

---

# End of Document
