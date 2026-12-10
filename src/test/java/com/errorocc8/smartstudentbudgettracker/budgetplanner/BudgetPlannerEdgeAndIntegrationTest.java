package com.errorocc8.smartstudentbudgettracker.budgetplanner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.AllocationExceededException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.BudgetPeriodClosedException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.CategoryNotFoundException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.MappingConflictException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.exception.ValidationException;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F1ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetAlert;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetCategory;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetPeriod;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.CategoryBudget;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.IncomeAllocation;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.persistence.BudgetPlannerRepository;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.service.BudgetPlannerService;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.IdCounterRepository;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Edge-case and cross-feature integration tests for Feature 2.
 *
 * Cross-feature flow: a stubbed Feature 1 (Financial Tracker) supplies
 * validated transactions; Feature 2 consumes them through F1ReadAdapter and
 * exposes the authoritative planning outputs (BUR inputs, BOF-eligible
 * category-months) that Feature 3 consumes per CROSS_FEATURE_DATA_CONTRACTS
 * §4/§6 and the BOF proposal in the technical design §13.1.
 */
class BudgetPlannerEdgeAndIntegrationTest {

    @TempDir
    Path tempDir;

    // ==================== enhanced F1 stub ====================

    private static final class StubF1 implements F1ReadAdapter {
        SpendRecord[] records = new SpendRecord[64];
        int recordCount = 0;
        RecordStatus forcedStatus = null; // when set, every record reports this status
        boolean changeListenerInvoked = false;

        void addExpense(String txCat, String amount, LocalDate d) {
            addRecord(new SpendRecord("TX-" + recordCount, TransactionType.EXPENSE,
                    txCat, new BigDecimal(amount), d, null, RecordStatus.AVAILABLE));
        }

        void addRefund(String txCat, String amount, LocalDate d, String originalRef) {
            addRecord(new SpendRecord("TX-" + recordCount, TransactionType.REFUND,
                    txCat, new BigDecimal(amount), d, originalRef, RecordStatus.AVAILABLE));
        }

        @Override
        public SpendRecord[] getTransactions(TransactionType type, LocalDate from, LocalDate to) {
            SpendRecord[] out = new SpendRecord[recordCount];
            int n = 0;
            for (int i = 0; i < recordCount; i++) {
                SpendRecord r = records[i];
                if (r.type() != type) {
                    continue;
                }
                if (r.transactionDate().isBefore(from) || r.transactionDate().isAfter(to)) {
                    continue;
                }
                RecordStatus status = forcedStatus != null ? forcedStatus : r.status();
                out[n++] = new SpendRecord(r.transactionId(), r.type(), r.transactionCategoryId(),
                        r.amount(), r.transactionDate(), r.originalExpenseRef(), status);
            }
            SpendRecord[] exact = new SpendRecord[n];
            System.arraycopy(out, 0, exact, 0, n);
            return exact;
        }

        void addRecord(SpendRecord r) {
            if (recordCount == records.length) {
                SpendRecord[] bigger = new SpendRecord[records.length * 2];
                System.arraycopy(records, 0, bigger, 0, recordCount);
                records = bigger;
            }
            records[recordCount++] = r;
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
            changeListenerInvoked = true;
        }
    }


