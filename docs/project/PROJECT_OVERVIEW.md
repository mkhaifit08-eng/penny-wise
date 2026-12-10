# PROJECT OVERVIEW
## Smart Student Budget Tracker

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
| Version | 1.0 |
| Document Status | APPROVED |
| Usage Readiness | Approved for operational use and implementation reference |
| Document Authority | Project-level overview |

---

## 1. Introduction

### 1.1 Background

Smart Student Budget Tracker is a student-oriented financial management application developed as part of the WIX1002 Fundamentals of Programming project at Universiti Malaya.

The project aims to provide a structured system for managing personal financial records, planning income allocation, monitoring spending budgets and obtaining financial guidance.

Rather than functioning as a basic income and expense tracker, the application integrates three major functional features:

1. Financial Tracker.
2. Budget Planner.
3. Financial Advisor.

These features operate as one integrated application while maintaining clearly defined ownership and responsibility boundaries.

### 1.2 Project Purpose

The primary purpose of Smart Student Budget Tracker is to help students understand and manage their financial condition through accurate financial records, structured budgeting and contextual financial guidance.

The application is intended to support users in:

- Recording actual income and expenses.
- Monitoring their financial position.
- Managing savings and debt.
- Planning how income should be allocated.
- Establishing and monitoring monthly spending budgets.
- Understanding spending patterns and financial conditions.
- Managing financial goals.
- Receiving AI-assisted financial insights and guidance.

### 1.3 Intended Application Model

The application follows a single-user local desktop model.

Its principal characteristics are:

| Aspect | Description |
|---|---|
| User Model | Single user |
| Application Type | Desktop application |
| Frontend | Graphical User Interface |
| Backend | Java |
| Persistence | Local TXT files |
| Currency | MYR |
| AI Integration | AI-assisted advisory functionality |

The application is not designed as a multi-user financial platform or a cloud-based banking system.

---

## 2. Project Objectives

The project has the following objectives.

### 2.1 Financial Record Management

Provide a reliable mechanism for recording and managing actual financial activities.

The system must distinguish actual financial movements from planned financial activities.

### 2.2 Budget Planning

Enable users to allocate income and establish monthly spending budgets.

Users should be able to monitor their budget utilisation and identify potential overspending.

### 2.3 Financial Assessment and Guidance

Provide financial assessments, insights and guidance based on validated financial information.

The system should help users interpret their financial condition rather than merely display numerical records.

### 2.4 Financial Goal Management

Allow users to establish and monitor financial goals through the Financial Advisor feature.

Goal progress must follow the approved lifecycle and evidence requirements.

### 2.5 AI-Assisted Financial Support

Integrate AI to provide contextual explanations, educational guidance and financial assistance.

AI must remain advisory. Java retains authority over official financial calculations, validation and financial state.

### 2.6 Academic Programming Requirements

Demonstrate the programming concepts and implementation requirements established by WIX1002.

The application must use Java for backend business logic and comply with the mandatory programming restrictions.

---

## 3. System Scope

### 3.1 In-Scope Features

The system consists of three major features.

### Feature 1 — Financial Tracker

**Feature Owner: Amzar**

Financial Tracker is responsible for actual financial record management.

Its functional scope includes:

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

Financial Tracker is the authoritative owner of:

- Actual financial transactions.
- Financial balances.
- Savings records.
- Debt records.
- Subscription records

Other features must obtain relevant financial information through the agreed integration interfaces.

### Feature 2 — Budget Planner

**Feature Owner: Fawwaz**

Budget Planner is responsible for financial planning and allocation.

Its functional scope includes:

1. Income Allocation.
2. Monthly Budget Management.
3. Budget Category Management.
4. Category Mapping.
5. Budget Utilisation.
6. Budget Monitoring and Alerts.
7. Priority Ranking.
8. Revision History.

Budget Planner manages planned financial allocations and spending budgets.

