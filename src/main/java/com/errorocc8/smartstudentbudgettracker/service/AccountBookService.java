package com.errorocc8.smartstudentbudgettracker.service;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;

import com.errorocc8.smartstudentbudgettracker.model.AccountBookEntry;
import com.errorocc8.smartstudentbudgettracker.model.AccountBookFilter;
import com.errorocc8.smartstudentbudgettracker.model.AccountBookPage;
import com.errorocc8.smartstudentbudgettracker.model.AdjustmentBucket;
import com.errorocc8.smartstudentbudgettracker.model.FinancialAdjustment;
import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
import com.errorocc8.smartstudentbudgettracker.model.PaymentMethod;
import com.errorocc8.smartstudentbudgettracker.model.Transaction;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;

/** Backend running-balance calculations for the bank-statement view. */
public final class AccountBookService {
    public enum SortOrder { OLDEST_FIRST, NEWEST_FIRST }
    public static final int PAGE_SIZE = 20;
    private static final BigDecimal ZERO = new BigDecimal("0.00");
    private final Supplier<OpeningBalance> openingSupplier;

    public AccountBookService(OpeningBalance opening) {
        this(() -> opening);
    }

    public AccountBookService(Supplier<OpeningBalance> openingSupplier) {
        this.openingSupplier = Objects.requireNonNull(openingSupplier);
    }

    public OpeningBalance getOpeningBalance() {
        return currentOpening();
    }

    public BigDecimal currentAvailableBalance(Transaction[] transactions) {
        return currentAvailableBalance(transactions, new FinancialAdjustment[0]);
    }

    public BigDecimal currentAvailableBalance(Transaction[] transactions, FinancialAdjustment[] adjustments) {
        AccountBookEntry[] statement = statement(transactions, adjustments);
        return statement[statement.length - 1].balance();
    }

    /** Rejects any ordinary transaction set that makes Available Balance negative. */
    public void validateNonNegativeBalances(Transaction[] transactions) {
        validateNonNegativeBalances(transactions, new FinancialAdjustment[0]);
    }

    /** Applies same-date Financial Adjustments after that date's transactions. */
    public void validateNonNegativeBalances(Transaction[] transactions, FinancialAdjustment[] adjustments) {
        AccountBookEntry[] rows = statement(transactions, adjustments);
        for (AccountBookEntry row : rows) {
            if (row.balance().signum() < 0)
                throw new IllegalArgumentException("Available Balance cannot become negative.");
        }
    }

    public AccountBookEntry[] getStatement(Transaction[] transactions, SortOrder order) {
        return getStatement(transactions, new FinancialAdjustment[0], order);
    }

    /** Returns transaction and Available Balance adjustment rows in date order. */
    public AccountBookEntry[] getStatement(Transaction[] transactions, FinancialAdjustment[] adjustments, SortOrder order) {
        if (order == null) order = SortOrder.OLDEST_FIRST;
        AccountBookEntry[] chronological = statement(transactions, adjustments);
        if (order == SortOrder.OLDEST_FIRST) return chronological;
        for (int i = 1; i < chronological.length; i++) {
            AccountBookEntry key = chronological[i];
            int j = i - 1;
            while (j >= 0 && chronological[j].date().isBefore(key.date())) {
                chronological[j + 1] = chronological[j];
                j--;
            }
            chronological[j + 1] = key;
        }
        return chronological;
    }

    /** Filters, sorts and paginates the statement; each page has at most 20 activity rows. */
    public AccountBookPage getPage(Transaction[] transactions, AccountBookFilter filter,
            SortOrder order, int pageNumber) {
        return getPage(transactions, new FinancialAdjustment[0], filter, order, pageNumber);
    }

