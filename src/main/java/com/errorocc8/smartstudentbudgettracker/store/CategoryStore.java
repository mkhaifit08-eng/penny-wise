package com.errorocc8.smartstudentbudgettracker.store;

import java.util.Arrays;

import com.errorocc8.smartstudentbudgettracker.model.Category;
import com.errorocc8.smartstudentbudgettracker.model.CustomCategory;
import com.errorocc8.smartstudentbudgettracker.model.StandardCategory;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;

/** Separate in-memory category arrays for Income and Expense categories. */
public final class CategoryStore {
    private static final int INITIAL_CAPACITY = 100;
    private static final String SAVINGS_INTEREST_CATEGORY_ID = "STD-INCOME-SAVINGS-INTEREST";

    private Category[] incomeCategories = new Category[INITIAL_CAPACITY];
    private Category[] expenseCategories = new Category[INITIAL_CAPACITY];
    private int incomeCategoryCount;
    private int expenseCategoryCount;

    public CategoryStore() {
        seedStandardCategories();
    }

    public int getIncomeCategoryCount() {
        return incomeCategoryCount;
    }

    public int getExpenseCategoryCount() {
        return expenseCategoryCount;
    }

    public Category findById(String id) {
        Category incomeMatch = findInArray(incomeCategories, incomeCategoryCount, id);
        return incomeMatch != null ? incomeMatch : findInArray(expenseCategories, expenseCategoryCount, id);
    }

    public Category[] getIncomeCategories(boolean activeOnly) {
        return copyCategories(incomeCategories, incomeCategoryCount, activeOnly);
    }

    public Category[] getExpenseCategories(boolean activeOnly) {
        return copyCategories(expenseCategories, expenseCategoryCount, activeOnly);
    }

    public Category[] getCustomCategories() {
        Category[] result = new Category[getCustomCount()];
        int next = 0;
        for (Category category : incomeCategories) {
            if (category != null && !category.isStandard()) result[next++] = category;
        }
        for (Category category : expenseCategories) {
            if (category != null && !category.isStandard()) result[next++] = category;
        }
        return result;
    }

    /** Replaces custom categories while retaining the built-in list. */
    public void replaceCustomCategories(Category[] customCategories) {
        CategoryStore replacement = new CategoryStore();
        if (customCategories == null) throw new IllegalArgumentException("Custom category list is required.");
        for (Category category : customCategories) {
            if (category == null || category.isStandard())
                throw new IllegalArgumentException("Only custom categories may be loaded.");
            replacement.addCustomCategory(category.getId(), category.getName(), category.getTransactionType());
            if (!category.isActive()) replacement.setCustomCategoryActive(category.getId(), false);
        }
        incomeCategories = replacement.incomeCategories;
        expenseCategories = replacement.expenseCategories;
        incomeCategoryCount = replacement.incomeCategoryCount;
        expenseCategoryCount = replacement.expenseCategoryCount;
    }

    private int getCustomCount() {
        int count = 0;
        for (Category category : incomeCategories) if (category != null && !category.isStandard()) count++;
        for (Category category : expenseCategories) if (category != null && !category.isStandard()) count++;
        return count;
    }

    /**
     * Adds a custom category. The ID must already have been allocated by the
     * shared ID counter service; this class never edits id_counters.txt.
     */
    public void addCustomCategory(String id, String name, TransactionType type) {
        validateCustomId(id, type);
        if (findById(id) != null) {
            throw new IllegalArgumentException("Category ID already exists.");
        }
        String normalizedName = normalizeName(name);
        ensureNameAvailable(normalizedName, type, null);
        CustomCategory category = new CustomCategory(id, normalizedName, type, true);
        append(category);
    }

    public boolean renameCustomCategory(String id, String newName) {
        Category[] categories = arrayForId(id);
        int count = countForId(id);
        int index = findIndexById(categories, count, id);
        if (index < 0) {
            return false;
        }
        Category category = categories[index];
        if (category.isStandard()) {
            throw new IllegalArgumentException("Standard categories cannot be renamed.");
        }
        String normalizedName = normalizeName(newName);
        ensureNameAvailable(normalizedName, category.getTransactionType(), id);
        categories[index] = ((CustomCategory) category).withName(normalizedName);
        return true;
    }

    public boolean setCustomCategoryActive(String id, boolean active) {
        Category[] categories = arrayForId(id);
        int count = countForId(id);
        int index = findIndexById(categories, count, id);
        if (index < 0) {
            return false;
        }
        Category category = categories[index];
        if (category.isStandard()) {
            throw new IllegalArgumentException("Standard categories cannot be archived or deactivated.");
        }
        CustomCategory customCategory = (CustomCategory) category;
        categories[index] = customCategory.withActiveStatus(active);
        return true;
    }

