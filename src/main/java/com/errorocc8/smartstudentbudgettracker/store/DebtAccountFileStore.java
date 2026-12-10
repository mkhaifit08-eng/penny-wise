package com.errorocc8.smartstudentbudgettracker.store;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;

import com.errorocc8.smartstudentbudgettracker.model.*;

/** Versioned TXT persistence for debt account snapshots. */
public final class DebtAccountFileStore {
    private static final String HEADER="PENNY_WISE|2|DEBT_ACCOUNTS";
    private static final String LEGACY_HEADER="PENNY_WISE|1|DEBT_ACCOUNTS";
    private final Path file;
    public DebtAccountFileStore(Path file){this.file=file;}
    public boolean exists(){return Files.exists(file);}
    public DebtAccount[] load() throws IOException {
        return loadSnapshot().accounts();
    }
    public Snapshot loadSnapshot() throws IOException {
        if(!exists()) throw new IOException("Debt account file is missing: "+file);
        String[] lines=Files.readString(file,StandardCharsets.UTF_8).split("\\R",-1);
        if(lines.length==0||(!HEADER.equals(lines[0])&&!LEGACY_HEADER.equals(lines[0]))) throw new IOException("Debt account header or version is invalid.");
        DebtAccount[] result=new DebtAccount[Math.max(8,lines.length)]; int count=0;
        DebtHistoryEntry[] history=new DebtHistoryEntry[Math.max(8,lines.length)]; int historyCount=0;
        try { for(int i=1;i<lines.length;i++) { if(lines[i].isEmpty()) continue; String[] f=TransactionFileStore.splitEscaped(lines[i]);
            if("DEBT".equals(f[0])&&f.length==11) result[count++]=parseAccount(f,1);
            else if("HISTORY".equals(f[0])&&f.length==14&&!LEGACY_HEADER.equals(lines[0])) { DebtAccount s=parseAccount(f,4); history[historyCount++]=new DebtHistoryEntry(f[1],Integer.parseInt(f[2]),f[3],s); }
            else throw new IllegalArgumentException("Invalid debt row.");
        }} catch(RuntimeException ex){throw new IOException("Debt account data is invalid.",ex);}
        return new Snapshot(java.util.Arrays.copyOf(result,count),java.util.Arrays.copyOf(history,historyCount));
    }
    public void save(DebtAccount[] accounts) throws IOException {
        save(accounts,new DebtHistoryEntry[0]);
    }
    public void save(DebtAccount[] accounts,DebtHistoryEntry[] history) throws IOException {
        String[] lines=new String[accounts.length+history.length+1]; lines[0]=HEADER;int row=1;
        for(DebtAccount a:accounts) lines[row++]=accountRow("DEBT",a);
        for(DebtHistoryEntry h:history) lines[row++]="HISTORY|"+e(h.accountId())+"|"+h.sequence()+"|"+e(h.action())+"|"+accountRow("SNAP",h.snapshot()).substring(5);
        Files.createDirectories(file.toAbsolutePath().getParent()); Path tmp=file.resolveSibling(file.getFileName()+".tmp");
        Files.writeString(tmp,String.join(System.lineSeparator(),lines)+System.lineSeparator(),StandardCharsets.UTF_8);
        try{Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException ex){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}
    }
    private static DebtAccount parseAccount(String[] f,int start){return new DebtAccount(f[start],DebtCategory.valueOf(f[start+1]),f[start+2],nil(f[start+3]),DebtAccountStatus.valueOf(f[start+4]),money(f[start+5]),money(f[start+6]),nil(f[start+7]),LocalDate.parse(f[start+8]),LocalDate.parse(f[start+9]));}
    private static String accountRow(String marker,DebtAccount a){return marker+"|"+e(a.id())+"|"+a.category()+"|"+e(a.accountName())+"|"+n(a.notes())+"|"+a.status()+"|"+n(a.baselineOutstanding())+"|"+n(a.currentOutstanding())+"|"+n(a.balanceContext())+"|"+a.createdDate()+"|"+a.lastUpdatedDate();}
    public record Snapshot(DebtAccount[] accounts,DebtHistoryEntry[] history){public Snapshot{accounts=accounts.clone();history=history.clone();}@Override public DebtAccount[] accounts(){return accounts.clone();}@Override public DebtHistoryEntry[] history(){return history.clone();}}
    private static String e(String s){return TransactionFileStore.escapeField(s);} private static String n(String s){return s==null?"\\N":e(s);}
    private static String n(BigDecimal v){return v==null?"\\N":v.toPlainString();} private static String nil(String s){return "\\N".equals(s)?null:s;}
    private static BigDecimal money(String s){return "\\N".equals(s)?null:new BigDecimal(s);}
}
