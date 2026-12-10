package com.errorocc8.smartstudentbudgettracker.store;

import java.util.Arrays;

import com.errorocc8.smartstudentbudgettracker.model.DebtAccount;
import com.errorocc8.smartstudentbudgettracker.model.DebtHistoryEntry;

/** Array-backed in-memory debt account storage. */
public final class DebtAccountStore {
    private DebtAccount[] accounts = new DebtAccount[8];
    private int count;
    private DebtHistoryEntry[] history = new DebtHistoryEntry[8];
    private int historyCount;
    public int getCount() { return count; }
    public DebtAccount[] getAll() { return Arrays.copyOf(accounts, count); }
    public DebtHistoryEntry[] getHistory() { return Arrays.copyOf(history, historyCount); }
    public DebtAccount findById(String id) { for (int i=0;i<count;i++) if(accounts[i].id().equals(id)) return accounts[i]; return null; }
    public void replaceAll(DebtAccount[] values) {
        if(values==null) throw new IllegalArgumentException("Debt accounts are required.");
        DebtAccount[] next=new DebtAccount[Math.max(8,values.length)];
        for(int i=0;i<values.length;i++) { if(values[i]==null) throw new IllegalArgumentException("Debt account cannot be null.");
            for(int j=0;j<i;j++) if(next[j].id().equals(values[i].id())) throw new IllegalArgumentException("Duplicate debt account ID."); next[i]=values[i]; }
        accounts=next; count=values.length;
    }
    public void replaceHistory(DebtHistoryEntry[] values) { if(values==null)throw new IllegalArgumentException("History required.");history=Arrays.copyOf(values,Math.max(8,values.length));historyCount=values.length; }
    public void addHistory(DebtHistoryEntry entry) { if(historyCount==history.length)history=Arrays.copyOf(history,history.length*2);history[historyCount++]=entry; }
    public void add(DebtAccount value) {
        if(findById(value.id())!=null) throw new IllegalArgumentException("Debt account ID already exists.");
        if(count==accounts.length) accounts=Arrays.copyOf(accounts,accounts.length*2); accounts[count++]=value;
    }
    public boolean replace(String id, DebtAccount value) { for(int i=0;i<count;i++) if(accounts[i].id().equals(id)) { accounts[i]=value; return true; } return false; }
}
