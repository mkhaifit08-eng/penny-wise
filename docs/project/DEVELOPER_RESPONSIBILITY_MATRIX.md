# DEVELOPER RESPONSIBILITY MATRIX
## Smart Student Budget Tracker

| Metadata | Details |
|---|---|
| Project | Smart Student Budget Tracker |
| Course | WIX1002 — Fundamentals of Programming |
| Institution | Universiti Malaya |
| Document | Developer Responsibility Matrix |
| Version | 1.0 |
| Document Status | APPROVED |
| Usage Readiness | Approved for operational use and implementation reference |
| Authority | Approved Phase 6 Task Redistribution Baseline |

---

## 1. Purpose

This document defines the responsibilities, ownership boundaries, implementation duties and coordination responsibilities of all four project members.

Its objectives are to:

1. Establish clear ownership of each feature.
2. Prevent overlapping or conflicting implementation responsibilities.
3. Define backend-to-backend integration ownership.
4. Define frontend-to-backend integration ownership.
5. Allocate shared component responsibilities.
6. Establish documentation, testing and review responsibilities.
7. Provide a clear reference for human developers and AI coding agents.

This document records the approved Phase 6 task redistribution baseline.

It does not redesign the three features or introduce new functional requirements.

## 2. Team Structure

The project consists of four developers.

| Member | Primary Role | Feature Ownership | Additional Responsibility |
|---|---|---|---|
| Khairul (K) | Project Leader | Feature 3 — Financial Advisor | Backend & Integration Lead |
| Nizar (N) | Frontend Owner | Frontend | Frontend-to-Backend Integration |
| Fawwaz (F) | Feature Owner | Feature 2 — Budget Planner | Report Coordinator |
| Amzar (A) | Feature Owner | Feature 1 — Financial Tracker | AIHelper Implementation Contributor; Presentation & Video Coordinator |

All four members are developers and must contribute to the implementation and testing of their assigned responsibilities.

## 3. Responsibility Ownership Principles

The following principles govern task allocation.

### 3.1 Feature Ownership

Each backend feature has one designated owner.

| Feature | Owner |
|---|---|
| Feature 1 — Financial Tracker | Amzar |
| Feature 2 — Budget Planner | Fawwaz |
| Feature 3 — Financial Advisor | Khairul |
| Frontend | Nizar |

A feature owner is responsible for the correctness and completeness of their feature's business logic, implementation, persistence and relevant testing.

Feature ownership does not automatically transfer to the Project Leader.

### 3.2 Integration Ownership

Two distinct integration responsibilities exist.

**Backend-to-Backend Integration**

- Performed exclusively by backend developers: Khairul, Fawwaz and Amzar.
- Khairul coordinates overall backend integration.
- Each feature owner remains responsible for their own feature's integration correctness.

**Frontend-to-Backend Integration**

- Owned by Nizar.
- Covers the connection between the GUI and the completed Java backend.
- Does not include backend-to-backend integration or ownership of backend business logic.

These responsibilities must remain separate.

### 3.3 Shared Component Coordination

Shared components may affect multiple features.

Khairul coordinates backend-wide integration and shared backend component consistency.

However:

- Coordination does not mean Khairul must implement every shared component.
- Each feature owner remains responsible for their feature-specific implementation.
- Shared component implementation must have an explicitly assigned developer.
- Changes affecting multiple features must be reviewed by the relevant backend developers.

No developer may assume ownership of another member's feature without an explicit approved task reassignment.

## 4. Individual Responsibility Matrix

### 4.1 Khairul (K)

**Role:** Project Leader, Feature 3 Owner, Backend & Integration Lead.

**Primary ownership:** Feature 3 — Financial Advisor.

### A. Feature 3 Development

Khairul is responsible for the implementation of:

1. Financial Assessment.
2. Financial Insights.
3. Financial Guidance.
4. Financial Action Planning.
5. Progress Monitoring.
6. Advisory Management.
7. Financial Goal Management.

### B. Backend Integration

