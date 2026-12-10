package com.errorocc8.smartstudentbudgettracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.model.FinancialAdjustment;
import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTargetOpeningAllocation;
import com.errorocc8.smartstudentbudgettracker.model.TransactionRole;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;
import com.errorocc8.smartstudentbudgettracker.store.CategoryStore;
import com.errorocc8.smartstudentbudgettracker.store.TransactionFileStore;
import com.errorocc8.smartstudentbudgettracker.store.TransactionStore;

class RefundServiceTest {
    @TempDir Path directory;
    @Test void enforcesLinkedPartialRefundTotalAndPersistsLinks() throws Exception {
        LocalDate today = LocalDate.of(2026, 12, 3);
        var store = new TransactionStore(); var categories = new CategoryStore();
        var file = new TransactionFileStore(directory.resolve("transactions.txt"));
        var opening = new OpeningBalance(today, new BigDecimal("500"), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, new SavingsTargetOpeningAllocation[0]);
        var ordinary = new TransactionService(store, categories, () -> "TXN-0001", file,
                new AccountBookService(opening), () -> new FinancialAdjustment[0],
                () -> new com.errorocc8.smartstudentbudgettracker.model.DebtPaymentAllocation[0]);
        ordinary.initializeEmpty(true);
        var expense = ordinary.add(today, "Books", new BigDecimal("100"), TransactionType.EXPENSE,
                "STD-EXPENSE-EDUCATION", null, null, today);
        AtomicInteger next = new AtomicInteger(2);
        var refunds = new RefundService(store, categories, file, () -> "TXN-%04d".formatted(next.getAndIncrement()));
        var first = refunds.add(expense.getId(), today, "Partial", new BigDecimal("60"), null, null, today);
        refunds.add(expense.getId(), today, "Final partial", new BigDecimal("40"), null, null, today);
        assertEquals(TransactionRole.REFUND, first.getRole());
        assertEquals(expense.getId(), file.load()[1].getRelatedTransactionId());
        assertThrows(IllegalArgumentException.class,
                () -> refunds.add(expense.getId(), today, "Over limit", BigDecimal.ONE, null, null, today));
        assertThrows(IllegalStateException.class, () -> ordinary.delete(expense.getId(), true));
        assertEquals(3, file.load().length);
    }
}
