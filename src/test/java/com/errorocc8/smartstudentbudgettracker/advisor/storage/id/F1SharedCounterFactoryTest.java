package com.errorocc8.smartstudentbudgettracker.advisor.storage.id;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * C4-WP02 §9.4 Feature 1 integration tests: the three approved ID formats,
 * minimum width with natural expansion, supplier integration over the
 * shared manager, independent sequence allocation, entity-record
 * reconciliation, and built-in category exclusion.
 */
class F1SharedCounterFactoryTest {

    @TempDir
    Path tempDir;

    private F1SharedCounterFactory newFactory() {
        IdCounterManager manager = new IdCounterManager(
                tempDir.resolve("id_counters.txt"),
                tempDir.resolve("id_counters.txt.lock"));
        SharedCounterRegistry.registerAll(manager);
        try {
            InstallationState.write(tempDir.resolve("id_counters.txt"),
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return new F1SharedCounterFactory(manager);
    }

    @Test
    void transactionSupplierProducesApprovedTxnFormat() {
        F1SharedCounterFactory factory = newFactory();
        var supplier = factory.transactionIdSupplier();
        assertEquals("TXN-0001", supplier.get());
        assertEquals("TXN-0002", supplier.get());
        assertEquals("TXN-0003", supplier.get());
    }

    @Test
    void categoryFunctionProducesApprovedPrefixesPerType() {
        F1SharedCounterFactory factory = newFactory();
        var function = factory.categoryIdFunction();
        assertEquals("INC-CAT-0001", function.apply(
                com.errorocc8.smartstudentbudgettracker.model.TransactionType.INCOME));
        assertEquals("EXP-CAT-0001", function.apply(
                com.errorocc8.smartstudentbudgettracker.model.TransactionType.EXPENSE));
        assertEquals("INC-CAT-0002", function.apply(
                com.errorocc8.smartstudentbudgettracker.model.TransactionType.INCOME));
        assertThrows(IllegalArgumentException.class, () -> function.apply(null));
    }

    @Test
    void sequencesAreIndependentAndExpandNaturally() {
        F1SharedCounterFactory factory = newFactory();
        var transactions = factory.transactionIdSupplier();
        var categories = factory.categoryIdFunction();
        var income = categories.apply(
                com.errorocc8.smartstudentbudgettracker.model.TransactionType.INCOME);
        var expense = categories.apply(
                com.errorocc8.smartstudentbudgettracker.model.TransactionType.EXPENSE);
        // Independent: category allocations did not consume the TXN sequence.
        assertEquals("TXN-0001", transactions.get());
        // Sequence continuity within one counter.
        assertEquals("INC-CAT-0002", categories.apply(
                com.errorocc8.smartstudentbudgettracker.model.TransactionType.INCOME));
        // Natural expansion beyond width 4.
        IdCounterManager manager = factory.getSharedManager();
        long last = 0;
        for (int i = 0; i < 10000; i++) {
            last = manager.nextValue("F1_TRANSACTION");
        }
        assertEquals("TXN-10001", FeatureIdFormatter.txn(last));
    }

    @Test
    void builtInCategoryIdsNeverPassThroughTheCounter() {
        // Built-in STD-* IDs are code constants (CategoryStore seeds them);
        // they are not registry counters and the factory serves no STD- format.
        F1SharedCounterFactory factory = newFactory();
        var manager = factory.getSharedManager();
        assertThrows(IllegalStateException.class,
                () -> manager.nextValue("STD-INCOME-ALLOWANCE"),
                "built-in category identifiers are not registry counters");
    }
}