    /** Filters and paginates transactions and Available Balance adjustments as statement activity rows. */
    public AccountBookPage getPage(Transaction[] transactions, FinancialAdjustment[] adjustments,
            AccountBookFilter filter, SortOrder order, int pageNumber) {
        if (pageNumber < 1) throw new IllegalArgumentException("Page number starts at 1.");
        if (order == null) order = SortOrder.OLDEST_FIRST;
        if (filter == null) filter = new AccountBookFilter(null, null, null, null, null);
        AccountBookEntry[] sorted = getStatement(transactions, adjustments, order);
        AccountBookEntry[] matchingEntries = new AccountBookEntry[sorted.length];
        int matchingCount = 0;
        AccountBookEntry openingRow = null;
        for (AccountBookEntry row : sorted) {
            if (row.openingRow()) {
                if (matches(row, null, filter)) openingRow = row;
            } else if (matches(row, row.adjustmentId() == null ? findById(transactions, row.transactionId()) : null, filter)) {
                matchingEntries[matchingCount++] = row;
            }
        }
        int total = matchingCount;
        int pages = (total + PAGE_SIZE - 1) / PAGE_SIZE;
        if (pages == 0 && openingRow != null) pages = 1;
        int start = (int) Math.min((long) (pageNumber - 1) * PAGE_SIZE, total);
        int end = Math.min(start + PAGE_SIZE, total);
        boolean openingFirst = order == SortOrder.OLDEST_FIRST && pageNumber == 1 && openingRow != null;
        boolean openingLast = order == SortOrder.NEWEST_FIRST && pageNumber == pages && openingRow != null;
        int pageCount = end - start;
        AccountBookEntry[] page = new AccountBookEntry[pageCount + ((openingFirst || openingLast) ? 1 : 0)];
        int destination = 0;
        if (openingFirst) page[destination++] = openingRow;
        for (int i = start; i < end; i++) page[destination++] = matchingEntries[i];
        if (openingLast && !openingFirst) page[destination] = openingRow;
        return new AccountBookPage(page, pageNumber, pages, total);
    }

    private static boolean matches(AccountBookEntry row, Transaction source, AccountBookFilter filter) {
        if (row.openingRow()) {
            if (filter.months().length > 0 && !hasMonth(filter.months(), YearMonth.from(row.date()))) return false;
            return filter.types().length == 0 && filter.categoryIds().length == 0
                    && filter.paymentMethods().length == 0 && filter.descriptionSearch().isEmpty();
        }
        if (filter.months().length > 0 && !hasMonth(filter.months(), YearMonth.from(row.date()))) return false;
        if (source == null) {
            if (filter.types().length > 0 || filter.categoryIds().length > 0 || filter.paymentMethods().length > 0)
                return false;
            return filter.descriptionSearch().isEmpty() || row.description().toLowerCase(Locale.ROOT)
                    .contains(filter.descriptionSearch().toLowerCase(Locale.ROOT));
        }
        if (filter.types().length > 0 && !hasType(filter.types(), source.getType())) return false;
        if (filter.categoryIds().length > 0 && !hasCategory(filter.categoryIds(), source.getCategoryId())) return false;
        if (filter.paymentMethods().length > 0 && !hasPaymentMethod(filter.paymentMethods(), source.getPaymentMethod())) return false;
        return filter.descriptionSearch().isEmpty() || row.description().toLowerCase(Locale.ROOT)
                .contains(filter.descriptionSearch().toLowerCase(Locale.ROOT));
    }

    private static Transaction findById(Transaction[] transactions, String id) {
        for (Transaction transaction : transactions) if (transaction.getId().equals(id)) return transaction;
        throw new IllegalStateException("Account Book row has no source transaction.");
    }

    private static boolean hasMonth(YearMonth[] options, YearMonth selected) {
        for (YearMonth option : options) if (option.equals(selected)) return true;
        return false;
    }

    private static boolean hasType(TransactionType[] options, TransactionType selected) {
        for (TransactionType option : options) if (option == selected) return true;
        return false;
    }

    private static boolean hasCategory(String[] options, String selected) {
        for (String option : options) if (option.equals(selected)) return true;
        return false;
    }

    private static boolean hasPaymentMethod(PaymentMethod[] options, PaymentMethod selected) {
        for (PaymentMethod option : options) if (option == selected) return true;
        return false;
    }

