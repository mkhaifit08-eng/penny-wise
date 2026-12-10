package com.errorocc8.smartstudentbudgettracker.store;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.util.Arrays;

import com.errorocc8.smartstudentbudgettracker.model.SavingsMovement;
import com.errorocc8.smartstudentbudgettracker.model.SavingsMovementType;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTarget;

/** Versioned UTF-8 TXT storage for savings targets and their internal movement history. */
public final class SavingsFileStore {
    private static final String HEADER = "PENNY_WISE|2|SAVINGS";
    private static final String LEGACY_HEADER = "PENNY_WISE|1|SAVINGS";
    private final Path file;

    public SavingsFileStore(Path file) { this.file = file; }
    public boolean exists() { return Files.exists(file); }

    public Snapshot load() throws IOException {
        if (!exists()) throw new IOException("Savings file is missing: " + file);
        String[] lines = Files.readString(file, StandardCharsets.UTF_8).split("\\R", -1);
        if (lines.length == 0 || (!HEADER.equals(lines[0]) && !LEGACY_HEADER.equals(lines[0])))
            throw new IOException("Savings header or schema version is invalid.");
        boolean legacy = LEGACY_HEADER.equals(lines[0]);
        SavingsTarget[] targets = new SavingsTarget[Math.max(8, lines.length)]; int targetCount = 0;
        SavingsMovement[] movements = new SavingsMovement[Math.max(16, lines.length)]; int movementCount = 0;
        try {
            for (int i = 1; i < lines.length; i++) {
                if (lines[i].isEmpty()) continue;
                String[] row = TransactionFileStore.splitEscaped(lines[i]);
                if ((!legacy && row.length == 5 || legacy && row.length == 4) && "TARGET".equals(row[0])) {
                    if (!legacy && !("true".equals(row[4]) || "false".equals(row[4])))
                        throw new IllegalArgumentException("Invalid target active state.");
                    SavingsTarget target = new SavingsTarget(row[1], row[2], new BigDecimal(row[3]),
                            legacy || Boolean.parseBoolean(row[4]));
                    for (int j = 0; j < targetCount; j++) if (targets[j].id().equals(target.id()))
                        throw new IllegalArgumentException("Duplicate savings target ID.");
                    targets[targetCount++] = target;
                } else if (row.length == 6 && "MOVE".equals(row[0])) {
                    String sourceId = "\\N".equals(row[3]) ? null : row[3];
                    String destinationId = "\\N".equals(row[4]) ? null : row[4];
                    movements[movementCount++] = new SavingsMovement(LocalDate.parse(row[1]),
                            SavingsMovementType.valueOf(row[2]), sourceId, destinationId, new BigDecimal(row[5]));
                } else throw new IllegalArgumentException("Invalid savings row.");
            }
        } catch (RuntimeException ex) { throw new IOException("Invalid savings data.", ex); }
        return new Snapshot(Arrays.copyOf(targets, targetCount), Arrays.copyOf(movements, movementCount));
    }

    public void save(SavingsTarget[] targets, SavingsMovement[] movements) throws IOException {
        String[] lines = new String[1 + targets.length + movements.length]; lines[0] = HEADER;
        int row = 1;
        for (SavingsTarget target : targets) {
            if (target == null) throw new IllegalArgumentException("Target list contains null.");
            lines[row++] = "TARGET|" + TransactionFileStore.escapeField(target.id()) + "|"
                    + TransactionFileStore.escapeField(target.name()) + "|" + target.targetAmount().toPlainString()
                    + "|" + target.active();
        }
        for (SavingsMovement movement : movements) {
            if (movement == null) throw new IllegalArgumentException("Movement list contains null.");
            lines[row++] = "MOVE|" + movement.date() + "|" + movement.type().name() + "|"
                    + (movement.sourceTargetId() == null ? "\\N" : TransactionFileStore.escapeField(movement.sourceTargetId()))
                    + "|" + (movement.destinationTargetId() == null ? "\\N" : TransactionFileStore.escapeField(movement.destinationTargetId()))
                    + "|" + movement.amount().toPlainString();
        }
        Path parent = file.toAbsolutePath().getParent(); Files.createDirectories(parent);
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, String.join(System.lineSeparator(), lines) + System.lineSeparator(), StandardCharsets.UTF_8);
        try { Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
        catch (java.nio.file.AtomicMoveNotSupportedException ex) { Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING); }
    }

    public record Snapshot(SavingsTarget[] targets, SavingsMovement[] movements) {
        public Snapshot { targets = targets.clone(); movements = movements.clone(); }
        @Override public SavingsTarget[] targets() { return targets.clone(); }
        @Override public SavingsMovement[] movements() { return movements.clone(); }
    }
}
