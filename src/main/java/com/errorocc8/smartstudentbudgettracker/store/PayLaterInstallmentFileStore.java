package com.errorocc8.smartstudentbudgettracker.store;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.Arrays;

import com.errorocc8.smartstudentbudgettracker.model.PayLaterInstallment;

public final class PayLaterInstallmentFileStore {
    private static final String HEADER="PENNY_WISE|2|PAYLATER_INSTALLMENTS";private static final String LEGACY="PENNY_WISE|1|PAYLATER_INSTALLMENTS";private final Path file;
    public PayLaterInstallmentFileStore(Path file){this.file=file;}public boolean exists(){return Files.exists(file);}
    public PayLaterInstallment[] load()throws IOException{if(!exists())throw new IOException("Installment file missing.");String[] lines=Files.readString(file,StandardCharsets.UTF_8).split("\\R",-1);if(lines.length==0||(!HEADER.equals(lines[0])&&!LEGACY.equals(lines[0])))throw new IOException("Installment header invalid.");PayLaterInstallment[] out=new PayLaterInstallment[Math.max(8,lines.length)];int n=0;try{for(int i=1;i<lines.length;i++){if(lines[i].isEmpty())continue;String[] f=TransactionFileStore.splitEscaped(lines[i]);if(!"INSTALMENT".equals(f[0])||(HEADER.equals(lines[0])&&f.length!=8)||(LEGACY.equals(lines[0])&&f.length!=7))throw new IllegalArgumentException("Invalid installment row.");LocalDate verified=LEGACY.equals(lines[0])||"\\N".equals(f[6])?null:LocalDate.parse(f[6]);out[n++]=new PayLaterInstallment(f[1],f[2],new BigDecimal(f[3]),LocalDate.parse(f[4]),new BigDecimal(f[5]),verified,f[LEGACY.equals(lines[0])?6:7]);}}catch(RuntimeException ex){throw new IOException("Invalid installment data.",ex);}return Arrays.copyOf(out,n);}
    public void save(PayLaterInstallment[] all)throws IOException{String[] lines=new String[all.length+1];lines[0]=HEADER;for(int i=0;i<all.length;i++){var x=all[i];lines[i+1]="INSTALMENT|"+e(x.id())+"|"+e(x.debtAccountId())+"|"+x.amount().toPlainString()+"|"+x.dueDate()+"|"+x.outstandingAmount().toPlainString()+"|"+(x.outstandingVerifiedAsOf()==null?"\\N":x.outstandingVerifiedAsOf())+"|"+e(x.verificationNote());}Files.createDirectories(file.toAbsolutePath().getParent());Path tmp=file.resolveSibling(file.getFileName()+".tmp");Files.writeString(tmp,String.join(System.lineSeparator(),lines)+System.lineSeparator(),StandardCharsets.UTF_8);try{Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException ex){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}}
    private static String e(String s){return TransactionFileStore.escapeField(s);}
}
