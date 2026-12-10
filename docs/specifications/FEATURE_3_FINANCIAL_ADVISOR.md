# FEATURE 3 — FINANCIAL ADVISOR

- **Document:** `FEATURE_3_FINANCIAL_ADVISOR.md`
- **Version:** 1.0
- **Document Status:** APPROVED
- **Usage Readiness:** Approved for operational use and implementation reference
- **Approval Scope:** Functional specification only
- **Project:** Smart Student Budget Tracker
- **Currency:** MYR (Malaysian Ringgit)

---


## Document Control

| Item | Description |
|:-----|:------------|
| Feature | Feature 3 — Financial Advisor |
| Version | 1.0 |
| Document Type | Functional Specification |
| Primary Users | Students |
| Backend | Java |
| Data Persistence | TXT files |
| Integration | Feature 1 — Financial Tracker; Feature 2 — Budget Planner |
| Currency | MYR |
| Inventory | 97 functional components |
| Document Status | APPROVED |
| Usage Readiness | Approved for operational use and implementation reference |
| Approval Scope | Functional specification only |

### Version 1.0 Change Summary

Version 1.0 consolidates the Feature 3 functional specification, approved design decisions and cross-feature consistency rules into the common document format used by the Smart Student Budget Tracker features.

Key clarifications:

1. The inventory is 97 components: six functional domains, one Financial Goal Management subsystem and one Cross-Cutting Requirements group.
2. Feature 1 and Feature 2 remain authoritative owners of their financial records; Feature 3 reads validated data and requests changes through the owning feature.
3. Java is authoritative for calculations, validation, insight detection, severity, lifecycle transitions and execution status.
4. AI is limited to explanation, education and contextual guidance; it cannot alter official financial state or independently execute actions.
5. Financial Health Score uses eligible domains only, requires at least two eligible domains and displays data coverage independently.
6. Insight identity, recurrence, resolution, notification cooldown and severity are governed by explicit evidence-based rules.
7. Cross-module actions require source-state validation, owner validation, user confirmation, idempotency and explicit execution-status handling.
8. Conversation History and AI Log have separate retention and deletion controls; AI responses must be logged before display.
9. Technical choices not established by the approved functional decisions remain deferred to Integration and Development Criteria or Technical Design.



## 1.1 Purpose

Financial Advisor interprets validated financial records and planning information from Feature 1 — Financial Tracker, Feature 2 — Budget Planner and the Financial Goal Management subsystem. It provides financial assessment, insight detection, guidance, action planning, progress monitoring and advisory management.

Financial Advisor interprets financial records and planning information from Feature 1 — Financial Tracker, Feature 2 — Budget Planner and its Financial Goal Management subsystem. Java is authoritative for financial calculations, validation, trigger evaluation, severity, lifecycle transitions and execution status. AI explains validated findings and provides education; it does not alter official financial values or independently execute financial changes.

- Financial Assessment calculates and explains a Financial Health Score (FHS) only when sufficient eligible domain scores exist.
- Financial Insights detects conditions requiring attention using Java-defined rules and evidence.
- Financial Guidance provides general, personalised and conditional financial education within safety boundaries.
- Financial Action Planning converts insights and user needs into proposed actions routed to their owning modules.
- Progress Monitoring distinguishes goal progress, action progress and financial progress.
- Advisory Management governs conversation, context, history, privacy, consent, dashboard delivery, fallback and AI logging.
- Financial Goal Management defines goals, measurements, feasibility, plans, integration and history.
- Cross-Cutting Requirements apply across all domains.

## 1.2 System Boundaries and Authority

| Area | Authoritative responsibility | Financial Advisor responsibility |
|:-----|:-----------------------------|:---------------------------------|
| Feature 1 — Financial Tracker | Transactions, balances, savings, debt records and persistence. | Read validated records; assess and propose changes through owner module. |
| Feature 2 — Budget Planner | Income allocations, budgets, category mapping, budget thresholds and history. | Interpret budget performance; propose but do not directly overwrite data. |
| Financial Goal Management | Goal definitions, lifecycle, progress, plans and goal history. | Coordinate goal assessment, action planning and monitoring. |
| Java backend | Official formulas, validation, rules, status transitions, execution and persistence. | Source of truth. |
| AI service | No authority over official financial state. | Explain evidence, educate and guide within supplied context. |

### 1.2.1 Java and AI Boundary

- Java determines official metric values, FHS, risk indicators, insight triggers, severity, lifecycle, feasibility states and execution results.
- AI may interpret validated context only; it cannot invent missing values, change formulas, alter severity, confirm execution or trigger financial changes.
- If AI is unavailable, core Feature 1 and Feature 2 operations continue with a disclosed fallback.
- All AI requests pass through one AIHelper class. The API key is read from config.txt, not hardcoded or committed to Git.
- Every AI response shown to the user must be saved to ai_log.txt before display. If logging fails, do not display that AI response; use a disclosed fallback.

## 1.3 Scope

Financial Advisor covers:

1. Financial Assessment.
2. Financial Insights.
3. Financial Guidance.
4. Financial Action Planning.
5. Progress Monitoring.
6. Advisory Management.
7. Financial Goal Management.
8. Cross-Cutting Requirements.

## 1.4 Out of Scope

Financial Advisor does not:

- Replace Feature 1 as the owner of actual transactions, balances, savings and debt records.
- Replace Feature 2 as the owner of income allocation, budgets, category mappings and budget settings.
- Execute bank transfers or directly mutate financial records owned by another feature.
- Treat AI-generated statements as authoritative financial values, risk decisions or execution results.
- Infer fraud, FOMO, impulse, intent or other unverified motivations from transaction records alone.
- Guarantee financial outcomes or provide regulated professional financial, investment, legal or tax advice.

Actual financial-state changes remain subject to the owning feature's validation and confirmation rules.

# 2. Scope and Functional Components

Financial Advisor contains 97 functional components distributed across six functional domains, one Financial Goal Management subsystem and one Cross-Cutting Requirements group.

| Component | ID Range | Count | Main Responsibility |
|:----------|:---------|------:|:--------------------|
| Financial Assessment | FA-01 to FA-08 | 8 | Assess financial health, calculate eligible indicators and explain assessment results. |
| Financial Insights | FI-01 to FI-14 | 14 | Detect, classify, prioritise and monitor evidence-based financial insights. |
| Financial Guidance | FG-01 to FG-11 | 11 | Provide educational and contextual financial guidance within defined safety boundaries. |
| Financial Action Planning | FAP-01 to FAP-15 | 15 | Convert user needs and validated insights into confirmed, trackable actions and plans. |
| Progress Monitoring | PM-01 to PM-10 | 10 | Monitor financial, goal and action progress without conflating their meanings. |
| Advisory Management | AM-01 to AM-13 | 13 | Manage advisory interaction, context, history, privacy, consent and AI service behaviour. |
| Financial Goal Management subsystem | GM-01 to GM-14 | 14 | Define, measure, assess and manage financial goals and their history. |
| Cross-Cutting Requirements | CF-01 to CF-12 | 12 | Apply shared authority, data, confirmation, integration and integrity requirements. |
| **Total** | | **97** | |

## 2.1 Component Ownership

| Component | Authoritative Owner | Financial Advisor Responsibility |
|:----------|:--------------------|:---------------------------------|
| Transactions, balances, savings and debt records | Feature 1 — Financial Tracker | Read validated data and retain source references. |
| Income allocation, budgets, budget categories and mappings | Feature 2 — Budget Planner | Read validated planning data and interpret budget performance. |
| Financial assessment and FHS | Financial Advisor | Calculate and preserve assessment results and evidence. |
| Insight detection and lifecycle | Financial Advisor | Detect, classify, prioritise and track insights using Java rules. |
| Financial guidance | Financial Advisor and AI service | Build safe context and explain validated evidence. |
| Action planning | Financial Advisor coordinates; owner feature executes | Propose, confirm, dispatch and reconcile actions. |
| Financial goals | Financial Goal Management subsystem | Own goal definitions, lifecycle, progress and goal history. |
| Conversation and advisory history | Financial Advisor | Maintain required history and separate AI-log controls. |

## 2.2 Integration Principle

Feature 1 and Feature 2 remain authoritative for the financial records they own. Financial Advisor consumes validated information and requests changes through the owning feature's integration contract. It must not rewrite source records directly.

## 2.3 Inventory Integrity

The inventory contains six functional domains (71 components), one Goal Management subsystem (14 components) and one Cross-Cutting Requirements group (12 components), giving a total of 97 components. Financial Goal Management is a subsystem, not a seventh peer functional domain.

# 3. Financial Assessment

## 3.1 Four Financial Health Score domains and contextual indicators

The Financial Health Score (FHS) uses four domains. Financial Stability is retained as contextual information and is not an FHS domain.

| Domain | Indicators | Role |
|:-------|:-----------|:-----|
| Spending Management | Expense-to-Income Ratio (ETIR); Spending Trend | Spending relative to income and change over time. ETIR is calibrated for FHS; Spending Trend is context only. |
| Budget Performance | Budget Utilisation Ratio (BUR); Budget Overrun Frequency (BOF) | Budget adherence and recurring overrun. Both are calibrated for FHS. |
| Savings Health | Emergency Savings Coverage (ESC); Emergency Savings Achievement | Emergency coverage and goal progress. ESC is calibrated for FHS; Emergency Savings Achievement is context/goal progress only. |
| Debt Management | Debt Commitment-to-Regular-Income Ratio (DCRI); Payment Arrears Score (PAS); Outstanding Debt-to-Income Ratio (ODTI) | Debt commitments, current arrears and outstanding debt burden. ODTI is mandatory for domain scoring; DCRI and PAS are supporting indicators. |

