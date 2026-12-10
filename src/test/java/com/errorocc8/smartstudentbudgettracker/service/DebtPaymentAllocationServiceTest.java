package com.errorocc8.smartstudentbudgettracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.model.*;
import com.errorocc8.smartstudentbudgettracker.store.*;

class DebtPaymentAllocationServiceTest {
    @TempDir Path directory;
    @Test void splitsRecordedExpenseAcrossAccountsWithoutChangingDebtOrTransaction() throws Exception {
        var txns=new TransactionStore();var expense=new Transaction("TXN-0001",LocalDate.of(2026,12,3),"Debt payment",new BigDecimal("100"),TransactionType.EXPENSE,"STD-EXPENSE-OTHER",null,null);txns.add(expense);
        var accounts=new DebtAccountStore();var debt=new DebtAccount("D1",DebtCategory.PERSONAL_LOAN,"Loan",null,DebtAccountStatus.OPEN,null,null,null,LocalDate.of(2026,12,1),LocalDate.of(2026,12,1));accounts.add(debt);
        var file=new DebtPaymentAllocationFileStore(directory.resolve("allocations.txt"));var store=new DebtPaymentAllocationStore();var next=new AtomicInteger(1);var service=new DebtPaymentAllocationService(store,file,accounts,txns,()->"A"+next.getAndIncrement());service.initializeEmpty(true);
        service.add(expense.getId(),debt.id(),new BigDecimal("60"));service.add(expense.getId(),debt.id(),new BigDecimal("40"));
        assertThrows(IllegalArgumentException.class,()->service.add(expense.getId(),debt.id(),BigDecimal.ONE));
        assertEquals(2,file.load().length);assertEquals(new BigDecimal("100.00"),txns.findById(expense.getId()).getAmount());assertEquals(2,service.getAll().length);
    }
    @Test void optionalInstallmentLinkMustMatchAccountAndCannotExceedInstallmentAmount() throws Exception {
        var txns=new TransactionStore();var expense=new Transaction("TXN-0010",LocalDate.of(2026,12,3),"Installment payment",new BigDecimal("20"),TransactionType.EXPENSE,"STD-EXPENSE-OTHER",null,null);txns.add(expense);
        var accounts=new DebtAccountStore();var debt=new DebtAccount("BNPL-1",DebtCategory.PAYLATER_BNPL,"Provider",null,DebtAccountStatus.OPEN,null,null,null,LocalDate.of(2026,12,1),LocalDate.of(2026,12,1));accounts.add(debt);
        var installments=new PayLaterInstallmentStore();installments.add(new PayLaterInstallment("I1",debt.id(),new BigDecimal("10"),LocalDate.of(2026,12,20),new BigDecimal("10"),LocalDate.of(2026,12,3),"verified"));
        var file=new DebtPaymentAllocationFileStore(directory.resolve("linked-allocations.txt"));var store=new DebtPaymentAllocationStore();var n=new AtomicInteger();var service=new DebtPaymentAllocationService(store,file,accounts,txns,installments,()->"L"+n.incrementAndGet());service.initializeEmpty(true);
        service.add(expense.getId(),debt.id(),"I1",new BigDecimal("7"));
        assertThrows(IllegalArgumentException.class,()->service.add(expense.getId(),debt.id(),"I1",new BigDecimal("4")));
        var loaded=file.load()[0];assertEquals("I1",loaded.installmentId());assertEquals(new BigDecimal("10.00"),installments.find("I1").outstandingAmount());
    }

    @Test void reloadRevalidatesExpenseAccountAndInstallmentReferencesAfterSourceChanges() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 3);
        var transactions = new TransactionStore();
        var expense = new Transaction("TXN-0020", date, "BNPL payment", new BigDecimal("20"),
                TransactionType.EXPENSE, "STD-EXPENSE-OTHER", null, null);
        transactions.add(expense);
        var accounts = new DebtAccountStore();
        var bnpl = new DebtAccount("BNPL-2", DebtCategory.PAYLATER_BNPL, "Provider", null,
                DebtAccountStatus.OPEN, null, null, null, date, date);
        accounts.add(bnpl);
        var installments = new PayLaterInstallmentStore();
        installments.add(new PayLaterInstallment("I-20", bnpl.id(), new BigDecimal("10"), date.plusDays(10),
                new BigDecimal("10"), date, "statement checked"));
        var file = new DebtPaymentAllocationFileStore(directory.resolve("reload-allocations.txt"));
        var service = new DebtPaymentAllocationService(new DebtPaymentAllocationStore(), file, accounts,
                transactions, installments, () -> "ALLOC-20");
        service.initializeEmpty(true);
        service.add(expense.getId(), bnpl.id(), "I-20", new BigDecimal("7"));

        var restarted = new DebtPaymentAllocationService(new DebtPaymentAllocationStore(), file, accounts,
                transactions, installments, () -> "UNUSED");
        restarted.loadExisting();
        assertEquals("I-20", restarted.getAll()[0].installmentId());

        transactions.replaceAll(new Transaction[]{new Transaction(expense.getId(), date, "Changed to income",
                new BigDecimal("20"), TransactionType.INCOME, "STD-INCOME-ALLOWANCE", null, null)});
        assertThrows(IOException.class, () -> new DebtPaymentAllocationService(new DebtPaymentAllocationStore(), file,
                accounts, transactions, installments, () -> "UNUSED").loadExisting());

        transactions.replaceAll(new Transaction[]{new Transaction(expense.getId(), date, "Reduced expense",
                new BigDecimal("5"), TransactionType.EXPENSE, "STD-EXPENSE-OTHER", null, null)});
        assertThrows(IOException.class, () -> new DebtPaymentAllocationService(new DebtPaymentAllocationStore(), file,
                accounts, transactions, installments, () -> "UNUSED").loadExisting());

        transactions.replaceAll(new Transaction[]{expense});
        accounts.replaceAll(new DebtAccount[0]);
        assertThrows(IOException.class, () -> new DebtPaymentAllocationService(new DebtPaymentAllocationStore(), file,
                accounts, transactions, installments, () -> "UNUSED").loadExisting());

        accounts.replaceAll(new DebtAccount[]{new DebtAccount(bnpl.id(), DebtCategory.PERSONAL_LOAN,
                "Reclassified provider", null, DebtAccountStatus.OPEN, null, null, null, date, date)});
        assertThrows(IOException.class, () -> new DebtPaymentAllocationService(new DebtPaymentAllocationStore(), file,
                accounts, transactions, installments, () -> "UNUSED").loadExisting());

        accounts.replaceAll(new DebtAccount[]{bnpl});
        assertThrows(IOException.class, () -> new DebtPaymentAllocationService(new DebtPaymentAllocationStore(), file,
                accounts, transactions, new PayLaterInstallmentStore(), () -> "UNUSED").loadExisting());
    }
}