It does not execute actual financial transactions.

### Feature 3 — Financial Advisor

**Feature Owner: Khairul**

Financial Advisor is responsible for interpreting validated financial information and providing financial assessment and guidance.

Its functional scope includes:

1. Financial Assessment.
2. Financial Insights.
3. Financial Guidance.
4. Financial Action Planning.
5. Progress Monitoring.
6. Advisory Management.
7. Financial Goal Management.

Financial Advisor consumes validated information from Financial Tracker and Budget Planner.

It must not independently modify financial records owned by those features.

### 3.2 Out-of-Scope Boundaries

The following responsibilities are not part of the system's intended authority:

- Banking infrastructure or direct bank account control.
- Actual execution of bank transfers.
- Direct financial transactions performed by AI.
- AI-generated financial values replacing Java calculations.
- Multi-user financial account management.
- Treating planned budgets as actual financial transactions.

These boundaries preserve the distinction between financial record management, financial planning and financial advisory functionality.

---

## 4. Conceptual System Architecture

### 4.1 Architectural Overview

The system follows an integrated application architecture consisting of:

1. Graphical User Interface.
2. Java Backend.
3. Three functional feature modules.
4. Shared backend components.
5. Local TXT persistence.
6. AI integration boundary.

Conceptually:

```text
                 USER
                   |
                   v
        +----------------------+
        |   Graphical User     |
        |      Interface       |
        +----------------------+
                   |
                   v
        +----------------------+
        |      Java Backend    |
        +----------------------+
                   |
          +--------+--------+
          |        |        |
          v        v        v
      +-------+ +-------+ +-------+
      |  F1   | |  F2   | |  F3   |
      |Financial|Budget |Financial|
      |Tracker|Planner | Advisor |
      +-------+ +-------+ +-------+
          |        |        |
          +--------+--------+
                   |
                   v
        +----------------------+
        |   TXT Persistence    |
        +----------------------+

                   F3
                   |
                   v
             +-----------+
             | AIHelper  |
             +-----------+
                   |
                   v
              External AI
                Service
```

This diagram represents the conceptual architecture, not the final Java class architecture or technical implementation.

### 4.2 Frontend Responsibility

The frontend provides the user interaction layer.

Its responsibilities include:

- Displaying application information.
- Collecting genuine user input.
- Presenting financial information.
- Sending requests to the Java backend.
- Displaying processing results.
- Presenting validation errors and system statuses.

The frontend must not independently become the authoritative owner of financial calculations or business rules.

**Frontend Owner: Nizar**

### 4.3 Backend Responsibility

The Java backend is responsible for:

- Business logic.
- Financial calculations.
- Input validation.
- Data processing.
- Feature integration.
- Persistence operations.
- Exception handling.
- Official financial state.

The Java backend remains authoritative regardless of the frontend technology selected.

### 4.4 Persistence Responsibility

Persistent application data must be stored in TXT files.

The application must:

- Save relevant data correctly.
- Reload saved data after restarting.
- Preserve data integrity.
- Handle file errors explicitly.
- Follow the approved file-format and recovery conventions.

---

## 5. Feature Ownership and System Boundaries

The three features have separate functional ownership.

| Responsibility | F1 | F2 | F3 |
|---|:---:|:---:|:---:|
| Actual financial transactions | Owner | Consumer | Consumer |
| Actual financial balances | Owner | Consumer where relevant | Consumer where relevant |
| Savings records | Owner | — | Consumer where relevant |
| Debt records | Owner | — | Consumer where relevant |
| Income allocation | — | Owner | Consumer |
| Monthly spending budgets | — | Owner | Consumer |
| Budget utilisation | — | Owner | Consumer |
| Financial assessment | — | — | Owner |
| Financial insights | — | — | Owner |
| Financial guidance | — | — | Owner |
| Financial goals | — | — | Owner |
| Financial action planning | — | — | Owner |