Khairul is responsible for:

- Coordinating overall backend-to-backend integration.
- Coordinating integration between Feature 1, Feature 2 and Feature 3.
- Ensuring Feature 3 consumes validated information from Feature 1 and Feature 2.
- Implementing Feature 3's integration with the other features.
- Ensuring controlled action requests follow the approved integration contracts.
- Coordinating backend-wide consistency and integration reviews.

### C. Feature 3 Persistence and Testing

Khairul is responsible for:

- Feature 3 TXT persistence.
- Feature 3 data validation.
- Feature 3 lifecycle and business-rule implementation.
- Feature 3 testing.
- Testing Feature 3 integration behaviour.
- Documenting Feature 3 implementation.

### D. Project Leadership

As Project Leader, Khairul is responsible for:

- Reviewing project-wide implementation progress.
- Coordinating backend integration activities.
- Reviewing important project deliverables.
- Reviewing and approving project outputs within the Project Leader's authority.
- Ensuring implementation remains consistent with approved project requirements.

### E. Explicit Exclusions

Khairul is not responsible for:

- Implementing Feature 1 business logic on behalf of Amzar.
- Implementing Feature 2 business logic on behalf of Fawwaz.
- Owning GUI implementation.
- Performing frontend-to-backend integration on behalf of Nizar.
- Preparing the general project report.
- Preparing the complete presentation or storyboard.
- Performing general pre-recording preparation.
- Editing the final demonstration video.

Khairul documents his own implementation and performs project-level review and approval.

---

### 4.2 Nizar (N)

**Role:** Frontend Owner.

**Primary ownership:** Graphical User Interface and Frontend-to-Backend Integration.

### A. Frontend Technology and Architecture

Nizar is responsible for:

- Proposing the frontend technology.
- Establishing the frontend project structure.
- Designing the GUI architecture.
- Establishing frontend components and interaction patterns.

Frontend technology must remain compatible with the project's Java backend requirements.

### B. GUI Development

Nizar is responsible for developing the GUI for:

1. Financial Tracker.
2. Budget Planner.
3. Financial Advisor.

This includes:

- Application shell.
- Navigation.
- Feature screens.
- Input forms.
- Data presentation.
- Reusable UI components.
- Validation feedback.
- Error and processing-status display.

### C. Frontend-to-Backend Integration

Nizar is responsible for:

- Connecting the frontend to the Java backend.
- Implementing frontend request and response handling.
- Displaying backend processing results.
- Handling validation and error responses.
- Ensuring frontend interactions use the appropriate backend functionality.
- Testing frontend-to-backend communication.

### D. GUI Testing and Documentation

Nizar is responsible for:

- GUI functional testing.
- Frontend integration testing.
- Capturing relevant GUI screenshots.
- Documenting frontend implementation.
- Recording relevant frontend issues and limitations.

### E. Explicit Exclusions

Nizar is not responsible for:

- Implementing Feature 1 business logic.
- Implementing Feature 2 business logic.
- Implementing Feature 3 business logic.
- Backend-to-backend integration.
- Owning Java financial calculations.
- Modifying backend business rules independently.

---

### 4.3 Fawwaz (F)

**Role:** Feature 2 Owner and Report Coordinator.

**Primary ownership:** Feature 2 — Budget Planner.

### A. Feature 2 Development

Fawwaz is responsible for implementing:

1. Income Allocation.
2. Monthly Budget Management.
3. Budget Category Management.
4. Category Mapping.
5. Budget Utilisation.
6. Budget Monitoring and Alerts.
7. Priority Ranking.
8. Revision History.

### B. Feature 1 Integration

Fawwaz is responsible for:

- Integrating Budget Planner with Financial Tracker.
- Consuming relevant validated transaction information from Feature 1.
- Implementing Feature 2's dependent recalculation behaviour.
- Maintaining the approved distinction between actual financial records and planned budget information.
- Ensuring Feature 2 does not modify Feature 1's authoritative transaction records.

### C. Persistence and Testing

