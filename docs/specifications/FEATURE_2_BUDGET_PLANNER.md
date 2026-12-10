# FEATURE 2 — BUDGET PLANNER

- **Document:** `FEATURE_2_BUDGET_PLANNER.md`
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
| Feature | Feature 2 — Budget Planner |
| Version | 1.0 |
| Document Type | Functional Specification |
| Primary Users | Students |
| Backend | Java |
| Data Persistence | TXT files |
| Integration | Feature 1 — Financial Tracker |
| Currency | MYR |
| Document Status | APPROVED |
| Usage Readiness | Approved for operational use and implementation reference |
| Approval Scope | Functional specification only |

### Version 1.0 Change Summary

This version consolidates the 81 consultation decisions and subsequent consistency audits.

Key clarifications:

1. Income Allocation, Monthly Budget and Actual Expenses are separate financial concepts.
2. Carry Forward applies only to unfulfilled Income Allocation Targets, not unused spending budgets.
3. Per-Income Fixed Allocation is capped at the remaining Monthly Allocation Target before Additional Allocation rules apply.
4. `Over-Allocated` and `Over Budget` are different conditions.
5. Settings Revision History and Allocation History are separate records.
6. Category Mapping preserves the distinction between current and historical mapping.
7. Budget Exceed Warning and Budget Threshold Alert have different purposes and timings.
8. Transaction Date and transaction creation time must be distinguished.
9. Related revision changes must support atomic Undo.
10. Technical implementation decisions remain deferred where they have not been established.



## 1.1 Purpose

Budget Planner helps users plan how their income should be allocated and establish spending budgets for different financial categories.

The feature provides a structured way to:

- Plan the allocation of received income.
- Establish monthly spending budgets.
- Monitor actual expenses against spending budgets.
- Identify budget shortfalls and overspending.
- Manage category priorities.
- Carry forward unfulfilled Income Allocation Targets.
- Receive notifications about budget utilisation.
- Review and manage changes to financial plans.

Budget Planner supports financial awareness and decision-making. It does not execute actual transfers of money.

## 1.2 Core Financial Concepts

The system distinguishes three separate dimensions:

| Concept | Meaning | Data Source |
|:--------|:--------|:------------|
| Income Allocation | Planned distribution of eligible income | Budget Planner |
| Monthly Budget | Planned spending limit for a category | Budget Planner |
| Actual Expenses | Money actually spent by the user | Financial Tracker |

These concepts are integrated but must not be treated as interchangeable.

Example:

| Financial Measure | Amount |
|:------------------|-------:|
| Income Allocation Target — Food | RM250 |
| Actual Planned Allocation — Food | RM200 |
| Monthly Spending Budget — Food | RM300 |
| Net Expenses — Food | RM120 |

Interpretation:

- The Income Allocation Target has an unfulfilled amount of RM50.
- The Monthly Spending Budget has RM180 remaining.
- Budget Utilisation is 40%.

The unfulfilled Income Allocation Target does not represent debt or money owed.

## 1.3 Scope

Budget Planner consists of:

1. Income Allocation.
2. Monthly Budget Management.
3. Budget Category Management.
4. Category Mapping.
5. Budget Utilisation.
6. Budget Monitoring and Alerts.
7. Priority Ranking.
8. Revision History.

## 1.4 Out of Scope

Budget Planner does not perform:

- Actual bank transfers.
- Actual savings deposits or withdrawals.
- Modification of Financial Tracker transactions.
- Bank or e-wallet integration.
- Automatic creation of financial transactions to represent planned allocations.
- Automatic conversion of unfulfilled allocation targets into debt.

Actual financial movements remain under Feature 1 — Financial Tracker.

# 2. Scope and Functional Components

| Component | Main Responsibility |
|:----------|:--------------------|
| Income Allocation | Plan how eligible income should be allocated |
| Monthly Budget | Establish spending targets for calendar months |
| Category Management | Manage Parent and Child Budget Categories |
| Category Mapping | Connect Financial Tracker categories to Budget Categories |
| Budget Utilisation | Compare Net Expenses against Monthly Budgets |
| Budget Alerts | Notify users about relevant budget thresholds |
| Priority Ranking | Establish the relative priority of Child Categories |
| Revision History | Record and manage changes to budget plans |

## 2.1 Integration Principle

Financial Tracker is the source of actual transaction data.

Budget Planner uses that information to calculate spending performance but does not alter the original transactions.

# 3. Income Allocation Overview

## 3.1 Purpose

Income Allocation provides a planning mechanism for distributing eligible income across Budget Categories.

It helps users determine how much of their received income should be assigned to different financial priorities.

## 3.2 Allocation Methods

The system supports:

- Fixed Amount Allocation.
- Percentage-Based Allocation.

Each allocation plan uses one method at a time.

A plan cannot combine Fixed Amount and Percentage-Based Allocation within the same active plan.

## 3.3 Allocation Periods

The system supports:

- Monthly Allocation.
- Per-Income Allocation.

Monthly Allocation is the main framework.

Per-Income Allocation determines how an individual eligible income receipt contributes towards the relevant monthly allocation targets.

The exact implementation of the allocation algorithm must follow the rules in Sections 5 and 6.

## 3.4 Planning Only

Income Allocation is strictly a planning function.

It does not:

- Transfer money between accounts.
- Change Available Balance.
- Increase Actual Savings.
- Create deposits in Financial Tracker.
- Execute a bank transaction.

Actual financial movements must be recorded separately in Feature 1.

# 4. Eligible Income

## 4.1 Eligible Income Definition

Only Regular Income is eligible for Income Allocation.

Eligible examples include:

- Allowance.
- Scholarship.
- Part-time Job.
- Freelance Income.
- Business Income.
- Gift.
- Other Regular Income.

## 4.2 Excluded Income

