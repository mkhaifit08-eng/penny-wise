package com.errorocc8.smartstudentbudgettracker.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.function.Supplier;

import com.errorocc8.smartstudentbudgettracker.model.Category;
import com.errorocc8.smartstudentbudgettracker.model.DebtPaymentAllocation;
import com.errorocc8.smartstudentbudgettracker.model.FinancialAdjustment;
import com.errorocc8.smartstudentbudgettracker.model.PaymentMethod;
import com.errorocc8.smartstudentbudgettracker.model.Transaction;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;
import com.errorocc8.smartstudentbudgettracker.store.CategoryStore;
import com.errorocc8.smartstudentbudgettracker.store.TransactionFileStore;
import com.errorocc8.smartstudentbudgettracker.store.TransactionStore;

/** Coordinates the initial in-memory ordinary Income/Expense use cases. */
public final class TransactionService {
    private final TransactionStore transactionStore;
    private final CategoryStore categoryStore;
    private final Supplier<String> transactionIdSupplier;
    private final TransactionFileStore fileStore;
    private final AccountBookService accountBookService;
    private final Supplier<FinancialAdjustment[]> adjustmentSupplier;
    private final Supplier<DebtPaymentAllocation[]> debtPaymentAllocationSupplier;
    private boolean ready;

    /** Injects the current adjustment snapshot so transaction validation uses the full Available Balance. */
    public TransactionService(TransactionStore transactionStore, CategoryStore categoryStore,
            Supplier<String> transactionIdSupplier, TransactionFileStore fileStore,
            AccountBookService accountBookService, Supplier<FinancialAdjustment[]> adjustmentSupplier,
            Supplier<DebtPaymentAllocation[]> debtPaymentAllocationSupplier) {
        this.transactionStore = Objects.requireNonNull(transactionStore);
        this.categoryStore = Objects.requireNonNull(categoryStore);
        this.transactionIdSupplier = Objects.requireNonNull(transactionIdSupplier);
        this.fileStore = Objects.requireNonNull(fileStore);
        this.accountBookService = Objects.requireNonNull(accountBookService);
        this.adjustmentSupplier = Objects.requireNonNull(adjustmentSupplier);
        this.debtPaymentAllocationSupplier = Objects.requireNonNull(debtPaymentAllocationSupplier);
        this.ready = false;
    }

    /** Loads existing records; a missing file is reported and never silently initialized. */
    public void loadExisting(LocalDate today) throws IOException {
        requirePersistence();
        Transaction[] loaded = fileStore.load();
        for (Transaction transaction : loaded) {
            Category category = categoryStore.findById(transaction.getCategoryId());
            try {
                TransactionValidator.validateEdit(transaction, transaction, category, today);
            } catch (RuntimeException ex) {
                throw new IOException("Stored transaction is invalid: " + transaction.getId(), ex);
            }
        }
        try {
            accountBookService.validateNonNegativeBalances(loaded, adjustmentSupplier.get());
        } catch (RuntimeException ex) {
            throw new IOException("Stored transactions violate Available Balance rules.", ex);
        }
        transactionStore.replaceAll(loaded);
        ready = true;
    }

    /** Creates a new empty history only after explicit confirmation. */
    public void initializeEmpty(boolean userConfirmed) throws IOException {
        requirePersistence();
        if (!userConfirmed) throw new IllegalStateException("Creating a new transaction file requires confirmation.");
        if (fileStore.exists()) throw new IllegalStateException("Transaction file already exists; load it instead.");
        transactionStore.replaceAll(new Transaction[0]);
        fileStore.save(transactionStore.getAll());
        ready = true;
    }

    public Transaction[] getAll() {
        requireReady();
        return transactionStore.getAll();
    }

    public Transaction findById(String id) {
        requireReady();
        return transactionStore.findById(id);
    }

    public Transaction add(
            LocalDate date,
            String description,
            BigDecimal amount,
            TransactionType type,
            String categoryId,
            PaymentMethod paymentMethod,
            String notes,
            LocalDate today) {
        requireReady();
        Transaction candidate = new Transaction("TXN-0000", date, description, amount, type,
                categoryId, paymentMethod, notes);
        Category category = categoryStore.findById(categoryId);
        TransactionValidator.validateNew(candidate, category, today);
        Transaction[] current = transactionStore.getAll();
        Transaction[] proposed = java.util.Arrays.copyOf(current, current.length + 1);
        proposed[current.length] = candidate;
        accountBookService.validateNonNegativeBalances(proposed, adjustmentSupplier.get());
        String id = Objects.requireNonNull(transactionIdSupplier.get(), "ID supplier returned no ID.");
        Transaction transaction = new Transaction(
                id, date, description, amount, type, categoryId, paymentMethod, notes);
        TransactionValidator.validateNew(transaction, category, today);
        transactionStore.add(transaction);
        persistOrRollback(() -> transactionStore.removeById(id));
        return transaction;
    }

