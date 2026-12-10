package com.errorocc8.smartstudentbudgettracker.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.model.AdjustmentBucket;
import com.errorocc8.smartstudentbudgettracker.model.AdjustmentEntry;
import com.errorocc8.smartstudentbudgettracker.model.FinancialAdjustment;
import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTargetOpeningAllocation;
import com.errorocc8.smartstudentbudgettracker.model.Transaction;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;

class OpeningBalanceFileStoreTest {
    @TempDir Path directory;

    @Test
    void savesAndReloadsOpeningAmountsAndAllocations() throws Exception {
        var file = new OpeningBalanceFileStore(directory.resolve("opening.txt"));
        var service = new com.errorocc8.smartstudentbudgettracker.service.OpeningBalanceService(file,
                java.time.Clock.fixed(LocalDate.of(2026, 12, 2).atStartOfDay(java.time.ZoneId.systemDefault()).toInstant(), java.time.ZoneId.systemDefault()));
        var opening = service.initialize(new BigDecimal("200.00"),
                new BigDecimal("50.00"), new BigDecimal("10.00"), new BigDecimal("5.00"),
                new SavingsTargetOpeningAllocation[]{new SavingsTargetOpeningAllocation("TARGET-1", new BigDecimal("35.00"))});
        var loaded = new com.errorocc8.smartstudentbudgettracker.service.OpeningBalanceService(file).loadExisting();
        assertEquals(new BigDecimal("250.00"), loaded.getInitialTotalActualBalance());
        assertEquals(opening.getStartDate(), loaded.getStartDate());
        assertEquals("35.00", loaded.getTargetAllocations()[0].amount().toPlainString());
        service.editAvailableBalance(new BigDecimal("225.00"), new com.errorocc8.smartstudentbudgettracker.model.Transaction[0],
                new com.errorocc8.smartstudentbudgettracker.model.FinancialAdjustment[0]);
        assertEquals(new BigDecimal("50.00"), service.getOpeningBalance().getInitialActualSavings());
    }

    @Test
    void rejectsSavingsAllocationsThatDoNotEqualInitialSavings() {
        assertThrows(IllegalArgumentException.class, () -> new OpeningBalance(LocalDate.now(),
                BigDecimal.ZERO, new BigDecimal("10"), new BigDecimal("9"), BigDecimal.ZERO,
                new SavingsTargetOpeningAllocation[0]));
    }

    @Test
    void refusesOpeningBalanceEditThatWouldMakeAnExpenseUnaffordable() throws Exception {
        var file = new OpeningBalanceFileStore(directory.resolve("guarded-opening.txt"));
        LocalDate start = LocalDate.of(2026, 12, 2);
        var service = new com.errorocc8.smartstudentbudgettracker.service.OpeningBalanceService(file,
                java.time.Clock.fixed(start.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant(), java.time.ZoneId.systemDefault()));
        service.initialize(new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new SavingsTargetOpeningAllocation[0]);
        Transaction[] transactions = {new Transaction("TXN-0001", start, "expense", new BigDecimal("70"),
                TransactionType.EXPENSE, "STD-EXPENSE-OTHER", null, null)};
        assertThrows(IllegalArgumentException.class,
                () -> service.editAvailableBalance(new BigDecimal("50.00"), transactions,
                        new com.errorocc8.smartstudentbudgettracker.model.FinancialAdjustment[0]));
        assertEquals(new BigDecimal("100.00"), service.getOpeningBalance().getAvailableBalance());
    }

    @Test
    void includesAdjustmentsWhenValidatingAnOpeningBalanceEdit() throws Exception {
        LocalDate start = LocalDate.of(2026, 12, 2);
        var service = new com.errorocc8.smartstudentbudgettracker.service.OpeningBalanceService(
                new OpeningBalanceFileStore(directory.resolve("adjusted-opening.txt")),
                java.time.Clock.fixed(start.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant(), java.time.ZoneId.systemDefault()));
        service.initialize(new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new SavingsTargetOpeningAllocation[0]);
        Transaction[] transactions = {new Transaction("TXN-0001", start, "expense", new BigDecimal("20"),
                TransactionType.EXPENSE, "STD-EXPENSE-OTHER", null, null)};
        FinancialAdjustment[] adjustments = {new FinancialAdjustment("ADJ-0001", start, "Cash correction", null,
                new AdjustmentEntry[]{new AdjustmentEntry(AdjustmentBucket.AVAILABLE_BALANCE, null, new BigDecimal("-30"))})};

        assertThrows(IllegalArgumentException.class, () -> service.editAvailableBalance(
                new BigDecimal("40.00"), transactions, adjustments));
        assertEquals(new BigDecimal("100.00"), service.getOpeningBalance().getAvailableBalance());
    }

    @Test
    void accountBookReadsAvailableBalanceChangesFromOpeningService() throws Exception {
        LocalDate start = LocalDate.of(2026, 12, 2);
        var file = new OpeningBalanceFileStore(directory.resolve("live-opening.txt"));
        var service = new com.errorocc8.smartstudentbudgettracker.service.OpeningBalanceService(file,
                java.time.Clock.fixed(start.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant(), java.time.ZoneId.systemDefault()));
        service.initialize(new BigDecimal("80.00"), new BigDecimal("20.00"), new BigDecimal("10.00"),
                new BigDecimal("10.00"), new SavingsTargetOpeningAllocation[0]);
        var accountBook = service.accountBookService();
        assertEquals(new BigDecimal("80.00"), accountBook.currentAvailableBalance(new Transaction[0]));
        service.editAvailableBalance(new BigDecimal("120.00"), new Transaction[0],
                new com.errorocc8.smartstudentbudgettracker.model.FinancialAdjustment[0]);
        assertEquals(new BigDecimal("120.00"), accountBook.currentAvailableBalance(new Transaction[0]));
        assertEquals(new BigDecimal("20.00"), file.load().getInitialActualSavings());
    }
}
