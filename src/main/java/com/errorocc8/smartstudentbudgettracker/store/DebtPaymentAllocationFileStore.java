package com.errorocc8.smartstudentbudgettracker.store;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Arrays;

import com.errorocc8.smartstudentbudgettracker.model.DebtPaymentAllocation;

public final class DebtPaymentAllocationFileStore {
    private static final String HEADER="PENNY_WISE|2|DEBT_PAYMENT_ALLOCATIONS";private static final String LEGACY="PENNY_WISE|1|DEBT_PAYMENT_ALLOCATIONS";private final Path file;
    public DebtPaymentAllocationFileStore(Path file){this.file=file;}public boolean exists(){return Files.exists(file);}
    public DebtPaymentAllocation[] load()throws IOException{if(!exists())throw new IOException("Allocation file missing.");String[] lines=Files.readString(file,StandardCharsets.UTF_8).split("\\R",-1);if(lines.length==0||(!HEADER.equals(lines[0])&&!LEGACY.equals(lines[0])))throw new IOException("Allocation header invalid.");DebtPaymentAllocation[] out=new DebtPaymentAllocation[Math.max(8,lines.length)];int n=0;try{for(int i=1;i<lines.length;i++){if(lines[i].isEmpty())continue;String[] f=TransactionFileStore.splitEscaped(lines[i]);if(!"ALLOC".equals(f[0])||(LEGACY.equals(lines[0])&&f.length!=5)||(HEADER.equals(lines[0])&&f.length!=6))throw new IllegalArgumentException("Invalid allocation row.");String installment=LEGACY.equals(lines[0])||"\\N".equals(f[4])?null:f[4];out[n++]=new DebtPaymentAllocation(f[1],f[2],f[3],installment,new BigDecimal(f[LEGACY.equals(lines[0])?4:5]));}}catch(RuntimeException ex){throw new IOException("Invalid allocation data.",ex);}return Arrays.copyOf(out,n);}
    public void save(DebtPaymentAllocation[] all)throws IOException{String[] lines=new String[all.length+1];lines[0]=HEADER;for(int i=0;i<all.length;i++){var a=all[i];lines[i+1]="ALLOC|"+e(a.id())+"|"+e(a.transactionId())+"|"+e(a.debtAccountId())+"|"+(a.installmentId()==null?"\\N":e(a.installmentId()))+"|"+a.amount().toPlainString();}Files.createDirectories(file.toAbsolutePath().getParent());Path tmp=file.resolveSibling(file.getFileName()+".tmp");Files.writeString(tmp,String.join(System.lineSeparator(),lines)+System.lineSeparator(),StandardCharsets.UTF_8);try{Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException ex){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}}
    private static String e(String v){return TransactionFileStore.escapeField(v);}
}
