# WIX1002 PROJECT GUIDELINES

| Metadata | Details |
|---|---|
| Project | Smart Student Budget Tracker |
| Course | WIX1002 — Fundamentals of Programming |
| Project Weightage | 15% |
| Version | 1.0 |
| Document Status | APPROVED |
| Usage Readiness | Approved for operational use and implementation reference |

---

## 1. Project Overview

The WIX1002 group project is a Java application development assignment that also serves as an entry for the FOP Hackathon.

Each team must develop an application that incorporates at least one useful AI feature relevant to its selected project track. The project contributes 15% towards the WIX1002 course grade.

### 1.1 Team Requirements

- Each team must consist of exactly four (4) students.
- All team members must belong to the same OCC.
- Individual project submissions are not permitted.
- Hackathon registration through the designated portal is compulsory.
- Students should use their UM SiswaMail accounts for registration.

### 1.2 Project Track

Each team must select ONE of the eight available project tracks.

| Track | Category | Example Project |
|---:|---|---|
| 1 | Student Learning & Education | Smart Quiz & Study Tutor |
| 2 | Campus Life & Student Services | Campus Services Assistant |
| 3 | Healthcare | Campus Clinic Appointment & Symptom Helper |
| 4 | Environment & Sustainability | Carbon & Waste Footprint Tracker |
| 5 | Business & Productivity | Campus Food-Stall Ordering System |
| 6 | Creative Content & Media | Interactive Story Maker |
| 7 | Community & Social Impact | Scam Message Checker |
| 8 | Fintech & Personal Finance | Student Budget & Expense Tracker |

Teams may develop the example project or propose another application within their selected track. A proposed project must clearly define its intended users, application menus or screens, and business rules before implementation.

Each project must also identify at least one relevant United Nations Sustainable Development Goal (SDG) and explain how the application contributes towards it.

### 1.3 AI Feature

Every project must incorporate at least one AI feature relevant to its selected track. The AI feature must provide useful functionality to the application's intended users.

---

## 2. Programming Language and Application Architecture

### 2.1 Backend Requirements

- Java must be used for the backend implementation.
- All application business logic, processing, data validation, file operations and exception handling must be implemented in Java.
- Java must remain responsible for processing application data and executing business rules.

### 2.2 Frontend Requirements

The frontend may use any suitable technology or framework, including:

- Java Swing
- JavaFX
- HTML, CSS and JavaScript
- React
- Other suitable frontend technologies

### 2.3 Frontend–Backend Connection

The frontend must communicate with the Java backend for application processing. The project report and presentation must explain how the frontend connects to the Java backend.

---

## 3. Graphical User Interface and User Input

**Status: MANDATORY — CLARIFIED BY LECTURER**

1. Every project must implement a Graphical User Interface (GUI).
2. A console-only application is not accepted.
3. Users must provide genuine input through the application interface.
4. GUI-based user input is fully acceptable.
5. User input does not have to be collected through a console-based text menu or Java `Scanner`.
6. The Java backend must process the user input and execute the application's business logic.

**Important instruction for developers and AI agents:**

Do not implement a console-based text menu or introduce `Scanner` solely to satisfy the original text-menu wording. GUI-based input satisfies the clarified requirement.

This clarification does not remove the mandatory GUI requirement and does not permit a console-only application.

---

## 4. Mandatory Java Programming Requirements

The Java backend must demonstrate the programming concepts and implementation restrictions required for the assignment.

### 4.1 Java Course Topics

- Demonstrate the relevant Java programming topics covered from Week 1 (Java Fundamentals) through Week 10 (Classes).
- Implement at least ten (10) Java classes.

### 4.2 Object Storage

**MANDATORY**

- Store objects using plain Java arrays.
- Maintain a separate integer counter for each array to track the number of stored objects.
- Use loops for operations such as searching, adding and deleting objects.
- Java Collections Framework classes must NOT be used for object storage.

Examples of prohibited object-storage implementations include:

- `ArrayList`
- `LinkedList`
- `HashMap`
- Other Java Collections Framework implementations

### 4.3 Inheritance

**MANDATORY — AT LEAST ONE LEVEL**

- Implement at least one justified level of inheritance.
- A superclass must have at least one directly derived subclass.
- A multi-level inheritance hierarchy is not required.

### 4.4 Polymorphism

**RECOMMENDED**