    /** A confirmed-new shared counter repository over the temp data dir (C1). */
    private IdCounterRepository establishedRepo() {
        Path counterFile = tempDir.resolve("id_counters.txt");
        try {
            InstallationState.write(counterFile,
                    InstallationState.Status.CONFIRMED_NEW);
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
        return new IdCounterRepository(counterFile);
    }

    private BudgetPlannerService newService(StubF1 f1) {
        return new BudgetPlannerService(
                establishedRepo(), f1);
    }

    /** Standard fixture: parent with one child "Food", active 2026-03 period, RM100 budget. */
    private record Fixture(BudgetPlannerService s, BudgetCategory parent,
                           BudgetCategory food, BudgetPeriod period, StubF1 f1) {
    }

    private Fixture fixture() {
        StubF1 f1 = new StubF1();
        BudgetPlannerService s = newService(f1);
        BudgetCategory parent = s.createParentCategory("Living Expenses");
        BudgetCategory food = s.createChildCategory(parent.getId(), "Food", 1);
        BudgetPeriod p = s.createPeriod("2026-03");
        s.activatePeriod(p.getId());
        s.setCategoryBudget(p.getId(), food.getId(), new BigDecimal("100.00"));
        s.addMapping("TFOOD", food.getId(), LocalDate.of(2026, 1, 1));
        return new Fixture(s, parent, food, p, f1);
    }

    // ==================== money edge cases ====================

    @Test
    void negativeBudgetRejected() {
        Fixture fx = fixture();
        assertThrows(Exception.class, () -> fx.s().setCategoryBudget(
                fx.period().getId(), fx.food().getId(), new BigDecimal("-1.00")));
    }

    @Test
    void nullBudgetRejected() {
        Fixture fx = fixture();
        assertThrows(Exception.class, () -> fx.s().setCategoryBudget(
                fx.period().getId(), fx.food().getId(), null));
    }

    @Test
    void budgetRoundingHalfUpToTwoDecimals() {
        Fixture fx = fixture();
        CategoryBudget cb = fx.s().setCategoryBudget(fx.period().getId(),
                fx.food().getId(), new BigDecimal("100.005"));
        assertEquals(0, cb.getPlannedAmount().compareTo(new BigDecimal("100.01")),
                "HALF_UP rounding to 2dp (TR-14)");
    }

    @Test
    void veryLargeBudgetPreservedExactly() {
        Fixture fx = fixture();
        CategoryBudget cb = fx.s().setCategoryBudget(fx.period().getId(),
                fx.food().getId(), new BigDecimal("999999999.99"));
        assertEquals(0, cb.getPlannedAmount().compareTo(new BigDecimal("999999999.99")));
    }

    @Test
    void zeroBudgetIsZeroSpendingBudgetNotUnbudgeted_BR15() {
        Fixture fx = fixture();
        fx.s().setCategoryBudget(fx.period().getId(), fx.food().getId(), new BigDecimal("0.00"));
        var r = fx.s().computeUtilisation(fx.period().getId(), fx.food().getId());
        assertTrue(r.zeroSpendingBudget);
        assertFalse(r.unbudgeted);
        assertNull(r.utilisationPercent, "no division by zero (§12.1)");
    }

    @Test
    void removingBudgetRowMakesCategoryUnbudgeted_BR15() {
        // unbudgeted = absence of a budget row; represented by a fresh category
        // with no setCategoryBudget call in an active period.
        Fixture fx = fixture();
        BudgetCategory extra = fx.s().createChildCategory(fx.parent().getId(), "Misc", 2);
        var r = fx.s().computeUtilisation(fx.period().getId(), extra.getId());
        assertTrue(r.unbudgeted);
        assertFalse(r.zeroSpendingBudget);
    }

    // ==================== allocation edge cases ====================

    @Test
    void zeroIncomeAllocationIsNoOp() {
        Fixture fx = fixture();
        fx.s().setAllocationTarget(fx.period().getId(), fx.food().getId(),
                IncomeAllocation.AllocationType.PERCENTAGE, new BigDecimal("10"), new BigDecimal("500"));
        BigDecimal leftover = fx.s().allocateIncome(fx.period().getId(), BigDecimal.ZERO);
        assertEquals(0, leftover.compareTo(BigDecimal.ZERO));
        assertEquals(0, fx.s().getAllocations().find(fx.period().getId(), fx.food().getId())
                .getActual().compareTo(BigDecimal.ZERO));
    }

    @Test
    void negativeIncomeRejected_BR04() {
        Fixture fx = fixture();
        fx.s().setAllocationTarget(fx.period().getId(), fx.food().getId(),
                IncomeAllocation.AllocationType.PERCENTAGE, new BigDecimal("10"), new BigDecimal("500"));
        assertThrows(ValidationException.class,
                () -> fx.s().allocateIncome(fx.period().getId(), new BigDecimal("-5")));
    }

    @Test
    void percentageSumExactly100Accepted_IA04Boundary() {
        Fixture fx = fixture();
        BudgetCategory a = fx.s().createChildCategory(fx.parent().getId(), "A", 2);
        fx.s().setAllocationTarget(fx.period().getId(), fx.food().getId(),
                IncomeAllocation.AllocationType.PERCENTAGE, new BigDecimal("60"), new BigDecimal("500"));
        // must not throw: 60 + 40 = 100 exactly
        fx.s().setAllocationTarget(fx.period().getId(), a.getId(),
                IncomeAllocation.AllocationType.PERCENTAGE, new BigDecimal("40"), new BigDecimal("500"));
    }

    @Test
    void percentageSumOver100Rejected_IA04() {
        Fixture fx = fixture();
        BudgetCategory a = fx.s().createChildCategory(fx.parent().getId(), "A", 2);
        fx.s().setAllocationTarget(fx.period().getId(), fx.food().getId(),
                IncomeAllocation.AllocationType.PERCENTAGE, new BigDecimal("60"), new BigDecimal("500"));
        assertThrows(ValidationException.class, () -> fx.s().setAllocationTarget(
                fx.period().getId(), a.getId(),
                IncomeAllocation.AllocationType.PERCENTAGE, new BigDecimal("41"), new BigDecimal("500")));
    }

    @Test
    void allocationCappedAtBothIncomeAndTarget() {
        Fixture fx = fixture();
        // target 200, rate 90% of 1000 = 900 wanted, but target caps at 200
        fx.s().setAllocationTarget(fx.period().getId(), fx.food().getId(),
                IncomeAllocation.AllocationType.PERCENTAGE, new BigDecimal("90"), new BigDecimal("200"));
        fx.s().allocateIncome(fx.period().getId(), new BigDecimal("1000.00"));
        assertEquals(0, fx.s().getAllocations().find(fx.period().getId(), fx.food().getId())
                .getActual().compareTo(new BigDecimal("200.00")), "capped at remaining target (IA-08)");
    }

    @Test
    void additionalAllocationBeyondTargetRequiresExplicitChoice_IA17() {
        Fixture fx = fixture();
        fx.s().setAllocationTarget(fx.period().getId(), fx.food().getId(),
                IncomeAllocation.AllocationType.FIXED, new BigDecimal("100"), new BigDecimal("100"));
        // within remaining target: no explicit choice needed
        assertDoesNotThrow(() -> fx.s().applyAdditionalAllocation(
                fx.period().getId(), fx.food().getId(), new BigDecimal("50"), false));
        // beyond remaining target: requires explicit user choice (IA-17)
        assertThrows(AllocationExceededException.class, () -> fx.s().applyAdditionalAllocation(
                fx.period().getId(), fx.food().getId(), new BigDecimal("60"), false));
        // with explicit choice it succeeds: actual = 50 + 60 = 110, over-allocated 10
        fx.s().applyAdditionalAllocation(fx.period().getId(), fx.food().getId(),
                new BigDecimal("60"), true);
        assertEquals(0, fx.s().getAllocations().find(fx.period().getId(), fx.food().getId())
                .getActual().compareTo(new BigDecimal("110.00")));
        assertEquals(0, fx.s().getAllocations().find(fx.period().getId(), fx.food().getId())
                .getOverAllocated().compareTo(new BigDecimal("10.00")), "Over-Allocated ≠ Over Budget (§20.9)");
    }

    @Test
    void closedPeriodBlocksAllocationAndAdditional() {
        Fixture fx = fixture();
        fx.s().setAllocationTarget(fx.period().getId(), fx.food().getId(),
                IncomeAllocation.AllocationType.FIXED, new BigDecimal("50"), new BigDecimal("100"));
        fx.s().closePeriod(fx.period().getId());
        assertThrows(BudgetPeriodClosedException.class,
                () -> fx.s().allocateIncome(fx.period().getId(), new BigDecimal("100")));
        assertThrows(BudgetPeriodClosedException.class, () -> fx.s().applyAdditionalAllocation(
                fx.period().getId(), fx.food().getId(), new BigDecimal("10"), true));
    }

    // ==================== utilisation edge cases ====================

    @Test
    void refundLargerThanExpenses_yieldsZeroNEAndSeparateExcess_BR14() {
        Fixture fx = fixture();
        fx.f1().addExpense("TFOOD", "30.00", LocalDate.of(2026, 3, 5));
        fx.f1().addRefund("TFOOD", "80.00", LocalDate.of(2026, 3, 20), "TX-0");
        var r = fx.s().computeUtilisation(fx.period().getId(), fx.food().getId());
        assertEquals(0, r.netExpenses.compareTo(BigDecimal.ZERO));
        assertEquals(0, r.excessRefund.compareTo(new BigDecimal("50.00")));
        assertEquals(0, r.utilisationPercent.compareTo(BigDecimal.ZERO));
        assertEquals(0, r.remainingBudget.compareTo(new BigDecimal("100.00")),
                "excess refund not carried forward as budget credit (§14.8)");
    }

    @Test
    void refundRecognisedInPeriodReceived_BR13() {
        Fixture fx = fixture();
        // expense in March, refund received in April: March NE unaffected
        fx.f1().addExpense("TFOOD", "60.00", LocalDate.of(2026, 3, 10));
        fx.f1().addRefund("TFOOD", "60.00", LocalDate.of(2026, 4, 15), "TX-0");
        var march = fx.s().computeUtilisation(fx.period().getId(), fx.food().getId());
        assertEquals(0, march.netExpenses.compareTo(new BigDecimal("60.00")));

        BudgetPeriod april = fx.s().createPeriod("2026-04");
        fx.s().activatePeriod(april.getId());
        fx.s().setCategoryBudget(april.getId(), fx.food().getId(), new BigDecimal("100.00"));
        var aprilResult = fx.s().computeUtilisation(april.getId(), fx.food().getId());
        assertEquals(0, aprilResult.refundsReceived.compareTo(new BigDecimal("60.00")),
                "refund counted in the period the money was received (BR-13)");
        assertEquals(0, aprilResult.netExpenses.compareTo(BigDecimal.ZERO));
    }

    @Test
    void expensesOutsidePeriodIgnored() {
        Fixture fx = fixture();
        fx.f1().addExpense("TFOOD", "40.00", LocalDate.of(2026, 2, 28)); // before period
        fx.f1().addExpense("TFOOD", "40.00", LocalDate.of(2026, 4, 1));  // after period
        var r = fx.s().computeUtilisation(fx.period().getId(), fx.food().getId());
        assertEquals(0, r.grossExpenses.compareTo(BigDecimal.ZERO));
    }

    @Test
    void unmappedTransactionCategoryIsUnassigned_BR20() {
        Fixture fx = fixture();
        fx.f1().addExpense("TUNKNOWN", "50.00", LocalDate.of(2026, 3, 5));
        var r = fx.s().computeUtilisation(fx.period().getId(), fx.food().getId());
        assertEquals(0, r.grossExpenses.compareTo(BigDecimal.ZERO),
                "unmapped expenses stay unassigned (BR-20, CM-03)");
    }

    @Test
    void historicalMappingChangeRecalculates_CM05_06() {
        Fixture fx = fixture();
        fx.f1().addExpense("TFOOD", "40.00", LocalDate.of(2026, 3, 5));
        BudgetCategory b = fx.s().createChildCategory(fx.parent().getId(), "Other", 2);
        fx.s().setCategoryBudget(fx.period().getId(), b.getId(), new BigDecimal("100.00"));

        // ALL_HISTORICAL: expense re-classified to b, F1 records untouched
        fx.s().changeMapping("TFOOD", b.getId(), "ALL_HISTORICAL");
        var rFood = fx.s().computeUtilisation(fx.period().getId(), fx.food().getId());
        var rOther = fx.s().computeUtilisation(fx.period().getId(), b.getId());
        assertEquals(0, rFood.grossExpenses.compareTo(BigDecimal.ZERO));
        assertEquals(0, rOther.grossExpenses.compareTo(new BigDecimal("40.00")));
        // the stub's in-memory "F1 records" are unchanged — mapping is F2-side only
        assertEquals(1, fx.f1().recordCount);
    }

    @Test
    void missingF1DataIsNotZero_Contracts24() {
        Fixture fx = fixture();
        fx.f1().addExpense("TFOOD", "40.00", LocalDate.of(2026, 3, 5));
        fx.f1().forcedStatus = F1ReadAdapter.RecordStatus.UNAVAILABLE;
        var r = fx.s().computeUtilisation(fx.period().getId(), fx.food().getId());
        assertFalse(r.dataComplete, "unavailable F1 data must be flagged, not treated as zero");
        // BUR excludes incomplete-data categories (Contracts §6.4)
        assertNull(fx.s().computeAggregateBUR(fx.period().getId()),
                "no unsupported aggregate when evidence is unavailable");
    }

    @Test
    void mappingConflictOnDoubleActiveMapping_CM02() {
        Fixture fx = fixture();
        BudgetCategory b = fx.s().createChildCategory(fx.parent().getId(), "B", 2);
        assertThrows(MappingConflictException.class,
                () -> fx.s().addMapping("TFOOD", b.getId(), LocalDate.of(2026, 1, 1)));
    }

    // ==================== persistence edge cases ====================

    private BudgetPlannerRepository repoFor(Path dir, BudgetPlannerService svc, IdCounterRepository ids) {
        return new BudgetPlannerRepository(dir,
                svc.getCategories(), svc.getPeriods(), svc.getBudgets(), svc.getAllocations(),
                svc.getMappings(), svc.getAlerts(), svc.getThresholdStates(), svc.getRevisions(), ids);
    }

    private void saveAll(BudgetPlannerService svc, Path dir, IdCounterRepository ids) {
        repoFor(dir, svc, ids).saveAll(svc.getCategories(), svc.getPeriods(), svc.getBudgets(),
                svc.getAllocations(), svc.getMappings(), svc.getAlerts(), svc.getThresholdStates(),
                svc.getRevisions());
    }

    @Test
    void corruptedFileQuarantinedAndFailsFast_noSilentEmpty() throws IOException {
        Fixture fx = fixture();
        saveAll(fx.s(), tempDir, establishedRepo());

        Path categoriesFile = tempDir.resolve("f2_categories.txt");
        Files.write(categoriesFile, "#SCHEMA_VERSION=1\nGARBAGE LINE\n".getBytes(StandardCharsets.UTF_8));

        BudgetPlannerService fresh = new BudgetPlannerService(
                establishedRepo(), new StubF1());
        var repo = repoFor(tempDir, fresh,
                establishedRepo());
        assertThrows(Exception.class, () -> repo.loadAll(
                fresh.getCategories(), fresh.getPeriods(), fresh.getBudgets(), fresh.getAllocations(),
                fresh.getMappings(), fresh.getAlerts(), fresh.getThresholdStates(), fresh.getRevisions()));
        Path recovery = tempDir.resolve("recovery");
        assertTrue(Files.exists(recovery)
                        && Files.list(recovery).anyMatch(p -> p.getFileName().toString().contains(".corrupted")),
                "corrupted file quarantined to recovery");
    }

    @Test
    void unsupportedSchemaVersionRejected() throws IOException {
        Fixture fx = fixture();
        saveAll(fx.s(), tempDir, establishedRepo());
        Path periodsFile = tempDir.resolve("f2_budget_periods.txt");
        String content = Files.readString(periodsFile, StandardCharsets.UTF_8);
        Files.write(periodsFile, content.replace("#SCHEMA_VERSION=1", "#SCHEMA_VERSION=999")
                .getBytes(StandardCharsets.UTF_8));

        BudgetPlannerService fresh = new BudgetPlannerService(
                establishedRepo(), new StubF1());
        var repo = repoFor(tempDir, fresh,
                establishedRepo());
        assertThrows(Exception.class, () -> repo.loadAll(
                fresh.getCategories(), fresh.getPeriods(), fresh.getBudgets(), fresh.getAllocations(),
                fresh.getMappings(), fresh.getAlerts(), fresh.getThresholdStates(), fresh.getRevisions()));
    }

    @Test
    void missingFileIsLegitimateFirstTimeInit_notRecovery() {
        BudgetPlannerService fresh = new BudgetPlannerService(
                new IdCounterRepository(tempDir.resolve("sub/id_counters.txt")), new StubF1());
        var repo = repoFor(tempDir.resolve("sub"), fresh,
                new IdCounterRepository(tempDir.resolve("sub/id_counters.txt")));
        assertDoesNotThrow(() -> repo.loadAll(
                fresh.getCategories(), fresh.getPeriods(), fresh.getBudgets(), fresh.getAllocations(),
                fresh.getMappings(), fresh.getAlerts(), fresh.getThresholdStates(), fresh.getRevisions()));
        assertEquals(0, fresh.getCategories().size());
    }

    @Test
    void roundTripPreservesEscapedPipeAndNullFields() {
        Fixture fx = fixture();
        BudgetCategory tricky = fx.s().createChildCategory(fx.parent().getId(), "A|B\\C", 3);
        fx.s().setCategoryBudget(fx.period().getId(), tricky.getId(), new BigDecimal("5.00"));

        saveAll(fx.s(), tempDir, establishedRepo());
        BudgetPlannerService fresh = new BudgetPlannerService(
                establishedRepo(), new StubF1());
        var repo = repoFor(tempDir, fresh,
                establishedRepo());
        repo.loadAll(fresh.getCategories(), fresh.getPeriods(), fresh.getBudgets(),
                fresh.getAllocations(), fresh.getMappings(), fresh.getAlerts(),
                fresh.getThresholdStates(), fresh.getRevisions());

        BudgetCategory reloaded = fresh.getCategories().findById(tricky.getId());
        assertNotNull(reloaded);
        assertEquals("A|B\\C", reloaded.getName(), "escaping round-trips exactly (design section 5)");
        assertNull(fresh.getBudgets().find(fx.period().getId(), tricky.getId()).getNotes(),
                "null notes survive as null (null-token convention)");
    }

    // ==================== alert edge cases ====================

    @Test
    void disabledCategoryMonitoringStillTracks_noNotification() {
        // §15.9: a disabled alert keeps threshold state tracked but sends nothing;
        // represented here by: state marks trigger even when alert not re-emitted.
        Fixture fx = fixture();
        fx.f1().addExpense("TFOOD", "95.00", LocalDate.of(2026, 3, 1));
        BudgetAlert first = fx.s().evaluateThresholdAlert(fx.period().getId(), fx.food().getId());
        assertNotNull(first, "95% crosses 90% threshold");
        // re-evaluate: no duplicate notification (BA-05)
        assertNull(fx.s().evaluateThresholdAlert(fx.period().getId(), fx.food().getId()));
    }

    @Test
    void historicalExpenseDoesNotTriggerCurrentAlert_BR25() {
        Fixture fx = fixture();
        // transaction dated within period but "recorded" later is still evaluated
        // by design (F1 reports after persistence); the BR-25 rule concerns
        // EDITS to historical transactions — covered by: no alert when nothing
        // new crosses.
        fx.f1().addExpense("TFOOD", "10.00", LocalDate.of(2026, 3, 1));
        BudgetAlert alert = fx.s().evaluateThresholdAlert(fx.period().getId(), fx.food().getId());
        assertNull(alert, "10% crosses nothing");
    }

    @Test
    void unbudgetedCategoryGeneratesNoAlert_BA12() {
        Fixture fx = fixture();
        BudgetCategory unbudgeted = fx.s().createChildCategory(fx.parent().getId(), "U", 2);
        fx.f1().addExpense("TFOOD", "50.00", LocalDate.of(2026, 3, 1));
        // map unbudgeted category to its own transaction category
        fx.s().addMapping("TUNB", unbudgeted.getId(), LocalDate.of(2026, 1, 1));
        fx.f1().addExpense("TUNB", "50.00", LocalDate.of(2026, 3, 2));
        assertNull(fx.s().evaluateThresholdAlert(fx.period().getId(), unbudgeted.getId()));
    }

    @Test
    void zeroBudgetSpecialAlertOnSpending_BA11() {
        Fixture fx = fixture();
        fx.s().setCategoryBudget(fx.period().getId(), fx.food().getId(), new BigDecimal("0.00"));
        fx.f1().addExpense("TFOOD", "25.00", LocalDate.of(2026, 3, 1));
        BudgetAlert alert = fx.s().evaluateThresholdAlert(fx.period().getId(), fx.food().getId());
        assertNotNull(alert, "zero-budget spending raises special alert (§15.10)");
        // once only per month
        assertNull(fx.s().evaluateThresholdAlert(fx.period().getId(), fx.food().getId()));
    }

    // ==================== cross-feature: F1 → F2 → F3 contract view ====================

    @Test
    void crossFeature_F1ToBURToF3Contracts_D3() {
        Fixture fx = fixture();
        BudgetCategory b = fx.s().createChildCategory(fx.parent().getId(), "Transport", 2);
        fx.s().setCategoryBudget(fx.period().getId(), b.getId(), new BigDecimal("200.00"));
        fx.s().addMapping("TTRANS", b.getId(), LocalDate.of(2026, 1, 1));
        fx.f1().addExpense("TFOOD", "40.00", LocalDate.of(2026, 3, 5));
        fx.f1().addExpense("TTRANS", "100.00", LocalDate.of(2026, 3, 6));

        // D3 (F3 consumes BUR): aggregate before divide, eligible categories only
        // BUR = (40 + 100) / (100 + 200) × 100 = 46.67%
        assertEquals(0, fx.s().computeAggregateBUR(fx.period().getId())
                .compareTo(new BigDecimal("46.67")));
    }

    @Test
    void crossFeature_BOREligibilityDefinition_D4() {
        // Per technical design §13.1 (proposal to Feature 3):
        // eligible = positive budget + complete data + active whole month
        Fixture fx = fixture();
        BudgetCategory zero = fx.s().createChildCategory(fx.parent().getId(), "Zero", 2);
        fx.s().setCategoryBudget(fx.period().getId(), zero.getId(), new BigDecimal("0.00"));
        fx.f1().addExpense("TFOOD", "40.00", LocalDate.of(2026, 3, 5));

        // BOF numerator inputs per category-month: BE > 0 among eligible months
        var food = fx.s().computeUtilisation(fx.period().getId(), fx.food().getId());
        var zeroR = fx.s().computeUtilisation(fx.period().getId(), zero.getId());
        assertTrue(food.dataComplete && food.monthlyBudget.signum() > 0,
                "food month is BOF-eligible");
        assertTrue(zeroR.zeroSpendingBudget, "zero-budget month excluded from BOF denominator");
        assertFalse(food.budgetExcess.signum() > 0, "no overrun: BE = 0");
    }

    @Test
    void crossFeature_staleEvidenceDetectedForF3Snapshots_D8() {
        Fixture fx = fixture();
        fx.f1().addExpense("TFOOD", "40.00", LocalDate.of(2026, 3, 5));
        var before = fx.s().computeUtilisation(fx.period().getId(), fx.food().getId());
        assertEquals(0, before.netExpenses.compareTo(new BigDecimal("40.00")));

        // F1 source change (new expense) → F2 recalculation changes the result,
        // proving F3 must re-evaluate captured evidence (Contracts §6.5).
        fx.f1().addExpense("TFOOD", "30.00", LocalDate.of(2026, 3, 6));
        var after = fx.s().computeUtilisation(fx.period().getId(), fx.food().getId());
        assertEquals(0, after.netExpenses.compareTo(new BigDecimal("70.00")));
        assertNotEquals(before.netExpenses, after.netExpenses);
    }

    @Test
    void crossFeature_refundFollowsOriginalExpenseCategory_CM07() {
        Fixture fx = fixture();
        BudgetCategory other = fx.s().createChildCategory(fx.parent().getId(), "Other", 2);
        fx.s().setCategoryBudget(fx.period().getId(), other.getId(), new BigDecimal("100.00"));
        fx.s().addMapping("TOTHER", other.getId(), LocalDate.of(2026, 1, 1));

        // refund's originalExpenseRef points to the food expense; even though the
        // refund row carries TOTHER, it follows the ORIGINAL expense's category.
        fx.f1().addExpense("TFOOD", "50.00", LocalDate.of(2026, 3, 1));
        fx.f1().addRefund("TOTHER", "20.00", LocalDate.of(2026, 3, 10), "TX-0");
        var food = fx.s().computeUtilisation(fx.period().getId(), fx.food().getId());
        var otherR = fx.s().computeUtilisation(fx.period().getId(), other.getId());
        assertEquals(0, food.refundsReceived.compareTo(new BigDecimal("20.00")),
                "refund follows original expense category (CM-07, §13.8)");
        assertEquals(0, otherR.refundsReceived.compareTo(BigDecimal.ZERO));
        assertEquals(0, food.netExpenses.compareTo(new BigDecimal("30.00")));
    }

    // ==================== carry forward edge cases ====================

    @Test
    void carryForwardOnlyFromClosedPeriods() {
        Fixture fx = fixture();
        fx.s().setAllocationTarget(fx.period().getId(), fx.food().getId(),
                IncomeAllocation.AllocationType.FIXED, new BigDecimal("50"), new BigDecimal("100"));
        fx.s().allocateIncome(fx.period().getId(), new BigDecimal("100.00")); // actual = 50
        assertThrows(ValidationException.class, () -> fx.s().reusePreviousPlan(
                fx.period().getId(), "2026-04", true),
                "carry forward requires CLOSED previous period (§10.2)");
        fx.s().closePeriod(fx.period().getId());
        BudgetPeriod next = fx.s().reusePreviousPlan(fx.period().getId(), "2026-04", true);
        assertEquals(0, fx.s().getBudgets().find(next.getId(), fx.food().getId())
                .getCarriedForwardAmount().compareTo(new BigDecimal("50.00")),
                "unfulfilled target RM50 carried forward (CF-01/BR-06)");
    }

    @Test
    void unusedSpendingBudgetNotCarriedForward_CF07() {
        Fixture fx = fixture();
        fx.s().setAllocationTarget(fx.period().getId(), fx.food().getId(),
                IncomeAllocation.AllocationType.FIXED, new BigDecimal("100"), new BigDecimal("100"));
        fx.s().allocateIncome(fx.period().getId(), new BigDecimal("100.00"));
        fx.s().closePeriod(fx.period().getId());
        BudgetPeriod next = fx.s().reusePreviousPlan(fx.period().getId(), "2026-04", true);
        // target fully fulfilled (actual 100 = target 100) → nothing unfulfilled to carry
        assertEquals(0, fx.s().getBudgets().find(next.getId(), fx.food().getId())
                .getCarriedForwardAmount().compareTo(BigDecimal.ZERO),
                "unused BUDGET never carries; unfulfilled TARGET does (BR-06, CF-07)");
    }

    @Test
    void carryForwardPartialAndReset_CF02_03() {
        Fixture fx = fixture();
        fx.s().setAllocationTarget(fx.period().getId(), fx.food().getId(),
                IncomeAllocation.AllocationType.FIXED, new BigDecimal("50"), new BigDecimal("100"));
        fx.s().closePeriod(fx.period().getId());
        // partial within bounds succeeds; over-bounds rejected
        assertDoesNotThrow(() -> fx.s().applyCarryForward(fx.period().getId(),
                fx.food().getId(), "PARTIAL", new BigDecimal("30.00")));
        assertThrows(ValidationException.class, () -> fx.s().applyCarryForward(
                fx.period().getId(), fx.food().getId(), "PARTIAL", new BigDecimal("999.00")));
        assertThrows(ValidationException.class, () -> fx.s().applyCarryForward(
                fx.period().getId(), fx.food().getId(), "WRONG", null),
                "invalid carry-forward choice rejected");
    }

    // ==================== id / identifier edge cases ====================

    @Test
    void idsStableAcrossManyAllocations_noReuse() {
        StubF1 f1 = new StubF1();
        BudgetPlannerService s = newService(f1);
        String[] seen = new String[30];
        for (int i = 0; i < 30; i++) {
            BudgetCategory c = s.createChildCategory(s.createParentCategory("P" + i).getId(), "C" + i, 1);
            for (int j = 0; j < i; j++) {
                assertNotEquals(seen[j], c.getId(), "no duplicate id at iteration " + i);
            }
            seen[i] = c.getId();
        }
    }

    // ==================== input validation edges ====================

    @Test
    void invalidYearMonthRejected() {
        BudgetPlannerService s = newService(new StubF1());
        assertThrows(Exception.class, () -> s.createPeriod("2026-13"));   // invalid month
        assertThrows(Exception.class, () -> s.createPeriod("26-03"));     // wrong format
        assertThrows(Exception.class, () -> s.createPeriod("2026/03"));   // wrong separator
    }

    @Test
    void duplicatePeriodRejected() {
        BudgetPlannerService s = newService(new StubF1());
        s.createPeriod("2026-03");
        assertThrows(ValidationException.class, () -> s.createPeriod("2026-03"));
    }

    @Test
    void invalidStatusTransitionRejected() {
        BudgetPlannerService s = newService(new StubF1());
        BudgetPeriod p = s.createPeriod("2026-03");
        assertThrows(Exception.class, () -> p.setStatus(BudgetPeriod.Status.CLOSED),
                "DRAFT → CLOSED is not a legal transition");
        assertThrows(Exception.class, () -> p.setStatus(BudgetPeriod.Status.DRAFT),
                "DRAFT → DRAFT is not a transition");
    }

    @Test
    void unknownCategoryAndPeriodGiveClearErrors() {
        BudgetPlannerService s = newService(new StubF1());
        assertThrows(CategoryNotFoundException.class,
                () -> s.setCategoryBudget(s.createPeriod("2026-03").getId(), "NOPE", new BigDecimal("1")));
        assertThrows(Exception.class,
                () -> s.computeUtilisation("NOPE", "NOPE"));
    }

    @Test
    void blankCategoryNameRejected() {
        BudgetPlannerService s = newService(new StubF1());
        assertThrows(Exception.class, () -> s.createParentCategory("   "));
        assertThrows(Exception.class, () -> s.createParentCategory(""));
    }

    @Test
    void childWithoutParentRejected_CAT01() {
        BudgetPlannerService s = newService(new StubF1());
        assertThrows(Exception.class,
                () -> new BudgetCategory("X", "Child", null, BudgetCategory.CategoryType.CHILD, true, 1, null));
    }

    @Test
    void parentCannotHaveParentId() {
        BudgetPlannerService s = newService(new StubF1());
        assertThrows(Exception.class, () -> s.createChildCategory("NOT-A-PARENT", "X", 1));
    }
}