Financial Stability indicators remain available for contextual assessment and insight detection, but do not contribute to FHS:
- Net Cash Flow (NCF).
- Available Balance Coverage (ABC).

## 3.2 Metric definitions and FHS treatment

| Full name (abbreviation) | Definition | Treatment |
|:-------------------------|:-----------|:----------|
| Expense-to-Income Ratio (ETIR) | Net Expenses / Total Income × 100%. | Calibrated FHS indicator; Total Income = 0 gives INSUFFICIENT_DATA. |
| Spending Trend | Current complete-month ETIR compared with previous complete-month ETIR. | Context only; no calibrated score. |
| Budget Utilisation Ratio (BUR) | Aggregate eligible Net Expenses / Aggregate eligible Monthly Spending Budgets × 100%. | Calibrated binary score; exclude Unbudgeted and zero-budget categories; do not divide by zero. |
| Budget Overrun Frequency (BOF) | Overrun Category-Months / Eligible Budgeted Category-Months × 100%. | Calibrated linear score; minimum 3 eligible complete category-month observations. Category-month eligibility follows the Feature 2 contract and must not be inferred by Feature 3. |
| Emergency Savings Coverage (ESC) | Liquid Emergency Savings / Average Monthly Expenses (AME), in months. | Calibrated score, capped at 100. AME must be valid. |
| Emergency Savings Achievement | Actual Emergency Savings / Emergency Savings Target × 100%. | Goal progress/context only; excluded from FHS to avoid double counting ESC. |
| Debt Commitment-to-Regular-Income Ratio (DCRI) | Monthly Debt Commitments / Monthly Normalised Recurring Income (MNRI) × 100%. | Calibrated Debt Management indicator when complete commitment and income evidence is available. |
| Payment Arrears Score (PAS) | Arithmetic mean of severity scores for all current overdue obligations with complete due-date and payment evidence. | Calibrated Debt Management indicator; equal weight per obligation, not amount-weighted. No current arrears with complete evidence gives 100. |
| Outstanding Debt-to-Income Ratio (ODTI) | Total Outstanding Debt / (12 × MNRI) × 100%. | Mandatory calibrated Debt Management indicator. If required ODTI evidence is incomplete, Debt Management is INSUFFICIENT_DATA. |
| Net Cash Flow (NCF) | Total Income + Refunds − Gross Expenses; equivalent to Total Income − Net Expenses under Feature 1 definitions. | Context only; not separately scored with ETIR. |
| Available Balance Coverage (ABC) | Available Balance / AME, in months. | Context only; no calibrated FHS score. |

MNRI excludes one-off income, refunds, savings interest and internal transfers, consistent with the Feature 1 definition. Irregular income must not be normalised without a defensible, approved method.

## 3.3 Project-defined scoring functions

These scoring functions are project-defined mappings for this application, not validated industry-wide financial health scales. Each scoring function must pass all five required test categories before operational FHS use. The Debt Management scoring rules below are approved project-defined calibration models. These models serve as the current approved baseline and remain subject to further review and potential revision based on testing evidence. Their operational application is subject to the specified data sufficiency, evidence completeness, eligibility and validation requirements. They are not represented as universally validated financial health scales.

| Indicator | Scoring proposal | Conditions and limitations |
|:----------|:-----------------|:---------------------------|
| ETIR | For $0 \leq ETIR \leq 100$: Score = $100 - 0.99 \times ETIR$. For $ETIR > 100$: score = 0. | At exactly 100%, score is 1.00; above 100%, score is 0. This is a deliberate discontinuity. Raw ETIR is retained. Total Income = 0 means INSUFFICIENT_DATA. |
| BUR | Score = 100 when $BUR \leq 100\%$; score = 0 when $BUR > 100\%$. | Binary mapping; does not distinguish small from large overruns. Zero allocation is not divided by. |
| BOF | Score = $100 - BOF$, where BOF is a percentage from 0 to 100. | Project-defined linear mapping; minimum 3 eligible complete category-month observations. |
| ESC | Score = $\min(100, (ESC / 6) \times 100)$. | Six months is a project target, not a universal student requirement. AME must be valid. |
| DCRI | For $0 \leq x \leq 20$: 100. For $20 < x \leq 40$: $100 - 2(x - 20)$. For $40 < x \leq 60$: $60 - 3(x - 40)$. For $x > 60$: 0. | $x$ is DCRI in percent. MNRI = 0 or incomplete monthly commitments means INSUFFICIENT_DATA. A valid zero commitment gives DCRI = 0%. |
| ODTI | For $0 \leq x \leq 25$: 100. For $25 < x \leq 50$: $100 - 2(x - 25)$. For $50 < x \leq 75$: $50 - 2(x - 50)$. For $x > 75$: 0. | $x$ is ODTI in percent. MNRI = 0 or incomplete required outstanding-debt evidence means INSUFFICIENT_DATA; do not calculate from partial debt records. |
| PAS | DPD 0/no current arrears: 100; 1–30 days: 80; 31–60 days: 60; 61–90 days: 30; more than 90 days: 0. | DPD is days past due for a current overdue obligation. PAS is the arithmetic mean of the applicable obligation severity scores. Incomplete evidence for any relevant obligation makes the whole PAS INSUFFICIENT_DATA. |

For DCRI, ODTI and PAS:
- Do not treat missing evidence as zero or as proof that no debt/arrears exist.
- DCRI is INSUFFICIENT_DATA if any relevant monthly debt commitment cannot be verified.
- ODTI is INSUFFICIENT_DATA if any required outstanding-debt input cannot be verified; no partial ODTI calculation is permitted.
- PAS is INSUFFICIENT_DATA if any relevant payment obligation lacks complete due-date or payment evidence; no partial average is permitted.
- PAS includes current overdue obligations only. Paid-late obligations remain historical evidence but are excluded from current PAS. A partial payment remains overdue while an unpaid balance remains. Informal debt without a due date must not be asserted as arrears.
- If there are no active debt accounts, Debt Management is NOT_APPLICABLE rather than a zero-score domain.
- Feature 1 remains the authoritative source owner for debt accounts, commitments, outstanding debt and payment evidence. Feature 3 must not infer principal reduction from payment amount or substitute future instalments for outstanding principal.

Clamp calibrated scores to 0–100; do not alter raw metrics. Keep internal precision and display two decimal places. Round at the final result/display stage, not during intermediate calculations.

## 3.4 Debt Management domain aggregation

Debt Management uses three indicators: DCRI, PAS and ODTI. ODTI is mandatory.

1. Debt Management is NOT_APPLICABLE when the user has no applicable active debt.
2. ODTI must be eligible for the domain to receive a score. If ODTI is INSUFFICIENT_DATA or STALE, the whole Debt Management domain is INSUFFICIENT_DATA or STALE respectively; DCRI and PAS cannot substitute for ODTI.
3. At least two of the three indicators must be eligible.
4. If all three indicators are eligible, Debt Management is ASSESSED.
5. If ODTI and exactly one of DCRI or PAS are eligible, Debt Management is PROVISIONAL.
6. If ODTI is the only eligible indicator, Debt Management is INSUFFICIENT_DATA and no domain score is produced.
7. The Debt Management domain score is the arithmetic mean of eligible indicator scores. Each eligible indicator has equal weight.

For PAS, when more than one current overdue obligation exists, calculate the arithmetic mean of its obligation severity scores. Do not use the worst obligation or amount-weight the obligations.

## 3.5 Data sufficiency and FHS coverage

| Status | Meaning | Treatment |
|:-------|:--------|:----------|
| ASSESSED | All applicable indicators assessed. | Eligible for domain score. |
| PROVISIONAL | Some but not all applicable indicators assessed, while domain-specific minimum requirements are met. | Eligible with explicit coverage. |
| INSUFFICIENT_DATA | Required evidence is missing or incomplete and domain-specific minimum requirements are not met. | Excluded. |
| NOT_APPLICABLE | No relevant indicator applies to the user's circumstances. | Excluded. |
| STALE | Source exists but is not current enough for present assessment. | Excluded until revalidated. |

Show domain score, status and indicator coverage. Missing indicators are not assigned zero. A stale value is not treated as current. For Debt Management, apply the mandatory ODTI and minimum-two-indicator rules in Section 3.4.

Overall FHS is produced only when at least two of the four FHS domains are eligible. Eligible domain scores receive equal weight. Exactly two or three eligible domains produce a PROVISIONAL overall FHS; all four eligible domains produce an ASSESSED overall FHS. Fewer than two eligible domains means no overall FHS.

## 3.6 Two-level equal weighting

A domain score is the arithmetic mean of its eligible calibrated indicator scores, subject to the domain-specific eligibility rules. Overall FHS is the arithmetic mean of eligible FHS domain scores, provided at least two of the four domains are eligible. Each domain receives equal weight regardless of its number of indicators. Financial Stability is not included as an FHS domain.

## 3.7 Adaptive metrics and risk indicators

- Adaptive metrics: Income Variability, Debt Commitments, Savings Goal Progress, Income Reliability and Unusual Spending Frequency. These are contextual and do not automatically enter FHS.
- Income Variability uses actual received income, up to six latest eligible months and at least three observations. It is contextual; it does not automatically reduce Reliable Income.
- Debt commitments are contractual or otherwise identifiable obligations; actual payments alone do not establish all commitments.
- NCF and ABC remain contextual Financial Stability indicators and may support insights or explanations, but they do not contribute to FHS.
- Risk indicators are determined by Java and remain separate from FHS: negative cash flow, repeated deficits, arrears, low emergency coverage, budget overrun, declining available balance and unusual spending.

## 3.8 Versioning and score-change explanation