Polymorphism is encouraged to demonstrate appropriate object-oriented programming design, including method overriding where applicable. It is not a mandatory minimum requirement under this guideline.

### 4.5 Custom Exceptions

**RECOMMENDED**

Developers are encouraged to implement custom exception classes for application-specific invalid situations and handle them appropriately.

Custom exceptions are not generally mandatory under this guideline, except for the specific AI integration requirement described in Section 5.

### 4.6 File I/O and Data Persistence

**MANDATORY**

- Application data must be saved in `.txt` files.
- Data must be loaded correctly when the application restarts.
- File formats and data structures must be documented.
- Any generated reports required by the application must be saved to files.

### 4.7 Code Quality

Developers should:

- Use clear and meaningful names.
- Apply consistent indentation and formatting.
- Comment each class and important methods.
- Implement the planned menus, screens and business rules.
- Ensure that the application compiles and runs successfully.

---

## 5. AI Integration Requirements

### 5.1 Centralised AI Helper

All AI requests must be routed through a central `AIHelper` class.

The class must provide the following method:

`String ask(String prompt)`

### 5.2 HTTP Communication

- Use `java.net.HttpURLConnection` to make HTTP requests.
- Read the AI response as text.
- For this assignment's AI integration task, construct and parse JSON using Java `String` methods such as `indexOf` and `substring`.
- Do not use external JSON libraries for this specific task.

### 5.3 API Key Management

- Read the API key from a local `config.txt` file.
- Never hardcode real API keys in Java source code.
- Never commit or push real API credentials to GitHub.
- Provide setup instructions so the evaluator can configure the API key.

### 5.4 Error Handling and Fallback

- If the API key or internet connection is unavailable, `AIHelper` must throw `AIServiceException`.
- The application must catch the exception and display an appropriate fallback message.
- AI service unavailability must not cause the entire application to stop functioning.

### 5.5 AI Output and Logging

- AI output must be used in a feature that provides value to the application's users.
- Every AI reply intended to be displayed to a user must be successfully saved to a text log, such as `ai_log.txt`, before it is displayed.
- If logging fails, the AI reply must not be displayed. The application must use an appropriate disclosed fallback instead.

---

## 6. Class Design and Error Handling

The project must satisfy the mandatory inheritance requirement in Section 4.3.

Polymorphism and application-specific custom exceptions are encouraged as additional demonstrations of object-oriented programming.

The AI integration must implement the mandatory `AIServiceException` fallback mechanism described in Section 5.

Invalid user input and application errors should be handled appropriately without causing unnecessary application crashes.

---

## 7. Development Tools and Environment

- ILMUCode is recommended because sponsored development credits are available.
- Teams may use other suitable development tools and IDEs.
- The project must compile and run successfully in NetBeans or another suitable IDE.
- Teams are responsible for verifying that the submitted application works in the intended evaluation environment.

---

## 8. Submission Requirements

The project submission consists of the following deliverables:

| No. | Deliverable | Requirements |
|---:|---|---|
| 1 | Source Code | Complete Java backend and frontend project, compressed into one `.zip` file. Include source files, required TXT data files and short running instructions. |
| 2 | Project Report | Complete the provided project report template and submit it as `.docx` or `.pdf`. |
| 3 | Video Presentation | A recorded presentation explaining the project and demonstrating its implementation. |

### 8.1 Source Code ZIP

The ZIP file must contain the complete project required to compile and run the application.

It must include:

- Java source files.
- Frontend source files.
- Required TXT data files.
- Relevant configuration templates and setup instructions.
- Instructions for running the application.

Real API credentials must not be included.

### 8.2 File Naming

Use the following naming convention:

`GroupNo_TrackNo_ProjectName`

Example:

`G05_T8_BudgetTracker.zip`

---

## 9. Video Presentation Requirements

The video must explain the project implementation and demonstrate that the application works.

It must cover:

1. **Introduction**
   - Group members.
   - Selected project track.
   - Project purpose and intended users.
2. **Code Explanation**
   - Main Java backend classes.
   - At least one justified level of inheritance.
   - Plain Java arrays and integer counters.
   - File I/O and data persistence.
   - Relevant error-handling implementation.
3. **Implementation**
   - Important methods and business rules.
   - AI feature implementation.
   - Frontend-to-backend connection.
