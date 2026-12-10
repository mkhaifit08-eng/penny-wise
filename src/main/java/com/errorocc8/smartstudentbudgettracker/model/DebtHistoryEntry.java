package com.errorocc8.smartstudentbudgettracker.model;

/** Immutable full account snapshot captured after a material Debt Account change. */
public record DebtHistoryEntry(String accountId,int sequence,String action,DebtAccount snapshot) {
    public DebtHistoryEntry { if(accountId==null||accountId.isBlank()||sequence<1||action==null||action.isBlank()||snapshot==null||!accountId.equals(snapshot.id()))throw new IllegalArgumentException("Invalid debt history entry."); }
}
