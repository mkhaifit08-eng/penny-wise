# DOCUMENT AUTHORITY AND CHANGE CONTROL
## Smart Student Budget Tracker

| Metadata | Details |
|---|---|
| Project | Smart Student Budget Tracker |
| Course | WIX1002 — Fundamentals of Programming |
| Institution | Universiti Malaya |
| Document | Document Authority and Change Control |
| Version | 1.0 |
| Document Status | APPROVED |
| Usage Readiness | Approved for operational use and implementation reference |
| Authority | Project Governance and Documentation Control |

---

## 1. Purpose

This document establishes the authority hierarchy, documentation status conventions and change control procedures for Smart Student Budget Tracker.

It ensures that:

1. Developers follow the correct and latest approved requirements.
2. AI agents do not treat drafts or proposals as approved decisions.
3. Existing approved decisions are not silently modified.
4. Changes to project requirements remain traceable.
5. Documentation and implementation remain consistent.
6. Conflicts between documents are handled through a controlled process.

This document applies to all project members and AI agents contributing to Smart Student Budget Tracker.

## 2. Documentation Scope

All project-specific working documentation must be maintained in Markdown (`.md`) format.

This includes:

- Project overview.
- Feature specifications.
- Integration architecture.
- Technical design.
- Development workflow.
- GitHub conventions.
- Developer responsibilities.
- Agent instructions.
- Testing and acceptance criteria.
- Project governance and decision records.

The following documents are retained for human reference and are not mandatory reading materials for AI agents:

- `WIX1002_Hackathon_Project_Instructions.pdf`
- `WIX1002_Project_Report_Template.docx`

Requirements relevant to development must be represented in the approved Markdown documentation.

The final formal project report may use DOCX and PDF formats as required for submission.

## 3. Document Authority Hierarchy

### 3.1 General Principle

Not all project documents have equal authority.

When determining what a developer or AI agent must follow, the following hierarchy applies.

| Priority | Authority Source | Description |
|---:|---|---|
| 1 | Official WIX1002 Project Guidelines and Lecturer Clarifications | Academic requirements and explicit lecturer instructions |
| 2 | Approved Feature Specifications | Authoritative functional requirements for F1, F2 and F3 |
| 3 | Approved Phase 4 and Phase 5 Decisions | System-wide functional resolutions and integration decisions |
| 4 | Approved Phase 6 Documents | Responsibility allocation, development workflow and governance |
| 5 | Approved Technical Designs | Detailed technical implementation decisions |
| 6 | Individual Agent Instructions | Assigned scope and execution boundaries derived from higher-level authority |
| 7 | Source Code and Test Evidence | Implementation and evidence of actual system behaviour |

### 3.2 Interpretation Rules

The hierarchy must be interpreted carefully.

### Official Guidelines and Lecturer Clarifications

Academic requirements established by the lecturer or official project guidelines cannot be overridden by internal project preferences.

Where a lecturer explicitly clarifies an ambiguous requirement, that clarification must be reflected in the relevant project documentation.

### Approved Feature Specifications

Feature specifications define the functional scope and behaviour of their respective modules.

Developers must not independently redesign or remove approved functionality.

### Approved Phase 4 and Phase 5 Decisions

These documents establish system-wide functional resolutions, integration architecture, cross-feature contracts and technical readiness decisions.

Their approved decisions must be preserved unless formally changed.

### Approved Phase 6 Documents

These documents define developer responsibilities, collaboration boundaries, Git workflow and AI-agent governance.

An individual developer or AI agent must not unilaterally reassign another member's responsibilities.

### Approved Technical Designs

Technical designs may specify implementation details that are not already fixed by higher-authority requirements.

They must remain consistent with the approved functional and integration baseline.

### Individual Agent Instructions

Agent instructions communicate the work assigned to an AI agent.

They cannot independently create new project requirements or override approved decisions.

### Source Code and Test Evidence

Source code demonstrates the current implementation.

Tests provide evidence of observed behaviour.

Neither source code nor test results automatically authorise a change to an approved requirement.

A discrepancy between implementation and an approved requirement must be investigated rather than resolved by assuming that the implementation is correct.

### 3.3 Conflict Resolution

If two documents appear to contradict each other:

1. Identify the conflicting statements.
2. Identify the authority level of each document.
3. Check whether a newer approved decision explicitly supersedes an earlier one.
4. Preserve the higher-authority requirement unless a valid change has been approved.
5. Record unresolved conflicts for human review.

Developers and AI agents must not silently choose whichever interpretation is easier to implement.

If the conflict cannot be resolved confidently, implementation of the affected requirement must be deferred until clarification is obtained.

## 4. Document Status Classification

Every controlled project document must have a clearly identifiable status.

