package com.errorocc8.smartstudentbudgettracker.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Objects;

/** Expected recurring debt obligation, distinct from payments made. */
public record DebtCommitment(String id,String debtAccountId,BigDecimal amount,String frequency,
        LocalDate dueDate,LocalDate effectiveFrom,LocalDate effectiveTo) {
    public DebtCommitment {
        if(id==null||id.isBlank()||debtAccountId==null||debtAccountId.isBlank()) throw new IllegalArgumentException("Commitment and account IDs are required.");
        amount=Objects.requireNonNull(amount).setScale(2,RoundingMode.HALF_UP);
        if(amount.signum()<=0) throw new IllegalArgumentException("Commitment amount must be positive.");
        if(frequency==null||frequency.isBlank()) throw new IllegalArgumentException("Commitment frequency is required."); frequency=frequency.trim();
        Objects.requireNonNull(effectiveFrom);
        if(effectiveTo!=null&&effectiveTo.isBefore(effectiveFrom)) throw new IllegalArgumentException("Effective end cannot precede start.");
    }
}
