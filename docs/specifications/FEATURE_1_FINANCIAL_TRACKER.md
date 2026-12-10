# SMART STUDENT BUDGET TRACKER
# FEATURE 1 — FINANCIAL TRACKER
## Functional & Financial Specification

| Metadata | Details |
|:---------|:--------|
| Project | Smart Student Budget Tracker |
| Feature | Feature 1 — Financial Tracker |
| Version | 1.0 |
| Currency | MYR |
| Application Type | Single-User Local Desktop Application |
| Backend | Java |
| Frontend | Technology selected by Frontend Team |
| Document Status | APPROVED |
| Usage Readiness | Approved for operational use and implementation reference |
| Approval Scope | Functional specification only |


### Consolidation and Amendment Note

This document retains the existing `v1.0` document identifier as directed by the project decision to update the existing specification rather than introduce a separate supplementary specification. Its consolidated content incorporates later functional refinements already documented for Feature 1, including Debt Management, Natural Language Quick-Add, Subscription & Fee Radar and cross-feature hardening.

The retained `v1.0` identifier is a document-management choice; it does not imply that every consolidated provision appeared in the original v1.0 text. This consolidated amendment was approved by the authorised human reviewer on 2026-12-01. Technical design and implementation details explicitly deferred by the specification remain deferred.

---

# 1. FEATURE OVERVIEW

## 1.1 Purpose

Financial Tracker is the primary financial record management component of Smart Student Budget Tracker.

Its purpose is to enable students to:

- Record and monitor income and expenses.
- Understand their actual financial position.
- Monitor available money and savings.
- Manage savings allocations, financial adjustments and debt records.
- Identify spending patterns.
- Maintain accurate historical financial records.

The system is designed for students aged approximately 7–25 years, with an emphasis on financial accuracy, accessibility and ease of understanding.

## 1.2 Core Components

1. Transaction Management
2. Account Book
3. Financial Summary
4. Transaction History
5. Refund Management
6. Opening Balance Management
7. Financial Adjustment
8. Savings Management
9. Savings Interest Management
10. Debt Management
11. Natural Language Quick-Add
12. Subscription & Fee Radar

---

# 2. FINANCIAL PRINCIPLES AND RULES

The following principles govern the entire feature:

1. Actual financial movements must be distinguished from planned financial activities.
2. Income and expenses are recorded based on actual cash movements.
3. Internal transfers must not be classified as Income or Expense.
4. Refunds must be distinguished from regular income.
5. Savings Interest must be recognised when actually received.
6. Saving Target and Actual Savings must never be treated as equivalent.
7. Every financial calculation must be traceable to actual records.
8. The same financial movement must not be counted twice.
9. Available Balance must not become negative through ordinary Expense transactions or negative Financial Adjustments.
10. All financial calculations must be handled by the Java backend.
11. Debt commitments, payments and outstanding debt must remain distinct financial concepts.
12. Debt records are owned and maintained by Financial Tracker; dependent features consume validated data through the agreed integration boundary.

Accounting approach: Cash-basis personal financial tracking.

This application is not intended to be a full accounting system or a substitute for statutory financial statements.

---

# 3. TRANSACTION MANAGEMENT

## 3.1 Transaction Types

The system supports two primary transaction types:

- INCOME
- EXPENSE

Refund is recorded as an INCOME transaction but has a separate transaction role of REFUND.

Savings Interest is also recorded as Income, with separate identification of its source and allocation destination.

## 3.2 Standard Income Categories

1. Allowance
2. Scholarship
3. Part-time Job
4. Freelance
5. Business
6. Gift
7. Savings Interest
8. Other Income

## 3.3 Standard Expense Categories

1. Food & Beverages
2. Transportation
3. Education
4. Accommodation
5. Utilities
6. Healthcare
7. Entertainment
8. Shopping
9. Personal Care
10. Other Expense

## 3.4 Custom Categories

Users can create custom Income and Expense categories.

Rules:

- Income and Expense custom categories are maintained separately.
- Only categories matching the selected transaction type are displayed.
- System standard categories cannot be deleted.
- Used custom categories cannot be destructively deleted.
- Used categories can be deactivated or archived.
- Historical transactions retain their original category references.
- Deactivated categories can be reactivated.

## 3.5 Transaction Fields

| Field | Requirement |
|:------|:------------|
| Transaction ID | Required |
| Date | Required |
| Description | Required |
| Amount | Required |
| Transaction Type | Required |
| Category | Required |
| Payment Method | Optional |
| Notes | Optional |

## 3.6 Transaction ID

Format: TXN-0001, TXN-0002, TXN-0003, etc.

Rules:

- IDs are generated by the system.
- IDs must be unique.
- IDs remain unchanged after editing.
- Deleted IDs must never be reused.
- The next ID counter must be persisted independently of the number of existing transactions.

## 3.7 Amount Validation

- Amount must be numeric.
- Amount must be strictly greater than zero.
- Zero and negative values are rejected.
- No application-defined maximum amount.
- Refunds must be recorded using positive values.
- Refunds must not be represented as negative Expenses.
- Use `BigDecimal` in Java.
- Avoid constructing monetary values from `double`.
- Use two decimal places for stored MYR values.
- Apply HALF_UP rounding at input-storage level.

Examples:

| Input | Stored Amount |
|------:|--------------:|
| RM10.124 | RM10.12 |
| RM10.125 | RM10.13 |
| RM10.126 | RM10.13 |

## 3.8 Date Validation

- Format: YYYY-MM-DD.
- Historical transactions are allowed.
- Current-date transactions are allowed.
- Future-dated transactions are rejected.
- Backend independently validates dates.
- GUI may provide the current date as the default.

## 3.9 Payment Methods

Available options:

- Cash
- Debit Card
- Credit Card
- Bank Transfer
- DuitNow QR
- E-Wallet
- Other
- Prefer Not to Say

Payment Method is descriptive only.

No direct bank or e-wallet integration is included in the MVP.

A blank payment method is different from Prefer Not to Say.

## 3.10 Transaction Editing and Deletion

Users can:

- Add transactions.
- Edit transactions.
- Delete transactions.

Rules:

