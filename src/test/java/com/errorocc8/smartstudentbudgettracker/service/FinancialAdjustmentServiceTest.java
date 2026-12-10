package com.errorocc8.smartstudentbudgettracker.service;
import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;import java.nio.file.Path;import java.time.LocalDate;import java.util.concurrent.atomic.AtomicInteger;import org.junit.jupiter.api.Test;import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.model.*;
import com.errorocc8.smartstudentbudgettracker.store.*;
class FinancialAdjustmentServiceTest{
 @TempDir Path directory;
 @Test void persistsConfirmedAdjustmentsAndDerivesAdjustedBalances()throws Exception{
  LocalDate date=LocalDate.of(2026,12,3);var opening=new OpeningBalance(date,new BigDecimal("100"),new BigDecimal("20"),new BigDecimal("10"),new BigDecimal("5"),new SavingsTargetOpeningAllocation[]{new SavingsTargetOpeningAllocation("T1",new BigDecimal("5"))});
  var savings=new SavingsService(new SavingsStore(),new SavingsFileStore(directory.resolve("savings.txt")),()->"T2");savings.initialize(opening,new SavingsTarget[]{new SavingsTarget("T1","Goal",new BigDecimal("50"))},true);
  var file=new FinancialAdjustmentFileStore(directory.resolve("adjustments.txt"));var store=new FinancialAdjustmentStore();var ids=new AtomicInteger();var service=new FinancialAdjustmentService(store,file,()->"A"+ids.incrementAndGet(),new AccountBookService(opening),savings);service.initializeEmpty(true);
  service.adjustAvailable(new BigDecimal("-30"),"Correction","Cash count",date,new Transaction[0],true);
  service.adjustSavings(new AdjustmentEntry[]{new AdjustmentEntry(AdjustmentBucket.UNALLOCATED_SAVINGS,null,new BigDecimal("-2")),new AdjustmentEntry(AdjustmentBucket.CUSTOM_TARGET,"T1",new BigDecimal("-1"))},"Correction",null,date,true);
  assertEquals(new BigDecimal("70.00"),service.currentAvailableBalance(new Transaction[0]));assertEquals(new BigDecimal("3.00"),service.currentSavingsBalance(AdjustmentBucket.UNALLOCATED_SAVINGS,null));assertEquals(new BigDecimal("4.00"),service.currentSavingsBalance(AdjustmentBucket.CUSTOM_TARGET,"T1"));assertEquals(2,file.load().length);
  assertThrows(IllegalArgumentException.class,()->service.adjustAvailable(new BigDecimal("-71"),"Overdraw",null,date,new Transaction[0],true));
 }
}
