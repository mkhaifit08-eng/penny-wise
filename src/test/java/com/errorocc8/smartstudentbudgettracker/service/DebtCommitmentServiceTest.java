package com.errorocc8.smartstudentbudgettracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.model.*;
import com.errorocc8.smartstudentbudgettracker.store.*;

class DebtCommitmentServiceTest {
    @TempDir Path directory;
    @Test void storesExpectedCommitmentSeparatelyAndAllowsUnknownDueDate() throws Exception {
        var accounts=new DebtAccountStore(); var debtFile=new DebtAccountFileStore(directory.resolve("debts.txt"));
        var debtService=new DebtAccountService(accounts,debtFile,()->"D-1");debtService.initializeEmpty(true);
        var account=debtService.create(DebtCategory.INFORMAL_DEBT,"Family loan",null,null,null,LocalDate.of(2026,12,3));
        var store=new DebtCommitmentStore();var file=new DebtCommitmentFileStore(directory.resolve("commitments.txt"));
        var service=new DebtCommitmentService(store,file,accounts,()->"C-1");service.initializeEmpty(true);
        var item=service.add(account.id(),new BigDecimal("50"),"Monthly",null,LocalDate.of(2026,12,1),null);
        var reloaded=new DebtCommitmentService(new DebtCommitmentStore(),file,accounts,()->"unused");reloaded.loadExisting();
        assertEquals(item.id(),reloaded.getAll()[0].id());assertNull(reloaded.getAll()[0].dueDate());
        assertEquals(new BigDecimal("50.00"),reloaded.getAll()[0].amount());
        assertThrows(IllegalArgumentException.class,()->service.add("unknown",BigDecimal.TEN,"Monthly",null,LocalDate.now(),null));
    }
}
