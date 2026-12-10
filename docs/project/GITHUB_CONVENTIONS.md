# GITHUB CONVENTIONS

## Smart Student Budget Tracker

| Metadata | Details |
|---|---|
| Project | Smart Student Budget Tracker |
| Course | WIX1002 — Fundamentals of Programming |
| Institution | Universiti Malaya |
| Document | GitHub Conventions |
| Version | 1.0 |
| Document Status | APPROVED |
| Usage Readiness | Approved for operational use and implementation reference |
| Repository Scope | `SmartSttudentBudgetTracker/` |

---

## 1. Purpose and Scope

This document establishes the Git and GitHub conventions for the Smart Student Budget Tracker project.

It provides a consistent workflow for all human developers and AI coding agents contributing to the repository.

The objectives are to:

1. Protect the stability of the `main` branch.
2. Provide clear and flexible branch naming guidance.
3. Standardise commit messages.
4. Define Pull Request requirements.
5. Establish code review and merge procedures.
6. Reduce integration conflicts.
7. Protect project credentials and sensitive information.
8. Ensure that AI-generated changes remain subject to human review.

All project-related GitHub development activities governed by this document must remain within:

`SmartSttudentBudgetTracker/`

Other directories at the repository root, including `Viva1/`, are separate academic materials and are outside this project's development scope.

Developers and AI coding agents must not modify unrelated directories as part of Smart Student Budget Tracker work.

## 2. Main Branch Protection

The `main` branch is the primary integration branch and must remain protected.

The following rules are mandatory:

1. Direct commits to `main` are prohibited.
2. Direct pushes to `main` are prohibited.
3. All development changes must be submitted through Pull Requests.
4. Pull Requests must receive the required review and approval before merging.
5. Developers must not approve their own Pull Requests.
6. Only authorised developers may approve and merge Pull Requests.

All developers must follow the established review and integration workflow before changes are incorporated into `main`.

## 3. Branch Naming and Management

The project adopts a flexible branch naming and management approach suitable for its team size and development scope.

### 3.1 Branch Naming

Developers may choose branch names according to their assigned work, development responsibilities or project activities.

The following guidelines apply:

- Branch names should be clear, meaningful and easy to identify.
- Branch names should avoid vague or ambiguous descriptions.
- No mandatory branch prefix or naming pattern is imposed.
- Developers are responsible for avoiding confusing or conflicting branch names.

### 3.2 Branch Management

The project does not enforce a one-branch-per-task policy.

- Developers may use a single development branch for multiple related tasks.
- Branches may be maintained throughout an assigned workstream or development phase when appropriate.
- Developers may create additional branches whenever necessary.
- Completed branches may be deleted or retained according to project needs.
- No mandatory branch deletion is required after a successful merge.

### 3.3 Development Repository and Fork Usage

Developers may perform development work using either:

- Development branches within the project's shared repository.
- Personal forks of the project's repository.

Neither approach is mandatory. The choice depends on the developer's workflow, repository permissions and project requirements.

For fork-based development:

- The original project repository remains the authoritative upstream repository.
- Developers may push their development changes to their own forks.
- Changes intended for the original project repository must be submitted through a Pull Request targeting the upstream `main` branch.
- Developers are responsible for keeping their forks reasonably synchronised with the upstream repository.
- Forks must follow the same project scope, security and contribution requirements as the original repository.

## 4. Commit Message Convention

All commits must use the following format:

`<type>(<scope>): <description>`

| Type | Purpose |
|---|---|
| `feat` | Add functionality |
| `fix` | Correct a defect |
| `docs` | Add or update documentation |
| `test` | Add or modify tests |
| `refactor` | Restructure code without intended behaviour changes |
| `chore` | Maintenance tasks |
| `build` | Build or configuration changes |

Examples:

```text
feat(financial-tracker): add transaction validation
fix(budget-planner): correct budget utilisation calculation
docs(integration): update cross-feature data contracts
test(financial-advisor): add assessment validation tests
refactor(shared): simplify date validation
chore(repository): update gitignore
build(java): configure project build settings
```

Commit rules:

1. Commit messages must describe the actual changes.
2. Avoid vague messages such as `update`, `changes`, `final` or `done`.
3. Do not combine unrelated changes into one commit unnecessarily.
4. Do not commit generated files or sensitive credentials.
5. A commit must not be described as tested unless the relevant tests were actually executed.

## 5. Pull Request Requirements

All changes intended for `main` must be submitted through a Pull Request.

Pull Requests may originate from development branches within the shared repository or from personal forks. Regardless of the source, all changes intended for integration must target the original project's `main` branch and comply with the same review, approval and merge requirements.

