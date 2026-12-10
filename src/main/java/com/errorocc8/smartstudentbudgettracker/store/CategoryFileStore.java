package com.errorocc8.smartstudentbudgettracker.store;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;

import com.errorocc8.smartstudentbudgettracker.model.Category;
import com.errorocc8.smartstudentbudgettracker.model.CustomCategory;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;

/** Provisional UTF-8 TXT persistence for custom categories only. */
public final class CategoryFileStore {
    private static final String HEADER = "PENNY_WISE|1|CUSTOM_CATEGORIES";
    private final Path file;

    public CategoryFileStore(Path file) {
        this.file = file;
    }

    public boolean exists() {
        return Files.exists(file);
    }

    public Category[] load() throws IOException {
        if (!Files.exists(file)) throw new IOException("Category file is missing: " + file);
        String[] lines = Files.readString(file, StandardCharsets.UTF_8).split("\\R", -1);
        if (lines.length == 0 || !HEADER.equals(lines[0]))
            throw new IOException("Category file header or schema version is invalid.");
        Category[] result = new Category[Math.max(1, lines.length - 1)];
        int count = 0;
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].isEmpty()) continue;
            String[] f = TransactionFileStore.splitEscaped(lines[i]);
            if (f.length != 4) throw new IOException("Invalid category field count at line " + (i + 1));
            try {
                TransactionType type = TransactionType.valueOf(f[1]);
                boolean active = switch (f[3]) {
                    case "ACTIVE" -> true;
                    case "ARCHIVED" -> false;
                    default -> throw new IllegalArgumentException("Invalid category status.");
                };
                result[count++] = new CustomCategory(f[0], f[2], type, active);
            } catch (RuntimeException ex) {
                throw new IOException("Invalid custom category at line " + (i + 1), ex);
            }
        }
        return Arrays.copyOf(result, count);
    }

    public void save(Category[] categories) throws IOException {
        String[] lines = new String[categories.length + 1];
        lines[0] = HEADER;
        for (int i = 0; i < categories.length; i++) {
            Category category = categories[i];
            if (category == null || category.isStandard())
                throw new IllegalArgumentException("Only custom categories may be persisted.");
            lines[i + 1] = TransactionFileStore.escapeField(category.getId()) + "|"
                    + category.getTransactionType().name() + "|"
                    + TransactionFileStore.escapeField(category.getName()) + "|"
                    + (category.isActive() ? "ACTIVE" : "ARCHIVED");
        }
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, String.join(System.lineSeparator(), lines) + System.lineSeparator(), StandardCharsets.UTF_8);
        try { Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
        catch (java.nio.file.AtomicMoveNotSupportedException ex) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
