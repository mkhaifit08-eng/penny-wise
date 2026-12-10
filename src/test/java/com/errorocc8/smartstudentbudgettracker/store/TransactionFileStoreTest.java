package com.errorocc8.smartstudentbudgettracker.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.model.Transaction;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;

class TransactionFileStoreTest {
    @TempDir Path directory;

    @Test
    void roundTripsEscapedTextAndDistinguishesNullFromEmpty() throws Exception {
        TransactionFileStore store = new TransactionFileStore(directory.resolve("transactions.txt"));
        Transaction original = new Transaction("TXN-0001", LocalDate.of(2026, 12, 2),
                "Lunch | cafe\\special\nwith friend", new BigDecimal("12.345"), TransactionType.EXPENSE,
                "STD-EXPENSE-FOOD-BEVERAGES", null, "");
        store.save(new Transaction[]{original});
        Transaction loaded = store.load()[0];
        assertEquals(original.getDescription(), loaded.getDescription());
        assertEquals(new BigDecimal("12.35"), loaded.getAmount());
        assertNull(loaded.getPaymentMethod());
        assertEquals("", loaded.getNotes());
    }
}