| Income Type | Eligible? | Reason |
|:------------|:----------|:-------|
| Regular Income | Yes | Represents eligible income received |
| Refund | No | Reversal or recovery of a previous expense |
| Savings Interest | No | Financial return from existing savings |

## 4.3 Income Availability Constraint

Income Allocation must not exceed actual eligible income available for allocation.

The system must not allocate income that has not been received.

Unfulfilled allocation targets remain planning targets. They are not actual money, debt or liabilities.

# 5. Income Allocation Structure

## 5.1 Category Structure

Income Allocation supports:

- System-Defined Categories.
- Custom Categories.

Users may create and manage custom allocation categories.

The category structure follows the Budget Category hierarchy described in Section 11.

## 5.2 Allocation Plan

Each plan has:

- An allocation period.
- An allocation method.
- Allocation targets.
- Category priorities where applicable.
- Allocation history.
- Revision history.

## 5.3 Method Consistency

A plan must use either:

1. Fixed Amount Allocation; or
2. Percentage-Based Allocation.

The user may change the method, but the new method applies only to future eligible income received after the change, except that a change between Fixed Amount and Percentage-Based Allocation takes effect from the next month.

# 6. Income Allocation Methods

## 6.1 Fixed Amount Allocation

Fixed Amount Allocation supports two approaches:

- Monthly Target-Based Fixed Allocation.
- Per-Income Fixed Amount Allocation.

These are available Fixed Amount approaches. The plan must not mix Fixed Amount and Percentage-Based Allocation.

### Monthly Target-Based Fixed Allocation

The user specifies a monthly allocation target for each relevant category.

The system tracks the amount already allocated and the remaining target.

### Per-Income Fixed Amount Allocation

The user specifies a fixed amount to allocate from each eligible income receipt.

The normal allocation is limited by the remaining Monthly Allocation Target.

If the specified amount exceeds the remaining target, the excess is handled through Additional Allocation rules in Section 7.

### Insufficient Eligible Income

If the available eligible income is insufficient to satisfy the intended allocation, the system asks the user whether to:

- Allocate the available amount.
- Retain the remaining target.
- Modify the allocation amount.

The system must not allocate more money than the eligible income available.

## 6.2 Percentage-Based Allocation

The user specifies a percentage for each allocation category.

The total allocation percentage must not exceed 100%.

$$\sum_{i=1}^{n}p_i\leq100\%$$

The remaining percentage, if any, represents Unallocated Income.

### Calculation Basis

Percentage-Based Allocation uses actual eligible income received during the month.

For an eligible income receipt:

$$PA_i=EI_i\times\frac{p_i}{100}$$

Where:

- $PA_i$ = Planned Allocation for the relevant category.
- $EI_i$ = Eligible Income received.
- $p_i$ = Allocation percentage.

This formula describes the percentage calculation. The final allocation behaviour must also respect Monthly Target fulfilment and Additional Allocation rules.

### Incremental Allocation

When new eligible income arrives:

- Calculate additional allocation using the new income.
- Do not recalculate previous allocations using the new total monthly income.
- Preserve previous allocation records.

### Allocation Rate Changes

If the user changes a percentage rate during the month:

- The new rate applies only to subsequent eligible income.
- Previous allocations remain unchanged.
- Undoing the rate change restores the previous rate for future income.
- Previously recorded allocations are not recalculated.

## 6.3 Fixed Amount Changes

If a Fixed Amount setting changes during the month:

- The new amount applies only to subsequent eligible income.
- Previous allocations remain unchanged.
- Undoing the change restores the previous setting for future income.
- Previously recorded allocations are not recalculated.

## 6.4 Allocation Method Changes

A change between Fixed Amount and Percentage-Based Allocation applies from the next month.

The current month's active method remains unchanged.

# 7. Additional Allocation

## 7.1 Purpose

Additional Allocation handles eligible income that remains after normal allocation targets have been fulfilled or when a normal allocation exceeds the remaining target.

## 7.2 When Additional Allocation Applies

Additional Allocation may be required when:

- All relevant Monthly Allocation Targets have been fulfilled.
- A Per-Income Fixed Amount exceeds the remaining Monthly Allocation Target.
- Additional eligible income remains available for allocation.

## 7.3 Destination

The user may choose to allocate additional income to:

- An existing Custom Category.
- A new Custom Category.
- An existing eligible allocation category where permitted by the plan.
- Unallocated Income.

## 7.4 Split Allocation

Users may divide Additional Allocation among multiple destinations.

The system must preserve the total amount available for Additional Allocation.

## 7.5 User Decision

The system asks the user how to handle the additional amount.

If the user declines further allocation, the amount remains Unallocated Income.

The system must not automatically distribute additional income without following the agreed user-decision rules.

## 7.6 Additional Allocation Beyond Category Target

When a category's target has already been fulfilled, the user chooses whether to:

1. Exceed the existing target.
2. Increase the target.
3. Record the amount as a separate Additional Allocation.

The selected action must be recorded.

Changes to targets and allocations arising from one user action must be handled atomically.

## 7.7 Unallocated Income Management

Unallocated Income supports:

- Manual allocation.
- System-suggested allocation.

Suggested allocation considers:

- Budget shortfall.
- User-defined category priority.

The system may recommend an allocation, but the user retains the decision.

# 8. Monthly Budget Overview

## 8.1 Purpose

Monthly Budget establishes spending targets for Budget Categories.

It allows users to compare planned spending against actual Net Expenses.

## 8.2 Budget Period

The system uses the calendar month.

Each monthly budget period starts on the first day of the month and ends on the last day of the month.

## 8.3 Relationship with Income Allocation

Monthly Budget and Income Allocation are separate but integrated systems.

Income Allocation may inform the budget planning process, but it does not automatically determine or equal the Monthly Category Budget.

## 8.4 Automatic Generation and User Control

