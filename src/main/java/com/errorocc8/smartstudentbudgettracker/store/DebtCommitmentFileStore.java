package com.errorocc8.smartstudentbudgettracker.store;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.Arrays;

import com.errorocc8.smartstudentbudgettracker.model.DebtCommitment;

public final class DebtCommitmentFileStore {
    private static final String HEADER="PENNY_WISE|1|DEBT_COMMITMENTS"; private final Path file;
    public DebtCommitmentFileStore(Path file){this.file=file;} public boolean exists(){return Files.exists(file);}
    public DebtCommitment[] load()throws IOException{if(!exists())throw new IOException("Commitment file missing.");String[] lines=Files.readString(file,StandardCharsets.UTF_8).split("\\R",-1);if(lines.length==0||!HEADER.equals(lines[0]))throw new IOException("Commitment header invalid.");DebtCommitment[] out=new DebtCommitment[Math.max(8,lines.length)];int n=0;try{for(int i=1;i<lines.length;i++){if(lines[i].isEmpty())continue;String[] f=TransactionFileStore.splitEscaped(lines[i]);if(f.length!=8||!"COMMITMENT".equals(f[0]))throw new IllegalArgumentException("Invalid commitment row.");out[n++]=new DebtCommitment(f[1],f[2],new BigDecimal(f[3]),f[4],nil(f[5])==null?null:LocalDate.parse(f[5]),LocalDate.parse(f[6]),nil(f[7])==null?null:LocalDate.parse(f[7]));}}catch(RuntimeException ex){throw new IOException("Invalid commitment data.",ex);}return Arrays.copyOf(out,n);}
    public void save(DebtCommitment[] all)throws IOException{String[] lines=new String[all.length+1];lines[0]=HEADER;for(int i=0;i<all.length;i++){var c=all[i];lines[i+1]="COMMITMENT|"+e(c.id())+"|"+e(c.debtAccountId())+"|"+c.amount().toPlainString()+"|"+e(c.frequency())+"|"+(c.dueDate()==null?"\\N":c.dueDate())+"|"+c.effectiveFrom()+"|"+(c.effectiveTo()==null?"\\N":c.effectiveTo());}Files.createDirectories(file.toAbsolutePath().getParent());Path tmp=file.resolveSibling(file.getFileName()+".tmp");Files.writeString(tmp,String.join(System.lineSeparator(),lines)+System.lineSeparator(),StandardCharsets.UTF_8);try{Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException ex){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}}
    private static String e(String s){return TransactionFileStore.escapeField(s);}private static String nil(String s){return "\\N".equals(s)?null:s;}
}
