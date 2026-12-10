package com.errorocc8.smartstudentbudgettracker.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Objects;
import java.util.function.Supplier;

import com.errorocc8.smartstudentbudgettracker.model.*;
import com.errorocc8.smartstudentbudgettracker.store.*;

/** Tracks BNPL installment amounts and user-verified outstanding values, independent of payment events. */
public final class PayLaterInstallmentService {
    private final PayLaterInstallmentStore installments;private final PayLaterInstallmentFileStore file;private final DebtAccountStore accounts;private final Supplier<String> idSupplier;private boolean ready;
    public PayLaterInstallmentService(PayLaterInstallmentStore installments,PayLaterInstallmentFileStore file,DebtAccountStore accounts,Supplier<String> idSupplier){this.installments=Objects.requireNonNull(installments);this.file=Objects.requireNonNull(file);this.accounts=Objects.requireNonNull(accounts);this.idSupplier=Objects.requireNonNull(idSupplier);}
    public void initializeEmpty(boolean confirmed)throws IOException{if(!confirmed)throw new IllegalStateException("Creating installment data requires confirmation.");if(file.exists())throw new IllegalStateException("Installment file exists; load it instead.");installments.replaceAll(new PayLaterInstallment[0]);file.save(installments.getAll());ready=true;}
    public void loadExisting()throws IOException{PayLaterInstallment[] all=file.load();for(var i:all)if(!isPayLater(i.debtAccountId()))throw new IOException("Installment references a non-BNPL account.");installments.replaceAll(all);ready=true;}
    public PayLaterInstallment[] getAll(){requireReady();return installments.getAll();}
    public PayLaterInstallment add(String accountId,BigDecimal amount,LocalDate dueDate,BigDecimal verifiedOutstanding,LocalDate verifiedAsOf,String note,boolean confirmed)throws IOException{requireReady();if(!confirmed)throw new IllegalStateException("Installment data requires user confirmation.");requireOpenPayLater(accountId);var item=new PayLaterInstallment(Objects.requireNonNull(idSupplier.get()),accountId,amount,dueDate,verifiedOutstanding,verifiedAsOf,note);PayLaterInstallment[] before=installments.getAll();installments.add(item);saveOrRollback(before);return item;}
    public boolean updateOutstanding(String id,BigDecimal verifiedOutstanding,LocalDate verifiedAsOf,String note,boolean confirmed)throws IOException{requireReady();if(!confirmed)throw new IllegalStateException("Outstanding installment updates require confirmation.");var old=installments.find(id);if(old==null)return false;var updated=new PayLaterInstallment(old.id(),old.debtAccountId(),old.amount(),old.dueDate(),verifiedOutstanding,verifiedAsOf,note);PayLaterInstallment[] before=installments.getAll();installments.replace(id,updated);saveOrRollback(before);return true;}
    public ArrearsAssessment assessArrears(String id,LocalDate asOfDate,LocalDate paymentsCompleteThrough){requireReady();Objects.requireNonNull(asOfDate);PayLaterInstallment item=installments.find(id);if(item==null)throw new IllegalArgumentException("Installment does not exist.");if(paymentsCompleteThrough==null||!paymentsCompleteThrough.equals(asOfDate)||item.outstandingVerifiedAsOf()==null||!item.outstandingVerifiedAsOf().equals(asOfDate))return new ArrearsAssessment(id,asOfDate,ArrearsStatus.INSUFFICIENT_EVIDENCE,BigDecimal.ZERO.setScale(2));if(!asOfDate.isAfter(item.dueDate())||item.outstandingAmount().signum()==0)return new ArrearsAssessment(id,asOfDate,ArrearsStatus.NO_ARREARS,BigDecimal.ZERO.setScale(2));return new ArrearsAssessment(id,asOfDate,ArrearsStatus.ARREARS,item.outstandingAmount());}
    private boolean isPayLater(String accountId){DebtAccount a=accounts.findById(accountId);return a!=null&&a.category()==DebtCategory.PAYLATER_BNPL;}
    private void requireOpenPayLater(String id){DebtAccount a=accounts.findById(id);if(a==null||a.category()!=DebtCategory.PAYLATER_BNPL||a.status()!=DebtAccountStatus.OPEN)throw new IllegalArgumentException("An open PayLater/BNPL account is required.");}
    private void saveOrRollback(PayLaterInstallment[] before)throws IOException{try{file.save(installments.getAll());}catch(IOException|RuntimeException ex){installments.replaceAll(before);if(ex instanceof IOException io)throw io;throw ex;}}
    private void requireReady(){if(!ready)throw new IllegalStateException("Load installments or confirm an empty file first.");}
}