| Status | Meaning |
|---|---|
| `DRAFT` | Document is being prepared and has not received content approval |
| `UNDER_REVIEW` | Document has been submitted for review |
| `APPROVED` | Document content has been formally approved |
| `SUPERSEDED` | Document has been replaced by a newer approved document or version |
| `DEFERRED` | Document or decision is intentionally postponed |

### 4.1 Approval Does Not Equal Deployment

Content approval and deployment readiness are separate matters.

A document may have approved content but still be awaiting finalisation, repository placement or deployment.

Therefore:

- `APPROVED` means its content has been accepted.
- It does not automatically mean the document is ready for release.
- Deployment must follow the project's versioning and release conventions.

The document's current version and deployment readiness must not be inferred from content approval alone.

### 4.2 Status Changes

A status change must reflect an actual review or approval outcome.

AI agents must not independently change a document's status to `APPROVED` merely because they consider its content complete.

Formal approval must come from the authorised human decision-maker.

## 5. Document Versioning Policy

### 5.1 Pre-Release Versions

Documents that have not yet been explicitly released or deployed must use the `v0.x` version series.

Examples:

- `v0.1`
- `v0.2`
- `v0.3`

This applies even when the document's content has already been approved.

### 5.2 Initial Release

A document may move to `v1.0` only when:

1. Its content has been approved.
2. Required revisions have been completed.
3. Its finalisation has been confirmed.
4. It has been explicitly declared ready for repository deployment or release.

Approval alone is insufficient.

### 5.3 Post-Release Versions

After the initial release:

| Version Change | Intended Use |
|---|---|
| `v1.0` → `v1.1` | Minor post-release update |
| `v1.1` → `v1.2` | Further minor update |
| `v1.x` → `v2.0` | Major revision |

A major revision should be used when substantial changes affect the document's structure, scope or fundamental requirements.

### 5.4 Version Integrity

Developers must not:

- Increase a version number merely to make a document appear final.
- Mark an unreleased document as `v1.0`.
- Reuse an existing version number for different content.
- Remove the history of important approved changes.
- Treat a draft revision as an approved baseline.

## 6. Change Control Principles

### 6.1 General Rule

Any proposed modification to an approved requirement, decision, responsibility or technical contract must follow a controlled change process.

No developer or AI agent may independently alter an approved project baseline.

### 6.2 Changes Requiring Formal Review

Formal review is required for changes affecting:

- Functional requirements.
- Feature ownership.
- Financial calculations.
- Financial data authority.
- Cross-feature integration contracts.
- Data persistence and file formats.
- Java programming restrictions.
- Security requirements.
- AI integration boundaries.
- Developer responsibilities.
- Testing and acceptance criteria.
- Approved technical architecture.

### 6.3 Changes That May Not Require Requirement Re-Approval

Routine implementation work that remains within approved requirements may proceed through the normal development workflow.

Examples include:

- Fixing an implementation defect without changing intended behaviour.
- Improving internal code readability.
- Adding tests for existing requirements.
- Correcting documentation formatting.
- Renaming an internal variable without affecting an external contract.

However, if a seemingly minor change affects an approved interface, requirement or cross-feature behaviour, it must undergo the appropriate review.

## 7. Change Request Procedure

A proposed change to an approved baseline must follow these steps.

## Step 1 — Identify the Existing Baseline

Identify:

- The affected document.
- Its current version.
- Its approval status.
- The specific requirement or decision affected.

## Step 2 — Describe the Proposed Change

The change proposal must explain:

- What is changing.
- Why the change is necessary.
- What problem it addresses.
- Which features or developers are affected.
- Potential implementation consequences.

## Step 3 — Analyse Impact

Evaluate the impact on:

- Functional behaviour.
- Financial correctness.
- Integration contracts.
- Existing data and persistence.
- Java academic constraints.
- Testing requirements.
- Developer responsibilities.
- Other approved documents.

## Step 4 — Review and Decision

The relevant developer or feature owner must review changes within their area of responsibility.

Cross-feature changes must involve all affected feature owners.

The Project Leader coordinates system-wide review and escalation but does not automatically become the owner or implementer of every affected feature.

Changes that affect academic requirements must be checked against the official guidelines and lecturer clarifications.

## Step 5 — Record the Decision

The outcome must be recorded clearly.

Possible outcomes include:

- `APPROVED`
- `REJECTED`
- `DEFERRED`
- `NEEDS_CLARIFICATION`

The decision record should include its rationale and affected documents.

## Step 6 — Update Documentation

After approval:

1. Update the affected documentation.
2. Update version metadata according to the versioning policy.
3. Identify documents that require corresponding updates.
4. Preserve the previous approved baseline where appropriate.
5. Submit the changes through the normal GitHub review process.

## Step 7 — Verify Implementation

