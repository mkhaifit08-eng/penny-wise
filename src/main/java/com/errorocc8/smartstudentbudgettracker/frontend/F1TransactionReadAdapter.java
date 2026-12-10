package com.errorocc8.smartstudentbudgettracker.frontend;

import java.time.LocalDate;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.model.Transaction;
import com.errorocc8.smartstudentbudgettracker.model.TransactionRole;
import com.errorocc8.smartstudentbudgettracker.service.CategoryService;
import com.errorocc8.smartstudentbudgettracker.service.TransactionService;

/**
 * Frontend-owned read-only bridge from Feature 1 transactions to Feature
 * 2's {@link F1ReadAdapter} contract. The adapter converts validated
 * Transaction records into SpendRecords; it performs no validation,
 * recalculation or persistence itself (source of truth remains Feature 1).
 *
 * <p>Refund mapping: a REFUND transaction is mapped to the F2 adapter's
 * REFUND type with the original expense reference preserved (CM-07/BR-13).</p>
 */
public final class F1TransactionReadAdapter implements F1ReadAdapter {

    private final TransactionService transactions;
    private final CategoryService categories;

    public F1TransactionReadAdapter(TransactionService transactions, CategoryService categories) {
        this.transactions = transactions;
        this.categories = categories;
    }

    @Override
    public SpendRecord[] getTransactions(F1ReadAdapter.TransactionType type,
            LocalDate from, LocalDate to) {
        Transaction[] all = transactions.getAll();
        SpendRecord[] out = new SpendRecord[all.length];
        int count = 0;
        for (Transaction t : all) {
            if (!matches(t, type)) {
                continue;
            }
            if (t.getDate().isBefore(from) || t.getDate().isAfter(to)) {
                continue;
            }
            out[count++] = toRecord(t);
        }
        return trim(out, count);
    }

    @Override
    public SpendRecord[] getEligibleIncome(LocalDate from, LocalDate to) {
        Transaction[] all = transactions.getAll();
        SpendRecord[] out = new SpendRecord[all.length];
        int count = 0;
        for (Transaction t : all) {
            if (t.getType() != com.errorocc8.smartstudentbudgettracker.model.TransactionType.INCOME
                    || t.getRole() != TransactionRole.STANDARD) {
                continue; // refunds and savings interest are excluded (BR-02/03)
            }
            if (t.getDate().isBefore(from) || t.getDate().isAfter(to)) {
                continue;
            }
            out[count++] = toRecord(t);
        }
        return trim(out, count);
    }

    @Override
    public SpendRecord getTransactionById(String transactionId) {
        Transaction found = transactions.findById(transactionId);
        return found == null ? null : toRecord(found);
    }

    @Override
    public void addChangeListener(Runnable listener) {
        // Change-listener delivery semantics remain an open technical-design
        // item (F1ReadAdapter contract §11); a no-op registration keeps the
        // GUI functional without inventing notification guarantees.
    }

    private boolean matches(Transaction t, F1ReadAdapter.TransactionType type) {
        return switch (type) {
            case INCOME -> t.getType() == com.errorocc8.smartstudentbudgettracker.model.TransactionType.INCOME;
            case EXPENSE -> t.getType() == com.errorocc8.smartstudentbudgettracker.model.TransactionType.EXPENSE;
            case REFUND -> t.getRole() == TransactionRole.REFUND;
        };
    }

    private SpendRecord toRecord(Transaction t) {
        F1ReadAdapter.TransactionType type =
                t.getRole() == TransactionRole.REFUND
                        ? F1ReadAdapter.TransactionType.REFUND
                        : (t.getType() == com.errorocc8.smartstudentbudgettracker.model.TransactionType.INCOME
                                ? F1ReadAdapter.TransactionType.INCOME
                                : F1ReadAdapter.TransactionType.EXPENSE);
        return new SpendRecord(t.getId(), type, t.getCategoryId(), t.getAmount(),
                t.getDate(), t.getRelatedTransactionId(), F1ReadAdapter.RecordStatus.AVAILABLE);
    }

    private static SpendRecord[] trim(SpendRecord[] source, int count) {
        SpendRecord[] result = new SpendRecord[count];
        System.arraycopy(source, 0, result, 0, count);
        return result;
    }
}