- Deletion requires confirmation.
- Backend validates all changes.
- Related financial calculations must be recalculated after editing or deletion.
- Users must not directly modify transaction TXT files.
- Transaction ID remains stable after editing.

Transaction edit/delete operations do not require a general-purpose audit log under the current specification.


## 3.11 Natural Language Quick-Add

Natural Language Quick-Add provides a single text input through which a user can describe a simple transaction in ordinary language.

Supported transaction types:

- INCOME.
- EXPENSE.

Examples:

| User input | Parsed preview |
|:-----------|:---------------|
| `Lunch Nasi Lemak 12.50` | EXPENSE; Food & Beverages; description `Lunch Nasi Lemak`; RM12.50 |
| `Salary 3500` | INCOME; Salary/Other Income category as selected or mapped; description `Salary`; RM3,500.00 |

Functional rules:

1. Quick-Add must identify the transaction type, amount and available description/category information.
2. Parsing must use deterministic rules and approved keyword/category mappings; an AI response is not the authoritative parser result.
3. The parser must not silently guess when the transaction type, amount or category is ambiguous. It must request clarification or allow the user to correct the preview.
4. The system must display a structured preview before saving.
5. The user must explicitly confirm the preview before a transaction is created.
6. The normal Transaction Management validation, date rules, category rules, amount rules and persistence process apply after confirmation.
7. Quick-Add does not bypass transaction IDs, validation, Refund rules or source-change recalculation.
8. Quick-Add does not create savings allocations, withdrawals, transfers, debt payments or other non-INCOME/EXPENSE operations.
9. If no date is supplied, the current date may be used as the default and must be visible in the preview.
10. If parsing fails, the user may switch to the standard transaction form; no partial transaction is saved.

Implementation constraint: the project must comply with the course restriction on Java Collections Framework use for object storage. Do not adopt a `HashMap`-based transaction store merely because it is suggested in an external idea. Keyword/category lookup must use an implementation compatible with the approved project constraints (for example, fixed arrays and counters).

## 3.12 Subscription & Fee Radar — Supporting Function

Subscription & Fee Radar helps users track recurring fees and upcoming renewals. It is a supporting Financial Tracker function; it does not replace Transaction Management.

Minimum subscription record information:

| Field | Requirement |
|:------|:------------|
| Subscription ID | System-generated unique identifier |
| Name / Provider | Required |
| Expected Amount | Required; MYR, greater than zero |
| Billing Frequency | Required (e.g. weekly, monthly, yearly or user-defined interval supported by the implementation) |
| Next Renewal Date | Required |
| Status | Active, Paused or Cancelled |
| Notes | Optional |
| Trial End Date | Optional, where applicable |
| Last Confirmed Date | Optional; records when the user last checked the details |

Functional rules:

1. Subscription records are entered and maintained by the user. Automatic extraction from bank statements, receipts, email or payment-provider accounts is not part of this approved scope.
2. The system calculates or stores the next renewal date from the user-confirmed billing details. The exact recurrence algorithm and supported interval set are technical-design items.
3. The system may remind the user before a trial ends or a renewal is due, using a configurable reminder lead time. Exact default lead times and notification mechanism are technical-design items.
4. A reminder is informational only. It does not cancel, pause or pay for a subscription.
5. A subscription renewal is not itself an actual Expense transaction. The actual payment must be recorded once through Transaction Management, manually or through the approved Quick-Add flow.
6. The same payment must not be recorded twice because both a reminder and a user-entered transaction refer to it.
7. Paused and Cancelled records do not generate future renewal reminders. Historical subscription information is retained according to the persistence/retention rules.
8. A trial is represented using Trial End Date and the relevant next renewal details. The system must not claim a trial will auto-renew unless the user confirms that condition.
9. Low-usage or unused-subscription warnings may be shown only when the system has reliable usage information supplied by the user or an explicitly approved data source. The system must not infer usage from payment history alone.
10. Student discounts, fee waivers and student-perk information may be recorded as user-provided notes or verified reference information. The system must not claim eligibility or savings without supporting information.
11. No bank connection, automatic cancellation, automatic payment, affiliate integration or new external account integration is included in this scope.
12. Subscription information may be surfaced to Feature 3 as validated recurring-commitment context, subject to the integration contract and user consent where required.

Subscription & Fee Radar is a tracking and reminder function, not a guarantee that every recurring charge will be detected.

---
---

# 4. REFUND MANAGEMENT

## 4.1 Refund Classification

| Field | Value |
|:------|:------|
| Transaction Type | INCOME |
| Transaction Role | REFUND |
| Category | Same as original Expense |
| Related Transaction ID | Original Expense ID |
| Date | Actual refund receipt date |

## 4.2 Refund Rules

1. Every Refund must be linked to an original Expense.
2. Multiple partial Refunds are allowed.
3. Cumulative Refunds cannot exceed the original Expense amount.
4. Refund is recorded in the month it is actually received.
5. Original Expense records are not modified when Refund is received.
6. Refund category follows the original Expense category.
7. Editing the original Expense category updates all linked Refund categories.
8. Original Expense cannot be deleted while linked Refunds exist.
9. Original Expense Amount cannot be reduced below cumulative linked Refunds.
10. Refund can be edited or deleted.
11. All related financial calculations must be updated after Refund modification or deletion.

## 4.3 Refund Validation Formula

Let:

- $E_o$ = Original Expense.
- $R_i$ = Individual Refund.
- $R_T$ = Total linked Refunds.

$$R_T = \sum R_i$$

Validation:

$$R_T \leq E_o$$

Remaining refundable amount:

$$R_{remaining} = E_o - R_T$$

---

# 5. FINANCIAL SUMMARY

## 5.1 Components

Financial Summary contains six primary metrics:

1. Total Income
2. Gross Expenses
3. Net Expenses
4. Net Cash Flow
5. Available Balance
6. Total Actual Savings

Refund Received is displayed separately to prevent confusion with regular income.

## 5.2 Total Income

Total Income includes regular income and Savings Interest actually received.

$$TI = I + J$$

Where:

- $I$ = Regular Income.
- $J$ = Savings Interest Received.

Refund is excluded from Total Income.

## 5.3 Gross Expenses

$$GE = \sum E_i$$

