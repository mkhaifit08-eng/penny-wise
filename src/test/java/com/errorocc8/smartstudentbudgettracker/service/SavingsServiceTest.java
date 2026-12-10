package com.errorocc8.smartstudentbudgettracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
import com.errorocc8.smartstudentbudgettracker.model.SavingsMovementType;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTarget;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTargetOpeningAllocation;
import com.errorocc8.smartstudentbudgettracker.store.SavingsFileStore;
import com.errorocc8.smartstudentbudgettracker.store.SavingsStore;

class SavingsServiceTest {
    @TempDir Path directory;
    private static final LocalDate DATE = LocalDate.of(2026, 12, 3);

    private OpeningBalance opening() {
        return new OpeningBalance(DATE, new BigDecimal("200"), new BigDecimal("100"),
                new BigDecimal("20"), new BigDecimal("30"),
                new SavingsTargetOpeningAllocation[]{new SavingsTargetOpeningAllocation("TARGET-A", new BigDecimal("50"))});
    }

    @Test
    void initializesTransfersBetweenSavingsBucketsAndCalculatesGoalProgress() throws Exception {
        var file = new SavingsFileStore(directory.resolve("savings.txt"));
        var service = new SavingsService(new SavingsStore(), file, () -> "TARGET-B");
        service.initialize(opening(), new SavingsTarget[]{new SavingsTarget("TARGET-A", "Laptop", new BigDecimal("100"))}, true);
        service.createTarget("Trip", new BigDecimal("80"));
        service.transferUnallocatedToTarget("TARGET-A", new BigDecimal("10"), DATE);
        service.transferBetweenTargets("TARGET-A", "TARGET-B", new BigDecimal("15"), DATE);
        service.updateTargetAmount("TARGET-A", new BigDecimal("40"));

        assertEquals(new BigDecimal("20.00"), service.getEmergencyBalance());
        assertEquals(new BigDecimal("20.00"), service.getUnallocatedBalance());
        assertEquals(new BigDecimal("45.00"), service.getTargetBalance("TARGET-A"));
        assertEquals(new BigDecimal("15.00"), service.getTargetBalance("TARGET-B"));
        assertEquals(new BigDecimal("-5.00"), service.getTargetRemaining("TARGET-A"));
        assertEquals(new BigDecimal("112.50"), service.getTargetAchievementPercent("TARGET-A"));
        assertEquals(new BigDecimal("100.00"), service.getTotalActualSavings());
        assertEquals(2, service.getMovements().length);
    }

    @Test
    void rejectsInvalidTransfersWithoutChangingBalancesOrHistory() throws Exception {
        var service = new SavingsService(new SavingsStore(), new SavingsFileStore(directory.resolve("savings.txt")), () -> "TARGET-B");
        service.initialize(opening(), new SavingsTarget[]{new SavingsTarget("TARGET-A", "Laptop", new BigDecimal("100"))}, true);

        assertThrows(IllegalArgumentException.class,
                () -> service.transferUnallocatedToTarget("TARGET-A", new BigDecimal("31"), DATE));
        assertThrows(IllegalArgumentException.class,
                () -> service.transferBetweenTargets("TARGET-A", "TARGET-A", BigDecimal.ONE, DATE));
        assertThrows(IllegalArgumentException.class,
                () -> service.transferBetweenTargets("TARGET-A", "TARGET-B", BigDecimal.ONE, DATE));
        assertThrows(IllegalArgumentException.class,
                () -> service.transferUnallocatedToTarget("TARGET-A", BigDecimal.ZERO, DATE));
        assertEquals(new BigDecimal("30.00"), service.getUnallocatedBalance());
        assertEquals(new BigDecimal("50.00"), service.getTargetBalance("TARGET-A"));
        assertEquals(0, service.getMovements().length);
    }

    @Test
    void requiresConfirmationAndMatchingOpeningTargetMetadata() {
        var service = new SavingsService(new SavingsStore(), new SavingsFileStore(directory.resolve("savings.txt")), () -> "TARGET-B");
        SavingsTarget[] target = {new SavingsTarget("TARGET-A", "Laptop", new BigDecimal("100"))};
        assertThrows(IllegalStateException.class, () -> service.initialize(opening(), target, false));
        assertThrows(IllegalArgumentException.class, () -> service.initialize(opening(), new SavingsTarget[0], true));
    }

    @Test
    void reloadsTargetsMovementsAndBalancesFromTxtFile() throws Exception {
        var file = new SavingsFileStore(directory.resolve("savings.txt"));
        var original = new SavingsService(new SavingsStore(), file, () -> "TARGET-B");
        original.initialize(opening(), new SavingsTarget[]{new SavingsTarget("TARGET-A", "Laptop | fund", new BigDecimal("100"))}, true);
        original.createTarget("Trip", new BigDecimal("80"));
        original.transferUnallocatedToTarget("TARGET-A", new BigDecimal("12.50"), DATE);

        var reloaded = new SavingsService(new SavingsStore(), file, () -> "unused");
        reloaded.loadExisting(opening());
        assertEquals("Laptop | fund", reloaded.getTargets()[0].name());
        assertEquals(new BigDecimal("17.50"), reloaded.getUnallocatedBalance());
        assertEquals(new BigDecimal("62.50"), reloaded.getTargetBalance("TARGET-A"));
        assertEquals(new BigDecimal("100.00"), reloaded.getTotalActualSavings());
        assertEquals(1, reloaded.getMovements().length);
    }

