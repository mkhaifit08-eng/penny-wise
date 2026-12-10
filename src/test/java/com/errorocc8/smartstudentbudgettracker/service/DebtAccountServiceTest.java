package com.errorocc8.smartstudentbudgettracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.model.DebtAccountStatus;
import com.errorocc8.smartstudentbudgettracker.model.DebtCategory;
import com.errorocc8.smartstudentbudgettracker.store.DebtAccountFileStore;
import com.errorocc8.smartstudentbudgettracker.store.DebtAccountStore;

class DebtAccountServiceTest {
    @TempDir Path directory;
    @Test void createsUpdatesAndReloadsAccountWithoutInferringPayments() throws Exception {
        var file=new DebtAccountFileStore(directory.resolve("debts.txt"));
        var service=new DebtAccountService(new DebtAccountStore(),file,()->"DEBT-1");
        service.initializeEmpty(true); LocalDate date=LocalDate.of(2026,12,3);
        var created=service.create(DebtCategory.EDUCATION_LOAN,"PTPTN",null,new BigDecimal("5000"),"User verified",date);
        service.updateOutstanding(created.id(),new BigDecimal("4800"),"Checked statement",true,date.plusDays(1));
        service.setStatus(created.id(),DebtAccountStatus.CLOSED,true,date.plusDays(1));
        var loaded=new DebtAccountService(new DebtAccountStore(),file,()->"unused"); loaded.loadExisting();
        assertEquals(new BigDecimal("5000.00"),loaded.getAll()[0].baselineOutstanding());
        assertEquals(new BigDecimal("4800.00"),loaded.getAll()[0].currentOutstanding());
        assertEquals(DebtAccountStatus.CLOSED,loaded.getAll()[0].status());
        assertEquals("Checked statement",loaded.getAll()[0].balanceContext());
        assertEquals(3,loaded.getHistory().length);
        assertEquals("CREATED",loaded.getHistory()[0].action());
        assertEquals("STATUS_CHANGED",loaded.getHistory()[2].action());
    }
    @Test void requiresConfirmationForOutstandingChanges() throws Exception {
        var service=new DebtAccountService(new DebtAccountStore(),new DebtAccountFileStore(directory.resolve("debts.txt")),()->"DEBT-1");
        service.initializeEmpty(true); LocalDate date=LocalDate.of(2026,12,3);
        var account=service.create(DebtCategory.CREDIT_CARD,"Card",null,null,null,date);
        assertThrows(IllegalStateException.class,()->service.updateOutstanding(account.id(),BigDecimal.TEN,"statement",false,date));
    }

    @Test void rollsBackAccountAndHistoryWhenLifecycleSaveFails() throws Exception {
        Path debtDirectory = directory.resolve("debt-data");
        var file = new DebtAccountFileStore(debtDirectory.resolve("debts.txt"));
        var service = new DebtAccountService(new DebtAccountStore(), file, () -> "DEBT-1");
        service.initializeEmpty(true);
        LocalDate date = LocalDate.of(2026, 12, 3);
        var account = service.create(DebtCategory.PERSONAL_LOAN, "Study loan", null,
                new BigDecimal("2000"), "User verified", date);
        Path savedDirectory = directory.resolve("saved-debt-data");
        Files.move(debtDirectory, savedDirectory);
        Files.writeString(debtDirectory, "blocks directory creation");

        assertThrows(java.io.IOException.class,
                () -> service.setStatus(account.id(), DebtAccountStatus.CLOSED, true, date.plusDays(1)));

        assertEquals(DebtAccountStatus.OPEN, service.getAll()[0].status());
        assertEquals(1, service.getHistory().length);
        assertEquals("CREATED", service.getHistory()[0].action());
        var persisted = new DebtAccountFileStore(savedDirectory.resolve("debts.txt")).loadSnapshot();
        assertEquals(DebtAccountStatus.OPEN, persisted.accounts()[0].status());
        assertEquals(1, persisted.history().length);
    }
}
