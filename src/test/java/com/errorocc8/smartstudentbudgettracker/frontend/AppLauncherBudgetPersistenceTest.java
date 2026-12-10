package com.errorocc8.smartstudentbudgettracker.frontend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.extension.ExtendWith;
import com.errorocc8.smartstudentbudgettracker.bootstrap.TestAppRootExtension;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetCategory;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetPeriod;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.service.BudgetPlannerService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Regression: the Feature 2 budget plan must survive an application
 * restart. Previously AppLauncher loaded the F2 TXT files into stores the
 * BudgetPlannerService never used and never wrote them back, so every
 * budget created in the GUI was lost on restart.
 */
@ExtendWith(TestAppRootExtension.class)
class AppLauncherBudgetPersistenceTest {

    @TempDir
    Path dataDir;

    private void writeOpeningBalance() throws Exception {
        Files.createDirectories(dataDir);
        Files.writeString(dataDir.resolve("opening_balance.txt"),
                "PENNY_WISE|1|OPENING_BALANCE\nOPENING|2026-11-01|1200.00|650.00|400.00|250.00\n",
                StandardCharsets.UTF_8);
    }

    @Test
    void budgetPlanSurvivesRestart() throws Exception {
        writeOpeningBalance();
        String month = YearMonth.now().toString();

        // ---- first session: create a plan and save it
        AppLauncher.Backend first = AppLauncher.boot(dataDir);
        BudgetPlannerService bp = first.budgetPlanner;
        BudgetCategory parent = bp.createParentCategory("Monthly spending");
        BudgetCategory food = bp.createChildCategory(parent.getId(), "Food & drinks", 1);
        BudgetPeriod period = bp.createPeriod(month);
        bp.activatePeriod(period.getId());
        bp.setCategoryBudget(period.getId(), food.getId(), new BigDecimal("120.00"));
        bp.addMapping("STD-EXPENSE-FOOD-BEVERAGES", food.getId(), LocalDate.now());
        first.saveBudgetPlanner();
        first.f3Lifecycle.shutdown();

        assertTrue(Files.exists(dataDir.resolve("f2_categories.txt")));
        assertTrue(Files.exists(dataDir.resolve("f2_budget_periods.txt")));

        // ---- second session: everything is back
        AppLauncher.Backend second = AppLauncher.boot(dataDir);
        BudgetPlannerService reloaded = second.budgetPlanner;
        BudgetPeriod restoredPeriod = reloaded.getPeriods().findByYearMonth(month);
        assertNotNull(restoredPeriod, "budget period must be reloaded");
        assertEquals(period.getId(), restoredPeriod.getId());
        assertEquals(period.getStatus(), restoredPeriod.getStatus());

        BudgetCategory restoredFood = reloaded.getCategories().findById(food.getId());
        assertNotNull(restoredFood, "budget category must be reloaded");
        assertEquals("Food & drinks", restoredFood.getName());
        assertEquals(parent.getId(), restoredFood.getParentId());

        assertEquals(0, new BigDecimal("120.00").compareTo(
                reloaded.computeUtilisation(restoredPeriod.getId(), food.getId()).monthlyBudget),
                "category limit must be reloaded");
        assertEquals(1, reloaded.getMappings().getCount(), "category link must be reloaded");

        // New records after a restart must not collide with reloaded IDs.
        BudgetCategory transport = reloaded.createChildCategory(parent.getId(), "Transport", 2);
        assertTrue(!transport.getId().equals(food.getId()) && !transport.getId().equals(parent.getId()),
                "IDs allocated after restart must be fresh");
        second.saveBudgetPlanner();
        second.f3Lifecycle.shutdown();
    }
}