4. **Live Demonstration**
   - Run the application.
   - Demonstrate the GUI.
   - Demonstrate the main application features.
5. **Results and Data Persistence**
   - Show the generated output files.
   - Demonstrate that saved data can be reloaded after restarting the application.
6. **Error Handling**
   - Demonstrate appropriate invalid-input handling.
   - Show relevant exception handling and AI fallback behaviour.
7. **Individual Contributions**
   - Every group member must present and explain their own contribution.

### 9.1 Video Duration

**5–7 minutes**

### 9.2 Video Format

The video may be submitted in the required format or through an accessible sharing link, subject to the lecturer's submission instructions.

---

## 10. Submission Deadline

**10 December 2026, 11:00 PM**

Submit the required deliverables through:

- ILMU Hackathon submission portal.
- Spectrum or the course submission platform specified by the lecturer.

Teams must verify the final submission instructions provided by their lecturer.

---

## 11. Requirement Interpretation and Compliance

This document is the consolidated project requirement reference for developers and AI coding agents.

The following interpretations apply:

| Requirement | Final interpretation |
|---|---|
| GUI | Mandatory |
| Console-only application | Not accepted |
| GUI-based user input | Accepted |
| `Scanner` console menu | Not required |
| Java backend | Mandatory |
| Plain Java arrays for object storage | Mandatory |
| Separate integer counters | Mandatory |
| Java Collections for object storage | Prohibited |
| At least 10 Java classes | Mandatory |
| Week 1–10 course topics | Must be demonstrated |
| At least one justified level of inheritance | Mandatory |
| Polymorphism | Recommended |
| Custom exceptions | Recommended |
| `AIHelper.ask(String prompt)` | Mandatory |
| `HttpURLConnection` | Mandatory for the AI integration task |
| `AIServiceException` fallback | Mandatory |
| TXT persistence and reload | Mandatory |
| AI response logging before display | Mandatory |

**For developers and AI agents:** Do not reinterpret a clarified requirement by following superseded wording. The consolidated requirements in this document represent the applicable project requirements.

---

## 12. Development Principles and AI Agent Conduct

All developers and AI coding agents must follow these principles when analysing requirements, designing solutions and implementing the application.

### 12.1 Clarification Before Assumption

**MANDATORY**

- If an AI agent encounters unclear, ambiguous, incomplete or potentially conflicting requirements, it must ask the responsible developer for clarification before proceeding with the affected implementation.
- The agent must not silently guess, invent requirements or choose an interpretation that could materially change the intended behaviour.
- The agent should clearly identify the source of confusion, explain the possible interpretations and state why clarification is necessary.
- Until clarification is received, the agent must avoid implementing the affected functionality based on an unverified assumption.
- The agent may continue with independent tasks that are not affected by the unresolved clarification.

**Important:** Asking for clarification is preferable to producing an implementation based on a potentially incorrect interpretation.

### 12.2 Natural and Justified Implementation

**MANDATORY DEVELOPMENT PRINCIPLE**

Programming requirements and recommended practices must be implemented naturally and only when justified by the application's actual design and functionality.

- Mandatory requirements must be fulfilled, but developers and AI agents must not force an artificial or meaningless implementation merely to demonstrate a programming concept.
- Recommended practices should only be adopted when they provide a meaningful benefit or are appropriate for the application's design.
- Do not introduce unnecessary classes, inheritance relationships, polymorphic behaviour, custom exceptions or other abstractions solely to satisfy a checklist.
- Each implementation decision should have a reasonable justification based on the application's requirements, responsibilities, maintainability or behaviour.
- If a mandatory programming concept does not appear naturally applicable to the initial design, the developer or AI agent must discuss an appropriate implementation with the responsible developer rather than silently omitting it or introducing an artificial design.

**Examples:**

1. **Inheritance:** Implement at least one justified level of inheritance using classes with a genuine IS-A relationship. Do not create an artificial parent class merely to satisfy the requirement.
2. **Polymorphism:** Use polymorphism when different implementations of a shared abstraction provide meaningful behaviour. Do not introduce unnecessary overriding solely for demonstration.
3. **Custom Exceptions:** Use custom exceptions when they meaningfully represent application-specific error conditions. Do not create excessive exception classes without a justified purpose.

**Core principle:**

> Requirements must be satisfied through meaningful, justified implementations. Compliance must not come at the expense of sound software design.
