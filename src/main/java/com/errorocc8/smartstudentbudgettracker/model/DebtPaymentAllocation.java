package com.errorocc8.smartstudentbudgettracker.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Links part of an already-recorded Expense payment to a debt account; it is not a cash movement. */
public record DebtPaymentAllocation(String id,String transactionId,String debtAccountId,String installmentId,BigDecimal amount) {
    public DebtPaymentAllocation {
        if(id==null||id.isBlank()||transactionId==null||transactionId.isBlank()||debtAccountId==null||debtAccountId.isBlank())
            throw new IllegalArgumentException("Allocation, transaction, and debt account IDs are required.");
        amount=Objects.requireNonNull(amount).setScale(2,RoundingMode.HALF_UP);
        if(amount.signum()<=0)throw new IllegalArgumentException("Allocation amount must be positive.");
    }
    public DebtPaymentAllocation(String id,String transactionId,String debtAccountId,BigDecimal amount){this(id,transactionId,debtAccountId,null,amount);}
}