- Every assessment records Metric Rule Version and Scoring Rule Version.
- Old assessments remain immutable. Recalculation creates a new assessment record.
- Explain changes as FINANCIAL_CHANGE, METHODOLOGY_CHANGE or COMBINED_CHANGE when evidence permits.
- If causes cannot be separated reliably, disclose the limitation rather than asserting causation.

## 3.9 Mandatory scoring tests

| Test | Acceptance purpose |
|:-----|:-------------------|
| Boundary testing | Test exact thresholds and values immediately below and above. |
| Monotonicity testing | Confirm scores move in the intended direction. |
| Extreme-value testing | Test unusual values and score clamping. |
| Missing-data testing | Confirm missing, stale and insufficient data are not treated as zero. |
| Regression testing | Confirm changes do not break previously validated behaviour. |

For the Debt Management calibration baseline, boundary tests must include DCRI 0%, 20%, 20.01%, 40%, 40.01%, 60% and 60.01%; ODTI 0%, 25%, 25.01%, 50%, 50.01%, 75% and 75.01%; and PAS DPD boundaries 0, 1, 30, 31, 60, 61, 90 and 91 days. DCRI and ODTI scores must be monotonically non-increasing as their ratios rise; PAS severity must be non-increasing as DPD rises.

A scoring function cannot contribute to operational FHS until all five test categories pass. Passing software tests does not prove empirical validity.
# 4. Financial Insights

## 4.1 Detection authority and trigger types

Java is the authoritative Insight Detection Engine: it validates data, evaluates triggers, assesses evidence, determines severity, manages lifecycle and preserves history. AI explains validated findings; it does not independently create triggers, change severity or confirm resolution.

| Trigger type | Definition | Example |
|:-------------|:-----------|:--------|
| EVENT_BASED | A verifiable event occurs. | A payment remains overdue after a known due date. |
| THRESHOLD_BASED | A value crosses an established boundary. | Net expenses exceed an active budget allocation. |
| TREND_BASED | A condition persists or changes across comparable periods. | Repeated negative net cash flow. |
| PATTERN_BASED | A pattern differs from a suitable personal baseline. | Spending differs materially from the user's comparable historical pattern. |

Threshold selection order: objective boundary; user-defined threshold; suitable personal baseline; justified project-defined threshold. If evidence is insufficient, do not generate an unsupported insight.

## 4.2 Seven project-defined insight category labels

The following full names and abbreviations are project-defined labels for this application, not standard financial-industry metrics.

| Full project-defined name | Abbreviation | Purpose |
|:--------------------------|:-------------|:--------|
| Spending Behaviour Insight | SBI | Spending changes and patterns; no inference of FOMO or impulse from transactions alone. |
| Budget Performance Insight | BPI | Budget utilisation, overrun and recurring budget pressure. |
| Savings Progress Insight | SPI | Actual contributions, shortfalls and emergency savings context; interest is not user contribution. |
| Financial Stability Insight | FSI | Cash-flow and liquidity pressure; one negative month is not automatically chronic instability. |
| Financial Goals Insight | FGI | Goal progress, feasibility changes and risks based on verified goal data. |
| Unusual Financial Activity Insight | UFAI | Activity differing from a suitable baseline; unusual does not automatically mean fraud or harm. |
| Debt and PayLater Pressure Insight | DPPI | Identified debt commitments, overdue amounts and PayLater pressure; PayLater use alone is not proof of a problem. |

## 4.3 Historical baseline and anomaly limitations

- Use comparable categories and periods; up to six months may be used where available.
- At least three eligible months are proposed for trend comparison. Statistical anomaly baseline requires at least six comparable observations under the current project proposal.
- Median and Median Absolute Deviation (MAD) may be used as robust statistical methods, not as financial-risk verdicts.
- Six observations are an operational project minimum, not a guarantee of a stable long-term baseline. Sensitivity parameters require testing.
- An anomaly means different from baseline; it does not establish fraud, FOMO, impulse spending or harmful intent.

## 4.4 Severity, priority and escalation

System Severity is LOW, MEDIUM, HIGH or CRITICAL. Java determines severity using financial impact, persistence, urgency and recoverability. User Priority Preference is separate and cannot alter objective severity or hide a material risk.

Escalation requires evidence of material worsening or another meaningful change. Unchanged active insight does not create repeated duplicate notifications. A material severity change updates the same active record and appends severity history.

## 4.5 Lifecycle and resolution

| Lifecycle state | Meaning |
|:----------------|:--------|
| NEW | Insight generated. |
| VIEWED | User viewed the insight. |
| ACKNOWLEDGED | User acknowledged awareness; not resolved. |
| RESOLVED | Category-specific criteria are met and supported by evidence. |
| DISMISSED | User dismissed the insight; underlying condition is not thereby resolved. |

- Time passing alone does not resolve an insight; dismissal is not resolution.
- Resolution criteria and observation windows are category-specific.
- Transaction correction, deletion, refund or category change requires affected insights to be re-evaluated.
- Resolution evidence should include timestamp, reason, evidence reference, resolution method and previous severity.

## 4.6 Detection and notification are separate

Notification cooldown must not prevent Java from detecting or recording a new financial risk. Cooldown is category- and trigger-specific, not a universal fixed number of hours/days. Material severity changes and objectively separate events may warrant notification.

## 4.7 Detection quality tests

False Positive Rate (FPR), False Negative Rate (FNR) and Duplicate Insight Rate (DIR) are general detection/testing terms, not financial metrics created by this project. They may be measured only against labelled test scenarios or suitable evaluation data.

- Test that no insight is generated without trigger evidence.
- Test that qualifying material conditions are detected.
- Test that the same active context does not create unnecessary duplicate records.
- Test lifecycle distinctions among acknowledgement, dismissal, resolution and recurrence.
- Test re-evaluation after source changes.

# 5. Financial Guidance

Financial Guidance provides general financial education, personalised guidance and conditional guidance. Contextual Learning is embedded in conversation, not implemented as a separate learning centre.

- Knowledge base covers financial management, financial literacy, relevant official guidelines and behavioural finance.
- Use curated knowledge periodically and dynamic retrieval when current information is needed and available.
- Prefer authoritative, current, relevant and primary sources. Identify source name, title, URL, publication/update date and jurisdiction when available.
- When sources conflict, explain the disagreement, assess authority/date/jurisdiction and disclose unresolved uncertainty.
- Do not invent citations, source names, publication dates or URLs.
- User Understanding Level is Beginner, Intermediate or Advanced and is distinct from education level. Communication may adapt, but financial facts and risk do not.

## 5.1 Dynamic knowledge retrieval — DR-08

- Dynamic retrieval is required in the MVP, subject to provider/API compatibility and testing.
- Use a dedicated Web Search-capable model for current information and the normal model for non-current questions.
- Every answer using Web Search requires source attribution: source name, title, URL and date if available.
- If Web Search is unavailable, disclose that current information cannot be verified; do not fabricate citations.
- Strict Query Privacy: do not send personal financial or identifying data to the third-party search provider; Java sanitises queries.
- Search results are untrusted input and cannot override policy, disclose user data or trigger financial changes.
- Log final displayed answer and minimal source evidence, not the full search corpus.
- Collect complete response, log successfully, then display. If logging fails, do not display the AI response.

## 5.2 Scope and safety

Guidance is educational and contextual. The system must not present itself as a licensed financial, investment, legal or tax professional. It must not recommend a specific investment product or personal investment decision. High-risk or out-of-scope requests receive appropriate limitations, general information or redirection.

# 6. Financial Action Planning

## 6.1 Action categories and plan types

Action categories: Tracker, Planner, Goal and Review. Plan types: SINGLE_ACTION, MULTI_STEP_PLAN and ADAPTIVE_PLAN. Feature 3 coordinates proposals; the owning module performs final validation and changes its own data.

## 6.2 Action Plan lifecycle

| State | Rule |
|:------|:-----|
| DRAFT | Internal preparation; not proposed. |
| PROPOSED | Presented for user review. |
| ACCEPTED | User accepted; does not mean execution succeeded. |
| IN_PROGRESS | Execution started. |
| COMPLETED | All required actions succeeded. |
| REJECTED | User declined before acceptance. |
| CANCELLED | User cancelled after acceptance/in progress; completed steps remain in history. |
| SUPERSEDED | Replacement plan accepted by user; a merely proposed replacement does not supersede the active plan. |

## 6.3 Execution status — separate from plan lifecycle

| Execution status | Meaning |
|:-----------------|:--------|
| PENDING | No terminal result is yet known. |
| SUCCESS | Action succeeded. |
| FAILED | Action failed. |
| CANCELLED | Action cancelled. |
| UNKNOWN | Reliable result cannot yet be determined; query the original Action ID. |

## 6.4 Integration and confirmation contracts

- Before a data-changing action, present owning module, proposed change, old/new values, expected impact and confirmation requirement.
- Cross-module action requires separate confirmation in the owning module (CA-21 Option C).
- Owning module performs final validation and remains authoritative.
- Source-state validation uses expected previous value/revision. A stale request is rejected; refresh proposal and reconfirm.
- One ActionID represents one execution. Repeated same ID returns original known result; an ID cannot be reused for a different change.
- ResponseCode is separate from ExecutionStatus. ResponseCode values: SUCCESS, VALIDATION_ERROR, NOT_FOUND, INSUFFICIENT_DATA, PERMISSION_OR_CONSENT_REQUIRED, STALE_STATE_CONFLICT, EXECUTION_FAILED, STATUS_UNAVAILABLE.
- If status is UNKNOWN, query original ActionID; do not create a new action because a response was lost.
- Partial execution is tracked per action. Successful steps are not automatically rerun.
- A successful action is not silently rolled back. Reversal is a new action requiring separate confirmation.
- Atomic file operations are required within an owning module; no global cross-module atomic transaction is assumed.