Refund does not modify Gross Expenses.

## 5.4 Refund Received

$$R = \sum R_i$$

Where $R_i$ represents each Refund received within the selected period.

## 5.5 Net Expenses

$$NE = \max(0,\; GE - R)$$

Net Expenses cannot become negative.

Excess Refund:

$$R_{excess} = \max(0,\; R - GE)$$

Excess Refund is displayed separately.

## 5.6 Net Cash Flow

$$NCF = TI + R - GE$$

Or equivalently:

$$NCF = I + J + R - GE$$

Interpretation:

- Positive: Cash inflows exceed cash outflows.
- Negative: Cash outflows exceed cash inflows.
- Zero: Cash inflows equal cash outflows.

Gross Expenses are used rather than Net Expenses to prevent Refund double counting.

## 5.7 Selected Period vs Current Position

Selected month affects:

- Total Income
- Gross Expenses
- Net Expenses
- Refund Received
- Net Cash Flow

Current financial position:

- Available Balance
- Total Actual Savings

Available Balance and Total Actual Savings represent the current position, not the selected month's historical totals.

---

# 6. ACCOUNT BOOK

## 6.1 Presentation

Account Book uses a bank-statement-inspired layout.

| Date | Description | Money Out | Money In | Balance |
|:-----|:------------|----------:|---------:|--------:|
| 2026-11-01 | Opening Balance | — | — | RM500.00 |
| 2026-11-02 | Food | RM15.00 | — | RM485.00 |
| 2026-11-03 | Allowance | — | RM100.00 | RM585.00 |

The interface must not require accounting knowledge.

Do not use traditional Debit/Credit columns as the primary student-facing presentation.

## 6.2 Running Balance

$$B_t = B_{t-1} + MI_t - MO_t$$

Where:

- $B_t$ = Closing balance after the transaction.
- $MI_t$ = Money In.
- $MO_t$ = Money Out.

Opening Balance is the initial value.

Running Balance must be recalculated when relevant historical records change.

## 6.3 Sorting

Available sorting:

- Oldest First — default.
- Newest First.

For transactions on the same date, original entry order is preserved using a stable entry sequence.

Sorting changes presentation order, not transaction records.

## 6.4 Filtering

Available filters:

- Month
- Transaction Type
- Category
- Payment Method
- Description Search

Filter combination:

- OR within the same filter category.
- AND across different filter categories.

Example:

Month = November AND Type = Expense AND (Category = Food OR Transportation) AND (Payment Method = DuitNow QR OR Cash)

## 6.5 Pagination

- Maximum 20 transactions per page.
- Filtering, sorting and pagination are processed by Java backend.

## 6.6 Month Dropdown

- All months since application first use.
- Includes months without transactions.
- Current month is selected by default.
- Newest month appears first.
- Future months are excluded.

Empty month message:

"No transactions found for this month."

An Add Transaction action must be available.

Default date when adding from an empty month:

| Selected Month | Default Date |
|:---------------|:-------------|
| Past month | First day of selected month |
| Current month | Current date |
| Future month | Not available |

Users may change the default date, subject to backend validation.

---

# 7. OPENING BALANCE

## 7.1 Initial Setup

The user must provide two separate values:

1. Available Balance ($AB$).
2. Initial Actual Savings ($IAS$).

Both may be RM0.00.

## 7.2 Initial Actual Savings Allocation

$IAS$ may be allocated to:

- Emergency Savings.
- Custom Saving Targets.
- Unallocated Savings.

$IAS$ is stored as opening savings allocation.

It must not be recorded as Income.

## 7.3 Opening Balance Date

- Date is fixed at Application Start Date.
- Opening Balance Amount can be edited through the initial setup/settings rules.
- Initial Actual Savings is locked after setup.
- Subsequent changes to actual financial position use Financial Adjustment.

## 7.4 Total Actual Balance

$$TAB = AB + IAS$$

After setup:

$$TAB = AB + TAS$$

Where $TAS$ is Total Actual Savings.

---

# 8. FINANCIAL ADJUSTMENT

Financial Adjustment is used when the user needs to modify the actual financial position after initial setup.

## 8.1 Rules

- Adjustment is recorded on the current date.
- Historical transactions are not retroactively changed.
- Financial Adjustment requires an audit record.
- Available Balance cannot become negative.
- Positive Savings adjustments require a destination.
- Negative Savings adjustments require the user to specify the source bucket or buckets.
- Negative adjustments must not exceed the available amount in their sources.
- Multiple-source adjustments must balance exactly.
- Operations must be all-or-nothing.

## 8.2 Adjustment Formula

For Available Balance:

$$AB_{new} = AB_{old} + F$$

For Savings:

$$S_{new} = S_{old} + F$$

Where $F$ represents the adjustment amount.

---

# 9. SAVINGS MANAGEMENT

## 9.1 Savings Structure

Three savings categories:

1. Emergency Savings.
2. Custom Saving Targets.
3. Unallocated Savings.

## 9.2 Total Actual Savings

$$TAS = ES + \sum_{i=1}^{n} C_i + U$$

Where:

- $ES$ = Emergency Savings.
- $C_i$ = Actual Savings of each Custom Target.
- $U$ = Unallocated Savings.

## 9.3 Emergency Savings

Emergency Savings:

- Is mandatory.
- May start at RM0.00.
- Has a user-adjustable target.
- Can use a 3-month or 6-month suggested target.
- Uses average monthly expenses as its estimation basis.

### Average Monthly Expenses

$$AME = \frac{\sum NE_i}{n}$$

The number of months is up to three recent eligible months.

### Emergency Savings Target

$$EST = AME \times k$$

Where $k$ is either 3 or 6.

If fewer than three eligible months exist, the system uses available valid months and labels the estimate:

"Provisional Estimate"

### Emergency Savings Achievement

$$ESA = \frac{ES}{EST} \times 100\%$$

Provided $EST > 0$.

### Monthly Performance

Display separately:

- Total Deposits.
- Total Withdrawals.
- Interest Received.

No Net Monthly Movement is displayed.

Closing balance:

$$ES_{closing} = ES_{opening} + D - W + J$$

Where:

- $D$ = Monthly deposits.
- $W$ = Monthly withdrawals.
- $J$ = Interest credited to Emergency Savings.

### Monthly Savings Shortfall

$$Shortfall = \max(0,\; MT - DA)$$

Interest is not considered a user-contributed deposit for meeting the Monthly Emergency Savings Target.

Three consecutive months of shortfall trigger an advisory recommendation.

Changing the monthly target resets the consecutive shortfall counter. A revised target applies from the next month.

## 9.4 Custom Saving Targets

Examples:

- Laptop.
- Holiday.
- Education.
- Personal goals.

Rules:

- Multiple targets are supported.
- Target Amount must be positive when created.
- Actual Savings are cumulative.
- Actual Savings do not reset monthly.
- Achievement may exceed 100%.
- Target may be changed below Actual Savings.
- No automatic removal of excess Actual Savings.
- Users may continue saving after reaching a target.
- System may recommend increasing the target.

### Custom Target Formulas

$$Remaining = Target\;Amount - Actual\;Savings$$

$$Achievement = \frac{Actual\;Savings}{Target\;Amount} \times 100\%$$

### Withdrawal

- Withdrawal reduces Actual Savings.
- Achievement is recalculated.
- Confirmation is required.
- Reason is optional.

### Deletion

If Actual Savings is zero, the target may be deleted directly.

If Actual Savings is positive, the user must choose:

- Move balance to Unallocated Savings.
- Move balance to Available Balance.

## 9.5 Emergency Savings Withdrawal

Emergency Savings withdrawal requires:

- Reason category.
- Optional additional description.
- Warning.
- User confirmation.

Withdrawal of all Emergency Savings is allowed but requires an additional warning.

## 9.6 Unallocated Savings

- Can be withdrawn.
- Confirmation is required.
- Can be allocated to Custom Saving Targets.
- Can be transferred to Available Balance.

## 9.7 Recurring Savings

- Monthly recurring savings only.
- Execution occurs at month end.
- Available Balance is checked.
- If sufficient, the scheduled amount is transferred.
- If insufficient, only the available amount is transferred.
- Unexecuted amount is not carried forward.
- Planned amounts are not counted as Actual Savings.

$$Actual\;Transfer = \min(Scheduled\;Amount,\; Available\;Balance)$$

---

# 10. SAVINGS INTEREST

## 10.1 Recognition

Savings Interest is recorded only when actually received.

Expected or projected interest is not counted as Actual Savings.

## 10.2 Category

Savings Interest is added to the standard Income categories.

## 10.3 Destination

The user selects one destination:

- Available Balance.
- Emergency Savings.
- Custom Saving Target.
- Unallocated Savings.

## 10.4 Financial Treatment

Savings Interest:

- Is recognised as Total Income.
- Is displayed separately in Emergency Savings performance.
- Increases Total Actual Balance.
- Increases the selected Savings bucket if allocated to Savings.
- Does not count as a user-contributed deposit for Monthly Emergency Savings Target.

## 10.5 Formula

$$J = \sum \text{actual Savings Interest received}$$

The system records actual credited interest rather than independently estimating bank interest.

Compound-interest calculations are educational concepts and are not used to invent unreceived interest.

---

# 11. INTERNAL TRANSFERS

## 11.1 Available Balance to Savings

$$AB_{new} = AB_{old} - x$$

$$S_{new} = S_{old} + x$$

## 11.2 Savings to Available Balance

$$AB_{new} = AB_{old} + x$$

$$S_{new} = S_{old} - x$$

## 11.3 Custom Target to Custom Target

$$C_{i,new} = C_{i,old} - x$$

$$C_{j,new} = C_{j,old} + x$$

Emergency Savings is excluded from Custom Target-to-Custom Target transfers.

## 11.4 Unallocated Savings to Custom Target

$$U_{new} = U_{old} - x$$

$$C_{target,new} = C_{target,old} + x$$

## 11.5 Conservation Principle

Internal transfers must not change Total Actual Balance.

$$TAB_{before} = TAB_{after}$$

This is a critical financial consistency requirement.

---

# 12. DATA RELIABILITY AND PERSISTENCE REQUIREMENTS

## 12.1 TXT Persistence

All required financial data must persist in TXT files.

Data must be reloaded when the application restarts.

Users must not be expected to manually edit TXT files.

## 12.2 Transactional Updates

Operations involving multiple records or data files must be all-or-nothing.

If an operation fails:

- Previous financial state must be preserved.
- Partial updates must not remain.
- Related calculations must not reflect an incomplete operation.

## 12.3 Backup and Recovery

If a TXT file is missing or corrupted:

1. Attempt recovery from backup.
2. Preserve corrupted files.
3. Notify the user if recovery fails.
4. Ask for confirmation before creating a new empty file.
5. Never silently overwrite corrupted data.

## 12.4 Audit Log

Audit log is required for:

- Financial Adjustment.
- Savings deposits and withdrawals.
- Internal Savings transfers.
- Other Savings operations that change allocation.

General transaction edits and deletions do not require an audit log under the current agreement.

---

# 13. DUPLICATE DETECTION

Duplicate Detection provides warnings only.

It must not automatically reject a transaction.

Suggested detection levels:

| Level | Criteria |
|:------|:---------|
| Strong Match | Same date, amount, type and normalised description |
| Possible Match | Same date, amount and type; similar description |
| Additional Signal | Matching payment method |

Users may:

- Cancel the transaction.
- Proceed with the transaction.

The system must not assume two transactions are duplicates solely because their amounts and dates match.

---

# 14. FINANCIAL MATHEMATICS — MASTER FORMULA REFERENCE