The system automatically generates an editable Monthly Budget plan using available budgeting information and the user's existing financial plan.

The exact method for generating initial suggested values is deferred to Technical Design.

Users retain control over the resulting budget values.

# 9. Monthly Budget Generation and Renewal

## 9.1 Monthly Renewal

At the beginning of a new calendar month, the system asks the user to choose between:

- Reusing the previous monthly plan.
- Creating a new monthly plan.

## 9.2 Reusing Previous Plan

When the user chooses to reuse the previous plan:

- Previous category values are used as the starting point.
- The plan remains editable.
- The new month receives its own budget plan.
- Previous monthly records remain unchanged.

## 9.3 Creating a New Plan

When the user chooses to create a new plan:

- The user establishes new category budgets.
- The system retains relevant category and mapping information.
- Previous monthly records remain available.

## 9.4 Calendar Month Separation

Each month must maintain its own Monthly Budget and utilisation records.

Unused spending budget does not automatically carry forward.

# 10. Carry Forward Management

## 10.1 Purpose

Carry Forward manages unfulfilled Income Allocation Targets.

It does not apply to unused Monthly Spending Budgets.

## 10.2 User Choice

At the end of a month, the user chooses the Carry Forward treatment for each relevant category:

- Carry Forward the full unfulfilled amount.
- Carry Forward a partial amount.
- Reset the unfulfilled amount.

## 10.3 Category-Level Decisions

Carry Forward decisions are made separately for each category.

The user may choose different treatments for different categories.

## 10.4 Carry Forward Priority

Carry Forward must be fulfilled before the new month's Monthly Allocation Target.

The order is:

1. Existing Carry Forward.
2. Current month's new Monthly Allocation Target.

## 10.5 Repeated Carry Forward

Unfulfilled Carry Forward may be carried forward repeatedly if the user chooses.

There is no predetermined maximum number of months.

## 10.6 Carry Forward and New Allocation

Carry Forward and new Monthly Allocation Targets are tracked separately.

The system must preserve the distinction between:

- Previous unfulfilled targets.
- Current month's new targets.
- Actual allocations recorded during the month.

## 10.7 No Eligible Income

If no eligible income is received during a month:

- The Monthly Allocation Target remains.
- Actual Allocation may remain zero.
- The unfulfilled target is not converted into debt.
- The user may choose Carry Forward according to the normal rules.

## 10.8 Carry Forward Financial Meaning

Carry Forward is a planning value only.

It does not represent:

- A loan.
- A liability.
- Actual available cash.
- A completed financial transfer.

# 11. Category Structure and Management

## 11.1 Hierarchical Structure

Budget Categories use a two-level hierarchy:

- Parent Category.
- Child Category.

A Parent Category must contain at least one Child Category.

A third hierarchy level is not supported.

## 11.2 Parent Budget Calculation

Parent Budget is automatically derived from its Child Budgets.

$$PB=\sum_{i=1}^{n}CB_i$$

Where:

- $PB$ = Parent Budget.
- $CB_i$ = Budget of each relevant Child Category.

Users change Child Budgets rather than directly editing Parent Budget.

Parent Budget must not be counted again alongside its Child Budgets.

## 11.3 Category Creation

Users may create custom Budget Categories.

Custom categories support:

- Custom category names.
- Budget targets.
- Transaction Category mapping.
- Activation and deactivation.
- Editing.
- Reactivation.

## 11.4 Category Deactivation

Categories are archived or deactivated rather than permanently deleted when they have relevant history.

Historical transactions and mappings must remain available.

## 11.5 Child Category Deactivation

When a Child Category is deactivated:

- It is no longer available for new budget planning.
- Historical information remains.
- Existing historical allocations and transactions remain accessible.

## 11.6 Parent Category Activation

A Parent Category must have at least one active Child Category.

If the last active Child Category is deactivated, the Parent Category is automatically deactivated.

## 11.7 Reactivation

When a Parent Category is reactivated, the user is asked which Child Categories should be active.

A Parent Category cannot remain active without at least one active Child Category.

Reactivating a category does not automatically modify historical transactions or historical allocation records.

## 11.8 Category Priority

New and reactivated categories require a user decision about their ranking position.

See Section 16.

# 12. Zero Spending Budget and Unbudgeted Categories

## 12.1 Zero Spending Budget

Zero Spending Budget means the user deliberately sets a category's spending budget to RM0.

It represents an intentional decision not to allocate a spending budget to that category.

When spending occurs:

- The system identifies the spending.
- The system displays the amount.
- A Zero Spending Budget alert may be triggered.
- Budget Utilisation is not calculated using ordinary percentage division.

A division-by-zero result must never be displayed.

## 12.2 Unbudgeted Category

Unbudgeted means that no spending budget has been assigned to the category.

It is not equivalent to a RM0 budget.

Unbudgeted Expenses:

- Are displayed separately.
- Are not automatically included in Parent Budget.
- Do not generate ordinary Budget Alerts.
- May be assigned a budget later.

## 12.3 Distinction

| Condition | Meaning | Alert |
|:----------|:--------|:------|
| Zero Spending Budget | Explicit budget of RM0 | Yes, when spending occurs |
| Unbudgeted | No budget assigned | No |

The backend must represent these states distinctly. An absent budget must not be interpreted as a numeric zero budget.

# 13. Transaction Category Mapping

## 13.1 Purpose

Category Mapping connects Transaction Categories from Financial Tracker to Budget Categories in Budget Planner.

## 13.2 Mapping Rules

The system supports One-to-Many Mapping:

- One Budget Category may receive multiple Transaction Categories.
- One Transaction Category may map to only one active Budget Category at a time.

This prevents duplicate counting.

## 13.3 Example

| Transaction Category | Budget Category |
|:---------------------|:----------------|
| Food & Beverages | Living Expenses |
| Accommodation | Living Expenses |
| Utilities | Living Expenses |
| Transportation | Transport |

