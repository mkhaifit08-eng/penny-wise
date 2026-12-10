package com.errorocc8.smartstudentbudgettracker.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;

/** Immutable representation of an ordinary Income or Expense transaction. */
public final class Transaction {
    private final String id;
    private final LocalDate date;
    private final String description;
    private final BigDecimal amount;
    private final TransactionType type;
    private final String categoryId;
    private final PaymentMethod paymentMethod;
    private final String notes;
    private final TransactionRole role;
    private final String relatedTransactionId;

    public Transaction(
            String id,
            LocalDate date,
            String description,
            BigDecimal amount,
            TransactionType type,
            String categoryId,
            PaymentMethod paymentMethod,
            String notes) {
        this(id, date, description, amount, type, categoryId, paymentMethod, notes, TransactionRole.STANDARD, null);
    }

    public Transaction(String id, LocalDate date, String description, BigDecimal amount, TransactionType type,
            String categoryId, PaymentMethod paymentMethod, String notes, TransactionRole role, String relatedTransactionId) {
        if (id == null || !id.matches("TXN-\\d{4,}")) {
            throw new IllegalArgumentException("Transaction ID must use the TXN-0001 format.");
        }
        if (description == null || description.isBlank()) {
            throw new IllegalArgumentException("Transaction description is required.");
        }
        if (categoryId == null || categoryId.isBlank()) {
            throw new IllegalArgumentException("Transaction category is required.");
        }

        this.id = id;
        this.date = Objects.requireNonNull(date, "Transaction date is required.");
        this.description = description;
        this.amount = Objects.requireNonNull(amount, "Transaction amount is required.")
                .setScale(2, RoundingMode.HALF_UP);
        if (this.amount.signum() <= 0) {
            throw new IllegalArgumentException("Transaction amount must be greater than zero after rounding.");
        }
        this.type = Objects.requireNonNull(type, "Transaction type is required.");
        this.categoryId = categoryId;
        this.paymentMethod = paymentMethod;
        this.notes = notes;
        this.role = Objects.requireNonNull(role, "Transaction role is required.");
        if (role == TransactionRole.REFUND && (type != TransactionType.INCOME || relatedTransactionId == null || relatedTransactionId.isBlank()))
            throw new IllegalArgumentException("A Refund must be Income linked to an Expense.");
        if (role == TransactionRole.STANDARD && relatedTransactionId != null)
            throw new IllegalArgumentException("Standard transactions cannot have a related transaction.");
        this.relatedTransactionId = relatedTransactionId;
    }

    public String getId() {
        return id;
    }

    public LocalDate getDate() {
        return date;
    }

    public String getDescription() {
        return description;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public TransactionType getType() {
        return type;
    }

    public String getCategoryId() {
        return categoryId;
    }

    public PaymentMethod getPaymentMethod() {
        return paymentMethod;
    }

    public String getNotes() {
        return notes;
    }

    public TransactionRole getRole() {
        return role;
    }

    public String getRelatedTransactionId() { return relatedTransactionId; }
}
