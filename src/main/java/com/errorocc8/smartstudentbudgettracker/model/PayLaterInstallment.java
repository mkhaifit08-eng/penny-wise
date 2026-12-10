package com.errorocc8.smartstudentbudgettracker.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;

/** Explicitly verified BNPL installment; payment events do not change its balance automatically. */
public record PayLaterInstallment(String id,String debtAccountId,BigDecimal amount,LocalDate dueDate,
        BigDecimal outstandingAmount,LocalDate outstandingVerifiedAsOf,String verificationNote) {
    public PayLaterInstallment {
        if(id==null||id.isBlank()||debtAccountId==null||debtAccountId.isBlank())throw new IllegalArgumentException("Installment and debt account IDs are required.");
        amount=money(amount,"Installment amount");outstandingAmount=money(outstandingAmount,"Outstanding installment amount");
        if(amount.signum()<=0)throw new IllegalArgumentException("Installment amount must be positive.");
        if(outstandingAmount.compareTo(amount)>0)throw new IllegalArgumentException("Outstanding installment cannot exceed its amount.");
        Objects.requireNonNull(dueDate,"Installment due date is required.");
        if(verificationNote==null||verificationNote.isBlank())throw new IllegalArgumentException("Verification note is required.");
    }
    public PayLaterInstallment(String id,String debtAccountId,BigDecimal amount,LocalDate dueDate,BigDecimal outstandingAmount,String verificationNote){this(id,debtAccountId,amount,dueDate,outstandingAmount,null,verificationNote);}
    private static BigDecimal money(BigDecimal v,String label){BigDecimal n=Objects.requireNonNull(v,label+" is required.").setScale(2,RoundingMode.HALF_UP);if(n.signum()<0)throw new IllegalArgumentException(label+" cannot be negative.");return n;}
}