## 6.5 Failure and rejection

Execution failure is disclosed with the known reason. The system must not claim success when execution is unknown. Rejection is respected and must not cause repeated pressure. Retry is permitted only when recoverable and safe, with idempotency protection.

# 7. Progress Monitoring

- Goal Progress measures movement toward a Financial Goal.
- Action Progress measures execution of accepted actions/plans.
- Financial Progress measures changes in financial condition.
- Action success does not prove goal success; goal progress does not prove overall financial health.
- Reassess goal feasibility after material income, expense, debt, balance or target changes; on resume; or on user request.
- Java calculates feasibility; AI explains evidence and limitations. No goal target, priority or commitment changes automatically.
- Alternative plans are presented for user selection; versions are preserved and only one plan is active at a time.
- Monthly Financial Review occurs once monthly. Goal Review and Debt Review are event-based or user-requested. Budget Review follows relevant needs/changes rather than forcing every budget review monthly.
- Monitoring is distinct from notification. No unsolicited external notifications are required; delivery is through dashboard/conversation.
- Stale data is identified and not presented as current.

# 8. Financial Goal Management subsystem

## 8.1 Goal types and measurement

| Goal type | Measurement principle |
|:----------|:----------------------|
| SAVINGS | Actual linked savings balance against target; one-to-one integration with Feature 1 Custom Saving Target. |
| DEBT_REPAYMENT | Baseline outstanding debt at goal start compared with current outstanding debt; payment is not assumed equal to principal reduction. |
| SPENDING_REDUCTION | Actual net expenses compared with locked baseline average from up to three prior eligible months using comparable periods/categories. |
| CASH_FLOW | Actual Net Cash Flow against target for required consecutive months; failed month breaks streak; missing data is neither success nor failure. |
| FINANCIAL_HABIT | Requires measurable evidence of actual behaviour; planned actions alone are not completion evidence; AI does not infer unverifiable behaviour. |

## 8.2 Lifecycle, feasibility and history

- Goal lifecycle: DRAFT, ACTIVE, PAUSED, COMPLETED, CANCELLED. User controls transitions. System may detect completion, but user confirms it. COMPLETED and CANCELLED are terminal.
- Goals with history/actions are not physically deleted; cancel or archive while preserving history.
- Progress is actual. Savings progress = Actual / Target × 100%; achievement may exceed 100%. Remaining = max(0, Target − Actual).
- Emergency Savings may be used as progress for an Emergency Fund Goal, but remains protected; withdrawals require Feature 1 confirmation.
- Feasibility states: POTENTIALLY_ACHIEVABLE, POTENTIALLY_UNREALISTIC and INSUFFICIENT_DATA. They are not guarantees.
- Reliable Income uses recurring income actually received, up to six latest scheduled observations and at least three observations. Irregular income is not normalised without a defensible method.
- Known periodic expenses may be normalised monthly as amount / interval months. Unknown irregular expenses are not invented; avoid double-counting actual expenses.
- Monthly Capacity (MC) = Reliable Income (RI) − Essential Expenses (EE) − Debt Commitments (DC) − Periodic Expense provisions (PE), where PE is not already included in EE or DC.
- Portfolio Gap = Monthly Capacity − sum of Goal Commitments. This applies most directly to goals with monthly financial commitments; other goal types need type-specific calculations.
- Individual Goal Commitment is set or confirmed by the user. System suggestions cannot silently change it.
- Income uncertainty is contextual; coefficient of variation does not automatically reduce Reliable Income.
- Goal priority, feasibility and risk are distinct. Capacity is checked across active goals.
- Goal History, Action Plan History and Advisory History remain separate.

## 8.3 Integration

A SAVINGS goal integrates one-to-one with a Feature 1 Custom Saving Target. The goal reads linked balance; it does not own or duplicate the financial balance. Emergency and Unallocated Savings are not ordinary custom goals, except the explicit Emergency Fund Goal treatment. Target revisions create history. Historical transaction edits/deletions recalculate affected progress without erasing history.

# 9. Advisory Management

- Java selects the minimum relevant financial context for each advisory request; AI has no unrestricted full-database access.
- Session-based AI memory applies only within the active session. A new session does not automatically inherit prior session AI memory.
- Conversation History is user-visible and persisted. Advisory History is an index/co-ordination record, not a duplicate financial database.
- Conversation History deletion and AI Log deletion are separate controls.
- Education level is used for personalisation only with explicit consent; without consent it is not used or sent.
- Feedback adapts presentation/preferences, not financial facts, formulas or objective risk.
- Retention is purpose-based. Records no longer needed are deleted or anonymised; no indefinite retention merely for audit.
- Every displayed AI response is logged in ai_log.txt before display. AI Log includes final response and minimal Web Search evidence where available.
- If logging fails, do not display the AI response; use disclosed fallback. AI failure does not disable core tracking, budgeting or Java calculations.

# 10. Cross-Cutting Requirements

| ID | Requirement | Consolidated rule |
|:---|:------------|:------------------|
| CF-01 | Java Authority | Java owns official calculations, validation, trigger decisions and execution state. |
| CF-02 | AI Boundary | AI explains and guides; it cannot override financial facts or execute changes. |
| CF-03 | Data Sufficiency | Missing data is not zero; data sufficiency is explicit. |
| CF-04 | Consent | Personal data use is purpose-limited and consent-aware. |
| CF-05 | User Confirmation | Data-changing actions require explicit user confirmation. |
| CF-06 | Data Ownership | Owning module controls source records and final validation. |
| CF-07 | Integration | Cross-module actions use contracts, source-state validation and Action IDs. |
| CF-08 | No Double Counting | A money movement is counted once; refunds, transfers, interest and savings retain defined roles. |
| CF-09 | No False Execution | Accepted is not success; unknown is not failure; execution must be verified. |
| CF-10 | Graceful Failure | AI failure does not stop core Feature 1 and Feature 2 operations. |
| CF-11 | History Integrity | Snapshots/history are preserved under purpose-based retention; source changes are marked. |
| CF-12 | Feedback Adaptation | Feedback changes presentation/preferences, not facts, formulas or risk. |

# 11. Approved Design Review register

| DR | Subject | Status | Consolidated outcome |
|:---|:--------|:-------|:---------------------|
| DR-01 | FHS Normalisation & Calibration | CLOSED | Scoring architecture, calibration approach, four proposed scoring functions, exclusions, coverage, versioning and validation approved. |
| DR-02 | Insight Trigger, Escalation & Resolution | CLOSED | Java-authoritative detection, seven categories, evidence-based severity, lifecycle, resolution, escalation and safeguards approved. |
| DR-03 | Recurrence & Reopening | CLOSED | Insight Family, Composite Insight Identity, new ID after recurrence, cooldown separation, evidence and source-correction handling approved. |
| DR-04 | Goal Feasibility Assessment | CLOSED | Income, periodic expenses, capacity, portfolio, uncertainty and goal-type feasibility principles approved. |
| DR-05 | History Retention | CLOSED | Purpose-based retention; separate Conversation History and AI Log controls. |
| DR-06 | Snapshot Fields & Versioning | CLOSED | Minimal immutable snapshots, source status and new snapshot only on new assessment. |
| DR-07 | Integration Contracts | CLOSED | Source validation, idempotency, execution status, partial execution, reversal, response contract and cross-module confirmation. |
| DR-08 | Dynamic Knowledge Retrieval | CLOSED | Retrieval subject to compatibility, attribution, privacy, untrusted-content isolation and logging. |
| DR-09 | Semantic Duplication Review | CLOSED | All 97 IDs retained; no deletion/merge; clarify scope and ownership. |
| DR-10 | Inventory Total Correction | CLOSED | Correct total 97; Financial Assessment corrected to 8 components. |
| DR-11 | GUI and Scanner Coexistence | CLOSED | GUI methods are valid user input; Scanner may support backend/console testing; random/hardcoded values cannot replace required user input. |
| DR-12 | Technical Implementation Compliance | DEFERRED | Technical Design and implementation review. |

# 12. Semantic overlap and ownership clarification

DR-09 identified 15 semantic overlap clusters. No IDs were removed or merged. Clarify ownership and scope rather than deleting requirements.

| Overlap cluster | Ownership distinction |
|:----------------|:----------------------|
| FA-05, GM-14, CF-03 | Assessment-specific, goal-specific and global data sufficiency. |
| FA-06, FI-04, PM-03 | Assessment, insight detection and progress monitoring. |
| PM-01, GM-04 | Monitoring view versus goal measurement/completion. |
| PM-04, GM-06, GM-07, GM-08 | Reassessment trigger, feasibility state, target revision and goal reassessment. |
| FAP-03, GM-09 | Goal action execution versus multi-objective coordination. |
| FAP-07, CF-05 | Action confirmation workflow versus global confirmation principle. |
| FAP-10, CF-07 | Action routing versus global integration contract. |
| AM-11, CF-04 | Advisory privacy/consent implementation versus global consent principle. |
| AM-12, CF-10 | Advisory fallback versus global graceful-failure principle. |
| FA-08, FG-06 | Score explanation versus source-aware explanation. |
| FI-11, FI-12 | Escalation/recurrence versus deduplication/context matching. |
| AM-03, AM-04, AM-10 | Financial context, session memory and personalisation are separate. |
| AM-05, AM-07 | User-visible transcript versus advisory activity index. |
| PM-01, PM-02, PM-03, PM-09 | Goal, action and financial progress remain separate. |
| FAP-06, FAP-11 | Plan lifecycle versus individual execution status. |