Fawwaz is responsible for:

- Feature 2 TXT persistence.
- Feature 2 data validation.
- Feature 2 business-rule implementation.
- Feature 2 testing.
- Feature 1-to-Feature 2 integration testing.
- Documenting Feature 2 implementation.

### D. Report Coordination

Fawwaz is responsible for coordinating the general project report.

This includes:

- Establishing the report preparation workflow.
- Coordinating report contributions from all members.
- Tracking missing report sections.
- Consolidating report materials.
- Coordinating report consistency and completeness.

Each member remains responsible for documenting their own implementation.

### E. Explicit Exclusions

Fawwaz is not responsible for:

- Implementing Feature 1 business logic.
- Implementing Feature 3 business logic.
- Owning GUI development.
- Frontend-to-backend integration.
- Taking over Khairul's backend integration leadership.

---

### 4.4 Amzar (A)

**Role:** Feature 1 Owner, AIHelper Implementation Contributor and Presentation & Video Coordinator.

**Primary ownership:** Feature 1 — Financial Tracker.

### A. Feature 1 Development

Amzar is responsible for implementing:

1. Transaction Management.
2. Account Book.
3. Financial Summary.
4. Transaction History.
5. Refund Management.
6. Opening Balance Management.
7. Financial Adjustment.
8. Savings Management.
9. Savings Interest Management.
10. Debt Management.
11. Natural Language Quick-Add.
12. Subscription & Fee Radar.

### B. Persistence and Testing

Amzar is responsible for:

- Feature 1 TXT persistence.
- Feature 1 data validation.
- Feature 1 business-rule implementation.
- Feature 1 testing.
- Feature 1 integration testing.
- Documenting Feature 1 implementation.

### C. Backend Integration

Amzar is responsible for:

- Maintaining Feature 1's integration interfaces.
- Providing the required validated financial data to dependent features.
- Integrating Feature 1 with Feature 2 and Feature 3 through the approved contracts.
- Ensuring Feature 1 remains the authoritative owner of actual financial records.

### D. AIHelper Implementation Contribution

Amzar contributes to the implementation of the central `AIHelper`.

The agreed method signature is:

`String ask(String prompt)`

His contribution covers the assigned AIHelper implementation work.

Khairul remains the Feature 3 owner and is responsible for integrating AIHelper into Financial Advisor.

### E. Presentation and Video Coordination

Amzar is responsible for coordinating:

- Presentation preparation.
- Presentation contribution collection.
- Video preparation.
- Recording coordination.
- Video editing.
- Final demonstration video coordination.

Each member remains responsible for explaining and presenting their own implementation.

### F. Explicit Exclusions

Amzar is not responsible for:

- Implementing Feature 2 business logic.
- Implementing Feature 3 business logic.
- Owning the overall backend integration leadership.
- Owning frontend development.
- Frontend-to-backend integration.

---

## 5. Feature Responsibility Matrix

The following table identifies the primary owner of each feature-level responsibility.

| Functional Area | Primary Owner | Supporting Responsibility |
|---|---|---|
| Transaction Management | Amzar | — |
| Account Book | Amzar | — |
| Financial Summary | Amzar | — |
| Transaction History | Amzar | — |
| Refund Management | Amzar | — |
| Opening Balance Management | Amzar | — |
| Financial Adjustment | Amzar | — |
| Savings Management | Amzar | — |
| Savings Interest Management | Amzar | — |
| Debt Management | Amzar | — |
| Natural Language Quick-Add | Amzar | — |
| Subscription & Fee Radar | Amzar | — |
| Income Allocation | Fawwaz | — |
| Monthly Budget Management | Fawwaz | — |
| Budget Category Management | Fawwaz | — |
| Category Mapping | Fawwaz | — |
| Budget Utilisation | Fawwaz | — |
| Budget Monitoring and Alerts | Fawwaz | — |
| Priority Ranking | Fawwaz | — |
| Revision History | Fawwaz | — |
| Financial Assessment | Khairul | — |
| Financial Insights | Khairul | — |
| Financial Guidance | Khairul | — |
| Financial Action Planning | Khairul | — |
| Progress Monitoring | Khairul | — |
| Advisory Management | Khairul | — |
| Financial Goal Management | Khairul | — |
| GUI and Navigation | Nizar | Feature owners provide requirements |
| Frontend-to-Backend Integration | Nizar | Backend developers provide interfaces |
| Backend-to-Backend Integration Coordination | Khairul | Fawwaz and Amzar implement their respective feature integrations |
| AIHelper Implementation Contribution | Amzar | Khairul integrates AIHelper into Feature 3 |
| General Report Coordination | Fawwaz | All members contribute their own sections |
| Presentation and Video Coordination | Amzar | All members contribute and present their own work |

