package com.errorocc8.smartstudentbudgettracker.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.model.TransactionType;
import com.errorocc8.smartstudentbudgettracker.store.CategoryFileStore;
import com.errorocc8.smartstudentbudgettracker.store.CategoryStore;

class CategoryServiceTest {
    @TempDir Path directory;

    @Test
    void persistsAddRenameArchiveAndRejectsDuplicateNames() throws Exception {
        var categories = new CategoryStore();
        var file = new CategoryFileStore(directory.resolve("categories.txt"));
        var service = new CategoryService(categories, file,
                type -> type == TransactionType.INCOME ? "INC-CAT-0001" : "EXP-CAT-0001");
        service.initializeEmpty(true);
        service.add("Books", TransactionType.EXPENSE);
        assertThrows(IllegalArgumentException.class,
                () -> categories.addCustomCategory("EXP-CAT-0002", " books ", TransactionType.EXPENSE));
        service.rename("EXP-CAT-0001", "Textbooks");
        service.setActive("EXP-CAT-0001", false);

        var reloaded = new CategoryStore();
        new CategoryService(reloaded, file, type -> "INC-CAT-0002").loadExisting();
        assertEquals("Textbooks", reloaded.findById("EXP-CAT-0001").getName());
        assertFalse(reloaded.findById("EXP-CAT-0001").isActive());
    }

    @Test
    void missingFileIsNotSilentlyTreatedAsEmpty() {
        var service = new CategoryService(new CategoryStore(),
                new CategoryFileStore(directory.resolve("missing.txt")), type -> "EXP-CAT-0001");
        assertThrows(IOException.class, service::loadExisting);
    }
}
