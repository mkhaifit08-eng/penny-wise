package com.errorocc8.smartstudentbudgettracker.budgetplanner.persistence;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.CorruptedDataFileException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.UnsupportedSchemaVersionException;

/**
 * Versioned TXT reader/writer per the approved TR-05 conventions and the
 * technical design §5: UTF-8, pipe delimiter, header block
 * (#FORMAT/#SCHEMA_VERSION/#ENTITY/#FIELDS), atomic tmp-then-move writes,
 * and quarantine recovery that never silently overwrites or silently
 * discards a corrupted financial data file.
 */
public class TxtFile {

    public static final int SUPPORTED_SCHEMA_VERSION = 1;
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final Path path;
    private final String entityName;
    private final String[] fieldNames;

    public TxtFile(Path path, String entityName, String[] fieldNames) {
        this.path = path;
        this.entityName = entityName;
        this.fieldNames = fieldNames.clone();
    }

    public Path getPath() {
        return path;
    }

    /**
     * Reads all records; each parsed line yields one String[] of unescaped
     * fields. Records are collected into a dynamically grown plain array
     * (System.arraycopy) — no Collections buffering (design Section 5).
     */
    public String[][] load() {
        if (!Files.exists(path)) {
            return new String[0][]; // first-time initialisation: legitimate empty state
        }
        String[][] records = new String[16][];
        int count = 0;
        try {
            var lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            int schemaVersion = -1;
            String entityHeader = null;
            String fieldsHeader = null;
            int dataStart = 0;
            boolean dataFound = false;
            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                if (line.startsWith("#FORMAT=")) {
                    if (!"budgetplanner-txt".equals(line.substring(8))) {
                        throw new CorruptedDataFileException("Unknown #FORMAT in " + path);
                    }
                } else if (line.startsWith("#SCHEMA_VERSION=")) {
                    schemaVersion = Integer.parseInt(line.substring("#SCHEMA_VERSION=".length()).trim());
                } else if (line.startsWith("#ENTITY=")) {
                    entityHeader = line.substring(8).trim();
                } else if (line.startsWith("#FIELDS=")) {
                    fieldsHeader = line.substring(8).trim();
                } else if (line.isBlank()) {
                    continue;
                } else {
                    dataStart = i;
                    dataFound = true;
                    break;
                }
            }
            if (!dataFound) {
                return new String[0][]; // header-only file: empty entity
            }
            if (schemaVersion == -1) {
                throw new CorruptedDataFileException("Missing #SCHEMA_VERSION header in " + path);
            }
            if (schemaVersion != SUPPORTED_SCHEMA_VERSION) {
                throw new UnsupportedSchemaVersionException(path.toString(), schemaVersion);
            }
            if (entityHeader != null && !entityHeader.equals(entityName)) {
                throw new CorruptedDataFileException("Entity header mismatch in " + path
                        + ": expected " + entityName + ", found " + entityHeader);
            }
            if (fieldsHeader != null && !fieldsHeader.equals(String.join("|", fieldNames))) {
                throw new CorruptedDataFileException("Field header mismatch in " + path);
            }
            for (int i = dataStart; i < lines.size(); i++) {
                String line = lines.get(i);
                if (line.isBlank()) {
                    continue;
                }
                if (count == records.length) {
                    String[][] bigger = new String[records.length * 2][];
                    System.arraycopy(records, 0, bigger, 0, count);
                    records = bigger;
                }
                records[count++] = splitRecord(line, path);
            }
        } catch (IOException | NumberFormatException e) {
            throw new CorruptedDataFileException("Cannot read " + path, e);
        }
        String[][] exact = new String[count][];
        System.arraycopy(records, 0, exact, 0, count);
        return exact;
    }

    /** Splits one record line on unescaped pipes and unescapes each field. */
    private String[] splitRecord(String line, Path path) {
        // two-pass split with a plain array: count unescaped-pipe boundaries
        // first, then fill (no Collections buffering, design Section 5).
        int fieldCount = 1;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\\' && i + 1 < line.length()) {
                i++; // skip escaped character (so \| is not a delimiter)
            } else if (c == '|') {
                fieldCount++;
            }
        }
        if (fieldCount != fieldNames.length) {
            throw new CorruptedDataFileException("Field count mismatch in " + path
                    + ": expected " + fieldNames.length + ", found " + fieldCount
                    + " in record: " + line);
        }
        String[] fields = new String[fieldCount];
        int idx = 0;
        StringBuilder current = new StringBuilder();
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\\' && i + 1 < line.length()) {
                current.append(c).append(line.charAt(++i)); // keep escape for unescape()
            } else if (c == '|') {
                fields[idx++] = TxtEscaper.unescape(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        fields[idx] = TxtEscaper.unescape(current.toString());
        return fields;
    }

    /** Atomic write: tmp file -> flush -> close -> ATOMIC_MOVE onto target. */
    public void store(String[][] records) {
        try {
            Path parent = path.getParent();
            if (parent != null && !Files.exists(parent)) {
                Files.createDirectories(parent);
            }
            Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
            try (var w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                w.write("#FORMAT=budgetplanner-txt");
                w.newLine();
                w.write("#SCHEMA_VERSION=" + SUPPORTED_SCHEMA_VERSION);
                w.newLine();
                w.write("#ENTITY=" + entityName);
                w.newLine();
                w.write("#FIELDS=" + String.join("|", fieldNames));
                w.newLine();
                for (String[] rec : records) {
                    if (rec.length != fieldNames.length) {
                        throw new CorruptedDataFileException("Record field count mismatch writing " + path);
                    }
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < rec.length; i++) {
                        if (i > 0) {
                            sb.append('|');
                        }
                        sb.append(TxtEscaper.escape(rec[i]));
                    }
                    w.write(sb.toString());
                    w.newLine();
                }
            }
            Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            // Persistence failure must be propagated; the operation must never
            // appear successful when its write failed (IA §9.2).
            throw new com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.BudgetPlannerException(
                    "Failed to persist " + path, e);
        }
    }

    /**
     * Quarantines this file to data/recovery/ with a timestamp and logs a
     * RecoveryEvent. The original content is preserved (moved, not deleted).
     */
    public void quarantine(String reason) {
        try {
            Path recoveryDir = path.getParent() == null
                    ? com.errorocc8.smartstudentbudgettracker.service.AppPaths.data().resolve("recovery")
                    : path.getParent().resolve("recovery");
            if (!Files.exists(recoveryDir)) {
                Files.createDirectories(recoveryDir);
            }
            String stamp = LocalDateTime.now().format(STAMP);
            Path target = recoveryDir.resolve(path.getFileName() + "-" + stamp + ".corrupted");
            if (Files.exists(path)) {
                Files.move(path, target, StandardCopyOption.ATOMIC_MOVE);
            }
            Path log = recoveryDir.resolve("recovery.log");
            try (var w = Files.newBufferedWriter(log, StandardCharsets.UTF_8,
                    java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND)) {
                w.write(LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"))
                        + " | " + entityName + " | " + reason + " | " + path + " | quarantined to " + target);
                w.newLine();
            }
        } catch (IOException e) {
            throw new com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.BudgetPlannerException(
                    "Recovery quarantine failed for " + path, e);
        }
    }
}