The Budget Category total is calculated from its mapped Transaction Categories.

## 13.4 Unmapped Categories

Unmapped Transaction Categories are classified as Unassigned Expenses.

They remain in Financial Tracker but are excluded from mapped Budget Category totals.

Users may map them later.

## 13.5 Mapping Changes

When a mapping changes, the system asks whether the change should apply to:

1. Future Transactions Only.
2. All Historical Transactions.

The system displays the potential impact before confirmation.

## 13.6 Future Transactions Only

When selected:

- Existing historical records retain their previous mapping.
- The new mapping applies to future transactions.
- Historical Budget Utilisation remains based on the previous mapping.

## 13.7 All Historical Transactions

When selected:

- Historical budget calculations are recalculated using the new mapping.
- Financial Tracker transactions remain unchanged.
- Historical transaction records are not rewritten.

## 13.8 Refund Mapping

Refunds follow the category of their original Expense.

The relationship is maintained through the original Expense reference.

A Refund must not be treated as an independent category assignment unrelated to its original Expense.

## 13.9 Mapping History

The implementation must support the distinction between current mapping and historical mapping.

The exact mapping-history storage structure is deferred to Technical Design.

## 13.10 Inactive Mapping

When a category has no active Budget Category mapping:

- New transactions are treated as Unassigned Expenses for Budget Planner purposes.
- Historical mapping information is preserved.
- Financial Tracker transaction categories are not changed.

# 14. Budget Utilisation

## 14.1 Purpose

Budget Utilisation measures how much of a Monthly Category Budget has been used based on Net Expenses.

## 14.2 Gross Expenses

Gross Expenses represent the total Expense transactions within the relevant period.

$$GE=\sum Expense$$

## 14.3 Refunds

Refunds are counted in the period in which the money is actually received.

They are not automatically moved back to the original Expense month.

## 14.4 Net Expenses

$$NE=\max(0,GE-R)$$

Where:

- $NE$ = Net Expenses.
- $GE$ = Gross Expenses.
- $R$ = Refunds received in the selected period.

## 14.5 Budget Utilisation

For a Monthly Budget greater than zero:

$$BU=\frac{NE}{MB}\times100\%$$

Where:

- $BU$ = Budget Utilisation.
- $NE$ = Net Expenses.
- $MB$ = Monthly Budget.

## 14.6 Remaining Budget

$$RB=MB-NE$$

A negative result represents the amount by which Net Expenses exceed the Monthly Budget.

## 14.7 Budget Excess

$$BE=\max(0,NE-MB)$$

## 14.8 Refund Exceeding Gross Expenses

If Refunds exceed Gross Expenses:

- Net Expenses are RM0.
- Excess Refund is displayed separately.
- Budget Utilisation is 0% where a positive budget exists.
- Excess Refund is not carried forward as a future budget credit.

$$R_{excess}=\max(0,R-GE)$$

## 14.9 Zero Spending Budget

If Monthly Budget is RM0:

- Do not calculate ordinary Budget Utilisation.
- Display the relevant spending amount and special status.
- Use the Zero Spending Budget alert rules.

## 14.10 Unbudgeted Expenses

Unbudgeted Expenses are displayed separately and are not automatically included in mapped Parent Budget calculations.

## 14.11 Refund Timing Example

| Month | Gross Expenses | Refunds Received |
|:------|---------------:|-----------------:|
| January | RM300 | RM0 |
| February | RM100 | RM0 |
| March | RM50 | RM200 |

For March:

$$NE=\max(0,50-200)=0$$

Excess Refund:

$$R_{excess}=200-50=RM150$$

The March Budget Utilisation is based on March's recorded Gross Expenses and Refunds.

The report should display Refunds separately to help users interpret unusually low utilisation.

# 15. Budget Monitoring and Alerts

## 15.1 Purpose

Budget Monitoring informs users when their spending approaches or exceeds a budget threshold.

## 15.2 Default Thresholds

The default thresholds are:

- 50%.
- 75%.
- 90%.
- 100%.
- Above 100%.

Users may customise thresholds by:

- Adding thresholds.
- Editing thresholds.
- Removing thresholds.
- Disabling thresholds.

## 15.3 Alert Scope

Alerts apply to Child Categories only.

Parent Categories display summaries and do not independently generate alerts.

## 15.4 Alert Trigger

Budget Alerts are triggered by eligible new transactions.

Historical edits, deletions and mapping changes may update calculations but do not trigger new alerts.

## 15.5 Alert Frequency

A notification is sent once per threshold crossing during the relevant calendar month.

If utilisation decreases and later increases again, an already-triggered threshold does not send another notification in the same month.

## 15.6 Multiple Thresholds Crossed

If one new transaction crosses multiple thresholds:

- Send one notification for the highest threshold crossed.
- Mark all crossed thresholds as triggered.

## 15.7 Monthly Reset

Threshold-triggered status resets at the beginning of each calendar month.

## 15.8 Refund Behaviour

Refunds update Budget Utilisation but do not reactivate already-triggered thresholds.

A Refund does not cause repeated notifications when utilisation subsequently rises again.

## 15.9 Disabled Alerts

When an alert is disabled for a category:

- Monitoring continues.
- Threshold status continues to be tracked.
- Notifications are not sent.
- Reactivation does not send delayed notifications.
- Future untriggered thresholds may still generate notifications.

## 15.10 Zero Spending Budget Alerts

Zero Spending Budget categories have a special alert when spending occurs.

No ordinary utilisation percentage is calculated.

## 15.11 Unbudgeted Categories

Unbudgeted Categories do not generate Budget Alerts.

## 15.12 Historical Transactions

A transaction entered today with a historical financial date updates the relevant historical budget calculations.

It does not trigger the current month's Budget Alert.

The implementation must distinguish:

