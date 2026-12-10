package com.errorocc8.smartstudentbudgettracker.budgetplanner.integration;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Feature 2's single dependency surface on Feature 1 — Financial Tracker
 * (technical design §11; CROSS_FEATURE_DATA_CONTRACTS §4).
 *
 * NOTHING in this interface is approved as the final shared contract: the
 * concrete method set, status representation and notification semantics must
 * be agreed with Amzar (Feature 1 side) and Khairul (coordination) before
 * integration. Feature 2 logic compiles against this interface and tests run
 * against a stub until the shared contract is finalised.
 *
 * Data sufficiency is explicit: a returned SpendRecord carries its status so
 * missing data is never silently interpreted as zero (Contracts §2.4).
 */
public interface F1ReadAdapter {

    enum RecordStatus { AVAILABLE, MISSING, INSUFFICIENT, STALE, UNAVAILABLE, NOT_APPLICABLE }

    enum TransactionType { INCOME, EXPENSE, REFUND }

    /** One validated transaction fact supplied by Feature 1. */
    record SpendRecord(
            String transactionId,
            TransactionType type,
            String transactionCategoryId,
            BigDecimal amount,
            LocalDate transactionDate,
            String originalExpenseRef, // refunds link to their original expense (BR-13, §13.8)
            RecordStatus status) {
    }

    /**
     * Returns validated transactions of the given type within the inclusive
     * date range. Never throws for "no data": it returns records with the
     * appropriate RecordStatus so the caller can distinguish missing from zero.
     */
    SpendRecord[] getTransactions(TransactionType type, LocalDate from, LocalDate to);

    /**
     * Returns eligible (Regular) income received in the range — Refunds and
     * Savings Interest are excluded by Feature 1's classification (BR-02/03).
     */
    SpendRecord[] getEligibleIncome(LocalDate from, LocalDate to);

    /**
     * Returns one validated transaction by stable id, or null when unknown.
     * Used to resolve the original Expense behind a Refund (CM-07).
     */
    SpendRecord getTransactionById(String transactionId);

    /**
     * Registers a listener for source-change events (add/edit/delete of
     * relevant transactions). Notification semantics (synchronous vs polling,
     * delivery guarantees) remain open per technical design §11.
     */
    void addChangeListener(Runnable listener);
}
