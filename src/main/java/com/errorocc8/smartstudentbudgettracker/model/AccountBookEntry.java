package com.errorocc8.smartstudentbudgettracker.model;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One statement row, including the synthetic opening-balance row. */
public record AccountBookEntry(LocalDate date, String description, BigDecimal moneyOut,
        BigDecimal moneyIn, BigDecimal balance, String transactionId, boolean openingRow,
        String adjustmentId) {
    public AccountBookEntry(LocalDate date, String description, BigDecimal moneyOut,
            BigDecimal moneyIn, BigDecimal balance, String transactionId, boolean openingRow) {
        this(date, description, moneyOut, moneyIn, balance, transactionId, openingRow, null);
    }
}
