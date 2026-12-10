package com.errorocc8.smartstudentbudgettracker.store;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Arrays;

import com.errorocc8.smartstudentbudgettracker.model.PaymentMethod;
import com.errorocc8.smartstudentbudgettracker.model.Transaction;
import com.errorocc8.smartstudentbudgettracker.model.TransactionRole;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;

/** Provisional UTF-8 TXT persistence for Feature 1 transactions. */
public final class TransactionFileStore {
    private static final String HEADER = "PENNY_WISE|2|TRANSACTIONS";
    private static final String LEGACY_HEADER = "PENNY_WISE|1|TRANSACTIONS";
    private final Path file;

    public TransactionFileStore(Path file) {
        this.file = file;
    }

    public boolean exists() {
        return Files.exists(file);
    }

    public Transaction[] load() throws IOException {
        if (!Files.exists(file)) {
            throw new IOException("Transaction file is missing: " + file);
        }
        String[] lines = Files.readString(file, StandardCharsets.UTF_8).split("\\R", -1);
        if (lines.length == 0 || (!HEADER.equals(lines[0]) && !LEGACY_HEADER.equals(lines[0]))) {
            throw new IOException("Transaction file header or schema version is invalid.");
        }
        Transaction[] result = new Transaction[100];
        int count = 0;
        for (int lineNumber = 1; lineNumber < lines.length; lineNumber++) {
            String line = lines[lineNumber];
            if (line.isEmpty()) continue;
            String[] fields = splitEscaped(line);
            if ((LEGACY_HEADER.equals(lines[0]) && fields.length != 9)
                    || (HEADER.equals(lines[0]) && fields.length != 10))
                throw new IOException("Invalid transaction field count at line " + (lineNumber + 1));
            try {
                PaymentMethod method = fields[6].equals("\\N") ? null : PaymentMethod.valueOf(fields[6]);
                String notes = fields[7].equals("\\N") ? null : fields[7];
                TransactionRole role = TransactionRole.valueOf(fields[8]);
                String relatedId = fields.length == 10 && !fields[9].equals("\\N") ? fields[9] : null;
                Transaction transaction = new Transaction(fields[0], LocalDate.parse(fields[1]), fields[2],
                        new BigDecimal(fields[3]), TransactionType.valueOf(fields[4]), fields[5], method, notes, role, relatedId);
                if (count == result.length) result = Arrays.copyOf(result, result.length * 2);
                result[count++] = transaction;
            } catch (RuntimeException ex) {
                throw new IOException("Invalid transaction at line " + (lineNumber + 1), ex);
            }
        }
        return Arrays.copyOf(result, count);
    }

    public void save(Transaction[] transactions) throws IOException {
        String[] lines = new String[transactions.length + 1];
        lines[0] = HEADER;
        for (int i = 0; i < transactions.length; i++) {
            Transaction t = transactions[i];
            if (t == null) throw new IllegalArgumentException("Transaction list cannot contain null entries.");
            lines[i + 1] = escapeField(t.getId()) + "|" + escapeField(t.getDate().toString()) + "|" + escapeField(t.getDescription())
                    + "|" + escapeField(t.getAmount().toPlainString()) + "|" + escapeField(t.getType().name())
                    + "|" + escapeField(t.getCategoryId()) + "|" + (t.getPaymentMethod() == null ? "\\N" : escapeField(t.getPaymentMethod().name()))
                    + "|" + (t.getNotes() == null ? "\\N" : escapeField(t.getNotes())) + "|" + escapeField(t.getRole().name())
                    + "|" + (t.getRelatedTransactionId() == null ? "\\N" : escapeField(t.getRelatedTransactionId()));
        }
        Path parent = file.toAbsolutePath().getParent();
        Files.createDirectories(parent);
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, String.join(System.lineSeparator(), lines) + System.lineSeparator(), StandardCharsets.UTF_8);
        try { Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
        catch (java.nio.file.AtomicMoveNotSupportedException ex) { Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING); }
    }

    static String escapeField(String value) {
        return value.replace("\\", "\\\\").replace("|", "\\|").replace("\r", "\\r").replace("\n", "\\n");
    }

    static String[] splitEscaped(String line) throws IOException {
        String[] fields = new String[line.length() + 1];
        int fieldCount = 0;
        StringBuilder current = new StringBuilder();
        boolean escaped = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (escaped) {
                switch (c) {
                    case 'n' -> current.append('\n');
                    case 'r' -> current.append('\r');
                    case '|' -> current.append('|');
                    case '\\' -> current.append('\\');
                    default -> current.append('\\').append(c);
                }
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '|') {
                fields[fieldCount++] = current.toString();
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (escaped) throw new IOException("Incomplete escape sequence.");
        fields[fieldCount++] = current.toString();
        return Arrays.copyOf(fields, fieldCount);
    }
}
