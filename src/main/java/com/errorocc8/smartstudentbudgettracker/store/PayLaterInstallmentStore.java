package com.errorocc8.smartstudentbudgettracker.store;

import java.util.Arrays;

import com.errorocc8.smartstudentbudgettracker.model.PayLaterInstallment;

public final class PayLaterInstallmentStore {
    private PayLaterInstallment[] values=new PayLaterInstallment[8];private int count;
    public PayLaterInstallment[] getAll(){return Arrays.copyOf(values,count);}
    public PayLaterInstallment find(String id){for(int i=0;i<count;i++)if(values[i].id().equals(id))return values[i];return null;}
    public void replaceAll(PayLaterInstallment[] all){if(all==null)throw new IllegalArgumentException("Installments required.");PayLaterInstallment[] n=new PayLaterInstallment[Math.max(8,all.length)];for(int i=0;i<all.length;i++){if(all[i]==null)throw new IllegalArgumentException("Installment cannot be null.");for(int j=0;j<i;j++)if(n[j].id().equals(all[i].id()))throw new IllegalArgumentException("Duplicate installment ID.");n[i]=all[i];}values=n;count=all.length;}
    public void add(PayLaterInstallment v){if(find(v.id())!=null)throw new IllegalArgumentException("Installment ID already exists.");if(count==values.length)values=Arrays.copyOf(values,values.length*2);values[count++]=v;}
    public boolean replace(String id,PayLaterInstallment v){for(int i=0;i<count;i++)if(values[i].id().equals(id)){values[i]=v;return true;}return false;}
}
