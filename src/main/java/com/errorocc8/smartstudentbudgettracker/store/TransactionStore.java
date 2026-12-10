package com.errorocc8.smartstudentbudgettracker.store;

import java.util.Arrays;

import com.errorocc8.smartstudentbudgettracker.model.Transaction;

/** In-memory transaction storage using only a plain array and a separate count. */
public final class TransactionStore {
    private static final int INITIAL_CAPACITY = 100;

    private Transaction[] transactions = new Transaction[INITIAL_CAPACITY];
    private int transactionCount;

    public int getCount() {
        return transactionCount;
    }

    public Transaction findById(String id) {
        int index = findIndexById(id);
        return index < 0 ? null : transactions[index];
    }

    public Transaction[] getAll() {
        return Arrays.copyOf(transactions, transactionCount);
    }

    /** Replaces the in-memory snapshot after validating unique, non-null records. */
    public void replaceAll(Transaction[] snapshot) {
        if (snapshot == null) throw new IllegalArgumentException("Transaction snapshot is required.");
        Transaction[] replacement = new Transaction[Math.max(INITIAL_CAPACITY, snapshot.length)];
        for (int i = 0; i < snapshot.length; i++) {
            Transaction transaction = snapshot[i];
            if (transaction == null) throw new IllegalArgumentException("Transaction snapshot contains null.");
            for (int j = 0; j < i; j++) {
                if (snapshot[j].getId().equals(transaction.getId()))
                    throw new IllegalArgumentException("Transaction ID already exists.");
            }
            replacement[i] = transaction;
        }
        transactions = replacement;
        transactionCount = snapshot.length;
    }

    public void add(Transaction transaction) {
        if (transaction == null) {
            throw new IllegalArgumentException("Transaction is required.");
        }
        if (findIndexById(transaction.getId()) >= 0) {
            throw new IllegalArgumentException("Transaction ID already exists.");
        }
        ensureCapacity();
        transactions[transactionCount] = transaction;
        transactionCount++;
    }

    /** Replaces a record while preserving its existing ID. */
    public boolean replace(String existingId, Transaction replacement) {
        if (replacement == null) {
            throw new IllegalArgumentException("Replacement transaction is required.");
        }
        if (!replacement.getId().equals(existingId)) {
            throw new IllegalArgumentException("A transaction ID cannot change during editing.");
        }
        int index = findIndexById(existingId);
        if (index < 0) {
            return false;
        }
        transactions[index] = replacement;
        return true;
    }

    /** Low-level removal; the application service must require user confirmation first. */
    public boolean removeById(String id) {
        int index = findIndexById(id);
        if (index < 0) {
            return false;
        }
        for (int current = index; current < transactionCount - 1; current++)
            transactions[current] = transactions[current + 1];
        transactions[transactionCount - 1] = null;
        transactionCount--;
        return true;
    }

    private int findIndexById(String id) {
        if (id == null) {
            return -1;
        }
        for (int index = 0; index < transactionCount; index++) {
            if (transactions[index].getId().equals(id)) {
                return index;
            }
        }
        return -1;
    }

    private void ensureCapacity() {
        if (transactionCount == transactions.length) {
            transactions = Arrays.copyOf(transactions, transactions.length * 2);
        }
    }
}
