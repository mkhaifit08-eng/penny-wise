package com.errorocc8.smartstudentbudgettracker.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.function.Supplier;

import com.errorocc8.smartstudentbudgettracker.model.*;
import com.errorocc8.smartstudentbudgettracker.store.*;

/** Validates and persists the Debt Account foundation; it never infers principal changes from payments. */
public final class DebtAccountService {
    private final DebtAccountStore accounts; private final DebtAccountFileStore file; private final Supplier<String> idSupplier; private boolean ready;
    public DebtAccountService(DebtAccountStore accounts,DebtAccountFileStore file,Supplier<String> idSupplier){this.accounts=Objects.requireNonNull(accounts);this.file=Objects.requireNonNull(file);this.idSupplier=Objects.requireNonNull(idSupplier);}
    public void initializeEmpty(boolean confirmed)throws IOException{if(!confirmed)throw new IllegalStateException("Creating debt data requires confirmation.");if(file.exists())throw new IllegalStateException("Debt data exists; load it instead.");accounts.replaceAll(new DebtAccount[0]);accounts.replaceHistory(new DebtHistoryEntry[0]);file.save(accounts.getAll(),accounts.getHistory());ready=true;}
    public void loadExisting()throws IOException{DebtAccountFileStore.Snapshot loaded=file.loadSnapshot();accounts.replaceAll(loaded.accounts());accounts.replaceHistory(loaded.history());ready=true;}
    public DebtAccount[] getAll(){requireReady();return accounts.getAll();}
    public DebtHistoryEntry[] getHistory(){requireReady();return accounts.getHistory();}
    public DebtAccount create(DebtCategory category,String name,String notes,BigDecimal initialOutstanding,String balanceContext,LocalDate today)throws IOException{
        requireReady();Objects.requireNonNull(today);BigDecimal baseline=initialOutstanding;
        DebtAccount a=new DebtAccount(Objects.requireNonNull(idSupplier.get()),category,name,notes,DebtAccountStatus.OPEN,baseline,initialOutstanding,balanceContext,today,today);
        DebtAccount[] before=accounts.getAll();DebtHistoryEntry[] oldHistory=accounts.getHistory();accounts.add(a);record("CREATED",a);saveOrRollback(before,oldHistory);return a;
    }
    public boolean editDetails(String id,DebtCategory category,String name,String notes,LocalDate today)throws IOException{
        requireReady();DebtAccount a=accounts.findById(id);if(a==null)return false;
        DebtAccount updated=new DebtAccount(a.id(),category,name,notes,a.status(),a.baselineOutstanding(),a.currentOutstanding(),a.balanceContext(),a.createdDate(),today);
        replaceAndSave(id,updated,"DETAILS_UPDATED");return true;
    }
    public boolean updateOutstanding(String id,BigDecimal amount,String context,boolean confirmed,LocalDate today)throws IOException{
        requireReady();if(!confirmed)throw new IllegalStateException("Outstanding-balance updates require explicit confirmation.");
        DebtAccount a=accounts.findById(id);if(a==null)return false;if(amount==null)throw new IllegalArgumentException("Outstanding amount is required.");
        DebtAccount updated=new DebtAccount(a.id(),a.category(),a.accountName(),a.notes(),a.status(),
                a.baselineOutstanding()==null?amount:a.baselineOutstanding(),amount,context,a.createdDate(),today);
        replaceAndSave(id,updated,"OUTSTANDING_UPDATED");return true;
    }
    public boolean setStatus(String id,DebtAccountStatus status,boolean confirmed,LocalDate today)throws IOException{
        requireReady();if(!confirmed)throw new IllegalStateException("Account lifecycle changes require explicit user confirmation.");
        DebtAccount a=accounts.findById(id);if(a==null)return false;
        DebtAccount updated=new DebtAccount(a.id(),a.category(),a.accountName(),a.notes(),Objects.requireNonNull(status),a.baselineOutstanding(),a.currentOutstanding(),a.balanceContext(),a.createdDate(),today);
        replaceAndSave(id,updated,"STATUS_CHANGED");return true;
    }
    private void replaceAndSave(String id,DebtAccount value,String action)throws IOException{DebtAccount[] before=accounts.getAll();DebtHistoryEntry[] oldHistory=accounts.getHistory();accounts.replace(id,value);record(action,value);saveOrRollback(before,oldHistory);}
    private void record(String action,DebtAccount snapshot){int sequence=1;for(DebtHistoryEntry h:accounts.getHistory())if(h.accountId().equals(snapshot.id()))sequence=Math.max(sequence,h.sequence()+1);accounts.addHistory(new DebtHistoryEntry(snapshot.id(),sequence,action,snapshot));}
    private void saveOrRollback(DebtAccount[] before,DebtHistoryEntry[] oldHistory)throws IOException{try{file.save(accounts.getAll(),accounts.getHistory());}catch(IOException|RuntimeException ex){accounts.replaceAll(before);accounts.replaceHistory(oldHistory);if(ex instanceof IOException io)throw io;throw ex;}}
    private void requireReady(){if(!ready)throw new IllegalStateException("Load debt data or confirm an empty file first.");}
}