- Transaction Date.
- Transaction Creation Time.

## 15.13 Budget Exceed Warning

Budget Exceed Warning is separate from Budget Threshold Alert.

Before recording a new Expense that would exceed a category's budget:

1. The system evaluates the projected result.
2. The system displays the potential excess.
3. The user chooses to confirm or cancel.
4. If confirmed, Financial Tracker records the transaction.
5. If cancelled, no transaction is recorded.

## 15.14 Budget Exceed Warning vs Budget Threshold Alert

| Feature | Budget Exceed Warning | Budget Threshold Alert |
|:--------|:----------------------|:-----------------------|
| Purpose | Obtain confirmation before recording an Expense | Notify user of budget utilisation |
| Timing | Before transaction is saved | After transaction is successfully recorded |
| User Action | Confirm or Cancel | Informational response |
| Main Scope | Potential budget excess | Threshold crossing |

The two functions may share backend calculation logic but must retain distinct behaviours.

The interface should avoid presenting duplicate or confusing notifications for the same transaction.

# 16. Priority Ranking

## 16.1 Purpose

Priority Ranking helps determine the relative importance of Child Budget Categories when the system suggests additional allocation.

## 16.2 Ranking Scope

Ranking applies to Child Categories only.

Parent Categories do not receive independent ranking positions.

## 16.3 Global Ranking

Ranking is global across Parent Categories.

Example:

| Rank | Child Category | Parent Category |
|-----:|:---------------|:----------------|
| 1 | Food | Living Expenses |
| 2 | Transportation | Living Expenses |
| 3 | Education | Personal Development |
| 4 | Entertainment | Lifestyle |
| 5 | Shopping | Lifestyle |

## 16.4 Ranking Management

The system may adjust rankings automatically.

Users may manually reorder categories.

New categories and reactivated categories require a user decision about their ranking position.

## 16.5 Priority and Budget Shortfall

Suggested allocation considers:

- User-defined Priority Ranking.
- Budget Shortfall.

The agreed approach is Balanced Consideration.

The exact weighting algorithm is deferred to Technical Design.

## 16.6 Categories Without Budget Shortfall

If categories have no relevant Budget Shortfall, the system asks the user how to proceed.

It must not silently allocate additional income without following the agreed user-decision rules.

# 17. Revision History

## 17.1 Purpose

Revision History records changes to Budget Planner settings and plans.

## 17.2 Full Revision History

The system maintains a full history of revisions.

Previous revisions must not be silently overwritten or deleted through ordinary editing.

## 17.3 Undo and Revert

Users may Undo or Revert changes.

A Revert operation creates a new revision.

The original revision history remains available.

## 17.4 Selective Revert

Users may select specific changes to revert.

However, changes that belong to one linked user action must be reverted together as one atomic operation.

## 17.5 Atomic Revision Changes

If one user action modifies multiple related values:

- All related changes must be committed together.
- If one part fails, the entire operation must be rolled back.
- The system must not leave partially updated settings.

## 17.6 Settings Revision History

Settings Revision History records changes such as:

- Allocation method.
- Allocation rate.
- Allocation target.
- Monthly Budget.
- Category settings.
- Category mapping.
- Priority ranking.
- Alert settings.

## 17.7 Allocation History

Allocation History records allocations that have already been generated.

It is separate from Settings Revision History.

## 17.8 Undo Does Not Recalculate Previous Allocations

If a user changes an allocation rate and later reverts that change:

- The previous setting is restored for future income.
- Previously recorded allocations remain unchanged.
- Existing Allocation History is not automatically recalculated.

This preserves the integrity of recorded allocation results.

# 18. Financial Tracker Integration

## 18.1 Integration Principle

Financial Tracker is the authoritative source for actual financial transactions.

Budget Planner uses its data for financial planning and monitoring.

## 18.2 Data Flow

### Financial Tracker Responsibilities

- Record Income.
- Record Expenses.
- Record Refunds.
- Record Savings Interest.
- Maintain transaction history.
- Validate actual financial transactions.
- Persist financial records.

### Budget Planner Responsibilities

- Plan Income Allocation.
- Generate Monthly Budgets.
- Manage Budget Categories.
- Map Transaction Categories.
- Calculate Budget Utilisation.
- Monitor spending thresholds.
- Manage allocation priorities.
- Maintain budget plan revisions.

## 18.3 Integration Rules

1. Budget Planner reads actual transactions from Financial Tracker.
2. Budget Planner does not rewrite Financial Tracker transactions.
3. Income Allocation does not execute financial transfers.
4. Refunds follow their original Expense relationship.
5. Category Mapping changes affect Budget Planner calculations, not original transaction data.
6. Monthly Budget changes do not modify actual expenses.
7. Budget Alerts must not be treated as transaction records.

## 18.4 Circular Dependency Prevention

Financial Tracker must not depend on Budget Planner to determine whether an actual financial transaction exists.

The correct relationship is:

- Financial Tracker records actual financial activity.
- Budget Planner reads that activity.
- Budget Planner may provide a warning before a new Expense is recorded.
- Financial Tracker remains responsible for recording the actual transaction.

# 19. Core Business Rules

