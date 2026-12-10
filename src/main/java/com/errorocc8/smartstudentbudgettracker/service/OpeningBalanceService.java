package com.errorocc8.smartstudentbudgettracker.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.Clock;
import java.time.ZoneId;
import java.util.Objects;

import com.errorocc8.smartstudentbudgettracker.model.FinancialAdjustment;
import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTargetOpeningAllocation;
import com.errorocc8.smartstudentbudgettracker.model.Transaction;
import com.errorocc8.smartstudentbudgettracker.store.OpeningBalanceFileStore;

/** Owns initial opening setup and later Available Balance edits. */
public final class OpeningBalanceService {
    private final OpeningBalanceFileStore fileStore;
    private final Clock clock;
    private OpeningBalance openingBalance;

    public OpeningBalanceService(OpeningBalanceFileStore fileStore) {
        this(fileStore, Clock.system(ZoneId.of("Asia/Kuala_Lumpur")));
    }

    public OpeningBalanceService(OpeningBalanceFileStore fileStore, Clock clock) {
        this.fileStore = Objects.requireNonNull(fileStore);
        this.clock = Objects.requireNonNull(clock);
    }

    public OpeningBalance loadExisting() throws IOException {
        openingBalance = fileStore.load();
        return openingBalance;
    }

    public OpeningBalance initialize(BigDecimal availableBalance, BigDecimal initialActualSavings,
            BigDecimal emergencySavings, BigDecimal unallocatedSavings,
            SavingsTargetOpeningAllocation[] targetAllocations) throws IOException {
        if (fileStore.exists()) throw new IllegalStateException("Opening balance already exists; load it instead.");
        OpeningBalance created = new OpeningBalance(LocalDate.now(clock), availableBalance, initialActualSavings,
                emergencySavings, unallocatedSavings, targetAllocations);
        fileStore.save(created);
        openingBalance = created;
        return created;
    }

    public OpeningBalance getOpeningBalance() {
        if (openingBalance == null) throw new IllegalStateException("Opening balance has not been initialized.");
        return openingBalance;
    }

    /** Supplies a live opening-balance view to transaction validation and Account Book queries. */
    public AccountBookService accountBookService() {
        return new AccountBookService(this::getOpeningBalance);
    }

    /** Only Available Balance can be edited; start date and initial savings stay fixed. */
    /** Revalidates the edited opening amount against transactions and the current Financial Adjustments. */
    public OpeningBalance editAvailableBalance(BigDecimal newAmount, Transaction[] currentTransactions,
            FinancialAdjustment[] adjustments) throws IOException {
        OpeningBalance current = getOpeningBalance();
        OpeningBalance updated = current.withAvailableBalance(newAmount);
        new AccountBookService(updated).validateNonNegativeBalances(currentTransactions, adjustments);
        fileStore.save(updated);
        openingBalance = updated;
        return updated;
    }
}
