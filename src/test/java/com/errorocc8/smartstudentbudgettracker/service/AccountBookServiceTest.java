package com.errorocc8.smartstudentbudgettracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.model.AccountBookFilter;
import com.errorocc8.smartstudentbudgettracker.model.AdjustmentBucket;
import com.errorocc8.smartstudentbudgettracker.model.AdjustmentEntry;
import com.errorocc8.smartstudentbudgettracker.model.FinancialAdjustment;
import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
import com.errorocc8.smartstudentbudgettracker.model.PaymentMethod;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTargetOpeningAllocation;
import com.errorocc8.smartstudentbudgettracker.model.Transaction;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;

class AccountBookServiceTest {
    private final LocalDate start = LocalDate.of(2026, 12, 1);
    private final AccountBookService service = new AccountBookService(new OpeningBalance(start,
            new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
            new SavingsTargetOpeningAllocation[0]));

    @Test
    void calculatesStableBalancesSortsFiltersAndPaginates() {
        Transaction[] transactions = new Transaction[22];
        transactions[0] = txn("TXN-0001", start, "income", "50.00", TransactionType.INCOME);
        transactions[1] = txn("TXN-0002", start, "expense", "20.00", TransactionType.EXPENSE);
        for (int i = 2; i < transactions.length; i++)
            transactions[i] = txn("TXN-%04d".formatted(i + 1), start.plusDays(i), "meal", "1.00", TransactionType.EXPENSE);

        var rows = service.getStatement(transactions, AccountBookService.SortOrder.OLDEST_FIRST);
        assertEquals("Opening Balance", rows[0].description());
        assertEquals(new BigDecimal("150.00"), rows[1].balance());
        assertEquals(new BigDecimal("130.00"), rows[2].balance());
        var first = service.getPage(transactions, null, AccountBookService.SortOrder.OLDEST_FIRST, 1);
        assertEquals(21, first.entries().length); // opening row plus up to 20 transactions
        assertEquals(22, first.totalEntries());
        assertEquals(2, first.totalPages());
        var lastNewest = service.getPage(transactions, null, AccountBookService.SortOrder.NEWEST_FIRST, 2);
        assertEquals("Opening Balance", lastNewest.entries()[lastNewest.entries().length - 1].description());
        var newest = service.getStatement(transactions, AccountBookService.SortOrder.NEWEST_FIRST);
        assertEquals("Opening Balance", newest[newest.length - 3].description());
        assertEquals("TXN-0001", newest[newest.length - 2].transactionId());
        assertEquals("TXN-0002", newest[newest.length - 1].transactionId());
        assertEquals(YearMonth.of(2026, 12), service.getAvailableMonths(YearMonth.of(2026, 12))[0]);
    }

    @Test
    void rejectsNegativeAvailableBalance() {
        Transaction[] transactions = {txn("TXN-0001", start, "overspend", "100.01", TransactionType.EXPENSE)};
        assertThrows(IllegalArgumentException.class, () -> service.validateNonNegativeBalances(transactions));
    }

    @Test
    void keepsPreStartTransactionsOutOfAccountBookAndRunningBalance() {
        Transaction beforeStart = txn("TXN-0001", start.minusDays(1), "historical income", "500.00", TransactionType.INCOME);
        Transaction[] transactions = {beforeStart,
            txn("TXN-0002", start, "current expense", "25.00", TransactionType.EXPENSE)};

        var rows = service.getStatement(transactions, AccountBookService.SortOrder.OLDEST_FIRST);

        assertEquals(2, rows.length);
        assertEquals("Opening Balance", rows[0].description());
        assertEquals("TXN-0002", rows[1].transactionId());
        assertEquals(new BigDecimal("75.00"), service.currentAvailableBalance(transactions));
        assertEquals(1, service.getAvailableMonths(YearMonth.of(2026, 12)).length);
    }