Where applicable, verify that the implementation conforms to the updated requirement.

Tests and integration checks must be updated when the change affects expected behaviour.

## 8. Decision Records

### 8.1 Purpose

Important project decisions must remain traceable.

A decision record should contain:

| Field | Description |
|---|---|
| Decision ID | Unique decision reference |
| Title | Short decision description |
| Context | Background and problem |
| Options | Alternatives considered, if applicable |
| Selected Decision | Approved outcome |
| Rationale | Reason for the selection |
| Impact | Affected features, documents or components |
| Status | Current decision status |
| Approval | Authorised human approval |
| Date | Decision date |

### 8.2 Existing Approved Decisions

Previously approved Phase 4, Phase 5 and Phase 6 decisions must remain part of the project baseline.

They must not be reopened merely because a new developer or AI agent proposes an alternative.

Reconsideration requires a justified change request and the appropriate review.

### 8.3 Superseding Decisions

When a decision is formally replaced:

- Preserve the original decision record.
- Record the new decision.
- Identify the superseded decision.
- Explain the reason for replacement.
- Update affected documentation.

A superseded decision must not be silently deleted from the project's decision history.

## 9. Documentation and GitHub Integration

### 9.1 Documentation Changes

All controlled documentation changes must be submitted through the established GitHub workflow.

The normal process is:

1. Create a documentation branch.
2. Modify the relevant Markdown files.
3. Review consistency with the approved baseline.
4. Commit the changes.
5. Submit a Pull Request.
6. Obtain the required review.
7. Merge after approval.

### 9.2 Documentation Consistency

When one document changes, developers must identify other documents that may now contain outdated information.

For example:

- A feature ownership change may affect the responsibility matrix and agent instructions.
- An integration contract change may affect feature specifications, technical designs and tests.
- A Java restriction clarification may affect the project overview, developer instructions and implementation criteria.

Related documents should be updated as part of the same controlled change where practical.

### 9.3 Traceability

Important changes should be traceable through:

- Decision records.
- Document version history.
- Git commits.
- Pull Requests.
- Review comments.
- Relevant tests.

This provides an auditable relationship between requirements, decisions and implementation.

## 10. AI Agent Compliance

All AI agents working on this project must follow this document.

An AI agent must:

1. Read the relevant approved documentation before implementation.
2. Distinguish approved requirements from drafts and proposals.
3. Preserve existing approved decisions.
4. Avoid inventing missing requirements.
5. Identify contradictions instead of silently resolving them.
6. Request human clarification when a decision is necessary.
7. Avoid modifying documents outside its assigned scope.
8. Avoid changing document approval status without authorisation.
9. Report proposed changes that may affect the approved baseline.
10. Provide evidence of implementation and testing.

### 10.1 Handling Unspecified Technical Details

When a technical detail remains undecided:

- Do not present an assumption as an approved decision.
- Use an explicitly temporary implementation choice only when it is safe and does not constrain future decisions.
- Record the unresolved matter.
- Mark it as `DEFERRED` or `NEEDS_CLARIFICATION`, as appropriate.
- Escalate when implementation cannot safely proceed.

## 11. Governance Responsibilities

| Role | Documentation and Change Control Responsibility |
|---|---|
| Project Leader (Khairul) | Coordinates system-wide governance, reviews cross-feature impacts and escalates unresolved matters |
| Feature 1 Owner (Amzar) | Reviews changes affecting Feature 1 and its business logic |
| Feature 2 Owner (Fawwaz) | Reviews changes affecting Feature 2 and its business logic |
| Feature 3 Owner (Khairul) | Reviews changes affecting Feature 3 and its business logic |
| Frontend Owner (Nizar) | Reviews changes affecting GUI implementation and frontend-to-backend integration |
| AI Agents | Follow approved documentation and report potential conflicts or change requirements |

The Project Leader's coordination responsibility does not transfer ownership of Feature 1, Feature 2 or frontend implementation to the Project Leader.

Likewise, the Report Coordinator and Presentation & Video Coordinator retain their assigned responsibilities independently of technical change control.

## 12. Governing Rules

1. Official academic requirements take precedence over internal project preferences.
2. Approved feature specifications define the functional baseline.
3. Approved Phase 4, Phase 5 and Phase 6 decisions must be preserved.
4. Drafts and proposals must not be treated as approved requirements.
5. Content approval and deployment readiness are separate.
6. Pre-release documents remain in the `v0.x` version series.
7. `v1.0` requires explicit finalisation and deployment readiness.
8. Changes to approved baselines require controlled review.
9. Superseded decisions must remain traceable.
10. Source code and test evidence do not independently override approved requirements.
11. AI agents cannot independently approve requirement changes.
12. Human developers remain accountable for project decisions and implementation.

---

**END OF DOCUMENT**