---

## 6. Integration Responsibility Matrix

### 6.1 Backend-to-Backend Integration

| Integration Area | Coordinator | Implementation Responsibility |
|---|---|---|
| F1 → F2 | Khairul | Amzar and Fawwaz |
| F1 → F3 | Khairul | Amzar and Khairul |
| F2 → F3 | Khairul | Fawwaz and Khairul |
| F3 → F1 controlled actions | Khairul | Khairul and Amzar |
| F3 → F2 controlled actions | Khairul | Khairul and Fawwaz |
| Shared backend consistency | Khairul | Relevant backend developers |

The coordinator does not replace the implementation responsibility of the relevant feature owners.

Each backend developer must ensure their own feature correctly implements its side of the integration contract.

### 6.2 Frontend-to-Backend Integration

| Responsibility | Owner |
|---|---|
| Frontend request handling | Nizar |
| Frontend response handling | Nizar |
| GUI data presentation | Nizar |
| Frontend validation feedback | Nizar |
| Backend interface implementation | Relevant backend feature owner |
| Backend business logic | Relevant backend feature owner |
| Frontend integration testing | Nizar |

The frontend communicates with the backend through the agreed interface.

Nizar does not become the owner of backend implementation merely because he integrates the frontend with it.

---

## 7. Shared Component Responsibility

Shared components must not become unassigned responsibilities.

Khairul coordinates backend-wide shared-component consistency and integration.

Implementation responsibility must be assigned according to the component's functional ownership and technical boundaries.

| Shared Area | Coordination | Implementation Boundary |
|---|---|---|
| Backend integration contracts | Khairul | Relevant feature owners |
| Shared identifier conventions | Khairul | Relevant backend developers |
| TXT persistence conventions | Khairul | Each feature owner for their own files |
| Feature-specific persistence | Relevant feature owner | Same owner |
| AIHelper | Khairul coordinates F3 integration | Amzar contributes implementation |
| GUI reusable components | Nizar | Nizar |
| Frontend/backend communication | Nizar | Nizar and relevant backend owners |

The table defines responsibility boundaries. It does not establish an unapproved transfer of implementation ownership.

Where a shared component requires a specific implementation owner, that assignment must be recorded before implementation begins.

---

## 8. Documentation Responsibility Matrix

| Documentation Area | Responsible Member | Supporting Members |
|---|---|---|
| Project-wide governance review | Khairul | All members where relevant |
| Feature 1 implementation documentation | Amzar | — |
| Feature 2 implementation documentation | Fawwaz | — |
| Feature 3 implementation documentation | Khairul | — |
| Frontend implementation documentation | Nizar | — |
| General project report coordination | Fawwaz | All members |
| GUI screenshots and evidence | Nizar | Feature owners provide relevant information |
| Presentation coordination | Amzar | All members |
| Video coordination and editing | Amzar | All members |
| Project-level review and approval | Khairul | Relevant contributors |

The Project Leader is not the default producer of every project document.

Each member must document their own implementation accurately.

---

## 9. Testing Responsibility Matrix

