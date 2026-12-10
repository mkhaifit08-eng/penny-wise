package com.errorocc8.smartstudentbudgettracker.service;

import java.io.IOException;
import java.util.Objects;
import java.util.function.Function;

import com.errorocc8.smartstudentbudgettracker.model.Category;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;
import com.errorocc8.smartstudentbudgettracker.store.CategoryFileStore;
import com.errorocc8.smartstudentbudgettracker.store.CategoryStore;

/** Coordinates custom category changes with provisional TXT persistence. */
public final class CategoryService {
    private final CategoryStore categories;
    private final CategoryFileStore fileStore;
    private final Function<TransactionType, String> idSupplier;
    private boolean ready;

    public CategoryService(CategoryStore categories, CategoryFileStore fileStore,
            Function<TransactionType, String> idSupplier) {
        this.categories = Objects.requireNonNull(categories);
        this.fileStore = Objects.requireNonNull(fileStore);
        this.idSupplier = Objects.requireNonNull(idSupplier);
    }

    public void loadExisting() throws IOException {
        categories.replaceCustomCategories(fileStore.load());
        ready = true;
    }

    /** Creates a new empty custom-category file only after explicit confirmation. */
    public void initializeEmpty(boolean userConfirmed) throws IOException {
        if (!userConfirmed) throw new IllegalStateException("Creating a new category file requires confirmation.");
        if (fileStore.exists()) throw new IllegalStateException("Category file already exists; load it instead.");
        categories.replaceCustomCategories(new Category[0]);
        fileStore.save(categories.getCustomCategories());
        ready = true;
    }

    public Category add(String name, TransactionType type) throws IOException {
        requireReady();
        Category[] before = categories.getCustomCategories();
        String id = Objects.requireNonNull(idSupplier.apply(type), "ID supplier returned no ID.");
        categories.addCustomCategory(id, name, type);
        persistOrRollback(before);
        return categories.findById(id);
    }

    public boolean rename(String id, String name) throws IOException {
        requireReady();
        Category[] before = categories.getCustomCategories();
        if (!categories.renameCustomCategory(id, name)) return false;
        persistOrRollback(before);
        return true;
    }

    public boolean setActive(String id, boolean active) throws IOException {
        requireReady();
        Category[] before = categories.getCustomCategories();
        if (!categories.setCustomCategoryActive(id, active)) return false;
        persistOrRollback(before);
        return true;
    }

    private void persistOrRollback(Category[] before) throws IOException {
        try {
            fileStore.save(categories.getCustomCategories());
        } catch (IOException | RuntimeException ex) {
            categories.replaceCustomCategories(before);
            if (ex instanceof IOException io) throw io;
            throw ex;
        }
    }

    private void requireReady() {
        if (!ready) throw new IllegalStateException("Load existing categories or confirm a new empty file first.");
    }
}
