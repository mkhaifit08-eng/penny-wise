package com.errorocc8.smartstudentbudgettracker.store;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.model.SavingsMovement;
import com.errorocc8.smartstudentbudgettracker.model.SavingsMovementType;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTarget;

class SavingsFileStoreTest {
    @TempDir Path directory;

    @Test
    void escapesTextAndReloadsTypedRecords() throws Exception {
        var store = new SavingsFileStore(directory.resolve("savings.txt"));
        SavingsTarget[] targets = {new SavingsTarget("T|1", "Goal\\Name", new BigDecimal("250.00"))};
        SavingsMovement[] movements = {new SavingsMovement(LocalDate.of(2026, 12, 3),
                SavingsMovementType.UNALLOCATED_TO_TARGET, null, "T|1", new BigDecimal("2.25"))};
        store.save(targets, movements);
        var loaded = store.load();
        assertEquals("T|1", loaded.targets()[0].id());
        assertEquals("Goal\\Name", loaded.targets()[0].name());
        assertEquals(new BigDecimal("2.25"), loaded.movements()[0].amount());
        assertEquals(SavingsMovementType.UNALLOCATED_TO_TARGET, loaded.movements()[0].type());
        assertEquals(true, loaded.targets()[0].active());
    }

    @Test
    void rejectsMissingAndMalformedFiles() throws Exception {
        var missing = new SavingsFileStore(directory.resolve("missing.txt"));
        assertThrows(java.io.IOException.class, missing::load);
        Path malformedPath = directory.resolve("malformed.txt");
        Files.writeString(malformedPath, "PENNY_WISE|1|SAVINGS\nTARGET|id|name|0\n");
        assertThrows(java.io.IOException.class, () -> new SavingsFileStore(malformedPath).load());
    }

    @Test
    void readsLegacySavingsFileAsActiveTargets() throws Exception {
        Path legacyPath = directory.resolve("legacy.txt");
        Files.writeString(legacyPath, "PENNY_WISE|1|SAVINGS\nTARGET|OLD|Legacy%20goal|25.00\n");
        var loaded = new SavingsFileStore(legacyPath).load();
        assertEquals("OLD", loaded.targets()[0].id());
        assertEquals(true, loaded.targets()[0].active());
    }
}
