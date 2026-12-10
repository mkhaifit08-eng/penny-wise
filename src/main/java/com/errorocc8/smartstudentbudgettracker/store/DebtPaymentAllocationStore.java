package com.errorocc8.smartstudentbudgettracker.store;

import java.util.Arrays;

import com.errorocc8.smartstudentbudgettracker.model.DebtPaymentAllocation;

public final class DebtPaymentAllocationStore {
    private DebtPaymentAllocation[] values=new DebtPaymentAllocation[8];private int count;
    public DebtPaymentAllocation[] getAll(){return Arrays.copyOf(values,count);}
    public DebtPaymentAllocation find(String id){for(int i=0;i<count;i++)if(values[i].id().equals(id))return values[i];return null;}
    public void replaceAll(DebtPaymentAllocation[] all){if(all==null)throw new IllegalArgumentException("Allocations required.");DebtPaymentAllocation[] n=new DebtPaymentAllocation[Math.max(8,all.length)];for(int i=0;i<all.length;i++){if(all[i]==null)throw new IllegalArgumentException("Allocation cannot be null.");for(int j=0;j<i;j++)if(n[j].id().equals(all[i].id()))throw new IllegalArgumentException("Duplicate allocation ID.");n[i]=all[i];}values=n;count=all.length;}
    public void add(DebtPaymentAllocation v){if(find(v.id())!=null)throw new IllegalArgumentException("Allocation ID exists.");if(count==values.length)values=Arrays.copyOf(values,values.length*2);values[count++]=v;}
    public boolean replace(String id,DebtPaymentAllocation v){for(int i=0;i<count;i++)if(values[i].id().equals(id)){values[i]=v;return true;}return false;}
    public boolean remove(String id){for(int i=0;i<count;i++)if(values[i].id().equals(id)){for(int j=i;j<count-1;j++)values[j]=values[j+1];values[--count]=null;return true;}return false;}
}