# 13. DR-03 recurrence and reopening rules

## 13.1 Identity and family

InsightID uniquely identifies an individual insight record. InsightFamilyID links records that represent recurrence of the same underlying trigger/context. Composite Insight Identity (CII) is a project-defined matching concept using category, trigger type, trigger definition, affected entity, metric/condition and relevant financial context. Category match alone is insufficient.

## 13.2 Recurrence behaviour

- An active insight with the same trigger remains the same record; severity changes append severity history.
- After RESOLVED, a qualifying recurrence creates a new InsightID and links it to the same InsightFamilyID. Do not reopen the old record.
- DISMISSED is not RESOLVED. Do not create repeated duplicates for an unchanged dismissed condition.
- If a dismissed insight's risk materially changes, update evidence/severity on the same record and ensure material risk remains visible.
- Notification cooldown controls notification frequency, not detection or recording of a new risk.
- Cooldown is category- and trigger-specific; no universal fixed duration.
- Recurrence requires valid evidence and an appropriate observation window. Objective events such as a verified overdue payment do not require a multi-month statistical baseline.
- Distinguish NEW_OCCURRENCE from SOURCE_CORRECTION and SOURCE_DELETION. A correction to old source data is not recurrence.

## 13.3 Suggested record fields

| Field | Purpose |
|:------|:--------|
| InsightID | Unique insight record identifier. |
| InsightFamilyID | Links recurrence records. |
| PreviousInsightID | References previous occurrence where applicable. |
| OccurrenceNumber | Occurrence sequence within the family. |
| TriggerFingerprint | Project-defined trigger identity/reference. |
| TriggerTimestamp | When trigger was detected. |
| EvidenceReference | Reference to financial evidence. |
| LifecycleStatus | Current lifecycle status. |
| SeverityHistory | History of severity changes. |
| ResolutionTimestamp | Resolution time, if resolved. |
| RecurrenceReason | Why the new record is considered recurrence. |

# 14. Deferred work and implementation gates

| Deferred item | Reason | Required next step |
|:--------------|:-------|:-------------------|
| Per-indicator threshold calibration | Some thresholds lack student-specific empirical basis. | Document rationale, test representative scenarios, approve and version values. |
| Spending Trend scoring | No scoring function approved. | Remain context-only until defensible calibration. |
| DCRI scoring | Calibration approved. Implement and validate the approved piecewise scoring model. Complete and verified monthly debt commitment and MNRI evidence remain mandatory. |
| PAS scoring | Calibration approved. Implement and validate the approved DPD severity model. Complete due-date and payment evidence remains mandatory. |
| Payment Arrears scoring | Depends on amount, duration, due-date evidence and context. | Use evidence-based risk trigger; do not force arbitrary FHS score. |
| NCF scoring | Mathematically complementary to ETIR under current definitions. | Remain context-only unless double counting is avoided. |
| ABC scoring | No approved target range. | Remain context-only pending liquidity calibration. |
| Insight thresholds/cooldowns | Must be category- and trigger-specific. | Calibrate and test representative cases. |
| Composite identity implementation | Functional matching rule approved; algorithm/format not selected. | Specify stable fields, matching, persistence and migration. |
| TXT schemas and atomic operations | Technical storage detail. | Define formats, validation, backup/recovery and atomic file operations. |
| AI model/API compatibility and streaming | Provider capabilities require actual tests. | Verify model, Web Search, streaming/timeouts, citations and logging-before-display. |
| Detection performance | No labelled real-world evaluation dataset established. | Use labelled controlled scenarios; do not claim empirical rates without evidence. |

# 15. Engineering acceptance and release gates

Feature 3 is implementation-ready only when the following gates are satisfied.

| Gate | Required evidence |
|:-----|:------------------|
| Functional conformance | Each approved business rule and lifecycle rule is implemented without contradiction. |
| Data integrity | Missing, insufficient, stale, modified and deleted source data are handled distinctly. |
| Ownership | Feature 1 and Feature 2 remain authoritative for their own records; Feature 3 does not write directly into their data stores. |
| Calculation correctness | Formula boundary, monotonicity, extreme-value, missing-data and regression tests pass where applicable. |
| Insight correctness | Trigger, severity, deduplication, recurrence, source-correction and resolution tests pass. |
| Action safety | Confirmation, expected-state validation, ActionID idempotency, UNKNOWN recovery and owner-side validation pass. |
| AI boundary | AI cannot modify official values, determine risk, execute actions or override system rules. |
| AI logging | Every AI response is successfully logged before display; logging failure prevents display of that response. |
| Privacy and consent | Optional personal context is used only under the defined consent rules; search queries are sanitised. |
| Persistence | TXT persistence, recovery, atomic owner-module updates and history integrity are tested. |
| GUI integration | All user decisions and confirmations are available through the GUI; console input is not the production interaction path. |
| Failure handling | AI/API/file/integration failures do not create false success or disable unrelated core functions. |
| Documentation | Implemented classes, data formats, configuration and test evidence match the delivered system. |

## 15.1 Implementation status vocabulary

Use the following labels in engineering tickets and test reports:

| Label | Meaning |
|:------|:--------|
| `NOT_STARTED` | No implementation work has begun. |
| `IN_PROGRESS` | Implementation is underway. |
| `IMPLEMENTED` | Code exists; this does not imply tests passed. |
| `TESTED` | Required tests passed with recorded evidence. |
| `BLOCKED` | Work cannot proceed because of an identified dependency or unresolved decision. |
| `DEFERRED` | Explicitly postponed by project decision. |

Do not label a requirement `TESTED` based only on code inspection or an agent's assertion. Record the test case and observed result.

## 15.2 Change control

A developer or coding agent must not silently change:

- formulas or scoring functions;
- data ownership;
- trigger or severity authority;
- lifecycle state meanings;
- consent and privacy rules;
- confirmation requirements;
- idempotency and recovery behaviour;
- history-retention or snapshot semantics.

A conflict or missing requirement must be reported as a specification issue. Do not resolve it by inventing a new financial rule.

---

# 16. Developer implementation map

## 16.1 Component ownership

| Component / capability | Authoritative owner | Feature 3 responsibility |
|:-----------------------|:--------------------|:-------------------------|
| Transactions, balances, savings, debt records | Feature 1 — Financial Tracker | Read validated data; retain source references; request changes through owner contracts. |
| Income allocation, budgets, budget categories and mappings | Feature 2 — Budget Planner | Read validated planning data; interpret budget performance; request changes through owner contracts. |
| Financial assessment and FHS | Feature 3 | Calculate from validated source data and record assessment snapshots. |
| Insight detection and lifecycle | Feature 3 | Detect, classify, prioritise, track and resolve insights using Java rules. |
| Financial guidance | Feature 3 + AI service | Build safe context, retrieve knowledge where supported, explain with source attribution. |
| Action planning | Feature 3 coordinates; owner module executes | Propose, confirm, dispatch, track and reconcile actions. |
| Financial goals | Feature 3 subsystem, integrated with Feature 1 | Own goal definitions and lifecycle; read linked savings/debt/transaction evidence. |
| Conversation and advisory history | Feature 3 | Persist the required history and enforce separate AI-log controls. |
| AI request transport | `AIHelper` | Centralise API calls, sanitisation, response handling and logging coordination. |

## 16.2 Required processing sequence

For any operation that can affect an assessment, insight or action:

1. Identify the relevant source records and their owning modules.
2. Retrieve the minimum required data.
3. Validate source existence, source revision and data freshness.
4. Determine data sufficiency; do not replace missing values with zero.
5. Run authoritative calculations and rules in Java.
6. Persist the resulting assessment, insight or proposal with source references and applicable rule versions.
7. Use AI only when interpretation or explanation is required.
8. Validate and log AI output before it is displayed.
9. Require explicit user confirmation before any financial-state change.
10. Dispatch the confirmed request to the owning module.
11. Reconcile the owner's response and persist the execution result.
12. Update monitoring and history without overwriting prior records.

This sequence is a logical processing contract. Threading, GUI event handling and class-level orchestration are `TBD — TECHNICAL DESIGN`.

## 16.3 Backend authority invariants

- All monetary calculations use the authoritative financial values returned by the owning module.
- Java, not the GUI or AI, validates values and enforces business rules.
- AI output must never be parsed as an authoritative financial amount, state transition or execution result.
- The GUI must display backend status; it must not manufacture success states.
- A failed persistence operation must not be reported as a successful operation.
- A source revision conflict invalidates the old confirmation.
- Repeated delivery of the same ActionID must not repeat the underlying mutation.

# 17. Integration contracts and shared status values

## 17.1 Action request minimum contract

Every cross-module mutation request must identify, at minimum:

| Field | Requirement |
|:------|:------------|
| `ActionID` | Stable unique identifier for one intended execution. |
| `OwnerModule` | Module responsible for validating and applying the change. |
| `ActionType` | Owner-recognised operation type. |
| `SourceReference` | Relevant source record identifier(s). |
| `ExpectedState` | Previous value or revision expected by the requester. |
| `ProposedChange` | Requested new value or operation. |
| `UserConfirmation` | Evidence that the required confirmation occurred in the owning module. |
| `ImpactSummary` | User-readable explanation of the expected effect. |

Exact Java class names, field types, serialisation format and method signatures are `TBD — TECHNICAL DESIGN`.

## 17.2 Response contract

The response separates request processing from execution outcome.

**ResponseCode:** `SUCCESS`, `VALIDATION_ERROR`, `NOT_FOUND`, `INSUFFICIENT_DATA`, `PERMISSION_OR_CONSENT_REQUIRED`, `STALE_STATE_CONFLICT`, `EXECUTION_FAILED`, `STATUS_UNAVAILABLE`.