| ID | Business Rule |
|:---|:--------------|
| BR-01 | Income Allocation is planning only. |
| BR-02 | Only Regular Income is eligible for Income Allocation. |
| BR-03 | Refunds and Savings Interest are excluded from Eligible Income. |
| BR-04 | Allocation cannot exceed actual eligible income available. |
| BR-05 | Income Allocation and Monthly Budget are separate financial concepts. |
| BR-06 | Carry Forward applies only to unfulfilled Income Allocation Targets. |
| BR-07 | Carry Forward is fulfilled before the new Monthly Allocation Target. |
| BR-08 | Unfulfilled targets are not debt or actual cash. |
| BR-09 | Monthly Budget uses calendar months. |
| BR-10 | Monthly Budget is automatically generated but editable. |
| BR-11 | Monthly Budget does not automatically equal Income Allocation. |
| BR-12 | Budget Utilisation uses Net Expenses. |
| BR-13 | Refunds are recognised in the period received. |
| BR-14 | Excess Refund is displayed separately. |
| BR-15 | Zero Spending Budget and Unbudgeted are distinct states. |
| BR-16 | Parent Budget is derived from Child Budgets. |
| BR-17 | Parent and Child totals must not be double-counted. |
| BR-18 | One Transaction Category maps to at most one active Budget Category. |
| BR-19 | Multiple Transaction Categories may map to one Budget Category. |
| BR-20 | Unmapped expenses are displayed as Unassigned Expenses. |
| BR-21 | Mapping changes must follow the user's historical or future-only choice. |
| BR-22 | Historical mapping changes do not alter Financial Tracker transactions. |
| BR-23 | Alerts apply to Child Categories only. |
| BR-24 | Parent Categories display summaries only. |
| BR-25 | Historical edits and deletions do not trigger new alerts. |
| BR-26 | Refunds update utilisation but do not reactivate triggered alerts. |
| BR-27 | Disabled alerts continue monitoring without notifications. |
| BR-28 | Budget Exceed Warning and Budget Threshold Alert are distinct. |
| BR-29 | Settings Revision History and Allocation History are separate. |
| BR-30 | Revert creates a new revision. |
| BR-31 | Related changes in one user action must be atomic. |
| BR-32 | Undoing a setting does not automatically recalculate previous allocations. |
| BR-33 | Actual financial movements remain under Financial Tracker. |

# 20. Key Financial Formulas

## 20.1 Percentage-Based Allocation

$$PA_i=EI_i\times\frac{p_i}{100}$$

Subject to:

$$\sum_{i=1}^{n}p_i\leq100\%$$

## 20.2 Parent Budget

$$PB=\sum_{i=1}^{n}CB_i$$

## 20.3 Net Expenses

$$NE=\max(0,GE-R)$$

## 20.4 Budget Utilisation

For $MB>0$:

$$BU=\frac{NE}{MB}\times100\%$$

## 20.5 Remaining Budget

$$RB=MB-NE$$

## 20.6 Budget Excess

$$BE=\max(0,NE-MB)$$

## 20.7 Excess Refund

$$R_{excess}=\max(0,R-GE)$$

## 20.8 Over-Allocated Amount

$$OA=\max(0,A-T)$$

Where:

- $A$ = Actual Planned Allocation.
- $T$ = Income Allocation Target.

## 20.9 Important Formula Distinctions

| Measure | Compares | Meaning |
|:--------|:---------|:--------|
| Over-Allocated | Actual Planned Allocation vs Income Allocation Target | Planned allocation exceeds its target |
| Over Budget | Net Expenses vs Monthly Budget | Actual net spending exceeds budget |

These conditions must not be treated as equivalent.

# 21. Functional Acceptance Criteria — Income Allocation

| ID | Test Scenario | Expected Result |
|:---|:--------------|:----------------|
| IA-01 | Regular Income is received | Allocation follows the active plan |
| IA-02 | Refund is received | Refund is excluded from Eligible Income |
| IA-03 | Savings Interest is received | Interest is excluded from Eligible Income |
| IA-04 | Total percentage exceeds 100% | Configuration is rejected |
| IA-05 | Total percentage is below 100% | Remaining amount stays as Unallocated Income |
| IA-06 | New eligible income arrives | Additional allocation uses the new income only |
| IA-07 | Allocation Targets are fulfilled | Additional Allocation rules apply |
| IA-08 | Per-Income Fixed Amount exceeds remaining target | Normal allocation is capped at the remaining target |
| IA-09 | Eligible income is insufficient | User is asked how to proceed |
| IA-10 | Monthly Allocation Target is unfulfilled | User chooses Carry Forward |
| IA-11 | Allocation Method changes during a month | New method applies from the next month |
| IA-12 | Percentage rate changes during a month | New rate applies to subsequent eligible income |
| IA-13 | Fixed Amount changes during a month | New amount applies to subsequent eligible income |
| IA-14 | Allocation setting is undone | Previous setting is restored for future income; recorded allocations remain unchanged |
| IA-15 | Additional Allocation is declined | Remaining amount stays as Unallocated Income |
| IA-16 | Additional Allocation is split | Total allocation does not exceed available amount |
| IA-17 | Additional Allocation exceeds category target | User chooses the required treatment |
| IA-18 | Income Allocation is generated | Available Balance and Actual Savings remain unchanged |

# 22. Functional Acceptance Criteria — Carry Forward

| ID | Test Scenario | Expected Result |
|:---|:--------------|:----------------|
| CF-01 | User selects Full Carry Forward | Entire unfulfilled target is carried forward |
| CF-02 | User selects Partial Carry Forward | Only the selected amount is carried forward |
| CF-03 | User selects Reset | Unfulfilled amount is not carried forward |
| CF-04 | Carry Forward exists with a new target | Carry Forward is fulfilled first |
| CF-05 | Carry Forward is not fully fulfilled | Remaining amount may be carried forward again |
| CF-06 | Carry Forward repeats across several months | System preserves the remaining amount |
| CF-07 | Monthly Spending Budget is unused | Unused spending budget is not carried forward |
| CF-08 | No Eligible Income is received | Target remains; no debt or cash is created |
| CF-09 | Different categories have different Carry Forward decisions | Each category follows its own user decision |

# 23. Functional Acceptance Criteria — Category Management

