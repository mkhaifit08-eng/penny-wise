package com.errorocc8.smartstudentbudgettracker.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.model.Category;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;

class CategoryFileStoreTest {
    @TempDir Path directory;

    @Test
    void roundTripsArchivedCustomCategory() throws Exception {
        CategoryStore categories = new CategoryStore();
        categories.addCustomCategory("EXP-CAT-0001", "Cafe | snacks", TransactionType.EXPENSE);
        categories.renameCustomCategory("EXP-CAT-0001", "Cafe\\snacks");
        categories.setCustomCategoryActive("EXP-CAT-0001", false);
        CategoryFileStore file = new CategoryFileStore(directory.resolve("categories.txt"));
        file.save(categories.getCustomCategories());
        CategoryStore restored = new CategoryStore();
        restored.replaceCustomCategories(file.load());
        Category loaded = restored.findById("EXP-CAT-0001");
        assertEquals("Cafe\\snacks", loaded.getName());
        assertEquals(TransactionType.EXPENSE, loaded.getTransactionType());
        assertFalse(loaded.isActive());
    }
}
