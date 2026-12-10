# Feature 1 Account Book and Opening Balance — Design Notes

| Metadata | Details |
|---|---|
| Owner | Amzar — Feature 1 |
| Status | Local implementation notes; shared UI integration pending |
| Source | `FEATURE_1_FINANCIAL_TRACKER.md`, Sections 6 and 7 |

## Implemented backend scope

- `OpeningBalanceService` captures the setup date using the `Asia/Kuala_Lumpur` clock. That date is fixed after setup.
- Initial setup stores Available Balance, Initial Actual Savings, and its Emergency, custom-target and Unallocated allocations. The allocations must sum to Initial Actual Savings.
- Both initial values may be zero. Amounts use `BigDecimal`, two decimal places and `HALF_UP` rounding; negative amounts are rejected.
- Later setup edits may change Available Balance only. Initial Actual Savings and its allocation are locked.
- `AccountBookService` calculates the opening row and chronological Money In, Money Out and closing balances. It preserves original entry order for transactions on the same date.
- The backend rejects an add, edit or delete that would produce a negative Available Balance. Opening-balance edits are checked against the existing statement before saving.
- Account Book sorting, OR-within-field / AND-across-field filtering, month choices and 20-transaction pagination are provided by backend services.
- Persistence uses provisional versioned UTF-8 TXT stores and atomic replacement; a missing file is not silently initialized.

## Current date-boundary interpretation

Amzar approved on 2026-12-02 that the opening balance is the point-in-time Available Balance at the Application Start Date. Transactions dated before that date remain stored and valid as historical records, but are omitted from the Account Book running balance and month choices. This prevents historical entries already reflected in the opening amount from being counted twice.

## Integration boundaries

- `TransactionService` receives the shared transaction ID supplier and `AccountBookService` through constructor injection.
- Khairul aligns shared ID and TXT conventions during backend integration.
- Nizar connects the GUI to these backend operations; no GUI work is included here.
- Savings modules will consume the initial allocation record and own subsequent savings movements. This slice does not implement ongoing savings operations or Financial Summary.

## Financial Adjustment integration

- Available Balance Financial Adjustments appear as separate Account Book activity rows and remain distinct from Income and Expense transactions.
- Rows are ordered by date. For the same date, transaction rows keep their original order and Available Balance adjustments follow them, as approved by Amzar on 2026-12-03.
- Adjustment rows participate in month and description filters. Transaction type, category and payment-method filters do not match adjustment rows.
- The 20-row page limit counts transaction and Available Balance adjustment activity rows; the opening row is additional.
- Account Book, transaction balance validation, opening-balance edits and Financial Summary must use the same current Financial Adjustment snapshot so an adjustment cannot be omitted from the Available Balance calculation.