| ID | Test Scenario | Expected Result |
|:---|:--------------|:----------------|
| CAT-01 | Parent Category has no Child Category | Creation or activation is rejected |
| CAT-02 | Child Budget changes | Parent Budget is recalculated |
| CAT-03 | Parent and Child totals are displayed | No double-counting occurs |
| CAT-04 | Child Category is deactivated | Historical data remains |
| CAT-05 | Last active Child Category is deactivated | Parent Category is automatically deactivated |
| CAT-06 | Parent Category is reactivated | User selects Child Categories to activate |
| CAT-07 | Child Category is reactivated | Previous history remains unchanged |
| CAT-08 | Zero Spending Budget receives an Expense | Special Zero Budget handling applies |
| CAT-09 | Unbudgeted Category receives an Expense | Expense is displayed as Unbudgeted |
| CAT-10 | Category with history is deactivated | Historical transactions and mappings remain accessible |
| CAT-11 | New transaction has no active mapping | It is treated as Unassigned Expenses |

# 24. Functional Acceptance Criteria — Category Mapping

| ID | Test Scenario | Expected Result |
|:---|:--------------|:----------------|
| CM-01 | Multiple Transaction Categories map to one Budget Category | Expenses are aggregated |
| CM-02 | One Transaction Category maps to two active Budget Categories | Operation is rejected |
| CM-03 | Transaction Category is unmapped | Expense appears as Unassigned |
| CM-04 | Mapping changes for future transactions only | Historical mapping remains unchanged |
| CM-05 | Mapping changes for all historical transactions | Historical budget calculations are updated |
| CM-06 | Mapping changes | Financial Tracker transactions remain unchanged |
| CM-07 | Refund is linked to an original Expense | Refund follows the original Expense category |
| CM-08 | Mapping history is required | Historical mapping can be identified |
| CM-09 | Category mapping becomes inactive | New transactions are treated as Unassigned |

# 25. Functional Acceptance Criteria — Budget Monitoring and Alerts

| ID | Test Scenario | Expected Result |
|:---|:--------------|:----------------|
| BA-01 | Utilisation reaches a configured threshold | Appropriate alert is generated |
| BA-02 | One transaction crosses multiple thresholds | One notification for the highest threshold crossed |
| BA-03 | Multiple thresholds are crossed | All crossed thresholds are marked as triggered |
| BA-04 | Utilisation decreases after Refund | Previously triggered thresholds remain triggered |
| BA-05 | Utilisation rises again in the same month | Previously triggered thresholds do not notify again |
| BA-06 | New calendar month begins | Threshold status resets |
| BA-07 | Parent Category reaches a threshold | Parent displays summary only |
| BA-08 | Child Category reaches a threshold | Child Category alert applies |
| BA-09 | Alert is disabled | Monitoring continues without notification |
| BA-10 | Alert is re-enabled | No delayed notification is sent |
| BA-11 | Zero Spending Budget receives spending | Special alert is generated |
| BA-12 | Unbudgeted Category receives spending | No Budget Alert is generated |
| BA-13 | Historical transaction is edited | Calculations update without a new alert |
| BA-14 | Historical transaction is deleted | Calculations update without a new alert |
| BA-15 | Mapping changes | Calculations update without a new alert |
| BA-16 | New transaction is entered with a historical date | Historical calculations update; current-month alert is not triggered |
| BA-17 | New Expense would exceed budget | Budget Exceed Warning appears before saving |
| BA-18 | User cancels the Expense | No transaction is recorded |
| BA-19 | User confirms the Expense | Financial Tracker records the transaction |
| BA-20 | Transaction is successfully recorded | Applicable Budget Threshold Alert rules are evaluated |

# 26. Functional Acceptance Criteria — Revision History

| ID | Test Scenario | Expected Result |
|:---|:--------------|:----------------|
| RH-01 | User changes a budget setting | New revision is recorded |
| RH-02 | User changes multiple linked settings in one action | Related changes are recorded together |
| RH-03 | User reverts a revision | New revision is created |
| RH-04 | User performs Selective Revert | Only selected independent changes are reverted |
| RH-05 | One action contains related changes | Related changes are reverted atomically |
| RH-06 | One part of Undo fails | Entire Undo operation is rolled back |
| RH-07 | Allocation rate is changed and later undone | Previous rate applies to future income |
| RH-08 | Allocation was already recorded before Undo | Existing Allocation History remains unchanged |
| RH-09 | Settings are reverted | Previous revision history remains available |
| RH-10 | Settings Revision History is viewed | It remains distinguishable from Allocation History |

# 27. Technical Design Deferred Items

The following matters are not final functional decisions. They require technical design and implementation discussion.

| Item | Deferred Technical Decision |
|:-----|:----------------------------|
| Java Class Architecture | Backend class structure and responsibilities |
| TXT Data Schema | File structure and record representation |
| Allocation Algorithm | Detailed implementation of Fixed and Percentage Allocation |
| Priority Ranking Algorithm | Balanced Consideration weighting |
| Category Mapping History | Historical mapping storage and retrieval |
| Revision History Structure | Revision storage and selective revert |
| Atomic Operations | Implementation of rollback and consistency |
| Backend–Frontend Contracts | Request, response and error formats |
| Alert Event Processing | Threshold evaluation and notification processing |
| Date and Time Handling | Transaction Date and Creation Timestamp |
| Error Handling | Exception classes and error response conventions |
| Persistence Recovery | Backup, recovery and corruption handling |

## 27.1 Technical Design Principle

Functional Specification defines what the application must do.

Technical Design defines how the application implements those requirements.

Technical decisions must remain consistent with the functional rules established in this document.

## 27.2 Project-Wide Implementation Constraints

The overall FOP project requires:

- Java backend for all business logic.
- Java arrays rather than Java Collections Framework for storing objects.
- GUI-based frontend.
- TXT-based data persistence.
- Application-specific custom exception classes are recommended when justified by meaningful error conditions; they are not a general mandatory requirement.
- Inheritance is mandatory: implement at least one justified level of inheritance.
- Polymorphism is recommended when meaningful and justified by the application design.
- Backend-authoritative calculations and validation.