    @Test
    void combinesFilterFieldsWithAndAndAlternativesWithinEachFieldWithOr() {
        Transaction[] transactions = {
            new Transaction("TXN-0001", start, "Food lunch", new BigDecimal("10"), TransactionType.EXPENSE,
                    "STD-EXPENSE-FOOD-BEVERAGES", PaymentMethod.CASH, null),
            new Transaction("TXN-0002", start, "Book", new BigDecimal("20"), TransactionType.EXPENSE,
                    "STD-EXPENSE-EDUCATION", PaymentMethod.DEBIT_CARD, null),
            new Transaction("TXN-0003", start, "Allowance", new BigDecimal("50"), TransactionType.INCOME,
                    "STD-INCOME-ALLOWANCE", PaymentMethod.CASH, null)
        };
        var filter = new AccountBookFilter(new YearMonth[]{YearMonth.from(start)},
                new TransactionType[]{TransactionType.EXPENSE},
                new String[]{"STD-EXPENSE-FOOD-BEVERAGES", "STD-EXPENSE-EDUCATION"},
                new PaymentMethod[]{PaymentMethod.CASH}, "food");
        var result = service.getPage(transactions, filter, AccountBookService.SortOrder.OLDEST_FIRST, 1);
        assertEquals(1, result.totalEntries());
        assertEquals("TXN-0001", result.entries()[0].transactionId());
    }

    @Test
    void appliesAvailableBalanceAdjustmentsAfterSameDayTransactions() {
        Transaction[] transactions = {txn("TXN-0001", start, "groceries", "30.00", TransactionType.EXPENSE)};
        FinancialAdjustment[] adjustments = {new FinancialAdjustment("ADJ-0001", start,
            "Cash correction", "Counted cash", new AdjustmentEntry[]{
                new AdjustmentEntry(AdjustmentBucket.AVAILABLE_BALANCE, null, new BigDecimal("-25.00"))})};

        var rows = service.getStatement(transactions, adjustments, AccountBookService.SortOrder.OLDEST_FIRST);

        assertEquals(3, rows.length);
        assertEquals(new BigDecimal("70.00"), rows[1].balance());
        assertEquals("ADJ-0001", rows[2].adjustmentId());
        assertEquals(new BigDecimal("25.00"), rows[2].moneyOut());
        assertEquals(new BigDecimal("45.00"), rows[2].balance());
        assertEquals(new BigDecimal("45.00"), service.currentAvailableBalance(transactions, adjustments));

        var textFilter = new AccountBookFilter(null, null, null, null, "cash correction");
        var matchingAdjustment = service.getPage(transactions, adjustments, textFilter,
                AccountBookService.SortOrder.OLDEST_FIRST, 1);
        assertEquals(1, matchingAdjustment.totalEntries());
        assertEquals("ADJ-0001", matchingAdjustment.entries()[0].adjustmentId());

        var expenseFilter = new AccountBookFilter(null, new TransactionType[]{TransactionType.EXPENSE},
                null, null, null);
        var matchingTransactions = service.getPage(transactions, adjustments, expenseFilter,
                AccountBookService.SortOrder.OLDEST_FIRST, 1);
        assertEquals(1, matchingTransactions.totalEntries());
        assertEquals("TXN-0001", matchingTransactions.entries()[0].transactionId());
    }

    @Test
    void rejectsDailyBalanceThatBecomesNegativeAfterAdjustment() {
        Transaction[] transactions = {txn("TXN-0001", start, "expense", "50.00", TransactionType.EXPENSE)};
        FinancialAdjustment[] adjustments = {new FinancialAdjustment("ADJ-0001", start,
            "Cash correction", null, new AdjustmentEntry[]{
                new AdjustmentEntry(AdjustmentBucket.AVAILABLE_BALANCE, null, new BigDecimal("-60.00"))})};
        assertThrows(IllegalArgumentException.class,
                () -> service.validateNonNegativeBalances(transactions, adjustments));
    }

    private static Transaction txn(String id, LocalDate date, String description, String amount, TransactionType type) {
        return new Transaction(id, date, description, new BigDecimal(amount), type,
                type == TransactionType.INCOME ? "STD-INCOME-ALLOWANCE" : "STD-EXPENSE-OTHER", null, null);
    }
}
