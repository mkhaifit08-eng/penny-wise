package com.errorocc8.smartstudentbudgettracker.model;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.Objects;

/** Selected-month activity alongside the current financial position. */
public record FinancialSummary(YearMonth period, BigDecimal totalIncome, BigDecimal grossExpenses,
        BigDecimal refundReceived, BigDecimal netExpenses, BigDecimal netCashFlow,
        BigDecimal availableBalance, BigDecimal totalActualSavings) {
    public FinancialSummary {
        Objects.requireNonNull(period);
        Objects.requireNonNull(totalIncome);
        Objects.requireNonNull(grossExpenses);
        Objects.requireNonNull(refundReceived);
        Objects.requireNonNull(netExpenses);
        Objects.requireNonNull(netCashFlow);
        Objects.requireNonNull(availableBalance);
        Objects.requireNonNull(totalActualSavings);
    }
}
