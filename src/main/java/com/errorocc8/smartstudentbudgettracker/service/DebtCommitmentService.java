package com.errorocc8.smartstudentbudgettracker.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.function.Supplier;

import com.errorocc8.smartstudentbudgettracker.model.*;
import com.errorocc8.smartstudentbudgettracker.store.*;

/** Maintains expected recurring debt obligations without creating or changing payment transactions. */
public final class DebtCommitmentService {
    private final DebtCommitmentStore commitments;private final DebtCommitmentFileStore file;private final DebtAccountStore accounts;private final Supplier<String> idSupplier;private boolean ready;
    public DebtCommitmentService(DebtCommitmentStore commitments,DebtCommitmentFileStore file,DebtAccountStore accounts,Supplier<String> idSupplier){this.commitments=Objects.requireNonNull(commitments);this.file=Objects.requireNonNull(file);this.accounts=Objects.requireNonNull(accounts);this.idSupplier=Objects.requireNonNull(idSupplier);}
    public void initializeEmpty(boolean confirmed)throws IOException{if(!confirmed)throw new IllegalStateException("Creating commitments requires confirmation.");if(file.exists())throw new IllegalStateException("Commitment file exists; load it instead.");commitments.replaceAll(new DebtCommitment[0]);file.save(commitments.getAll());ready=true;}
    public void loadExisting()throws IOException{DebtCommitment[] loaded=file.load();validateAccounts(loaded);commitments.replaceAll(loaded);ready=true;}
    public DebtCommitment[] getAll(){requireReady();return commitments.getAll();}
    public DebtCommitment add(String accountId,BigDecimal amount,String frequency,LocalDate dueDate,LocalDate from,LocalDate to)throws IOException{requireReady();requireAccount(accountId);DebtCommitment value=new DebtCommitment(Objects.requireNonNull(idSupplier.get()),accountId,amount,frequency,dueDate,from,to);DebtCommitment[] before=commitments.getAll();commitments.add(value);saveOrRollback(before);return value;}
    public boolean edit(String id,BigDecimal amount,String frequency,LocalDate dueDate,LocalDate from,LocalDate to)throws IOException{requireReady();DebtCommitment old=commitments.find(id);if(old==null)return false;DebtCommitment value=new DebtCommitment(id,old.debtAccountId(),amount,frequency,dueDate,from,to);DebtCommitment[] before=commitments.getAll();commitments.replace(id,value);saveOrRollback(before);return true;}
    private void validateAccounts(DebtCommitment[] values)throws IOException{for(DebtCommitment c:values)if(accounts.findById(c.debtAccountId())==null)throw new IOException("Commitment references an unknown debt account: "+c.id());}
    private void requireAccount(String id){DebtAccount account=accounts.findById(id);if(account==null)throw new IllegalArgumentException("Debt account does not exist.");if(account.status()!=DebtAccountStatus.OPEN)throw new IllegalStateException("Commitments can only be added to open debt accounts.");}
    private void saveOrRollback(DebtCommitment[] before)throws IOException{try{file.save(commitments.getAll());}catch(IOException|RuntimeException ex){commitments.replaceAll(before);if(ex instanceof IOException io)throw io;throw ex;}}
    private void requireReady(){if(!ready)throw new IllegalStateException("Load commitments or confirm an empty file first.");}
}