These project-wide requirements apply to Budget Planner implementation.

# 28. Financial References

The following references provide supporting financial concepts.

## 28.1 OpenStax — Principles of Accounting

Relevant to:

- Basic accounting concepts.
- Financial position.
- Assets and liabilities.
- Accounting equations.
- Financial record interpretation.

Official resource: https://openstax.org/details/books/principles-financial-accounting

## 28.2 Consumer Financial Protection Bureau (CFPB)

Relevant to:

- Budgeting.
- Spending management.
- Savings planning.
- Financial awareness.

Official resource: https://www.consumerfinance.gov/

## 28.3 IFRS Foundation — IAS 7, Statement of Cash Flows

Relevant to:

- Cash inflows and outflows.
- Cash flow classification.
- Understanding cash movement.

Official resource: https://www.ifrs.org/issued-standards/list-of-standards/ias-7-statement-of-cash-flows/

## 28.4 Reference Limitations

These references support general financial concepts.

The following are application-specific business rules and must not be represented as mandatory IFRS or CFPB formulas:

- Budget Utilisation.
- Carry Forward.
- Priority Ranking.
- Additional Allocation.
- Budget Alert thresholds.
- Over-Allocated Amount.

These rules are designed for Smart Student Budget Tracker.

Bibliographic details and the exact editions or pages consulted must be verified before inclusion in the final academic report.

# Appendix A — Consolidated Financial Terminology

| Term | Definition |
|:-----|:-----------|
| Eligible Income | Regular Income available for Income Allocation |
| Income Allocation | Planned distribution of Eligible Income |
| Allocation Target | Intended allocation amount for a category |
| Actual Planned Allocation | Allocation amount already generated by the planning system |
| Additional Allocation | Allocation beyond normal target fulfilment |
| Unallocated Income | Eligible income not assigned to an allocation category |
| Carry Forward | Unfulfilled Income Allocation Target carried to a subsequent month |
| Monthly Budget | Spending target for a Budget Category |
| Gross Expenses | Total Expense transactions in the selected period |
| Refunds Received | Refund money received in the selected period |
| Net Expenses | Gross Expenses less Refunds, floored at zero |
| Budget Utilisation | Net Expenses divided by a positive Monthly Budget |
| Remaining Budget | Monthly Budget less Net Expenses |
| Budget Excess | Amount by which Net Expenses exceed Monthly Budget |
| Over-Allocated | Actual Planned Allocation exceeds Income Allocation Target |
| Unassigned Expenses | Expenses not mapped to an active Budget Category |
| Zero Spending Budget | Explicit Monthly Budget of RM0 |
| Unbudgeted | Category without an assigned spending budget |
| Parent Category | Higher-level Budget Category |
| Child Category | Budget Category under a Parent Category |
| Priority Ranking | Relative priority assigned to Child Categories |
| Settings Revision History | Record of changes to Budget Planner settings |
| Allocation History | Record of allocations already generated |

# Appendix B — Financial Logic Examples

## B1. Income Allocation vs Monthly Budget

| Measure | Amount |
|:--------|-------:|
| Income Allocation Target | RM250 |
| Actual Planned Allocation | RM200 |
| Monthly Budget | RM300 |
| Net Expenses | RM120 |

Results:

- Unfulfilled Income Allocation Target: RM50.
- Remaining Budget: RM180.
- Budget Utilisation: 40%.

## B2. Over-Allocated

| Measure | Amount |
|:--------|-------:|
| Income Allocation Target | RM300 |
| Actual Planned Allocation | RM400 |
| Over-Allocated Amount | RM100 |

$$OA=\max(0,400-300)=RM100$$

## B3. Over Budget

| Measure | Amount |
|:--------|-------:|
| Monthly Budget | RM300 |
| Net Expenses | RM400 |
| Budget Excess | RM100 |

$$BE=\max(0,400-300)=RM100$$

## B4. Refund Exceeds Gross Expenses

| Measure | Amount |
|:--------|-------:|
| Gross Expenses | RM100 |
| Refunds Received | RM150 |
| Net Expenses | RM0 |
| Excess Refund | RM50 |

## B5. Zero Spending Budget

| Measure | Amount |
|:--------|-------:|
| Monthly Budget | RM0 |
| Net Expenses | RM30 |

Result:

- No ordinary Budget Utilisation percentage.
- Zero Spending Budget status applies.
- Special alert rules apply.

# Appendix C — Specification Status

| Area | Status |
|:-----|:-------|
| Income Allocation | Functional rules established |
| Fixed Amount Allocation | Functional rules established |
| Percentage-Based Allocation | Functional rules established |
| Additional Allocation | Functional rules established |
| Monthly Budget | Functional rules established |
| Carry Forward | Functional rules established |
| Category Hierarchy | Functional rules established |
| Zero Spending Budget | Functional rules established |
| Unbudgeted Categories | Functional rules established |
| Category Mapping | Functional rules established |
| Budget Utilisation | Formulas established |
| Budget Alerts | Functional rules established |
| Priority Ranking | Functional rules established; weighting deferred |
| Revision History | Functional rules established |
| Financial Tracker Integration | Functional boundaries established |
| Acceptance Criteria | Consolidated |
| Java Architecture | Deferred to Technical Design |
| TXT Data Schema | Deferred to Technical Design |
| Backend–Frontend Contracts | Deferred to Integration Design |
| Implementation Testing | Pending |

---

# End of Document

- **Version:** 1.0
- **Status:** Final Functional Specification

This document consolidates the agreed functional decisions for Feature 2 — Budget Planner. Technical implementation details that have not yet been decided remain explicitly deferred.

No technical design, implementation detail or financial behaviour should contradict the confirmed business rules in this specification without an explicit revision to the document.