| No. | Formula | Purpose |
|----:|:--------|:--------|
| 1 | $TI = I + J$ | Total Income |
| 2 | $GE = \sum E_i$ | Gross Expenses |
| 3 | $R = \sum R_i$ | Refund Received |
| 4 | $NE = \max(0,\; GE - R)$ | Net Expenses |
| 5 | $R_{excess} = \max(0,\; R - GE)$ | Excess Refund |
| 6 | $NCF = TI + R - GE$ | Net Cash Flow |
| 7 | $B_t = B_{t-1} + MI - MO$ | Account Book Running Balance |
| 8 | $TAS = ES + \sum C_i + U$ | Total Actual Savings |
| 9 | $TAB = AB + TAS$ | Total Actual Balance |
| 10 | $Remaining = T - A$ | Remaining Saving Target |
| 11 | $Achievement = \frac{A}{T} \times 100\%$ | Custom Target Achievement |
| 12 | $AME = \frac{\sum NE_i}{n}$ | Average Monthly Expenses |
| 13 | $EST = AME \times k$ | Emergency Savings Target |
| 14 | $ESA = \frac{ES}{EST} \times 100\%$ | Emergency Savings Achievement |
| 15 | $ES_{close} = ES_{open} + D - W + J$ | Emergency Savings Closing Balance |
| 16 | $Shortfall = \max(0,\; MT - DA)$ | Monthly Savings Shortfall |
| 17 | $ActualTransfer = \min(Scheduled,\; AB)$ | Recurring Savings |
| 18 | $R_{remaining} = E_o - \sum R_{linked}$ | Refund Limit |
| 19 | $TAB_{before} = TAB_{after}$ | Internal Transfer Invariant |
| 20 | $AB_{new} = AB_{old} + F$ | Available Balance Adjustment |
| 21 | $DCRI = \frac{Monthly\ Debt\ Commitments}{Monthly\ Normalised\ Recurring\ Income} \times 100\%$ | Debt Commitment-to-Regular-Income Ratio; denominator excludes one-off income, refunds, savings interest and internal transfers |

---

# 15. FRONTEND AND BACKEND RESPONSIBILITY MATRIX

## 15.1 Frontend Team

Frontend is responsible for presentation and user interaction.

| Component | Frontend Responsibility |
|:----------|:------------------------|
| Transaction Form | Input fields, date selection, dropdowns and form layout |
| Transaction History | Display records, filters, sorting controls and pagination navigation |
| Account Book | Bank-statement-style presentation |
| Financial Summary | Display financial metrics returned by backend |
| Refund Management | Refund form, linked Expense selection and confirmation |
| Opening Balance | Initial setup interface |
| Financial Adjustment | Adjustment form and confirmation |
| Emergency Savings | Target display, deposits, withdrawals and warnings |
| Custom Saving Targets | Create, edit, withdraw and delete interfaces |
| Unallocated Savings | Display and withdrawal interface |
| Savings Interest | Interest entry and destination selection |
| Debt Management | Debt account details, commitments, payment allocation, outstanding debt and history |
| Natural Language Quick-Add | Text input, parsed preview, correction and explicit confirmation |
| Subscription & Fee Radar | Subscription details, renewal reminders and status presentation |
| Duplicate Warning | Present possible-duplicate warning and user choices |
| Error Handling UI | Display backend validation and error messages |
| Empty States | Display messages and appropriate actions |

### Frontend Restrictions

Frontend must not independently:

- Calculate Net Expenses.
- Calculate Net Cash Flow.
- Calculate Available Balance.
- Calculate Total Actual Savings.
- Calculate Saving Target Achievement.
- Perform authoritative Refund validation.
- Execute Savings transfers.
- Modify TXT files.
- Recalculate historical balances.

Frontend may perform basic input checks for user experience, but Java backend remains the authoritative source of validation and financial results.

## 15.2 Backend Team

Backend is responsible for all business logic and financial processing.

| Component | Backend Responsibility |
|:----------|:-----------------------|
| Transaction Management | Create, edit, delete and validate transactions |
| Transaction ID | Generate and maintain unique sequential IDs |
| Category Management | Manage standard and custom categories |
| Amount Validation | Validate positive monetary amounts and rounding |
| Date Validation | Validate transaction dates |
| Refund Management | Maintain linked Refunds and enforce cumulative limits |
| Financial Summary | Calculate all financial metrics |
| Account Book | Calculate running balances and filtering results |
| Opening Balance | Maintain opening financial state |
| Financial Adjustment | Process and validate adjustments |
| Savings Management | Maintain savings buckets and allocation |
| Emergency Savings | Calculate targets and monthly performance |
| Custom Saving Targets | Calculate achievement and remaining amounts |
| Savings Interest | Recognise and allocate received interest |
| Recurring Savings | Calculate and execute scheduled transfers |
| Debt Management | Own debt accounts, commitments, payment allocations, outstanding debt, arrears evidence and debt history |
| Natural Language Quick-Add | Deterministic parsing, preview data, standard transaction validation and persistence after confirmation |
| Subscription & Fee Radar | Maintain subscription records and reminder eligibility without creating automatic Expense transactions |
| Duplicate Detection | Identify potential duplicates |
| Persistence | Read and write TXT files |
| Recovery | Backup, restore and error handling |
| Audit Log | Record required financial operations |
| Exception Handling | Handle exceptions appropriately; application-specific custom exceptions are recommended where justified |

## 15.3 Shared Integration Responsibilities

Both teams must coordinate on:

- Input and output data contracts.
- Request and response formats.
- Error response formats.
- Transaction confirmation workflow.
- Backend validation feedback.
- Empty-state handling.
- Date and monetary value formats.
- Refreshing financial summaries after successful operations.
- Handling unsuccessful operations without displaying false success messages.

This responsibility matrix describes functional ownership. It does not dictate which team member must implement a specific Java class or frontend screen.

---

# 16. TESTING AND VALIDATION REQUIREMENTS