Each Pull Request must contain:

| Section | Required Information |
|---|---|
| Purpose | Why the change is necessary |
| Scope | Which feature, module or documentation area is affected |
| Requirements | Relevant approved requirements or specification references |
| Changes | Summary of implemented modifications |
| Testing | Tests performed and their actual results |
| Risks | Known limitations, dependencies or possible side effects |
| Evidence | Relevant screenshots, test output or other supporting evidence |

Pull Request rules:

- A Pull Request must have a clearly defined purpose.
- Changes must remain within the stated scope.
- Relevant tests must be executed before requesting approval.
- Known defects and incomplete work must be disclosed.
- Conflicts with approved specifications must be reported rather than silently resolved.
- Unrelated changes must not be included merely for convenience.

## 6. Code Review and Approval

Code review is required before merging changes into `main`.

The reviewer must consider:

1. Compliance with approved functional specifications.
2. Compliance with the assigned development responsibility.
3. Correctness of Java business logic.
4. Financial calculation integrity.
5. Data ownership and integration boundaries.
6. TXT persistence and recovery behaviour where relevant.
7. WIX1002 programming restrictions.
8. Test evidence and error handling.
9. Security and credential handling.
10. Unintended modifications outside the task scope.

AI coding agents may generate code, documentation and tests.

However:

- AI agents cannot approve their own Pull Requests.
- AI-generated changes require human review.
- AI agents must not independently merge their own changes without explicit authorisation.
- Significant architectural or functional changes require the appropriate human decision and approval.

The Project Leader coordinates project-level review and integration governance.

Feature owners remain responsible for reviewing changes affecting their own feature's business logic.

## 7. Merge Requirements

A Pull Request may be merged only when:

1. Its purpose and scope are clear.
2. Required review and approval have been obtained.
3. Relevant tests have passed.
4. No unresolved critical defect remains.
5. The changes do not contradict approved project requirements.
6. Merge conflicts have been resolved and reviewed.

The selected merge strategy must preserve a clear and understandable project history.

The exact GitHub merge method remains a repository configuration decision.

## 8. Merge Conflict Handling

When a merge conflict occurs:

1. Identify the conflicting files.
2. Determine which changes are intended and authoritative.
3. Consult the relevant feature owner when business logic is affected.
4. Resolve the conflict without silently discarding valid work.
5. Re-run relevant tests.
6. Review the final diff before committing the resolution.

AI agents must not resolve specification or business-rule conflicts by inventing new behaviour.

## 9. Security and Sensitive Data

The repository must not contain:

- API keys.
- Private access tokens.
- Passwords.
- `config.txt` containing real secrets.
- Personal financial information.
- Other confidential credentials or sensitive information.

Credentials must be stored locally and excluded from Git tracking.

The project `.gitignore` must exclude relevant secret files and unnecessary generated files.

Before pushing changes, developers must inspect the staged files and ensure that no secret or unintended file is included.

If a credential is accidentally committed, removing it from the latest commit alone may not be sufficient. The exposed credential must be treated as compromised and replaced or revoked.

## 10. AI Agent Compliance

All AI coding agents must follow the same repository conventions as human developers.

AI agents must:

1. Read the project README and relevant approved documentation before modifying files.
2. Work only within their assigned task and permitted directory scope.
3. Use an authorised development branch or fork-based workflow, as applicable.
4. Follow the commit message convention.
5. Avoid direct commits or pushes to `main`.
6. Never commit API keys or confidential information.
7. Report files changed and tests executed.
8. Identify incomplete work and known limitations.
9. Avoid changing approved business rules without explicit authorisation.
10. Leave Pull Request approval and merge authority to authorised humans.

AI-generated output is not automatically accepted merely because it compiles or passes a limited test.

## 11. Relationship to the Development Workflow

This document defines repository-level Git and GitHub conventions.

The detailed development sequence, task handover, feature integration workflow and Definition of Done are governed by:

`DEVELOPMENT_WORKFLOW.md`

If a task-specific workflow appears to contradict repository protection or security rules, the repository protection and security requirements must be respected.

## 12. Exceptions and Governance

All project contributors are expected to follow these conventions.

Any proposed exception must be:

1. Clearly identified.
2. Justified.
3. Reviewed by the relevant responsible person.
4. Explicitly authorised before implementation.

No contributor may bypass these rules merely for convenience.

---

**Version:** 1.0

**Status:** APPROVED — FINAL

**Deployment:** Approved for repository deployment

---

**END OF DOCUMENT**