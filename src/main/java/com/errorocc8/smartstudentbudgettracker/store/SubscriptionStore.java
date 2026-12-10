package com.errorocc8.smartstudentbudgettracker.store;
import java.util.Arrays;

import com.errorocc8.smartstudentbudgettracker.model.Subscription;
public final class SubscriptionStore {
    private Subscription[] values=new Subscription[8];private int count;
    public Subscription[] getAll(){return Arrays.copyOf(values,count);}public Subscription find(String id){for(int i=0;i<count;i++)if(values[i].id().equals(id))return values[i];return null;}
    public void replaceAll(Subscription[] all){if(all==null)throw new IllegalArgumentException("Subscriptions required.");Subscription[] n=new Subscription[Math.max(8,all.length)];for(int i=0;i<all.length;i++){if(all[i]==null)throw new IllegalArgumentException("Subscription cannot be null.");for(int j=0;j<i;j++)if(n[j].id().equals(all[i].id()))throw new IllegalArgumentException("Duplicate subscription ID.");n[i]=all[i];}values=n;count=all.length;}
    public void add(Subscription v){if(find(v.id())!=null)throw new IllegalArgumentException("Subscription ID already exists.");if(count==values.length)values=Arrays.copyOf(values,values.length*2);values[count++]=v;}
    public boolean replace(String id,Subscription v){for(int i=0;i<count;i++)if(values[i].id().equals(id)){values[i]=v;return true;}return false;}
}