| Test ID | Scenario | Expected Result |
|:--------|:---------|:----------------|
| FT-01 | Amount = RM0 | Reject |
| FT-02 | Negative Amount | Reject |
| FT-03 | Future-dated transaction | Reject |
| FT-04 | Duplicate transaction | Warning only |
| FT-05 | Refund exceeds original Expense | Reject |
| FT-06 | Delete Expense with linked Refund | Reject |
| FT-07 | Edit Expense below cumulative Refund | Reject |
| FT-08 | Refund received in a different month | Count in receipt month |
| FT-09 | Refund exceeds monthly Gross Expenses | Net Expenses = RM0; excess shown separately |
| FT-10 | Available Balance insufficient for Expense | Reject |
| FT-11 | Savings transfer | Total Actual Balance unchanged |
| FT-12 | Withdrawal exceeds Savings bucket | Reject |
| FT-13 | Custom Target withdrawal | Actual and Achievement recalculated |
| FT-14 | Interest credited to Savings | Selected Savings bucket increases |
| FT-15 | Interest credited to Available Balance | Available Balance increases |
| FT-16 | Interest credited to Emergency Savings | Interest displayed separately |
| FT-17 | Scheduled Savings exceeds Available Balance | Transfer available amount only |
| FT-18 | TXT write failure | Previous state preserved |
| FT-19 | TXT corruption | Backup recovery attempted |
| FT-20 | Multiple-file Savings update fails | Entire operation rolled back |
| FT-21 | Create a Debt Account | A unique owner-generated Debt Account ID is assigned and the account is persisted |
| FT-22 | Record a Monthly Commitment | Commitment amount, due-date information, frequency and effective period are retained separately from actual payments |
| FT-23 | Record a payment against one debt | Payment Allocation references the owning Debt Account and retains payment evidence |
| FT-24 | Allocate one payment across multiple debts | Each allocation references its target Debt Account; the source payment is not duplicated as multiple cash outflows |
| FT-25 | Payment is recorded but principal reduction is not verified | Outstanding Debt is not reduced by assuming the entire payment is principal |
| FT-26 | Calculate Payment Arrears without due-date or payment evidence | Do not assert an overdue amount; represent the evidence as insufficient |
| FT-27 | Close a Debt Account | Exclude it from current commitments and arrears while retaining its history |
| FT-28 | Reopen a previously closed Debt Account | Require an explicit user action and validate the current debt state before it contributes to current metrics |
| FT-29 | Archive a Debt Account | Preserve its records and history; archiving alone does not alter outstanding debt or financial values |
| FT-30 | Record a PayLater/BNPL account | Retain instalment, due-date and outstanding-instalment information under Debt Management |
| FT-31 | Edit/delete an Expense with linked Refunds | Enforce cumulative Refund limits and linked-record restrictions |
| FT-32 | Source persistence succeeds but dependent recalculation fails | Keep the source change and mark dependent processing stale/pending for retry |

These are functional acceptance tests. The backend team should expand them into detailed unit and integration test cases.

---

# 17. OUTSTANDING IMPLEMENTATION DECISIONS

| ID | Outstanding Item | Responsible Discussion |
|:---|:-----------------|:-----------------------|
| OI-01 | Exact Savings Interest transaction representation and edit/delete rules | Backend |
| OI-02 | Financial Adjustment reason categories and detailed data fields | Product + Backend |
| OI-03 | Exact backup frequency and retention policy | Backend |
| OI-04 | Recovery behaviour when all backups are corrupted | Backend |
| OI-05 | Exact TXT file structure | Backend |
| OI-06 | Atomic update and rollback mechanism | Backend |
| OI-07 | Audit log data structure | Backend |
| OI-08 | Exact duplicate detection algorithm | Backend |
| OI-09 | Detailed precision rules for intermediate calculations | Backend + Financial Logic Review |
| OI-10 | Savings Interest and Monthly Savings Target presentation | Frontend + Backend |

These are implementation refinements. They do not reopen agreed financial principles unless testing reveals a genuine contradiction.

---

# 18. FINANCIAL REFERENCES

The financial logic was developed with reference to:

1. IFRS Foundation — IAS 7, Statement of Cash Flows.
   - Cash inflows and outflows.
   - Cash movement classification.
   - Internal transfers between cash components.

2. Consumer Financial Protection Bureau (CFPB).
   - Simple interest.
   - Compound interest.
   - Savings growth concepts.

3. OpenStax — Principles of Accounting.
   - Cash-basis accounting.
   - Assets and liabilities.
   - Accounting equation.
   - Financial position.

These references inform the financial concepts, but the application's personal finance metrics are specifically designed for this project.

---

# 19. FEATURE 1 COMPLETION STATUS

| Area | Status |
|:-----|:-------|
| Transaction Management | Functional rules established |
| Refund Management | Functional rules established |
| Financial Summary | Formula established |
| Account Book | Functional rules established |
| Opening Balance | Functional rules established |
| Financial Adjustment | Core rules established |
| Emergency Savings | Core rules established |
| Custom Saving Targets | Core rules established |
| Unallocated Savings | Core rules established |
| Savings Interest | Core rules established |
| Internal Transfers | Mathematical rules established |
| Persistence Requirements | Requirements established |
| Frontend/Backend Boundaries | Established |
| Java Architecture | To be decided by Backend Team |
| Detailed TXT Schema | To be decided by Backend Team |
| Integration Testing | Pending |

Overall Status: Functional specification consolidated; ready for team-level technical breakdown and implementation planning.

---

# 20. PROJECT-WIDE DESIGN PRINCIPLE

Financial accuracy takes priority over implementation convenience.

All financial calculations must:

- Reflect actual monetary movements.
- Maintain consistent mathematical relationships.
- Avoid double counting.
- Preserve historical financial integrity.
- Remain understandable to users with different levels of financial literacy.

The frontend must communicate financial information clearly.

The backend must preserve mathematical and financial integrity.

---

# 21. TEAM DISTRIBUTION GUIDELINE

For subsequent task redistribution, use three responsibility layers:

| Layer | Owner |
|:------|:------|
| Functional & Financial Specification | Project Leader / System Architect |
| User Interface & User Experience | Frontend Team |
| Business Logic, Persistence & Validation | Backend Team |

Do not divide responsibilities solely by screen names.

For example, Savings Management includes both:

- Frontend: presentation, input, interaction and confirmation.
- Backend: allocation, validation, financial formulas and persistence.

Both sides must have clear ownership and an agreed integration interface.

Feature 1 provides the functional basis for technical breakdown, subject to the approved consolidated amendment.

After all three feature specifications pass the cross-document consistency review, they may be used as inputs to the Project Master Specification.



---

# 22. DEBT MANAGEMENT — FUNCTIONAL SPECIFICATION

## 22.1 Ownership and Scope

Debt Management is an official core component of Feature 1 — Financial Tracker. Feature 1 is the authoritative owner of debt records. Feature 3 — Financial Advisor may read validated debt information and request changes through the Feature 1 owner contract, but must not directly modify debt source records.