    @Test
    void rollsBackInMemoryTargetWhenPersistenceFails() throws Exception {
        Path savingsDirectory = directory.resolve("savings-data");
        var file = new SavingsFileStore(savingsDirectory.resolve("savings.txt"));
        var service = new SavingsService(new SavingsStore(), file, () -> "TARGET-B");
        service.initialize(opening(), new SavingsTarget[]{new SavingsTarget("TARGET-A", "Laptop", new BigDecimal("100"))}, true);
        Files.move(savingsDirectory, directory.resolve("saved-data"));
        Files.writeString(savingsDirectory, "blocks directory creation");

        assertThrows(java.io.IOException.class, () -> service.createTarget("Trip", new BigDecimal("80")));
        assertEquals(1, service.getTargets().length);
        assertEquals("TARGET-A", service.getTargets()[0].id());
        assertEquals(new BigDecimal("100.00"), service.getTotalActualSavings());
    }

    @Test
    void movesTargetBalanceToUnallocatedAndRetainsArchivedId() throws Exception {
        var file = new SavingsFileStore(directory.resolve("savings.txt"));
        var service = new SavingsService(new SavingsStore(), file, () -> "TARGET-B");
        service.initialize(opening(), new SavingsTarget[]{new SavingsTarget("TARGET-A", "Laptop", new BigDecimal("100"))}, true);
        BigDecimal totalBefore = service.getTotalActualSavings();

        service.transferTargetToUnallocated("TARGET-A", new BigDecimal("20"), DATE);
        assertEquals(new BigDecimal("30.00"), service.getTargetBalance("TARGET-A"));
        assertEquals(new BigDecimal("50.00"), service.getUnallocatedBalance());
        assertEquals(totalBefore, service.getTotalActualSavings());

        assertEquals(true, service.deleteTarget("TARGET-A", DATE, true));
        assertEquals(new BigDecimal("0.00"), service.getTargetBalance("TARGET-A"));
        assertEquals(new BigDecimal("80.00"), service.getUnallocatedBalance());
        assertEquals(totalBefore, service.getTotalActualSavings());
        assertEquals(false, service.getTargets()[0].active());
        assertEquals(SavingsMovementType.TARGET_TO_UNALLOCATED, service.getMovements()[1].type());
        assertEquals(2, service.getMovements().length);
        assertEquals(false, service.deleteTarget("TARGET-A", DATE, true));
        assertThrows(IllegalArgumentException.class,
                () -> service.transferUnallocatedToTarget("TARGET-A", BigDecimal.ONE, DATE));

        var reloaded = new SavingsService(new SavingsStore(), file, () -> "TARGET-A");
        reloaded.loadExisting(opening());
        assertEquals("TARGET-A", reloaded.getTargets()[0].id());
        assertEquals(false, reloaded.getTargets()[0].active());
        assertEquals(new BigDecimal("80.00"), reloaded.getUnallocatedBalance());
        assertEquals(totalBefore, reloaded.getTotalActualSavings());
        assertThrows(IllegalArgumentException.class, () -> reloaded.createTarget("Reused", BigDecimal.TEN));
    }

    @Test
    void requiresConfirmationBeforeArchivingTarget() throws Exception {
        var service = new SavingsService(new SavingsStore(), new SavingsFileStore(directory.resolve("savings.txt")), () -> "TARGET-B");
        service.initialize(opening(), new SavingsTarget[]{new SavingsTarget("TARGET-A", "Laptop", new BigDecimal("100"))}, true);
        assertThrows(IllegalStateException.class, () -> service.deleteTarget("TARGET-A", DATE, false));
        assertEquals(true, service.getTargets()[0].active());
        assertEquals(0, service.getMovements().length);
    }

    @Test
    void rollsBackTargetDeletionWhenPersistenceFails() throws Exception {
        Path savingsDirectory = directory.resolve("savings-data");
        var file = new SavingsFileStore(savingsDirectory.resolve("savings.txt"));
        var service = new SavingsService(new SavingsStore(), file, () -> "TARGET-B");
        service.initialize(opening(), new SavingsTarget[]{new SavingsTarget("TARGET-A", "Laptop", new BigDecimal("100"))}, true);
        Files.move(savingsDirectory, directory.resolve("saved-data"));
        Files.writeString(savingsDirectory, "blocks directory creation");

        assertThrows(java.io.IOException.class, () -> service.deleteTarget("TARGET-A", DATE, true));
        assertEquals(true, service.getTargets()[0].active());
        assertEquals(0, service.getMovements().length);
        assertEquals(new BigDecimal("50.00"), service.getTargetBalance("TARGET-A"));
        assertEquals(new BigDecimal("30.00"), service.getUnallocatedBalance());
        assertEquals(new BigDecimal("100.00"), service.getTotalActualSavings());
    }
}
