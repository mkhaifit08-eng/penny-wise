package com.errorocc8.smartstudentbudgettracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.model.*;
import com.errorocc8.smartstudentbudgettracker.store.*;

class PayLaterInstallmentServiceTest {
    @TempDir Path directory;
    @Test void tracksVerifiedInstallmentAndDoesNotAssumePaymentReduction() throws Exception {
        LocalDate date=LocalDate.of(2026,12,3);var accounts=new DebtAccountStore();
        accounts.add(new DebtAccount("BNPL-1",DebtCategory.PAYLATER_BNPL,"Atome",null,DebtAccountStatus.OPEN,null,null,null,date,date));
        var file=new PayLaterInstallmentFileStore(directory.resolve("installments.txt"));var service=new PayLaterInstallmentService(new PayLaterInstallmentStore(),file,accounts,()->"INS-1");service.initializeEmpty(true);
        service.add("BNPL-1",new BigDecimal("300"),date.plusDays(30),new BigDecimal("300"),date,"Provider statement",true);
        var restored=new PayLaterInstallmentService(new PayLaterInstallmentStore(),file,accounts,()->"unused");restored.loadExisting();
        assertEquals(new BigDecimal("300.00"),restored.getAll()[0].outstandingAmount());
        assertEquals(date.plusDays(30),restored.getAll()[0].dueDate());
        assertThrows(IllegalStateException.class,()->service.updateOutstanding("INS-1",BigDecimal.ZERO,date,"paid",false));
        service.updateOutstanding("INS-1",BigDecimal.ZERO,date.plusDays(31),"Provider confirmed paid",true);
        assertEquals(BigDecimal.ZERO.setScale(2),file.load()[0].outstandingAmount());
        assertEquals(ArrearsStatus.NO_ARREARS,service.assessArrears("INS-1",date.plusDays(31),date.plusDays(31)).status());
    }
    @Test void staleOrUnconfirmedEvidenceCannotProduceAnArrearsFinding()throws Exception{
        LocalDate date=LocalDate.of(2026,12,3);var accounts=new DebtAccountStore();accounts.add(new DebtAccount("BNPL-1",DebtCategory.PAYLATER_BNPL,"Atome",null,DebtAccountStatus.OPEN,null,null,null,date,date));
        var service=new PayLaterInstallmentService(new PayLaterInstallmentStore(),new PayLaterInstallmentFileStore(directory.resolve("evidence.txt")),accounts,()->"I2");service.initializeEmpty(true);
        service.add("BNPL-1",BigDecimal.TEN,date.minusDays(1),BigDecimal.TEN,date,"verified",true);
        assertEquals(ArrearsStatus.INSUFFICIENT_EVIDENCE,service.assessArrears("I2",date,null).status());
        assertEquals(ArrearsStatus.INSUFFICIENT_EVIDENCE,service.assessArrears("I2",date.minusDays(-1),date).status());
    }
}