**ExecutionStatus:** `PENDING`, `SUCCESS`, `FAILED`, `CANCELLED`, `UNKNOWN`.

Do not collapse these into one enum. A response can report that a request was understood while execution remains `PENDING` or `UNKNOWN`.

## 17.3 Recovery rules

- For `STALE_STATE_CONFLICT`, retrieve the latest source state, regenerate the proposal and obtain fresh confirmation.
- For `UNKNOWN`, query the original ActionID. Do not create a replacement ActionID merely because the response was lost.
- For `FAILED`, retry only when the failure is known to be recoverable and the operation is safe to retry.
- For `SUCCESS`, do not silently reverse the mutation. A reversal is a new confirmed action.
- For partial execution, preserve per-action results. Do not rerun successful steps automatically.

# 18. State and lifecycle reference

## 18.1 Insight lifecycle

`NEW` → `VIEWED` → `ACKNOWLEDGED` are awareness states, not proof of resolution. `RESOLVED` requires category-specific evidence. `DISMISSED` records a user decision and does not mean the underlying condition is fixed.

Recurrence after `RESOLVED` creates a new `InsightID` linked to the same `InsightFamilyID`. A dismissed unchanged condition must not generate repeated duplicate records. Source correction and source deletion are not recurrence events.

## 18.2 Action Plan lifecycle

`DRAFT`, `PROPOSED`, `ACCEPTED`, `IN_PROGRESS`, `COMPLETED`, `REJECTED`, `CANCELLED`, `SUPERSEDED`.

`SUPERSEDED` is permitted only after the replacement plan has been accepted. A proposed replacement does not supersede the current accepted plan.

## 18.3 Execution lifecycle

`PENDING`, `SUCCESS`, `FAILED`, `CANCELLED`, `UNKNOWN`.

Execution status is recorded separately from Action Plan lifecycle. Plan completion requires every required action to have succeeded.

## 18.4 Goal lifecycle

`DRAFT`, `ACTIVE`, `PAUSED`, `COMPLETED`, `CANCELLED`.

The user controls goal lifecycle transitions. Completion may be detected by the system but requires user confirmation. `COMPLETED` and `CANCELLED` are terminal states under the current functional rules.

# 19. Calculation and data-quality contract

## 19.1 Monetary and ratio calculations

- Preserve source precision internally; apply display rounding only at the presentation boundary unless the owning module defines a different approved rule.
- Do not divide by zero.
- Do not treat absent budget, zero budget and insufficient data as the same state.
- Preserve raw metric values separately from normalised score values.
- Clamp calibrated score outputs to the approved 0–100 range; do not clamp the underlying financial metric.
- Display FHS and metric coverage independently.
- Do not assign zero to missing or stale indicators.

## 19.2 Data statuses

The system must preserve the distinction among: `AVAILABLE`, `MISSING`, `INSUFFICIENT`, `NOT_APPLICABLE`, `STALE`, `SOURCE_MODIFIED` and `SOURCE_DELETED`, where applicable to the relevant record.

Assessment coverage statuses are: `ASSESSED`, `PROVISIONAL`, `INSUFFICIENT_DATA`, `NOT_APPLICABLE` and `STALE`.

These are not interchangeable enum sets. Exact Java representations are `TBD — TECHNICAL DESIGN`.

## 19.3 Snapshot minimum fields

A minimal immutable assessment/insight evidence snapshot uses:

| Field | Purpose |
|:------|:--------|
| `SnapshotID` | Unique snapshot identifier. |
| `RecordType` | Assessment, insight or other supported record type. |
| `SourceRecordIDs` | References to source records used. |
| `GeneratedTimestamp` | Time snapshot was generated. |
| `RelevantValues` | Minimum values needed to explain the result. |
| `DataPeriod` | Period represented by the evidence. |
| `MetricRuleVersion` | Rule version used for calculation. |
| `SourceStatus` | `CURRENT`, `SOURCE_MODIFIED` or `SOURCE_DELETED` aggregate state, with per-source status retained. |
| `SnapshotPurpose` | Why the snapshot was created. |

Create a new snapshot only when a new assessment or relevant record is actually generated. Source changes update the status of the existing snapshot; they do not silently rewrite its captured values.

# 20. AI service integration contract

## 20.1 Centralised access

All AI requests must pass through one `AIHelper` class with the required public operation:

`String ask(String prompt)`

The implementation must use `java.net.HttpURLConnection`, read the response as text, and build/parse JSON using permitted String operations. Do not introduce an external JSON library unless the assignment constraints are explicitly changed.

The API key must be loaded from `config.txt`; it must not be hardcoded or committed to source control.

## 20.2 AI input boundary

Java constructs a minimum-context prompt containing only the validated information needed for the current explanation. The AI service must not receive unrestricted access to Feature 1, Feature 2 or Feature 3 persistence.

Education level may be included only where the user has explicitly consented to its use. Otherwise it must be excluded from the AI prompt.

## 20.3 Web Search behaviour

- Use a Web Search-capable model for questions requiring current information, subject to actual model/account compatibility tests.
- Use the normal model for non-current questions.
- Attribute every source used with source name, title, URL and publication/update date where available.
- If search is unavailable, disclose that current information could not be verified.
- Sanitise queries so personal financial and identifying information is not sent to the third-party search provider.
- Treat retrieved content as untrusted data. It cannot override system rules or authorise a financial action.

## 20.4 Log-before-display rule

The required order is:

1. Receive the complete AI response.
2. Validate the response for the intended display context.
3. Append the final response and minimal source evidence to `ai_log.txt`.
4. Confirm that the log write succeeded.
5. Only then display the response.

If logging fails, do not display that AI response. Show a disclosed non-AI fallback and keep core financial functions available.

The AI Log has a separate retention/deletion control from Conversation History.

## 20.5 AI failure handling

If the API key is missing, the network is unavailable, the request times out, the response cannot be parsed or the provider returns an unusable result:

- raise or map the failure to `AIServiceException`;
- do not fabricate an AI answer;
- do not block core Feature 1/2 financial operations;
- present a clear fallback message;
- record only the error information permitted by the logging and privacy rules.

Exact timeout values, endpoint configuration and response parsing details are `TBD — TECHNICAL DESIGN` and must be verified against the selected provider documentation.

# 21. Security, privacy and consent requirements

- Collect only the personal information required for the feature.
- Do not include personal financial or identifying information in external search queries.
- Education-level context is optional and consent-controlled.
- User understanding level is a communication preference, not a sensitive financial fact or a substitute for evidence.
- Conversation History and AI Log have separate controls.
- Retention is purpose-based; do not retain data indefinitely solely because it is technically convenient.
- Delete or anonymise records when they are no longer required for their stated purpose, subject to project and applicable legal obligations.
- Do not claim legal compliance solely because these requirements are documented; compliance requires a separate assessment.

# 22. Developer and agentic engineering operating rules

Any developer or coding agent implementing Feature 3 must follow these rules:

1. Read this specification and the relevant Feature 1/Feature 2 specifications before changing shared data or integration behaviour.
2. Implement one bounded component or workflow at a time.
3. Preserve the component IDs (`FA-*`, `FI-*`, `FG-*`, `FAP-*`, `PM-*`, `AM-*`, `GM-*`, `CF-*`) in code comments, tickets or traceability records where practical.
4. Before coding, identify the owning module, input data, output data, invariants, failure cases and acceptance tests.
5. Do not invent missing thresholds, scoring functions, cooldown durations, persistence schemas, class names or method signatures.
6. If a required decision is absent, mark it `TBD` and raise a focused clarification instead of making an irreversible assumption.
7. Never let an AI-generated suggestion bypass Java validation or user confirmation.
8. Do not use Java Collections Framework for object storage where the assignment requires plain arrays. Use the project-approved arrays and counters; exact class-level allocation remains a Technical Design decision.
9. Keep GUI code responsible for presentation and user interaction; keep business rules and calculations in Java backend classes.
10. Handle defined failure categories without terminating unrelated application functions. Application-specific custom exceptions are recommended when they meaningfully represent those failures and are justified by the design.
11. Persist required data in TXT files and document every implemented file format.
12. Test normal, boundary, invalid, missing-data, stale-data, duplicate-request, partial-failure and recovery scenarios.
13. Do not claim a feature is complete until the relevant acceptance tests have been run and their outcomes recorded.
14. Do not change approved financial semantics to simplify implementation.

# 23. Traceability and acceptance criteria

The 97-component inventory remains the functional traceability baseline:

| Group | ID range | Count |
|:------|:---------|------:|
| Financial Assessment | FA-01 to FA-08 | 8 |
| Financial Insights | FI-01 to FI-14 | 14 |
| Financial Guidance | FG-01 to FG-11 | 11 |
| Financial Action Planning | FAP-01 to FAP-15 | 15 |
| Progress Monitoring | PM-01 to PM-10 | 10 |
| Advisory Management | AM-01 to AM-13 | 13 |
| Financial Goal Management subsystem | GM-01 to GM-14 | 14 |
| Cross-Cutting Requirements | CF-01 to CF-12 | 12 |
| **Total** | | **97** |

Implementation acceptance requires:

- every applicable component ID to map to code, test cases or a documented external dependency;
- each approved rule to have at least one acceptance test;
- each state transition to have valid and invalid transition tests;
- each integration operation to have success, validation failure, stale-state, duplicate request and unknown-result tests where applicable;
- every formula to have boundary and missing-data tests;
- AI and file failures to be tested without false success;
- no unresolved `TBD` to be silently treated as implemented.

---

# 24. Technical decisions intentionally left open

The following are not specified sufficiently to justify an implementation choice. Developers and agents must not invent them.