The table describes functional ownership and consumption boundaries. It does not define every individual data field or API contract.

Detailed contracts are maintained in the integration documentation.

### 5.1 Backend-to-Backend Integration

Backend-to-backend integration is handled exclusively by backend developers:

- Khairul.
- Fawwaz.
- Amzar.

Khairul coordinates overall backend integration.

Each feature owner remains responsible for the correctness of their own feature's implementation and integration behaviour.

### 5.2 Frontend-to-Backend Integration

Nizar owns frontend-to-backend integration.

This responsibility is separate from backend-to-backend integration.

Nizar does not own backend business logic or integration between the three backend feature modules.

---

## 6. Financial Authority and Data Integrity

### 6.1 Java as the Financial Authority

Java is the authoritative implementation of:

- Financial calculations.
- Financial validation.
- Business rules.
- Financial state transitions.
- Official financial records.

No AI response or frontend calculation may override Java's authoritative results.

### 6.2 Separation of Financial Concepts

The application must maintain clear distinctions between:

- Actual Income and planned Income Allocation.
- Actual Expenses and Monthly Spending Budgets.
- Savings Targets and Actual Savings.
- Debt Commitments and actual Debt Payments.
- Financial Goals and Action Plans.
- Source Status and Processing Status.

These concepts must not be treated as interchangeable.

Their detailed definitions and operational rules are maintained in the relevant feature specifications.

### 6.3 Cross-Feature Consistency

Cross-feature operations must preserve data ownership and financial consistency.

In particular:

- Source data must be successfully persisted before dependent processing is considered successful.
- Downstream recalculation failure must not automatically roll back successfully persisted source records.
- Missing information must not silently be interpreted as zero.
- Cross-feature actions must follow the approved execution and reconciliation rules.
- Repeated processing must not create duplicate financial effects.

---

## 7. AI Integration Model

### 7.1 AI's Role

AI supports Financial Advisor by providing explanations, contextual guidance and educational assistance.

AI is not the authoritative financial calculation engine.

### 7.2 AIHelper Boundary

The application uses a central `AIHelper` integration boundary.

The agreed method signature is:

`String ask(String prompt)`

AIHelper implementation is contributed by Amzar.

Khairul is responsible for integrating AIHelper into Feature 3.

### 7.3 AI Security and Reliability

The implementation must follow these rules:

1. API keys must never be hardcoded in Java source files.
2. API credentials must not be committed to GitHub.
3. AI requests must pass through the approved AIHelper boundary.
4. AI unavailability must not disable core financial functionality.
5. AI must not independently modify official financial records.
6. AI responses must not replace Java financial calculations.
7. AI failures must be handled through explicit error handling and fallback behaviour.

### 7.4 AI Response Logging

Every AI response intended for display must first be saved to `ai_log.txt`.

If logging fails, the AI response must not be displayed. An appropriate disclosed fallback must be used.

---

## 8. Technical and Academic Constraints

The project must comply with the mandatory WIX1002 programming requirements.

### 8.1 Programming Language

Java must implement all backend business logic.

The frontend may use an appropriate GUI technology, subject to the project requirements and the team's technical decision.

### 8.2 Mandatory Java Concepts

The project must demonstrate the following mandatory requirements:

- Plain Java arrays for object storage.
- Separate integer counters.
- Inheritance is mandatory: implement at least one justified level of inheritance.
- Java File I/O.

Polymorphism and application-specific custom exception classes are recommended when they are appropriate and justified by the application design. They must not be forced into the implementation solely to demonstrate a concept. The AI-specific `AIServiceException` fallback remains mandatory under the AI integration requirements.

### 8.3 Java Collections Restriction

Java Collections Framework classes must not be used for object storage.

Examples include:

- `ArrayList`.
- `LinkedList`.
- `HashMap`.
- Other Java Collections Framework implementations.

The mandatory plain-array storage approach must be preserved.