    private void seedStandardCategories() {
        addStandard("STD-INCOME-ALLOWANCE", "Allowance", TransactionType.INCOME);
        addStandard("STD-INCOME-SCHOLARSHIP", "Scholarship", TransactionType.INCOME);
        addStandard("STD-INCOME-PART-TIME-JOB", "Part-time Job", TransactionType.INCOME);
        addStandard("STD-INCOME-FREELANCE", "Freelance", TransactionType.INCOME);
        addStandard("STD-INCOME-BUSINESS", "Business", TransactionType.INCOME);
        addStandard("STD-INCOME-GIFT", "Gift", TransactionType.INCOME);
        addStandard(SAVINGS_INTEREST_CATEGORY_ID, "Savings Interest", TransactionType.INCOME);
        addStandard("STD-INCOME-OTHER", "Other Income", TransactionType.INCOME);

        addStandard("STD-EXPENSE-FOOD-BEVERAGES", "Food & Beverages", TransactionType.EXPENSE);
        addStandard("STD-EXPENSE-TRANSPORTATION", "Transportation", TransactionType.EXPENSE);
        addStandard("STD-EXPENSE-EDUCATION", "Education", TransactionType.EXPENSE);
        addStandard("STD-EXPENSE-ACCOMMODATION", "Accommodation", TransactionType.EXPENSE);
        addStandard("STD-EXPENSE-UTILITIES", "Utilities", TransactionType.EXPENSE);
        addStandard("STD-EXPENSE-HEALTHCARE", "Healthcare", TransactionType.EXPENSE);
        addStandard("STD-EXPENSE-ENTERTAINMENT", "Entertainment", TransactionType.EXPENSE);
        addStandard("STD-EXPENSE-SHOPPING", "Shopping", TransactionType.EXPENSE);
        addStandard("STD-EXPENSE-PERSONAL-CARE", "Personal Care", TransactionType.EXPENSE);
        addStandard("STD-EXPENSE-OTHER", "Other Expense", TransactionType.EXPENSE);
    }

    private void addStandard(String id, String name, TransactionType type) {
        append(new StandardCategory(id, name, type));
    }

    private void append(Category category) {
        if (category.getTransactionType() == TransactionType.INCOME) {
            if (incomeCategoryCount == incomeCategories.length) {
                incomeCategories = Arrays.copyOf(incomeCategories, incomeCategories.length * 2);
            }
            incomeCategories[incomeCategoryCount++] = category;
        } else {
            if (expenseCategoryCount == expenseCategories.length) {
                expenseCategories = Arrays.copyOf(expenseCategories, expenseCategories.length * 2);
            }
            expenseCategories[expenseCategoryCount++] = category;
        }
    }

    private static Category[] copyCategories(Category[] source, int count, boolean activeOnly) {
        int resultCount = 0;
        for (int index = 0; index < count; index++) {
            if (!activeOnly || source[index].isActive()) {
                resultCount++;
            }
        }
        Category[] result = new Category[resultCount];
        int destinationIndex = 0;
        for (int index = 0; index < count; index++) {
            if (!activeOnly || source[index].isActive()) {
                result[destinationIndex++] = source[index];
            }
        }
        return result;
    }

    private static Category findInArray(Category[] categories, int count, String id) {
        int index = findIndexById(categories, count, id);
        return index < 0 ? null : categories[index];
    }

    private static int findIndexById(Category[] categories, int count, String id) {
        if (id == null) {
            return -1;
        }
        for (int index = 0; index < count; index++) {
            if (categories[index].getId().equals(id)) {
                return index;
            }
        }
        return -1;
    }

    private Category[] arrayForId(String id) {
        Category incomeMatch = findInArray(incomeCategories, incomeCategoryCount, id);
        return incomeMatch != null ? incomeCategories : expenseCategories;
    }

    private int countForId(String id) {
        Category incomeMatch = findInArray(incomeCategories, incomeCategoryCount, id);
        return incomeMatch != null ? incomeCategoryCount : expenseCategoryCount;
    }

    private void ensureNameAvailable(String name, TransactionType type, String ignoredId) {
        Category[] categories = type == TransactionType.INCOME ? incomeCategories : expenseCategories;
        int count = type == TransactionType.INCOME ? incomeCategoryCount : expenseCategoryCount;
        for (int index = 0; index < count; index++) {
            Category category = categories[index];
            if (!category.getId().equals(ignoredId)
                    && category.getName().trim().equalsIgnoreCase(name)) {
                throw new IllegalArgumentException("A category with this name already exists for this type.");
            }
        }
    }

    private static String normalizeName(String name) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Category name is required.");
        }
        return name.trim();
    }

    private static void validateCustomId(String id, TransactionType type) {
        String prefix = type == TransactionType.INCOME ? "INC-CAT-" : "EXP-CAT-";
        if (id == null || !id.matches(prefix + "\\d{4,}")) {
            throw new IllegalArgumentException("Custom category ID does not match its category type.");
        }
    }
}