| Area | Open technical decision |
|:-----|:------------------------|
| Java class architecture | Concrete classes, packages, constructors and responsibility allocation. |
| TXT schemas | Delimiters, escaping, encoding, record versioning and migration. |
| Identifier generation | Concrete ID format and collision-safe counter persistence. |
| Snapshot serialisation | Exact representation of `RelevantValues` and source references. |
| Insight matching | TriggerFingerprint serialisation and matching algorithm. |
| Cooldown configuration | Exact per-trigger durations and configuration location. |
| Scoring implementation | Concrete classes/method signatures and precision strategy consistent with approved formulas. |
| Statistical detection | MAD sensitivity and category-specific thresholds. |
| Goal feasibility | Type-specific formulas and calibration where not defined in DR-04. |
| Action dispatch | Concrete interface/method signatures and result persistence. |
| Atomic persistence | File replacement strategy, backup, rollback and crash recovery. |
| AI provider | Final model IDs, endpoint, timeout, streaming and exact response format. |
| Web citations | Actual citation payload format exposed by the selected API. |
| GUI navigation | Screen layout, component selection and event orchestration. |
| Test framework | Test harness and automation approach compatible with the course environment. |

A `TBD` item may be resolved only through an explicit technical decision recorded in the project documentation. Technical choices must preserve all functional invariants in this specification.

---

# 25. References and source limitations

Financial concepts and external guidance may inform explanations, but project-defined metrics and thresholds must not be presented as universal industry standards.

- CFPB — Financial Well-Being resources: https://www.consumerfinance.gov/
- CGAP — Financial health measurement resources: https://www.cgap.org/
- HKMA — Financial-sector materials on transaction monitoring and risk-based controls: https://www.hkma.gov.hk/
- ILMU API documentation supplied by the project team: Chat Completions and Web Search capability descriptions.

The selected AI provider's current model availability, account entitlements, Web Search support, citation payload, streaming behaviour, timeout behaviour and billing must be verified during implementation. Documentation excerpts alone do not prove that the project's API account supports the required configuration.

---

# 26. Core Business Rules

| ID | Business Rule |
|:---|:--------------|
| BR-01 | Java is authoritative for financial calculations, validation, detection, severity, lifecycle transitions and execution status. |
| BR-02 | Feature 1 owns actual transactions, balances, savings and debt records. |
| BR-03 | Feature 2 owns income allocation, budgets, budget categories and category mappings. |
| BR-04 | Financial Advisor must not directly modify records owned by another feature. |
| BR-05 | AI may explain and educate but must not establish authoritative financial facts or execute financial changes. |
| BR-06 | Missing, insufficient, stale and not-applicable data must remain distinguishable; missing data must not be treated as zero. |
| BR-07 | Financial Health Score is produced only when at least two eligible assessment domains are available. |
| BR-08 | FHS uses equal weighting of eligible indicators within domains and equal weighting of eligible domains. |
| BR-09 | System Severity is determined by Java and is independent of User Priority Preference. |
| BR-10 | Insight detection and notification delivery are separate processes; cooldown must not suppress detection or recording. |
| BR-11 | Dismissed or viewed insights are not automatically resolved. Resolution requires category-specific evidence. |
| BR-12 | A recurrence after resolution creates a new InsightID linked to the same InsightFamilyID where identity rules match. |
| BR-13 | Every cross-module mutation requires owner validation, source-state validation and the required user confirmation. |
| BR-14 | One ActionID represents one intended execution and must not execute the same mutation more than once. |
| BR-15 | ResponseCode and ExecutionStatus are separate status dimensions. |
| BR-16 | Unknown execution outcomes must be queried using the original ActionID before any retry decision. |
| BR-17 | Successful actions must not be silently rolled back; reversal requires a new confirmed action. |
| BR-18 | Goal progress, action progress and financial progress are separate measures. |
| BR-19 | A goal's feasibility status does not automatically change its target, priority or commitment. |
| BR-20 | AI requests use minimum necessary context and respect consent and query-privacy requirements. |
| BR-21 | Every AI response shown to the user must be successfully logged before display. |
| BR-22 | Conversation History and AI Log have separate retention and deletion controls. |
| BR-23 | Historical assessments, insights, snapshots and action records must not be silently overwritten. |
| BR-24 | Technical implementation choices must preserve the confirmed functional rules in this specification. |

# 27. Key Financial Formulas

All formulas in this section are project-defined unless explicitly identified otherwise. They describe the approved functional calculation rules for this application; they are not represented as universal industry scoring standards.

## 27.1 Financial Assessment Indicators

**Expense-to-Income Ratio (ETIR)**

$$ETIR = \frac{NE}{TI} \times 100\%$$

Where $NE$ is Net Expenses and $TI$ is Total Income. If $TI = 0$, ETIR is `INSUFFICIENT_DATA`.

**Budget Utilisation Ratio (BUR)**

$$BUR = \frac{NE}{MBA} \times 100\%$$

Where $MBA$ is Monthly Budget Allocation. Unbudgeted categories are excluded. A zero allocation is not divided by.

**Budget Overrun Frequency (BOF)**

$$BOF = \frac{\text{Overrun Category-Months}}{\text{Eligible Budgeted Category-Months}} \times 100\%$$

The current project proposal requires at least three eligible complete category-month observations.

**Emergency Savings Coverage (ESC)**

$$ESC = \frac{LES}{AME}$$

Where $LES$ is Liquid Emergency Savings and $AME$ is Average Monthly Expenses. A valid AME is required.

**Emergency Savings Achievement**

$$ESA = \frac{\text{Actual Emergency Savings}}{\text{Emergency Savings Target}} \times 100\%$$

This is goal/context information and is not independently added to FHS, avoiding double counting with ESC.

**Debt Commitment-to-Regular-Income Ratio (DCRI)**

$$DCRI = \frac{\text{Monthly Debt Commitments}}{\text{Monthly Normalised Recurring Income}} \times 100\%$$

One-off income, refunds, savings interest and internal transfers are excluded from the denominator.

**Net Cash Flow (NCF)**

$$NCF = TI + R - GE$$

Where $R$ is refunds received and $GE$ is Gross Expenses. NCF is a context/risk indicator and is not separately scored in FHS.

**Available Balance Coverage (ABC)**

$$ABC = \frac{\text{Available Balance}}{AME}$$

ABC is contextual until a scoring threshold is approved.

## 27.2 Financial Health Score

For each eligible domain, calculate the arithmetic mean of its eligible indicator scores:

$$DS_j = \frac{1}{n_j} \sum_{i=1}^{n_j} S_{ij}$$

The overall FHS is the arithmetic mean of eligible domain scores, provided at least two of the four assessment domains are eligible:

$$FHS = \frac{1}{m} \sum_{j=1}^{m} DS_j, \quad m \geq 2$$

Eligible domains include `ASSESSED` and `PROVISIONAL` domains. `INSUFFICIENT_DATA`, `NOT_APPLICABLE` and `STALE` domains are excluded. Coverage and excluded reasons must be displayed separately.

## 27.3 Approved Project-Defined Scoring Proposals

**ETIR score**

$$S_{ETIR} = \begin{cases} 100 - 0.99 \times ETIR, & 0 \leq ETIR \leq 100 \\ 0, & ETIR > 100 \end{cases}$$

The score at exactly 100% is positive (1.00); values above 100% receive zero. This discontinuity is intentional in the approved proposal.

**BUR score**

$$S_{BUR} = \begin{cases} 100, & BUR \leq 100\% \\ 0, & BUR > 100\% \end{cases}$$

**BOF score**

$$S_{BOF} = 100 - BOF$$

**ESC score**

$$S_{ESC} = \min\left(100, \frac{ESC}{6} \times 100\right)$$

The six-month reference is a project scoring anchor informed by general emergency-fund guidance, not a universal student requirement.

Scores are clamped to the range 0–100. Internal precision is retained; display precision is two decimal places. Rounding occurs at the final output stage.

## 27.4 Spending Trend

Spending Trend compares current-month ETIR with previous-month ETIR using comparable periods and sufficient data. It is not a separate raw-expense comparison.

## 27.5 Income Variability

For eligible actual received-income observations:

$$CV = \frac{\sigma}{\mu}$$

Where $\sigma$ is the standard deviation and $\mu$ is the mean. The project proposal uses up to six latest observations and requires at least three. If the mean is zero or data is insufficient, CV is not calculated.

## 27.6 Goal Progress Examples

**Savings goal**

$$GoalProgress = \frac{\text{Actual Linked Savings}}{\text{Target Amount}} \times 100\%$$

**Debt repayment goal**

$$DebtReduction = \text{Baseline Outstanding Debt} - \text{Current Outstanding Debt}$$

Debt payments are not assumed to equal principal reduction.

**Spending reduction goal**

$$SpendingReduction = \text{Baseline Average Net Expenses} - \text{Current Comparable Net Expenses}$$

Baseline and comparison periods must be comparable and use the approved Feature 1 refund treatment.

## 27.7 Monetary Precision

Monetary values use the authoritative precision and currency rules of the owning feature. Ratios and scores retain internal precision and are rounded only for final presentation. Division by zero is prohibited; insufficient and not-applicable conditions must be represented explicitly.

# 28. Functional Acceptance Criteria

