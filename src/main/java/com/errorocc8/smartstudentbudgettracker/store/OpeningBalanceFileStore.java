package com.errorocc8.smartstudentbudgettracker.store;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Arrays;

import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTargetOpeningAllocation;

/** Provisional TXT persistence for the single opening-balance record. */
public final class OpeningBalanceFileStore {
    private static final String HEADER = "PENNY_WISE|1|OPENING_BALANCE";
    private final Path file;

    public OpeningBalanceFileStore(Path file) { this.file = file; }
    public boolean exists() { return Files.exists(file); }

    public OpeningBalance load() throws IOException {
        if (!exists()) throw new IOException("Opening balance file is missing: " + file);
        String[] lines = Files.readString(file, StandardCharsets.UTF_8).split("\\R", -1);
        if (lines.length < 2 || !HEADER.equals(lines[0]))
            throw new IOException("Opening balance header or schema version is invalid.");
        try {
            String[] base = TransactionFileStore.splitEscaped(lines[1]);
            if (base.length != 6 || !"OPENING".equals(base[0])) throw new IllegalArgumentException("Invalid opening record.");
            SavingsTargetOpeningAllocation[] allocations = new SavingsTargetOpeningAllocation[lines.length - 2];
            int count = 0;
            for (int i = 2; i < lines.length; i++) {
                if (lines[i].isEmpty()) continue;
                String[] row = TransactionFileStore.splitEscaped(lines[i]);
                if (row.length != 3 || !"TARGET".equals(row[0])) throw new IllegalArgumentException("Invalid allocation row.");
                allocations[count++] = new SavingsTargetOpeningAllocation(row[1], new BigDecimal(row[2]));
            }
            return new OpeningBalance(LocalDate.parse(base[1]), new BigDecimal(base[2]),
                    new BigDecimal(base[3]), new BigDecimal(base[4]), new BigDecimal(base[5]),
                    Arrays.copyOf(allocations, count));
        } catch (RuntimeException ex) {
            throw new IOException("Opening balance data is invalid.", ex);
        }
    }

    public void save(OpeningBalance record) throws IOException {
        SavingsTargetOpeningAllocation[] allocations = record.getTargetAllocations();
        String[] lines = new String[allocations.length + 2];
        lines[0] = HEADER;
        lines[1] = "OPENING|" + record.getStartDate() + "|" + record.getAvailableBalance().toPlainString()
                + "|" + record.getInitialActualSavings().toPlainString() + "|"
                + record.getEmergencySavings().toPlainString() + "|" + record.getUnallocatedSavings().toPlainString();
        for (int i = 0; i < allocations.length; i++)
            lines[i + 2] = "TARGET|" + TransactionFileStore.escapeField(allocations[i].targetId()) + "|"
                    + allocations[i].amount().toPlainString();
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, String.join(System.lineSeparator(), lines) + System.lineSeparator(), StandardCharsets.UTF_8);
        try { Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
        catch (java.nio.file.AtomicMoveNotSupportedException ex) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
