package com.errorocc8.smartstudentbudgettracker.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Structured, non-persisted quick-add preview. */
public record QuickAddPreview(boolean ready,String clarification,TransactionType type,String categoryId,
        String description,BigDecimal amount,LocalDate date) { }
