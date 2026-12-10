package com.errorocc8.smartstudentbudgettracker.service;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Objects;
import java.util.function.Supplier;

import com.errorocc8.smartstudentbudgettracker.model.FinancialAdjustment;
import com.errorocc8.smartstudentbudgettracker.model.FinancialSummary;
import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
import com.errorocc8.smartstudentbudgettracker.model.Transaction;
import com.errorocc8.smartstudentbudgettracker.model.TransactionRole;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;

/**
 * Calculates selected-period totals for STANDARD Income/Expense and linked Refund records.
 * Savings Interest is explicitly unsupported in this slice. Available Balance and actual
 * Savings are current-position values, not values limited to the selected period.
 */
public final class FinancialSummaryService {
    private final AccountBookService accountBook;
    private final SavingsService savings;
    private final Supplier<FinancialAdjustment[]> adjustmentSupplier;

    public FinancialSummaryService(AccountBookService accountBook, SavingsService savings,
            Supplier<FinancialAdjustment[]> adjustmentSupplier) {
        this.accountBook = Objects.requireNonNull(accountBook);
        this.savings = Objects.requireNonNull(savings);
        this.adjustmentSupplier = Objects.requireNonNull(adjustmentSupplier);
    }

    /** Savings Interest is deferred and fails explicitly rather than being silently misclassified. */
    public FinancialSummary calculate(YearMonth period, Transaction[] transactions) {
        Objects.requireNonNull(period, "Summary period is required.");
        if (transactions == null) throw new IllegalArgumentException("Transactions are required.");
        OpeningBalance opening = accountBook.getOpeningBalance();
        BigDecimal income = BigDecimal.ZERO.setScale(2);
        BigDecimal expenses = BigDecimal.ZERO.setScale(2);
        BigDecimal refunds = BigDecimal.ZERO.setScale(2);
        for (Transaction transaction : transactions) {
            if (transaction == null) throw new IllegalArgumentException("Transactions cannot contain null.");
            if (transaction.getRole() == TransactionRole.SAVINGS_INTEREST)
                throw new IllegalArgumentException("Savings Interest is not yet supported in this summary slice.");
            if (transaction.getDate().isBefore(opening.getStartDate())
                    || !YearMonth.from(transaction.getDate()).equals(period)) continue;
            if (transaction.getRole() == TransactionRole.REFUND) refunds = refunds.add(transaction.getAmount());
            else if (transaction.getType() == TransactionType.INCOME) income = income.add(transaction.getAmount());
            else expenses = expenses.add(transaction.getAmount());
        }
        BigDecimal netExpenses = expenses.subtract(refunds).max(BigDecimal.ZERO.setScale(2));
        BigDecimal netCashFlow = income.add(refunds).subtract(expenses);
        return new FinancialSummary(period, income, expenses, refunds, netExpenses, netCashFlow,
                accountBook.currentAvailableBalance(transactions, adjustmentSupplier.get()), savings.getTotalActualSavings());
    }
}