### 8.4 Data Standards

| Area | Requirement |
|---|---|
| Currency | MYR |
| Monetary type | `BigDecimal` |
| Monetary precision | 2 decimal places |
| Date format | ISO `YYYY-MM-DD` |
| Persistence | TXT files |
| Encoding | UTF-8 |
| Object storage | Plain Java arrays |
| Identifier management | Stable, unique IDs |
| Shared identifier counters | `id_counters.txt` |

---

## 9. Development and Team Structure

The project has four developers with separate primary responsibilities.

| Member | Role | Primary Development Scope |
|---|---|---|
| Khairul | Project Leader; F3 Owner; Backend & Integration Lead | Financial Advisor and backend integration coordination |
| Nizar | Frontend Owner | GUI and frontend-to-backend integration |
| Fawwaz | F2 Owner; Report Coordinator | Budget Planner |
| Amzar | F1 Owner; AIHelper Contributor; Presentation & Video Coordinator | Financial Tracker and AIHelper implementation contribution |

All members remain responsible for the quality, testing and documentation of their own implementation.

Coordination responsibilities do not transfer feature ownership.

---

## 10. Project Documentation and Reference Boundary

### 10.1 Project Documentation

Project documentation is maintained within:

`SmartSttudentBudgetTracker/docs/`

The documentation is organised into:

- `project/`
- `specifications/`
- `integration/`
- `technical-design/`
- `agent-instructions/`

### 10.2 Project Directory Boundary

Only the `SmartSttudentBudgetTracker/` directory is within the scope of this project.

All developers and AI agents must use project materials from this directory.

Other repository-root directories, including `Viva1/`, are separate viva or academic learning materials.

They must not be treated as project requirements, technical references or implementation sources for Smart Student Budget Tracker.

The repository's shared Git history does not change this scope boundary.

### 10.3 Human-Only References

Lecturer-provided instructions and the original report template are maintained under:

`reference/human-only/`

Requirements relevant to AI agents must be represented in Markdown documentation.

AI agents do not need to read the human-only PDF or DOCX files.

---

## 11. Development Lifecycle

The project has completed the preparation phases required before implementation.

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

Its proposed work areas include:

1. Documentation Deployment & Environment Initialisation.
2. AI Agent Onboarding & Context Verification.
3. Technical Design & Implementation Readiness.
4. Backend Foundation & Shared Components.
5. Feature Development.
6. Frontend Development & Integration.
7. System Integration & Testing.
8. Final Hardening & Submission Preparation.

The detailed execution plan and completion criteria are governed by their respective project documents.

---

## 12. Document Authority and Change Control

This document provides a project-level overview.

It does not replace the detailed functional specifications or approved decision records.

The governing authority hierarchy is:

1. Official WIX1002 Project Guidelines and lecturer clarifications.
2. Approved feature specifications.
3. Approved Phase 4 and Phase 5 decisions.
4. Approved Phase 6 responsibility and workflow documents.
5. Approved technical designs.
6. Individual AI agent instructions.

If this overview conflicts with a more authoritative approved document, the higher-authority document takes precedence.

Any necessary change to approved project requirements must follow the established change-control process.

Unresolved technical decisions must remain explicitly unresolved until they are reviewed and approved.

---

## 13. Summary

Smart Student Budget Tracker is an integrated student financial management application consisting of three independently owned but interconnected features.

- Financial Tracker manages actual financial records.
- Budget Planner manages financial planning and spending budgets.
- Financial Advisor provides assessment, insights, guidance and financial goal management.

The Java backend remains authoritative for all official financial calculations, validation and financial state.

The GUI provides user interaction, TXT files provide persistence, and AI provides advisory support under controlled integration boundaries.

The project must preserve its approved functional baseline, comply with WIX1002 programming restrictions and maintain clear ownership boundaries throughout development.

---

**END OF DOCUMENT**
