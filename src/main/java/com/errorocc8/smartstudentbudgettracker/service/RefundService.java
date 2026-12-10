package com.errorocc8.smartstudentbudgettracker.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.function.Supplier;

import com.errorocc8.smartstudentbudgettracker.model.Category;
import com.errorocc8.smartstudentbudgettracker.model.Transaction;
import com.errorocc8.smartstudentbudgettracker.model.TransactionRole;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;
import com.errorocc8.smartstudentbudgettracker.store.CategoryStore;
import com.errorocc8.smartstudentbudgettracker.store.TransactionFileStore;
import com.errorocc8.smartstudentbudgettracker.store.TransactionStore;

/** Creates and maintains Refund income records linked to their original Expense. */
public final class RefundService {
    private final TransactionStore transactions;
    private final CategoryStore categories;
    private final TransactionFileStore file;
    private final Supplier<String> idSupplier;

    public RefundService(TransactionStore transactions, CategoryStore categories,
            TransactionFileStore file, Supplier<String> idSupplier) {
        this.transactions = Objects.requireNonNull(transactions);
        this.categories = Objects.requireNonNull(categories);
        this.file = Objects.requireNonNull(file);
        this.idSupplier = Objects.requireNonNull(idSupplier);
    }

    public Transaction add(String expenseId, LocalDate date, String description, BigDecimal amount,
            com.errorocc8.smartstudentbudgettracker.model.PaymentMethod method, String notes, LocalDate today) throws IOException {
        Transaction expense = requireExpense(expenseId);
        validateDateAndAmount(date, amount, today);
        if (refunded(expenseId, null).add(amount).compareTo(expense.getAmount()) > 0)
            throw new IllegalArgumentException("Cumulative refunds cannot exceed the original expense.");
        String categoryId = expense.getCategoryId();
        Category category = categories.findById(categoryId);
        if (category == null || category.getTransactionType() != TransactionType.EXPENSE)
            throw new IllegalArgumentException("Refund must use the original Expense category.");
        Transaction refund = new Transaction(Objects.requireNonNull(idSupplier.get()), date, description, amount,
                TransactionType.INCOME, categoryId, method, notes, TransactionRole.REFUND, expenseId);
        mutate(refund, null);
        return refund;
    }

    public boolean edit(String refundId, LocalDate date, String description, BigDecimal amount,
            com.errorocc8.smartstudentbudgettracker.model.PaymentMethod method, String notes, LocalDate today) throws IOException {
        Transaction old = transactions.findById(refundId);
        if (old == null || old.getRole() != TransactionRole.REFUND) return false;
        validateDateAndAmount(date, amount, today);
        Transaction expense = requireExpense(old.getRelatedTransactionId());
        if (refunded(expense.getId(), refundId).add(amount).compareTo(expense.getAmount()) > 0)
            throw new IllegalArgumentException("Cumulative refunds cannot exceed the original expense.");
        Transaction replacement = new Transaction(old.getId(), date, description, amount, TransactionType.INCOME,
                expense.getCategoryId(), method, notes, TransactionRole.REFUND, expense.getId());
        mutate(replacement, old);
        return true;
    }

    public boolean delete(String refundId, boolean confirmed) throws IOException {
        if (!confirmed) throw new IllegalStateException("Refund deletion requires confirmation.");
        Transaction refund = transactions.findById(refundId);
        if (refund == null || refund.getRole() != TransactionRole.REFUND) return false;
        Transaction[] before = transactions.getAll();
        transactions.removeById(refundId);
        persistOrRollback(before);
        return true;
    }

    private void mutate(Transaction replacement, Transaction previous) throws IOException {
        Transaction[] before = transactions.getAll();
        if (previous == null) transactions.add(replacement);
        else transactions.replace(previous.getId(), replacement);
        persistOrRollback(before);
    }
    private void persistOrRollback(Transaction[] before) throws IOException {
        try { file.save(transactions.getAll()); }
        catch (IOException | RuntimeException ex) { transactions.replaceAll(before); if (ex instanceof IOException io) throw io; throw ex; }
    }
    private Transaction requireExpense(String id) {
        Transaction expense = transactions.findById(id);
        if (expense == null || expense.getType() != TransactionType.EXPENSE || expense.getRole() != TransactionRole.STANDARD)
            throw new IllegalArgumentException("Original Expense was not found.");
        return expense;
    }
    private BigDecimal refunded(String expenseId, String exceptId) {
        BigDecimal sum = BigDecimal.ZERO;
        for (Transaction tx : transactions.getAll())
            if (tx.getRole() == TransactionRole.REFUND && expenseId.equals(tx.getRelatedTransactionId())
                    && !tx.getId().equals(exceptId)) sum = sum.add(tx.getAmount());
        return sum;
    }
    private static void validateDateAndAmount(LocalDate date, BigDecimal amount, LocalDate today) {
        Objects.requireNonNull(date); Objects.requireNonNull(today);
        if (date.isAfter(today)) throw new IllegalArgumentException("Future-dated refunds are not allowed.");
        if (amount == null || amount.signum() <= 0) throw new IllegalArgumentException("Refund amount must be positive.");
    }
}