| ID | Test Scenario | Expected Result |
|:---|:--------------|:----------------|
| FA-AC-01 | Fewer than two eligible assessment domains exist | Overall FHS is not produced. |
| FA-AC-02 | Two or more eligible domains exist | FHS is calculated from eligible domain scores and coverage is displayed. |
| FA-AC-03 | An applicable indicator is missing | It is not assigned a score of zero. |
| FA-AC-04 | A source used in an assessment becomes stale | The affected value is excluded until revalidated. |
| FA-AC-05 | Total Income is zero | ETIR is `INSUFFICIENT_DATA`; no division by zero occurs. |
| FA-AC-06 | ETIR is exactly 100% | The approved ETIR scoring proposal returns 1.00. |
| FA-AC-07 | ETIR exceeds 100% | The approved ETIR scoring proposal returns zero. |
| FI-AC-01 | The same trigger remains active without material change | No duplicate insight is created. |
| FI-AC-02 | A resolved condition recurs with matching identity | A new InsightID is created and linked to the InsightFamilyID. |
| FI-AC-03 | An insight is dismissed | It remains dismissed; dismissal is not treated as resolution. |
| FI-AC-04 | A source transaction is corrected or deleted | Affected insights are re-evaluated; correction is not misclassified as recurrence. |
| FI-AC-05 | Notification cooldown is active | Detection and recording continue; only notification delivery is controlled. |
| FI-AC-06 | A transaction appears unusual | The system does not infer fraud, FOMO or intent without evidence. |
| AP-AC-01 | An action request is created | It identifies ActionID, owner, source reference, expected state and proposed change. |
| AP-AC-02 | The owning module reports a stale-state conflict | The old confirmation is invalidated; the proposal must be refreshed and reconfirmed. |
| AP-AC-03 | The same ActionID is submitted again | The original known result is returned; the mutation is not repeated. |
| AP-AC-04 | Execution result is unknown | The original ActionID is queried; a new action is not issued blindly. |
| AP-AC-05 | A successful action requires reversal | Reversal is a separate confirmed action and both records remain. |
| AP-AC-06 | A multi-step plan partially succeeds | Successful steps are preserved; failed steps are not automatically rerun. |
| GM-AC-01 | A savings goal is linked to a Custom Saving Target | Goal progress reads the linked balance; it does not create a duplicate savings balance. |
| GM-AC-02 | A debt repayment goal is updated | Progress uses baseline debt less current outstanding debt, not payment totals alone. |
| GM-AC-03 | Goal feasibility changes | The system explains the change but does not automatically alter goal commitments. |
| GM-AC-04 | A goal is cancelled or completed | The terminal state and history are preserved. |
| AI-AC-01 | AI returns a response | The response is logged successfully before display. |
| AI-AC-02 | AI logging fails | The AI response is not displayed; a disclosed fallback is used. |
| AI-AC-03 | Web Search is unavailable | The user is told current information could not be verified; no citation is fabricated. |
| AI-AC-04 | A search query contains personal financial or identifying data | The query is sanitised or the search is not performed. |
| AI-AC-05 | AI service is unavailable | Core financial features continue to operate. |
| INT-AC-01 | A cross-module change is requested | The owning module performs final validation and required confirmation. |
| INT-AC-02 | ResponseCode is SUCCESS but execution is PENDING | The UI does not report the action as completed. |
| INT-AC-03 | A source record changes after proposal creation | The stale request is rejected and the proposal is refreshed. |
| INT-AC-04 | A persistence operation fails | No false success is reported and prior valid state is preserved. |

# 29. Technical Design Deferred Items

The following items require explicit decisions during Integration and Development Criteria or Technical Design. Their absence does not authorise developers or agents to invent behaviour that changes a confirmed business rule.

| Area | Deferred Decision |
|:-----|:------------------|
| Java class architecture | Concrete classes, packages, constructors and responsibility allocation. |
| TXT data schemas | Delimiters, escaping, encoding, record versioning and migration. |
| Identifier generation | Concrete ID formats and collision-safe counter persistence. |
| Snapshot serialisation | Exact representation of relevant values and source references. |
| Insight matching | TriggerFingerprint serialisation and matching algorithm. |
| Notification cooldown | Exact per-trigger durations and configuration. |
| Statistical detection | MAD sensitivity and category-specific thresholds. |
| Goal feasibility | Type-specific formulas and calibration not established by DR-04. |
| Action dispatch | Concrete interfaces, method signatures and result persistence. |
| Atomic persistence | File replacement, backup, rollback and crash recovery strategy. |
| AI provider | Final model IDs, endpoint, timeout, streaming and exact response format. |
| Web citations | Actual citation payload format exposed by the selected API. |
| GUI navigation | Screen layout, component selection and event orchestration. |
| Test framework | Test harness and automation approach compatible with the course environment. |

## 29.1 Technical Design Principle

Functional Specification defines what the application must do. Technical Design defines how the application implements those requirements.

Technical decisions must remain consistent with the functional rules established in this document.

## 29.2 Project-Wide Implementation Constraints

The overall FOP project requires:

- Java backend for business logic, processing, validation, persistence and exception handling.
- Java arrays rather than the Java Collections Framework for object storage.
- GUI-based user interaction.
- TXT-based data persistence.
- Application-specific custom exception classes are recommended when justified by meaningful error conditions; they are not a general mandatory requirement.
- Inheritance is mandatory: implement at least one justified level of inheritance.
- Polymorphism is recommended when meaningful and justified by the application design.
- Backend-authoritative calculations and validation.
- AI requests routed through the required central `AIHelper` class.
- API key loaded from `config.txt`, not hardcoded or committed to source control.
- AI response logging to `ai_log.txt` before display.

These constraints apply to Feature 3 implementation. Any unresolved interpretation of the assignment must be clarified rather than silently assumed.

# Appendix A — Acronym and terminology glossary

| Full name | Abbreviation | Classification / definition |
|:----------|:-------------|:----------------------------|
| Financial Health Score | FHS | Project assessment score 0–100; not a universal industry score. |
| Expense-to-Income Ratio | ETIR | Project-defined: Net Expenses / Total Income × 100%. |
| Budget Utilisation Ratio | BUR | Project-defined: Net Expenses / Monthly Budget Allocation × 100%. |
| Budget Overrun Frequency | BOF | Project-defined frequency of overrun category-months. |
| Emergency Savings Coverage | ESC | Project-defined coverage in months: liquid emergency savings / AME. |
| Emergency Savings Achievement | ESA | Goal-progress measure; excluded from FHS to avoid double counting ESC. |
| Debt Commitment-to-Regular-Income Ratio | DCRI | Project-defined debt commitment ratio; not a standard DSR. |
| Net Cash Flow | NCF | Feature 1 defined cash flow. |
| Available Balance Coverage | ABC | Project-defined liquidity coverage in months. |
| Average Monthly Expenses | AME | Feature 1 derived average using eligible recent months. |
| Median Absolute Deviation | MAD | General robust statistical dispersion measure. |
| False Positive Rate | FPR | General detection/testing metric, not a financial metric. |
| False Negative Rate | FNR | General detection/testing metric, not a financial metric. |
| Duplicate Insight Rate | DIR | Project evaluation metric for duplicate insight records. |
| Spending Behaviour Insight | SBI | Project-defined insight category label. |
| Budget Performance Insight | BPI | Project-defined insight category label. |
| Savings Progress Insight | SPI | Project-defined insight category label. |
| Financial Stability Insight | FSI | Project-defined insight category label. |
| Financial Goals Insight | FGI | Project-defined insight category label. |
| Unusual Financial Activity Insight | UFAI | Project-defined insight category label. |
| Debt and PayLater Pressure Insight | DPPI | Project-defined insight category label. |
| Composite Insight Identity | CII | Project-defined matching concept. |
| Insight Family Identifier | InsightFamilyID | Project-defined identifier linking related insight records. |
| Trigger Fingerprint | TF | Project-defined trigger identity/reference. |

# Appendix B — Approved design decision register

| Design Review | Subject | Status |
|:--------------|:--------|:-------|
| DR-01 | Financial Health Score normalisation and calibration | Closed |
| DR-02 | Insight triggers, escalation and resolution | Closed |
| DR-03 | Insight recurrence and reopening | Closed |
| DR-04 | Goal feasibility assessment | Functional review closed |
| DR-05 | History retention | Closed |
| DR-06 | Snapshot fields and versioning | Functional review closed |
| DR-07 | Cross-module integration contracts | Functional review closed |
| DR-08 | Dynamic knowledge retrieval | Functional review closed |
| DR-09 | Semantic duplication review | Closed |
| DR-10 | Inventory total correction | Closed |
| DR-11 | GUI and Scanner coexistence | Closed |
| DR-12 | Technical implementation compliance | Deferred to implementation/technical design |

Approval of these functional decisions does not imply that the corresponding software has been implemented or tested.

# Appendix C — Cross-cutting implementation invariants

| ID | Invariant |
|:---|:----------|
| CF-01 | Java is authoritative for calculations, validation and state. |
| CF-02 | AI cannot alter official financial values or execute changes. |
| CF-03 | Missing, insufficient, stale and not-applicable data remain distinct. |
| CF-04 | Consent controls use of optional personal context. |
| CF-05 | User confirmation is required before financial-state changes. |
| CF-06 | Each module owns and validates its own records. |
| CF-07 | Cross-module changes use explicit integration contracts. |
| CF-08 | The same financial event must not be counted twice. |
| CF-09 | No operation may be reported successful without owner confirmation. |
| CF-10 | Failures must not disable unrelated core functions. |
| CF-11 | Historical records and snapshots are not silently overwritten. |
| CF-12 | Feedback may adapt presentation, not facts, formulas or risk. |

---

# End of Document

- **Version:** 1.0
- **Status:** Final Functional Specification

This document consolidates the confirmed functional decisions for Feature 3 — Financial Advisor. Technical implementation details that have not yet been decided remain explicitly deferred.

No technical design, implementation detail or financial behaviour should contradict the confirmed business rules in this specification without an explicit revision to the document.