    public Transaction edit(
            String id,
            LocalDate date,
            String description,
            BigDecimal amount,
            TransactionType type,
            String categoryId,
            PaymentMethod paymentMethod,
            String notes,
            LocalDate today) {
        requireReady();
        Transaction existing = transactionStore.findById(id);
        if (existing == null) {
            throw new IllegalArgumentException("Transaction was not found.");
        }
        if (existing.getRole() != com.errorocc8.smartstudentbudgettracker.model.TransactionRole.STANDARD)
            throw new IllegalArgumentException("Special transactions must use their dedicated service.");
        Transaction replacement = new Transaction(
                id, date, description, amount, type, categoryId, paymentMethod, notes);
        BigDecimal linkedDebtAllocations = totalDebtPaymentAllocations(id);
        if (linkedDebtAllocations.signum() > 0 && replacement.getType() != TransactionType.EXPENSE)
            throw new IllegalArgumentException("An Expense linked to debt payments cannot be changed to Income.");
        if (linkedDebtAllocations.compareTo(replacement.getAmount()) > 0)
            throw new IllegalArgumentException("Expense cannot be reduced below its linked debt payment allocations.");
        BigDecimal linkedRefunds = totalRefunds(id);
        if (existing.getType() == TransactionType.EXPENSE && linkedRefunds.compareTo(replacement.getAmount()) > 0)
            throw new IllegalArgumentException("Expense cannot be reduced below its linked refunds.");
        Category category = categoryStore.findById(categoryId);
        TransactionValidator.validateEdit(existing, replacement, category, today);
        Transaction[] before = transactionStore.getAll();
        transactionStore.replace(id, replacement);
        if (existing.getType() == TransactionType.EXPENSE && !existing.getCategoryId().equals(categoryId)) {
            Transaction[] records = transactionStore.getAll();
            for (Transaction record : records) if (record.getRole() == com.errorocc8.smartstudentbudgettracker.model.TransactionRole.REFUND
                    && id.equals(record.getRelatedTransactionId()))
                transactionStore.replace(record.getId(), new Transaction(record.getId(), record.getDate(), record.getDescription(),
                        record.getAmount(), record.getType(), categoryId, record.getPaymentMethod(), record.getNotes(),
                        record.getRole(), id));
        }
        validateBalancesOrRollback(() -> transactionStore.replaceAll(before));
        persistOrRollback(() -> transactionStore.replaceAll(before));
        return replacement;
    }

    /** The caller must pass true only after receiving explicit user confirmation. */
    public boolean delete(String id, boolean userConfirmed) {
        requireReady();
        if (!userConfirmed) {
            throw new IllegalStateException("Transaction deletion requires user confirmation.");
        }
        Transaction existing = transactionStore.findById(id);
        if (existing == null) return false;
        if (existing.getRole() != com.errorocc8.smartstudentbudgettracker.model.TransactionRole.STANDARD)
            throw new IllegalArgumentException("Special transactions must use their dedicated service.");
        if (totalRefunds(id).signum() > 0) throw new IllegalStateException("Expense with linked refunds cannot be deleted.");
        if (totalDebtPaymentAllocations(id).signum() > 0)
            throw new IllegalStateException("Expense with linked debt payment allocations cannot be deleted.");
        Transaction[] before = transactionStore.getAll();
        transactionStore.removeById(id);
        validateBalancesOrRollback(() -> transactionStore.replaceAll(before));
        persistOrRollback(() -> transactionStore.replaceAll(before));
        return true;
    }

    private void persistOrRollback(Runnable rollback) {
        try {
            fileStore.save(transactionStore.getAll());
        } catch (IOException ex) {
            rollback.run();
            throw new IllegalStateException("Transaction could not be saved.", ex);
        }
    }

    private void validateBalancesOrRollback(Runnable rollback) {
        try {
            accountBookService.validateNonNegativeBalances(transactionStore.getAll(), adjustmentSupplier.get());
        } catch (RuntimeException ex) {
            rollback.run();
            throw ex;
        }
    }

    private void requirePersistence() {
        // The constructor requires a file store.
    }

    private void requireReady() {
        if (!ready) throw new IllegalStateException("Load existing data or confirm a new empty history first.");
    }

    private BigDecimal totalRefunds(String expenseId) {
        BigDecimal total = BigDecimal.ZERO;
        for (Transaction tx : transactionStore.getAll())
            if (tx.getRole() == com.errorocc8.smartstudentbudgettracker.model.TransactionRole.REFUND
                    && expenseId.equals(tx.getRelatedTransactionId())) total = total.add(tx.getAmount());
        return total;
    }

    private BigDecimal totalDebtPaymentAllocations(String transactionId) {
        BigDecimal total = BigDecimal.ZERO;
        DebtPaymentAllocation[] allocations = Objects.requireNonNull(
                debtPaymentAllocationSupplier.get(), "Debt payment allocation snapshot is required.");
        for (DebtPaymentAllocation allocation : allocations) {
            if (allocation != null && transactionId.equals(allocation.transactionId()))
                total = total.add(allocation.amount());
        }
        return total;
    }
}