PayLater/Buy Now, Pay Later (BNPL) is included within Debt Management. It is not a separate subsystem.

Supported debt categories:

1. Education Loan (e.g. PTPTN).
2. Personal Loan.
3. Credit Card.
4. PayLater/BNPL (e.g. SPayLater, Atome).
5. Informal Debt (family/friend).
6. Other Debt.

These categories classify debt accounts. They do not imply that every category has identical repayment terms or data requirements.

Minimum category-specific treatment:

- Education Loan and Personal Loan: retain the identifiable loan obligation and any supported repayment commitment/due-date information; do not infer a monthly commitment from an isolated payment.
- Credit Card: retain the identifiable card debt/outstanding amount and the supported payment obligation/due-date information; do not assume every payment equals principal reduction.
- PayLater/BNPL: retain instalment-level amount, due-date and outstanding-instalment information.
- Informal Debt: retain the agreed/identifiable amount and repayment terms. If no due date is established, do not assert Payment Arrears.
- Other Debt: retain user-provided debt classification and only those commitments/due dates that are identifiable and supported.

For every category, Monthly Commitment and Payment Allocation remain separate records. Category selection alone does not prove that a recurring commitment or overdue amount exists.

## 22.2 Debt Data Structure

Debt Management separates the following linked functional records:

| Record | Functional responsibility |
|:-------|:--------------------------|
| Debt Account | Identifies the debt relationship and its category, provider/creditor context and lifecycle. |
| Monthly Commitment | Records the expected/contractual recurring payment amount, due-date information, frequency and effective period. |
| Payment Allocation | Records how an actual payment is allocated to one or more Debt Accounts. |
| Outstanding Debt | Represents the currently recorded outstanding amount and its verification/update context. |
| Debt History | Preserves material changes and historical debt states. |

Each record has an owner-generated unique identity under SW-33. Related records refer to the owning record's ID; they must not create substitute identities for the same source record.

The exact field schema, ID format, TXT representation and Java class design are technical-design items. Every actual debt payment must correspond to one actual cash movement recorded once in Financial Tracker. Payment Allocation links that payment to one or more Debt Accounts; it must not create a second cash movement. The exact source-transaction linkage identifier and interface are integration-design items.

## 22.3 Monthly Commitments and Actual Payments

1. Monthly Commitment is distinct from an actual payment.
2. A commitment records an obligation; a payment records money actually paid.
3. A payment may be allocated to one Debt Account or split across multiple Debt Accounts.
4. Payment Allocation must retain its relationship to the relevant Debt Account and payment evidence.
5. A payment amount must not automatically be treated as an equal reduction in principal or Outstanding Debt.
6. Outstanding Debt changes only according to a supported update/verification basis. The system must not infer principal reduction from the payment amount alone.
7. The system must preserve the distinction between scheduled instalments and instalments actually paid.

## 22.4 Payment Arrears

Payment Arrears represents an overdue amount supported by both relevant due-date information and payment evidence.

- A missed/overdue amount must not be asserted solely because a payment record is absent when the underlying payment evidence is incomplete.
- The system must distinguish no arrears evidence from insufficient arrears evidence.
- A payment that settles an overdue amount updates the current arrears view after validation.
- Arrears is a contextual/risk indicator for Feature 3; it is not independently treated as proof of financial distress.

## 22.5 Debt Account Lifecycle

Debt Accounts support creation, editing, closure, reopening and archiving.

- `OPEN` accounts contribute to current debt commitments and applicable arrears calculations.
- `CLOSED` accounts are excluded from current commitments and current arrears, while their historical records remain available.
- A closed account may be reopened only through an explicit user action and validation of its current debt state.
- `ARCHIVED` is a record-management state; archiving must not itself erase history or change Outstanding Debt.
- Physical deletion must not remove debt records that are needed to preserve payment, allocation, goal or assessment history.

The exact closure eligibility checks and archive presentation behaviour are subject to the detailed acceptance tests and technical workflow, but the exclusion and history-preservation rules above are mandatory.

## 22.6 PayLater/BNPL

PayLater/BNPL accounts are managed under Debt Management and must support the functional representation of:

- instalment amount;
- instalment due-date information;
- outstanding instalments;
- actual payment allocations; and
- current account/outstanding status.

PayLater usage alone is not evidence of a financial problem. Feature 3 must evaluate relevant commitments, overdue evidence and context rather than classify use itself as risk.

## 22.7 Debt Metrics and Cross-Feature Rules

Debt Commitment-to-Regular-Income Ratio (DCRI):

$$DCRI = \frac{Monthly\ Debt\ Commitments}{Monthly\ Normalised\ Recurring\ Income} \times 100\%$$

The denominator excludes one-off income, refunds, savings interest and internal transfers. If Monthly Normalised Recurring Income is zero or insufficiently supported, DCRI is `INSUFFICIENT_DATA`; do not divide by zero.

- Debt commitments are contractual or otherwise identifiable obligations; actual payments alone do not establish all commitments.
- `CLOSED` Debt Accounts are excluded from current commitments and current arrears, but historical debt evidence remains.
- Feature 3 consumes validated debt values and references from Feature 1.
- Debt repayment goal progress uses Baseline Outstanding Debt minus Current Outstanding Debt; payment amounts are not assumed to equal principal reduction.

## 22.8 Debt Management Acceptance Criteria