| Testing Area | Primary Responsibility | Supporting Responsibility |
|---|---|---|
| Feature 1 functional testing | Amzar | — |
| Feature 2 functional testing | Fawwaz | — |
| Feature 3 functional testing | Khairul | — |
| Frontend GUI testing | Nizar | Feature owners provide expected behaviour |
| Frontend-to-backend integration testing | Nizar | Relevant backend owners |
| F1-to-F2 integration testing | Amzar and Fawwaz | Khairul coordinates |
| F1-to-F3 integration testing | Amzar and Khairul | Khairul coordinates |
| F2-to-F3 integration testing | Fawwaz and Khairul | Khairul coordinates |
| System-wide backend integration testing | Khairul coordinates | Fawwaz and Amzar |
| Final system testing | All members | Khairul coordinates |

Each developer must test their own implementation before declaring it ready for integration.

Testing another feature does not transfer ownership of that feature.

---

## 10. Decision and Escalation Boundaries

### 10.1 Feature-Level Decisions

A feature owner is responsible for decisions within their approved feature scope.

However, a change affecting approved financial rules, cross-feature contracts or another feature's responsibilities must not be made unilaterally.

### 10.2 Integration Decisions

Cross-feature integration issues are coordinated by Khairul.

The affected feature owners must participate when their feature's implementation or contract is involved.

### 10.3 Frontend Decisions

Nizar coordinates frontend implementation decisions.

Changes affecting backend contracts or business rules require coordination with the relevant backend owners.

### 10.4 Project-Level Decisions

Project-wide changes, changes to approved responsibilities and changes to the project baseline must follow the established approval and change-control process.

No developer or AI agent may silently override an approved project decision.

---

## 11. AI Agent Responsibility Alignment

Each developer may use AI coding agents to assist with assigned implementation work.

AI agents must follow the corresponding individual instruction file:

| Developer | Agent Instruction |
|---|---|
| Khairul | `AGENT_KHAIRUL_F3_BACKEND_LEAD.md` |
| Nizar | `AGENT_NIZAR_FRONTEND.md` |
| Fawwaz | `AGENT_FAWWAZ_F2.md` |
| Amzar | `AGENT_AMZAR_F1.md` |

AI agents must:

1. Work only within the `SmartSttudentBudgetTracker/` project directory.
2. Follow the assigned developer's responsibilities.
3. Respect feature ownership boundaries.
4. Avoid modifying another feature's business logic without explicit authorisation.
5. Follow approved specifications and integration contracts.
6. Comply with mandatory WIX1002 restrictions.
7. Never invent approvals or implementation progress.
8. Provide relevant testing evidence.
9. Never expose or commit API credentials.

AI agents are development assistants, not independent project authorities.

The assigned human developer remains accountable for reviewing and validating AI-generated work.

---

## 12. Responsibility Change Control

Responsibilities must remain consistent with the approved Phase 6 task redistribution baseline.

If a responsibility needs to change:

1. Identify the affected task or ownership boundary.
2. Explain why the change is necessary.
3. Identify all affected members.
4. Evaluate integration and workload consequences.
5. Obtain the required approval.
6. Update the relevant responsibility and agent-instruction documents.

A temporary request for assistance does not automatically transfer permanent ownership.

---

## 13. Governing Rules

The following rules are mandatory for project coordination:

1. Every feature has a designated owner.
2. Feature owners remain accountable for their own feature's business logic.
3. Backend-to-backend integration is handled only by backend developers.
4. Khairul coordinates overall backend integration.
5. Nizar owns frontend-to-backend integration.
6. Nizar does not own backend business logic or backend-to-backend integration.
7. Khairul does not automatically implement all shared components.
8. Khairul does not take over Feature 1 or Feature 2 business logic.
9. Amzar contributes to AIHelper implementation; Khairul owns its Feature 3 integration.
10. Fawwaz coordinates the general project report.
11. Amzar coordinates presentation and video preparation/editing.
12. Each member documents and presents their own implementation.
13. Project Leader review does not mean Project Leader must produce every deliverable.
14. AI agents must follow their assigned responsibility boundaries.

---

**END OF DOCUMENT**