    /** Returns all months from application start through the current month, newest first. */
    public YearMonth[] getAvailableMonths(YearMonth currentMonth) {
        OpeningBalance opening = currentOpening();
        YearMonth start = YearMonth.from(opening.getStartDate());
        if (start.isAfter(currentMonth)) return new YearMonth[0];
        int count = Math.toIntExact(java.time.temporal.ChronoUnit.MONTHS.between(start, currentMonth)) + 1;
        YearMonth[] months = new YearMonth[count];
        for (int i = 0; i < count; i++) months[i] = currentMonth.minusMonths(i);
        return months;
    }

    private AccountBookEntry[] statement(Transaction[] transactions, FinancialAdjustment[] adjustments) {
        OpeningBalance opening = currentOpening();
        if (transactions == null) throw new IllegalArgumentException("Transactions are required.");
        if (adjustments == null) throw new IllegalArgumentException("Financial Adjustments are required.");
        StatementEvent[] ordered = new StatementEvent[transactions.length + adjustments.length];
        int count = 0;
        for (int i = 0; i < transactions.length; i++) {
            if (transactions[i] == null) throw new IllegalArgumentException("Transactions cannot contain null.");
            ordered[count++] = StatementEvent.transaction(transactions[i]);
        }
        for (FinancialAdjustment adjustment : adjustments) {
            if (adjustment == null) throw new IllegalArgumentException("Financial Adjustments cannot contain null.");
            boolean affectsAvailableBalance = false;
            for (var entry : adjustment.entries())
                if (entry.bucket() == AdjustmentBucket.AVAILABLE_BALANCE) affectsAvailableBalance = true;
            if (affectsAvailableBalance) ordered[count++] = StatementEvent.adjustment(adjustment);
        }
        ordered = java.util.Arrays.copyOf(ordered, count);
        for (int i = 1; i < ordered.length; i++) {
            StatementEvent key = ordered[i];
            int j = i - 1;
            while (j >= 0 && ordered[j].date().isAfter(key.date())) {
                ordered[j + 1] = ordered[j];
                j--;
            }
            ordered[j + 1] = key;
        }
        int included = 0;
        for (StatementEvent item : ordered) if (!item.date().isBefore(opening.getStartDate())) included++;
        AccountBookEntry[] result = new AccountBookEntry[included + 1];
        BigDecimal balance = opening.getAvailableBalance();
        result[0] = new AccountBookEntry(opening.getStartDate(), "Opening Balance", ZERO, ZERO, balance, null, true);
        int row = 1;
        for (StatementEvent item : ordered) {
            if (item.date().isBefore(opening.getStartDate())) continue;
            if (item.transaction() != null) {
                Transaction transaction = item.transaction();
                BigDecimal out = transaction.getType() == TransactionType.EXPENSE ? transaction.getAmount() : ZERO;
                BigDecimal in = transaction.getType() == TransactionType.INCOME ? transaction.getAmount() : ZERO;
                balance = balance.add(in).subtract(out);
                result[row++] = new AccountBookEntry(transaction.getDate(), transaction.getDescription(), out, in,
                        balance, transaction.getId(), false);
            } else {
                FinancialAdjustment adjustment = item.adjustment();
                BigDecimal delta = availableBalanceDelta(adjustment);
                BigDecimal out = delta.signum() < 0 ? delta.abs() : ZERO;
                BigDecimal in = delta.signum() > 0 ? delta : ZERO;
                balance = balance.add(delta);
                result[row++] = new AccountBookEntry(adjustment.date(), "Financial Adjustment: " + adjustment.reason(),
                        out, in, balance, null, false, adjustment.id());
            }
        }
        return result;
    }

    private static BigDecimal availableBalanceDelta(FinancialAdjustment adjustment) {
        for (var entry : adjustment.entries())
            if (entry.bucket() == AdjustmentBucket.AVAILABLE_BALANCE) return entry.delta();
        return ZERO;
    }

    private OpeningBalance currentOpening() {
        return Objects.requireNonNull(openingSupplier.get(), "Opening balance is not initialized.");
    }

    private record StatementEvent(Transaction transaction, FinancialAdjustment adjustment) {
        private static StatementEvent transaction(Transaction value) { return new StatementEvent(value, null); }
        private static StatementEvent adjustment(FinancialAdjustment value) { return new StatementEvent(null, value); }
        private java.time.LocalDate date() { return transaction != null ? transaction.getDate() : adjustment.date(); }
    }
}
