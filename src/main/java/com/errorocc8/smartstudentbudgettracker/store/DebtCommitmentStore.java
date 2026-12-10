package com.errorocc8.smartstudentbudgettracker.store;

import java.util.Arrays;

import com.errorocc8.smartstudentbudgettracker.model.DebtCommitment;

/** Array-backed storage for distinct expected debt commitments. */
public final class DebtCommitmentStore {
    private DebtCommitment[] values=new DebtCommitment[8]; private int count;
    public DebtCommitment[] getAll(){return Arrays.copyOf(values,count);}
    public DebtCommitment find(String id){for(int i=0;i<count;i++)if(values[i].id().equals(id))return values[i];return null;}
    public void replaceAll(DebtCommitment[] all){if(all==null)throw new IllegalArgumentException("Commitments required.");DebtCommitment[] n=new DebtCommitment[Math.max(8,all.length)];for(int i=0;i<all.length;i++){if(all[i]==null)throw new IllegalArgumentException("Commitment cannot be null.");for(int j=0;j<i;j++)if(n[j].id().equals(all[i].id()))throw new IllegalArgumentException("Duplicate commitment ID.");n[i]=all[i];}values=n;count=all.length;}
    public void add(DebtCommitment value){if(find(value.id())!=null)throw new IllegalArgumentException("Commitment ID already exists.");if(count==values.length)values=Arrays.copyOf(values,values.length*2);values[count++]=value;}
    public boolean replace(String id,DebtCommitment value){for(int i=0;i<count;i++)if(values[i].id().equals(id)){values[i]=value;return true;}return false;}
}