| Test ID | Scenario | Expected Result |
|:--------|:---------|:----------------|
| DM-01 | Create a debt account in each supported category | Account is classified and assigned a unique owner-generated ID |
| DM-02 | Create/edit a Monthly Commitment | Amount, due-date information, frequency and effective period remain distinct from actual payments |
| DM-03 | Record a payment allocation to one debt | Payment Allocation references the Debt Account and preserves payment evidence |
| DM-04 | Allocate a payment across multiple debts | Separate allocations reference each relevant Debt Account without duplicating the source cash movement |
| DM-05 | Payment exists but principal reduction is unknown | Outstanding Debt is not reduced by assuming payment equals principal |
| DM-06 | Due-date or payment evidence is missing | Arrears is not fabricated; evidence is marked insufficient where relevant |
| DM-07 | Close an account | Account is excluded from current commitments and arrears; history remains |
| DM-08 | Reopen a closed account | Explicit user action and current-state validation are required |
| DM-09 | Archive an account | Historical records remain; Outstanding Debt is not silently changed |
| DM-10 | Record PayLater instalments | Instalment, due-date and outstanding-instalment information is retained |
| DM-11 | Calculate DCRI | Only supported Monthly Debt Commitments and Monthly Normalised Recurring Income are used |
| DM-12 | Feature 3 requests a debt mutation | Feature 1 validates and executes; Feature 3 does not directly rewrite source debt records |
| DM-13 | Create an Education Loan, Personal Loan or Credit Card account | Record only identifiable debt and supported commitment/due-date information; do not infer recurring commitments from isolated payments |
| DM-14 | Create an Informal Debt without an agreed due date | Preserve the debt record but do not assert Payment Arrears without due-date evidence |
| DM-15 | Create an Other Debt account | Use user-provided classification and supported obligation details; do not infer unsupported terms |
| DM-16 | Record a debt payment | Link its Payment Allocation to one actual cash movement; do not duplicate the movement |

---

# 23. FUNCTIONAL HARDENING AND CROSS-FEATURE CONTRACTS

## 23.1 Transaction Correction Impact

A transaction correction or deletion is validated by Feature 1 before source persistence. The operation must respect linked-record constraints, including Refund relationships. After successful persistence, dependent calculations are recalculated by their owning features.

| Source change | Feature 1 | Feature 2 | Feature 3 |
|:-------------|:----------|:----------|:----------|
| Expense amount edited | Validate and update source/balance | Recalculate affected budget period | Mark affected evidence/snapshot status |
| Expense date edited | Validate and update source/balance | Recalculate old and new affected periods | Mark affected evidence/snapshot status |
| Expense category edited | Update source and linked Refund category | Apply valid mapping and recalculate | Mark affected evidence/snapshot status |
| Expense deleted | Reject while linked Refunds exist; otherwise validate deletion | Recalculate affected period | Mark source reference as modified/deleted as applicable |
| Refund added/edited/deleted | Enforce original Expense link and cumulative limit | Recalculate receipt-period Net Expenses and utilisation | Update affected evidence status |
| Debt payment/outstanding debt changed | Update owner debt records using supported evidence | No budget change unless a separately valid Expense source event exists | Recalculate relevant debt indicators/goals and mark old evidence status |
| Savings withdrawal | Update source savings/balance | No automatic spending-budget change | Recalculate linked goal/assessment evidence |

## 23.2 Master Financial Event Lifecycle

For a source operation that affects dependent features:

1. User submits an input or action request.
2. The owning feature validates the request and all applicable business rules.
3. The owning feature persists the source record.
4. Only after successful source persistence, dependent recalculation is triggered.
5. Each dependent feature updates its own calculated records/views and processing status.
6. The interface displays the source result separately from dependent processing status.

If source persistence fails, no successful source change is reported. If source persistence succeeds but dependent recalculation fails, the source change is not rolled back; dependent data is marked stale/pending and retried under the agreed processing rules.

## 23.3 Source Status and Processing Status

Source Status and Processing Status are separate status groups under SW-34.

- Source Status describes the state of the authoritative source record.
- Processing Status describes whether dependent calculation/processing has completed.
- A current source may coexist with pending or failed dependent processing.
- A source modification/deletion may invalidate the currentness of an existing Feature 3 snapshot without rewriting the snapshot's captured values.

Exact enum representation and persistence are technical-design items.

---

# 24. SCOPE ENHANCEMENTS — QUICK-ADD AND SUBSCRIPTION RADAR

## 24.1 Natural Language Quick-Add Acceptance Criteria

| ID | Scenario | Expected result |
|:---|:---------|:----------------|
| QA-01 | User enters a valid simple Expense description and amount | Show an EXPENSE preview with parsed amount and available category/description |
| QA-02 | User enters a valid Income description and amount | Show an INCOME preview with parsed amount and available category/description |
| QA-03 | User edits a parsed field | Preview reflects the user's correction before confirmation |
| QA-04 | Required information is ambiguous or missing | Ask for clarification; do not save a transaction |
| QA-05 | User cancels the preview | No transaction is created |
| QA-06 | User confirms a valid preview | Run standard backend validation and save exactly one transaction |
| QA-07 | Confirmed transaction is saved | Normal balance updates and dependent recalculation rules apply |
| QA-08 | User enters a savings transfer/withdrawal/debt payment phrase | Do not misclassify it as INCOME or EXPENSE; route to the relevant standard function or ask the user to use it |

## 24.2 Subscription & Fee Radar Acceptance Criteria

| ID | Scenario | Expected result |
|:---|:---------|:----------------|
| SR-01 | User creates a subscription with required valid fields | Save one uniquely identified subscription record |
| SR-02 | Renewal/trial date approaches | Show a reminder according to configured lead time |
| SR-03 | Subscription is Paused or Cancelled | Do not issue future renewal reminders while in that state |
| SR-04 | User records the actual subscription payment | Save one ordinary Expense transaction; do not create a second Expense from the subscription record |
| SR-05 | Subscription amount or renewal date changes | Update the subscription record and future reminder schedule; do not rewrite historical transactions |
| SR-06 | No reliable usage data exists | Do not label the subscription unused or rarely used |
| SR-07 | Student discount/waiver evidence is absent | Do not claim eligibility or a guaranteed saving |
| SR-08 | Reminder is displayed | Do not cancel, pay or otherwise execute a provider-side action |

## 24.3 Cross-Feature Integration Boundary

- Feature 1 owns Subscription records, renewal dates, status and actual transaction records.
- Feature 2 continues to calculate budgets from actual Expense transactions. A planned subscription renewal is not an actual Expense and must not be counted as one.
- Feature 3 may use confirmed upcoming recurring commitments as contextual input to Financial Runway and affordability assessments. It must distinguish expected commitments from actual recorded transactions.
- Subscription records must not be double-counted with the actual Expense when the payment is recorded.
- Exact data-transfer methods, scheduling implementation, notification mechanism and TXT schemas are technical-design items.

# End of Document
