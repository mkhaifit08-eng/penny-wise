package com.errorocc8.smartstudentbudgettracker.budgetplanner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.AllocationExceededException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.MappingConflictException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.ValidationException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.AlertThresholdState;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetAlert;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetCategory;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetPeriod;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.CategoryBudget;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.CategoryMapping;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.IncomeAllocation;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.persistence.BudgetPlannerRepository;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.service.BudgetPlannerService;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.AlertThresholdStateStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.BudgetAlertStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.BudgetCategoryStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.BudgetPeriodStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.BudgetRevisionStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.CategoryBudgetStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.CategoryMappingStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.IdCounterRepository;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.IncomeAllocationStore;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Feature 2 backend tests mapped to the functional acceptance criteria
 * (FEATURE_2_BUDGET_PLANNER §21–26) and the technical design testing plan
 * (§12). F1 is stubbed with an in-memory adapter — the shared contract is
 * not yet finalised, so Feature 2 compiles against the interface (design §11).
 */
class BudgetPlannerServiceTest {

    @TempDir
    Path tempDir;

    // ---------- F1 stub ----------

    private static F1ReadAdapter.SpendRecord expense(String txCat, String amount, LocalDate d) {
        return new F1ReadAdapter.SpendRecord("T1", F1ReadAdapter.TransactionType.EXPENSE,
                txCat, new BigDecimal(amount), d, null, F1ReadAdapter.RecordStatus.AVAILABLE);
    }

    private static final class StubF1 implements F1ReadAdapter {
        SpendRecord[] records = new SpendRecord[64];
        int recordCount = 0;

        void addRecord(SpendRecord r) {
            if (recordCount == records.length) {
                SpendRecord[] bigger = new SpendRecord[records.length * 2];
                System.arraycopy(records, 0, bigger, 0, recordCount);
                records = bigger;
            }
            records[recordCount++] = r;
        }

        public SpendRecord[] getTransactions(TransactionType type, LocalDate from, LocalDate to) {
            SpendRecord[] out = new SpendRecord[recordCount];
            int n = 0;
            for (int i = 0; i < recordCount; i++) {
                SpendRecord r = records[i];
                if (r.type() == type && !r.transactionDate().isBefore(from) && !r.transactionDate().isAfter(to)) {
                    out[n++] = r;
                }
            }
            SpendRecord[] exact = new SpendRecord[n];
            System.arraycopy(out, 0, exact, 0, n);
            return exact;
        }

        @Override
        public SpendRecord[] getEligibleIncome(LocalDate from, LocalDate to) {
            return new SpendRecord[0];
        }

        @Override
        public SpendRecord getTransactionById(String transactionId) {
            for (SpendRecord r : records) {
                if (r.transactionId().equals(transactionId)) {
                    return r;
                }
            }
            return null;
        }

        @Override
        public void addChangeListener(Runnable listener) {
            // no-op stub
        }
    }


