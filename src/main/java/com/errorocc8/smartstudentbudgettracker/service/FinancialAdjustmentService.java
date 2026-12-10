package com.errorocc8.smartstudentbudgettracker.service;

import java.io.IOException;import java.math.BigDecimal;import java.time.LocalDate;import java.util.Objects;import java.util.function.Supplier;

import com.errorocc8.smartstudentbudgettracker.model.*;
import com.errorocc8.smartstudentbudgettracker.store.*;

/** Append-only, single-file manual financial adjustment ledger. */
public final class FinancialAdjustmentService {
    private final FinancialAdjustmentStore store;private final FinancialAdjustmentFileStore file;private final Supplier<String> ids;private final AccountBookService accountBook;private final SavingsService savings;private boolean ready;
    public FinancialAdjustmentService(FinancialAdjustmentStore store,FinancialAdjustmentFileStore file,Supplier<String> ids,AccountBookService accountBook,SavingsService savings){this.store=Objects.requireNonNull(store);this.file=Objects.requireNonNull(file);this.ids=Objects.requireNonNull(ids);this.accountBook=Objects.requireNonNull(accountBook);this.savings=Objects.requireNonNull(savings);}
    public void initializeEmpty(boolean confirmed)throws IOException{if(!confirmed)throw new IllegalStateException("Creating adjustment data requires confirmation.");if(file.exists())throw new IllegalStateException("Adjustment file exists; load it instead.");store.replaceAll(new FinancialAdjustment[0]);file.save(store.getAll());ready=true;}
    public void loadExisting()throws IOException{store.replaceAll(file.load());ready=true;}
    public FinancialAdjustment[] getAll(){requireReady();return store.getAll();}
    public BigDecimal currentAvailableBalance(Transaction[] transactions){requireReady();return accountBook.currentAvailableBalance(transactions,store.getAll());}
    public BigDecimal currentSavingsBalance(AdjustmentBucket bucket,String targetId){requireReady();if(bucket==AdjustmentBucket.AVAILABLE_BALANCE)throw new IllegalArgumentException("Use currentAvailableBalance for cash.");BigDecimal value=baseSavings(bucket,targetId);for(FinancialAdjustment a:store.getAll())for(AdjustmentEntry e:a.entries())if(e.bucket()==bucket&&Objects.equals(e.bucketId(),targetId))value=value.add(e.delta());return value;}
    public FinancialAdjustment adjustAvailable(BigDecimal delta,String reason,String explanation,LocalDate date,Transaction[] transactions,boolean confirmed)throws IOException{requireReady();confirm(confirmed);if(delta==null||delta.signum()==0)throw new IllegalArgumentException("Adjustment must be nonzero.");if(currentAvailableBalance(transactions).add(delta).signum()<0)throw new IllegalArgumentException("Available Balance cannot become negative.");return append(new FinancialAdjustment(nextId(),date,reason,explanation,new AdjustmentEntry[]{new AdjustmentEntry(AdjustmentBucket.AVAILABLE_BALANCE,null,delta)}));}
    public FinancialAdjustment adjustSavings(AdjustmentEntry[] entries,String reason,String explanation,LocalDate date,boolean confirmed)throws IOException{requireReady();confirm(confirmed);FinancialAdjustment adjustment=new FinancialAdjustment(nextId(),date,reason,explanation,entries);for(AdjustmentEntry e:adjustment.entries()){if(e.bucket()==AdjustmentBucket.CUSTOM_TARGET)savings.getTargetBalance(e.bucketId());BigDecimal current=currentSavingsBalance(e.bucket(),e.bucketId());if(e.delta().signum()<0&&current.compareTo(e.delta().abs())<0)throw new IllegalArgumentException("Adjustment exceeds the selected savings bucket.");}return append(adjustment);}
    private BigDecimal baseSavings(AdjustmentBucket bucket,String targetId){return switch(bucket){case EMERGENCY_SAVINGS->savings.getEmergencyBalance();case UNALLOCATED_SAVINGS->savings.getUnallocatedBalance();case CUSTOM_TARGET->savings.getTargetBalance(targetId);case AVAILABLE_BALANCE->throw new IllegalArgumentException("Available Balance is not a savings bucket.");};}
    private FinancialAdjustment append(FinancialAdjustment a)throws IOException{FinancialAdjustment[] before=store.getAll();store.add(a);try{file.save(store.getAll());}catch(IOException|RuntimeException ex){store.replaceAll(before);if(ex instanceof IOException io)throw io;throw ex;}return a;}
    private String nextId(){return Objects.requireNonNull(ids.get(),"Adjustment ID supplier returned no ID.");}
    private static void confirm(boolean value){if(!value)throw new IllegalStateException("Financial Adjustment requires explicit confirmation.");}
    private void requireReady(){if(!ready)throw new IllegalStateException("Load adjustments or confirm an empty file first.");}
}