    /** A confirmed-new readonly shared counter repo over the temp dir (C1). */
    private com.errorocc8.smartstudentbudgettracker.budgetplanner.store.IdCounterRepository
            establishedReadonlyRepo() {
        java.nio.file.Path counterFile =
                tempDir.resolve("id_counters_readonly.txt");
        try {
            InstallationState.write(counterFile,
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return new com.errorocc8.smartstudentbudgettracker.budgetplanner.store
                .IdCounterRepository(counterFile);
    }

    private BudgetPlannerService newService(StubF1 f1) {
        try {
            InstallationState.write(tempDir.resolve("id_counters.txt"),
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        IdCounterRepository ids = new IdCounterRepository(tempDir.resolve("id_counters.txt"));
        return new BudgetPlannerService(ids, f1);
    }

    // ---------- categories ----------

    @Test
    void childRequiresParent_CAT01() {
        StubF1 f1 = new StubF1();
        BudgetPlannerService s = newService(f1);
        BudgetCategory parent = s.createParentCategory("Living Expenses");
        assertNotNull(parent);
        assertFalse(parent.isActive(), "parent starts inactive without children (§11.6)");

        BudgetCategory child = s.createChildCategory(parent.getId(), "Food", 1);
        assertTrue(child.isActive());
        assertTrue(parent.isActive(), "parent auto-reactivates on child creation (§11.6)");
    }

    @Test
    void lastChildDeactivationAutoDeactivatesParent_CAT05() {
        BudgetPlannerService s = newService(new StubF1());
        BudgetCategory parent = s.createParentCategory("L");
        BudgetCategory child = s.createChildCategory(parent.getId(), "Food", 1);
        s.deactivateCategory(child.getId());
        assertFalse(child.isActive());
        assertFalse(parent.isActive(), "parent auto-deactivates when last child deactivates (CAT-05)");
    }

    @Test
    void parentBudgetIsDerivedNotStored_CAT02_03() {
        BudgetPlannerService s = newService(new StubF1());
        BudgetCategory parent = s.createParentCategory("L");
        BudgetCategory child = s.createChildCategory(parent.getId(), "Food", 1);
        BudgetPeriod p = s.createPeriod("2026-12");
        s.activatePeriod(p.getId());
        s.setCategoryBudget(p.getId(), child.getId(), new BigDecimal("300.00"));
        assertEquals(new BigDecimal("300.00"), s.deriveParentBudget(p.getId(), parent.getId()));
    }

    // ---------- monthly budgets ----------

    @Test
    void zeroBudgetVsUnbudgetedAreDistinct_BR15() {
        BudgetPlannerService s = newService(new StubF1());
        BudgetCategory parent = s.createParentCategory("L");
        BudgetCategory zero = s.createChildCategory(parent.getId(), "Zero Cat", 1);
        BudgetCategory unbudgeted = s.createChildCategory(parent.getId(), "No Budget Cat", 2);
        BudgetPeriod p = s.createPeriod("2026-12");
        s.activatePeriod(p.getId());
        s.setCategoryBudget(p.getId(), zero.getId(), new BigDecimal("0.00"));

        var zr = s.computeUtilisation(p.getId(), zero.getId());
        assertTrue(zr.zeroSpendingBudget);
        assertNull(zr.utilisationPercent, "no ordinary percentage for zero budget (§14.9)");

        var ur = s.computeUtilisation(p.getId(), unbudgeted.getId());
        assertTrue(ur.unbudgeted);
        assertNull(ur.utilisationPercent);
    }

    @Test
    void closedPeriodBlocksEdits() {
        BudgetPlannerService s = newService(new StubF1());
        BudgetCategory parent = s.createParentCategory("L");
        BudgetCategory child = s.createChildCategory(parent.getId(), "Food", 1);
        BudgetPeriod p = s.createPeriod("2026-12");
        s.activatePeriod(p.getId());
        s.closePeriod(p.getId());
        assertThrows(Exception.class, () -> s.setCategoryBudget(p.getId(), child.getId(), new BigDecimal("1.00")));
    }

    // ---------- income allocation ----------

    @Test
    void percentageAllocationIncremental_IA04_05_06() {
        BudgetPlannerService s = newService(new StubF1());
        BudgetCategory parent = s.createParentCategory("L");
        BudgetCategory food = s.createChildCategory(parent.getId(), "Food", 1);
        BudgetPeriod p = s.createPeriod("2026-12");
        s.activatePeriod(p.getId());
        s.setAllocationTarget(p.getId(), food.getId(),
                IncomeAllocation.AllocationType.PERCENTAGE, new BigDecimal("10"), new BigDecimal("500"));

        // first receipt RM2000 -> PA = 200
        BigDecimal unallocated = s.allocateIncome(p.getId(), new BigDecimal("2000.00"));
        assertEquals(0, s.getAllocations().find(p.getId(), food.getId()).getActual()
                .compareTo(new BigDecimal("200.00")));

        // second receipt RM1000 -> incremental PA = 100; actual = 300 (IA-06: no recalculation)
        s.allocateIncome(p.getId(), new BigDecimal("1000.00"));
        assertEquals(0, s.getAllocations().find(p.getId(), food.getId()).getActual()
                .compareTo(new BigDecimal("300.00")));

        // unallocated from first receipt = 2000 - 200 = 1800 — Unallocated Income (IA-05)
        assertEquals(0, unallocated.compareTo(new BigDecimal("1800.00")));
    }

    @Test
    void fixedAllocationCappedAtRemainingTarget_IA08() {
        BudgetPlannerService s = newService(new StubF1());
        BudgetCategory parent = s.createParentCategory("L");
        BudgetCategory food = s.createChildCategory(parent.getId(), "Food", 1);
        BudgetPeriod p = s.createPeriod("2026-12");
        s.activatePeriod(p.getId());
        s.setAllocationTarget(p.getId(), food.getId(),
                IncomeAllocation.AllocationType.FIXED, new BigDecimal("100"), new BigDecimal("150"));

        // receipt RM1000: fixed amount 100 capped at remaining target 150 -> granted 100
        s.allocateIncome(p.getId(), new BigDecimal("1000.00"));
        assertEquals(0, s.getAllocations().find(p.getId(), food.getId()).getActual()
                .compareTo(new BigDecimal("100.00")));

        // next receipt: fixed 100 exceeds remaining target 50 -> granted capped at 50 (IA-08)
        s.allocateIncome(p.getId(), new BigDecimal("1000.00"));
        assertEquals(0, s.getAllocations().find(p.getId(), food.getId()).getActual()
                .compareTo(new BigDecimal("150.00")));
        assertEquals(0, s.getAllocations().find(p.getId(), food.getId()).getOverAllocated()
                .compareTo(new BigDecimal("0.00")));
    }

    @Test
    void allocationCannotExceedEligibleIncome_BR04() {
        BudgetPlannerService s = newService(new StubF1());
        BudgetCategory parent = s.createParentCategory("L");
        BudgetCategory food = s.createChildCategory(parent.getId(), "Food", 1);
        BudgetPeriod p = s.createPeriod("2026-12");
        s.activatePeriod(p.getId());
        s.setAllocationTarget(p.getId(), food.getId(),
                IncomeAllocation.AllocationType.FIXED, new BigDecimal("500"), new BigDecimal("500"));
        assertThrows(AllocationExceededException.class,
                () -> s.allocateIncome(p.getId(), new BigDecimal("100.00")));
    }

    @Test
    void methodConsistencyInSection53() {
        BudgetPlannerService s = newService(new StubF1());
        BudgetCategory parent = s.createParentCategory("L");
        BudgetCategory a = s.createChildCategory(parent.getId(), "A", 1);
        BudgetCategory b = s.createChildCategory(parent.getId(), "B", 2);
        BudgetPeriod p = s.createPeriod("2026-12");
        s.activatePeriod(p.getId());
        s.setAllocationTarget(p.getId(), a.getId(),
                IncomeAllocation.AllocationType.PERCENTAGE, new BigDecimal("10"), new BigDecimal("100"));
        assertThrows(ValidationException.class, () -> s.setAllocationTarget(p.getId(), b.getId(),
                IncomeAllocation.AllocationType.FIXED, new BigDecimal("50"), new BigDecimal("100")));
    }

    // ---------- utilisation ----------

    @Test
    void netExpensesAndExcessRefund_BR12_13_14() {
        StubF1 f1 = new StubF1();
        BudgetPlannerService s = newService(f1);
        BudgetCategory parent = s.createParentCategory("L");
        BudgetCategory food = s.createChildCategory(parent.getId(), "Food", 1);
        BudgetPeriod p = s.createPeriod("2026-03");
        s.activatePeriod(p.getId());
        s.setCategoryBudget(p.getId(), food.getId(), new BigDecimal("100.00"));

        // map transaction category -> budget category
        s.addMapping("TFOOD", food.getId(), LocalDate.of(2026, 1, 1));

        f1.addRecord(expense("TFOOD", "50.00", LocalDate.of(2026, 3, 10)));
        f1.addRecord(new F1ReadAdapter.SpendRecord("T2", F1ReadAdapter.TransactionType.REFUND,
                "TFOOD", new BigDecimal("200.00"), LocalDate.of(2026, 3, 20), "T1",
                F1ReadAdapter.RecordStatus.AVAILABLE));

        var r = s.computeUtilisation(p.getId(), food.getId());
        assertEquals(0, r.grossExpenses.compareTo(new BigDecimal("50.00")));
        assertEquals(0, r.refundsReceived.compareTo(new BigDecimal("200.00")));
        assertEquals(0, r.netExpenses.compareTo(new BigDecimal("0.00")), "NE floored at zero (§14.4)");
        assertEquals(0, r.excessRefund.compareTo(new BigDecimal("150.00")), "excess refund displayed separately (BR-14)");
        assertEquals(0, r.utilisationPercent.compareTo(new BigDecimal("0.00")));
    }

    @Test
    void aggregateBURexcludesUnbudgetedAndZero_Contracts63() {
        StubF1 f1 = new StubF1();
        BudgetPlannerService s = newService(f1);
        BudgetCategory parent = s.createParentCategory("L");
        BudgetCategory a = s.createChildCategory(parent.getId(), "A", 1);
        BudgetCategory z = s.createChildCategory(parent.getId(), "Z", 2);
        BudgetPeriod p = s.createPeriod("2026-12");
        s.activatePeriod(p.getId());
        s.setCategoryBudget(p.getId(), a.getId(), new BigDecimal("100.00"));
        s.setCategoryBudget(p.getId(), z.getId(), new BigDecimal("0.00"));
        s.addMapping("TA", a.getId(), LocalDate.of(2026, 1, 1));
        f1.addRecord(expense("TA", "40.00", LocalDate.of(2026, 12, 5)));

        // BUR = 40/100 = 40% — zero-budget category excluded from both sums
        assertEquals(0, s.computeAggregateBUR(p.getId()).compareTo(new BigDecimal("40.00")));
    }

    // ---------- alerts ----------

    @Test
    void thresholdAlertOncePerMonth_highestCrossed_BA02_03_05() {
        StubF1 f1 = new StubF1();
        BudgetPlannerService s = newService(f1);
        BudgetCategory parent = s.createParentCategory("L");
        BudgetCategory food = s.createChildCategory(parent.getId(), "Food", 1);
        BudgetPeriod p = s.createPeriod("2026-12");
        s.activatePeriod(p.getId());
        s.setCategoryBudget(p.getId(), food.getId(), new BigDecimal("100.00"));
        s.addMapping("TFOOD", food.getId(), LocalDate.of(2026, 1, 1));

        // 40 -> no alert
        f1.addRecord(expense("TFOOD", "40.00", LocalDate.of(2026, 12, 1)));
        assertNull(s.evaluateThresholdAlert(p.getId(), food.getId()));

        // +30 -> 70%: crosses 50 only
        f1.addRecord(expense("TFOOD", "30.00", LocalDate.of(2026, 12, 2)));
        BudgetAlert first = s.evaluateThresholdAlert(p.getId(), food.getId());
        assertNotNull(first);
        assertEquals(0, first.getThresholdPercent().compareTo(new BigDecimal("50.00")));

        // +50 -> 120%: crosses 90,100,ABOVE100 -> ONE alert at highest (>100)
        f1.addRecord(expense("TFOOD", "50.00", LocalDate.of(2026, 12, 3)));
        BudgetAlert second = s.evaluateThresholdAlert(p.getId(), food.getId());
        assertNotNull(second);
        assertTrue(second.getThresholdPercent().compareTo(new BigDecimal("100.00")) > 0);

        // re-evaluate same state -> no repeat notification in same month (BA-05)
        assertNull(s.evaluateThresholdAlert(p.getId(), food.getId()));

        // monthly reset re-arms thresholds (BA-06)
        s.resetThresholdsForNewMonth(p.getId());
        assertNotNull(s.evaluateThresholdAlert(p.getId(), food.getId()));
    }

    @Test
    void budgetExceedWarningIsPreSave_BR28() {
        StubF1 f1 = new StubF1();
        BudgetPlannerService s = newService(f1);
        BudgetCategory parent = s.createParentCategory("L");
        BudgetCategory food = s.createChildCategory(parent.getId(), "Food", 1);
        BudgetPeriod p = s.createPeriod("2026-12");
        s.activatePeriod(p.getId());
        s.setCategoryBudget(p.getId(), food.getId(), new BigDecimal("100.00"));
        s.addMapping("TFOOD", food.getId(), LocalDate.of(2026, 1, 1));
        f1.addRecord(expense("TFOOD", "80.00", LocalDate.of(2026, 12, 1)));

        BigDecimal excess = s.evaluateBudgetExceedWarning(p.getId(), food.getId(), new BigDecimal("50.00"));
        assertEquals(0, excess.compareTo(new BigDecimal("30.00")), "potential excess shown before saving (BA-17)");
    }

    // ---------- mapping ----------

    @Test
    void oneActiveMappingPerTransactionCategory_BR18_CM02() {
        BudgetPlannerService s = newService(new StubF1());
        BudgetCategory parent = s.createParentCategory("L");
        BudgetCategory a = s.createChildCategory(parent.getId(), "A", 1);
        BudgetCategory b = s.createChildCategory(parent.getId(), "B", 2);
        s.addMapping("TCAT", a.getId());
        assertThrows(MappingConflictException.class, () -> s.addMapping("TCAT", b.getId()));
    }

    @Test
    void futureOnlyMappingPreservesHistorical_CM04() {
        BudgetPlannerService s = newService(new StubF1());
        BudgetCategory parent = s.createParentCategory("L");
        BudgetCategory a = s.createChildCategory(parent.getId(), "A", 1);
        BudgetCategory b = s.createChildCategory(parent.getId(), "B", 2);
        LocalDate before = LocalDate.now().minusDays(2);
        s.addMapping("TCAT", a.getId(), before);
        assertEquals(a.getId(), s.resolveBudgetCategory("TCAT", before));

        s.changeMapping("TCAT", b.getId(), "FUTURE_ONLY");
        assertEquals(a.getId(), s.resolveBudgetCategory("TCAT", before), "historical mapping unchanged (CM-04)");
        assertEquals(b.getId(), s.resolveBudgetCategory("TCAT", LocalDate.now().plusDays(1)),
                "new mapping governs future dates (CM-04, §13.6)");
        assertEquals(a.getId(), s.resolveBudgetCategory("TCAT", LocalDate.now()),
                "boundary date still governed by the previous mapping");
        assertNull(s.resolveBudgetCategory("TCAT", before.minusDays(1)), "date before mapping start is unmapped");
    }

    // ---------- revisions ----------

    @Test
    void revertCreatesNewRevision_BR30() {
        BudgetPlannerService s = newService(new StubF1());
        BudgetCategory parent = s.createParentCategory("L");
        int before = s.getRevisions().size();
        s.revertRevision(s.getRevisions().all()[0].getId());
        assertEquals(before + 1, s.getRevisions().size());
        assertEquals("RESTORE", s.getRevisions().all()[s.getRevisions().size() - 1].getChangeType().name());
    }

    // ---------- persistence round-trip ----------

    @Test
    void txtRoundTripAndReloadAfterRestart() {
        StubF1 f1 = new StubF1();
        BudgetPlannerService s = newService(f1);
        BudgetCategory parent = s.createParentCategory("L");
        BudgetCategory child = s.createChildCategory(parent.getId(), "Food", 1);
        BudgetPeriod p = s.createPeriod("2026-12");
        s.activatePeriod(p.getId());
        s.setCategoryBudget(p.getId(), child.getId(), new BigDecimal("300.00"));
        s.setAllocationTarget(p.getId(), child.getId(),
                IncomeAllocation.AllocationType.PERCENTAGE, new BigDecimal("10"), new BigDecimal("500"));
        s.allocateIncome(p.getId(), new BigDecimal("2000.00"));
        s.addMapping("TFOOD", child.getId(), LocalDate.of(2026, 1, 1));

        BudgetPlannerRepository repo = new BudgetPlannerRepository(tempDir,
                s.getCategories(), s.getPeriods(), s.getBudgets(), s.getAllocations(),
                s.getMappings(), s.getAlerts(), s.getThresholdStates(), s.getRevisions(),
                establishedReadonlyRepo());
        repo.saveAll(s.getCategories(), s.getPeriods(), s.getBudgets(), s.getAllocations(),
                s.getMappings(), s.getAlerts(), s.getThresholdStates(), s.getRevisions());

        // fresh stores = application restart
        BudgetPlannerService s2 = newService(f1);
        new BudgetPlannerRepository(tempDir,
                s2.getCategories(), s2.getPeriods(), s2.getBudgets(), s2.getAllocations(),
                s2.getMappings(), s2.getAlerts(), s2.getThresholdStates(), s2.getRevisions(),
                establishedReadonlyRepo())
                .loadAll(s2.getCategories(), s2.getPeriods(), s2.getBudgets(), s2.getAllocations(),
                        s2.getMappings(), s2.getAlerts(), s2.getThresholdStates(), s2.getRevisions());

        assertEquals(2, s2.getCategories().size());
        assertEquals(1, s2.getPeriods().size());
        assertEquals(0, s2.getBudgets().find(p.getId(), child.getId()).getPlannedAmount()
                .compareTo(new BigDecimal("300.00")));
        assertEquals(0, s2.getAllocations().find(p.getId(), child.getId()).getActual()
                .compareTo(new BigDecimal("200.00")), "actual allocation reloaded (IA-06 integrity)");
        assertEquals(1, s2.getMappings().size());
        assertEquals(child.getId(), s2.resolveBudgetCategory("TFOOD", LocalDate.now()));
    }

    // ---------- Balanced Consideration (UNAPPROVED proposal demonstration) ----------

    @Test
    void balancedConsiderationIsProposalOnly() {
        BudgetPlannerService s = newService(new StubF1());
        BudgetCategory parent = s.createParentCategory("L");
        s.createChildCategory(parent.getId(), "Food", 1);
        s.createChildCategory(parent.getId(), "Transport", 2);
        s.createChildCategory(parent.getId(), "Fun", 3);
        var suggestion = s.suggestAdditionalAllocation("P1", new BigDecimal("300.00"));
        // weights 1 + 1/2 + 1/3 = 1.8333; Food = 163.64, Transport = 81.82, Fun = remainder 54.54
        assertEquals(3, suggestion.length);
        BigDecimal sum = BigDecimal.ZERO;
        for (var item : suggestion) {
            sum = sum.add(item.suggestedAmount);
        }
        assertEquals(0, sum.compareTo(new BigDecimal("300.00")), "suggested split sums to shortfall");
    }
}
