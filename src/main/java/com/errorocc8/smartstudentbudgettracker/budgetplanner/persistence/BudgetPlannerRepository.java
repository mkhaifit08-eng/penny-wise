package com.errorocc8.smartstudentbudgettracker.budgetplanner.persistence;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.AlertThresholdState;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetAlert;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetCategory;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetPeriod;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetRevision;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.CategoryBudget;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.CategoryMapping;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.IncomeAllocation;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.AlertThresholdStateStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.BudgetAlertStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.BudgetCategoryStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.BudgetPeriodStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.BudgetRevisionStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.CategoryBudgetStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.CategoryMappingStore;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.IdCounterRepository;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.store.IncomeAllocationStore;

/**
 * Feature 2 persistence: loads every entity TXT file into its store on
 * startup and rewrites the affected file after each operation (design §5).
 * One file per entity; Feature 2 owns only its own files. Reload after
 * restart is mandatory and tested (WIX1002 requirement).
 */
public class BudgetPlannerRepository {

    private static final DateTimeFormatter DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final TxtFile categoriesFile;
    private final TxtFile periodsFile;
    private final TxtFile budgetsFile;
    private final TxtFile allocationsFile;
    private final TxtFile mappingsFile;
    private final TxtFile alertsFile;
    private final TxtFile thresholdStatesFile;
    private final TxtFile revisionsFile;

    public BudgetPlannerRepository(Path dataDir,
                                   BudgetCategoryStore categories,
                                   BudgetPeriodStore periods,
                                   CategoryBudgetStore budgets,
                                   IncomeAllocationStore allocations,
                                   CategoryMappingStore mappings,
                                   BudgetAlertStore alerts,
                                   AlertThresholdStateStore thresholdStates,
                                   BudgetRevisionStore revisions,
                                   IdCounterRepository idCounters) {
        this.categoriesFile = new TxtFile(dataDir.resolve("f2_categories.txt"), "category",
                new String[]{"id", "name", "parentId", "type", "active", "priorityRank", "createdAt", "updatedAt"});
        this.periodsFile = new TxtFile(dataDir.resolve("f2_budget_periods.txt"), "budget_period",
                new String[]{"id", "yearMonth", "status", "createdAt", "updatedAt", "closedAt"});
        this.budgetsFile = new TxtFile(dataDir.resolve("f2_category_budgets.txt"), "category_budget",
                new String[]{"id", "budgetPeriodId", "categoryId", "plannedAmount",
                        "carriedForwardAmount", "notes", "createdAt", "updatedAt"});
        this.allocationsFile = new TxtFile(dataDir.resolve("f2_income_allocations.txt"), "income_allocation",
                new String[]{"id", "budgetPeriodId", "categoryId", "allocationType",
                        "rateOrAmount", "target", "actual", "createdAt", "updatedAt"});
        this.mappingsFile = new TxtFile(dataDir.resolve("f2_category_mappings.txt"), "category_mapping",
                new String[]{"id", "transactionCategoryId", "budgetCategoryId",
                        "activeFrom", "activeTo", "createdAt"});
        this.alertsFile = new TxtFile(dataDir.resolve("f2_alerts.txt"), "budget_alert",
                new String[]{"id", "budgetPeriodId", "categoryId", "thresholdPercent",
                        "triggeredAt", "status", "message"});
        this.thresholdStatesFile = new TxtFile(dataDir.resolve("f2_alert_threshold_state.txt"),
                "alert_threshold_state",
                new String[]{"budgetPeriodId", "categoryId", "thresholdKey", "triggered"});
        this.revisionsFile = new TxtFile(dataDir.resolve("f2_revisions.txt"), "budget_revision",
                new String[]{"id", "entityType", "entityId", "changeType",
                        "previousValue", "newValue", "changeGroupId", "changedAt"});
    }

    /** Loads all entity files into stores (mandatory reload after restart). */
    public void loadAll(BudgetCategoryStore categories,
                        BudgetPeriodStore periods,
                        CategoryBudgetStore budgets,
                        IncomeAllocationStore allocations,
                        CategoryMappingStore mappings,
                        BudgetAlertStore alerts,
                        AlertThresholdStateStore thresholdStates,
                        BudgetRevisionStore revisions) {
        loadCategories(categories);
        loadPeriods(periods);
        loadBudgets(budgets);
        loadAllocations(allocations);
        loadMappings(mappings);
        loadAlerts(alerts);
        loadThresholdStates(thresholdStates);
        loadRevisions(revisions);
    }

    private void loadCategories(BudgetCategoryStore store) {
        try {
            for (String[] f : categoriesFile.load()) {
                BudgetCategory c = new BudgetCategory(f[0], f[1],
                        nullFrom(f[2]),
                        BudgetCategory.CategoryType.valueOf(f[3]),
                        Boolean.parseBoolean(f[4]), Integer.parseInt(f[5]),
                        LocalDateTime.parse(f[6], DT));
                c.setActive(Boolean.parseBoolean(f[4]));
                store.add(c);
            }
        } catch (RuntimeException e) {
            categoriesFile.quarantine(e.getMessage());
            throw e; // fail fast: do not silently continue with a partial load
        }
    }

    private static String nullFrom(String field) {
        return field == null ? null : field;
    }

    private void loadPeriods(BudgetPeriodStore store) {
        try {
            for (String[] f : periodsFile.load()) {
                BudgetPeriod p = new BudgetPeriod(f[0], f[1],
                        BudgetPeriod.Status.valueOf(f[2]), LocalDateTime.parse(f[3], DT));
                store.add(p);
            }
        } catch (RuntimeException e) {
            periodsFile.quarantine(e.getMessage());
            throw e;
        }
    }

    private void loadBudgets(CategoryBudgetStore store) {
        try {
            for (String[] f : budgetsFile.load()) {
                store.add(new CategoryBudget(f[0], f[1], f[2], new BigDecimal(f[3]),
                        new BigDecimal(f[4]), nullFrom(f[5]), LocalDateTime.parse(f[6], DT)));
            }
        } catch (RuntimeException e) {
            budgetsFile.quarantine(e.getMessage());
            throw e;
        }
    }

    private void loadAllocations(IncomeAllocationStore store) {
        try {
            for (String[] f : allocationsFile.load()) {
                IncomeAllocation a = new IncomeAllocation(f[0], f[1], f[2],
                        IncomeAllocation.AllocationType.valueOf(f[3]), new BigDecimal(f[4]),
                        new BigDecimal(f[5]), LocalDateTime.parse(f[7], DT));
                // restore persisted actual amount (constructor initialises to zero)
                BigDecimal persisted = new BigDecimal(f[6]);
                BigDecimal delta = persisted.subtract(a.getActual());
                if (delta.signum() > 0) {
                    a.addActual(delta);
                }
                store.add(a);
            }
        } catch (RuntimeException e) {
            allocationsFile.quarantine(e.getMessage());
            throw e;
        }
    }

    private void loadMappings(CategoryMappingStore store) {
        try {
            for (String[] f : mappingsFile.load()) {
                CategoryMapping m = new CategoryMapping(f[0], f[1], f[2],
                        LocalDate.parse(f[3]), LocalDateTime.parse(f[5], DT));
                if (f[4] != null && !f[4].isBlank()) {
                    m.close(LocalDate.parse(f[4]));
                }
                store.add(m);
            }
        } catch (RuntimeException e) {
            mappingsFile.quarantine(e.getMessage());
            throw e;
        }
    }

    private void loadAlerts(BudgetAlertStore store) {
        try {
            for (String[] f : alertsFile.load()) {
                BudgetAlert a = new BudgetAlert(f[0], f[1], f[2], new BigDecimal(f[3]),
                        LocalDateTime.parse(f[4], DT), nullFrom(f[6]));
                if ("ACKNOWLEDGED".equals(f[5])) {
                    a.acknowledge();
                }
                store.add(a);
            }
        } catch (RuntimeException e) {
            alertsFile.quarantine(e.getMessage());
            throw e;
        }
    }

    private void loadThresholdStates(AlertThresholdStateStore store) {
        try {
            for (String[] f : thresholdStatesFile.load()) {
                AlertThresholdState s = new AlertThresholdState(f[0], f[1], f[2]);
                if (Boolean.parseBoolean(f[3])) {
                    s.markTriggered();
                }
                store.add(s);
            }
        } catch (RuntimeException e) {
            thresholdStatesFile.quarantine(e.getMessage());
            throw e;
        }
    }

    private void loadRevisions(BudgetRevisionStore store) {
        try {
            for (String[] f : revisionsFile.load()) {
                store.append(new BudgetRevision(f[0], f[1], f[2],
                        BudgetRevision.ChangeType.valueOf(f[3]), nullFrom(f[4]), nullFrom(f[5]),
                        nullFrom(f[6]), LocalDateTime.parse(f[7], DT)));
            }
        } catch (RuntimeException e) {
            revisionsFile.quarantine(e.getMessage());
            throw e;
        }
    }

    // ================ write methods (atomic rewrite per file) ================

    public void saveCategories(BudgetCategoryStore store) {
        BudgetCategory[] items = store.all();
        String[][] rows = new String[items.length][];
        for (int i = 0; i < items.length; i++) {
            BudgetCategory c = items[i];
            rows[i] = new String[]{
                    c.getId(), c.getName(), c.getParentId() == null ? null : c.getParentId(),
                    c.getType().name(), Boolean.toString(c.isActive()),
                    Integer.toString(c.getPriorityRank()),
                    c.getCreatedAt().format(DT), c.getUpdatedAt().format(DT)};
        }
        categoriesFile.store(rows);
    }

    public void savePeriods(BudgetPeriodStore store) {
        BudgetPeriod[] items = store.all();
        String[][] rows = new String[items.length][];
        for (int i = 0; i < items.length; i++) {
            BudgetPeriod p = items[i];
            rows[i] = new String[]{
                    p.getId(), p.getYearMonth(), p.getStatus().name(),
                    p.getCreatedAt().format(DT), p.getUpdatedAt().format(DT),
                    p.getClosedAt() == null ? null : p.getClosedAt().format(DT)};
        }
        periodsFile.store(rows);
    }

    public void saveBudgets(CategoryBudgetStore store) {
        CategoryBudget[] items = store.all();
        String[][] rows = new String[items.length][];
        for (int i = 0; i < items.length; i++) {
            CategoryBudget b = items[i];
            rows[i] = new String[]{
                    b.getId(), b.getBudgetPeriodId(), b.getCategoryId(),
                    b.getPlannedAmount().toPlainString(),
                    b.getCarriedForwardAmount().toPlainString(),
                    b.getNotes() == null ? null : b.getNotes(),
                    b.getCreatedAt().format(DT), b.getUpdatedAt().format(DT)};
        }
        budgetsFile.store(rows);
    }

    public void saveAllocations(IncomeAllocationStore store) {
        IncomeAllocation[] items = store.all();
        String[][] rows = new String[items.length][];
        for (int i = 0; i < items.length; i++) {
            IncomeAllocation a = items[i];
            rows[i] = new String[]{
                    a.getId(), a.getBudgetPeriodId(), a.getCategoryId(),
                    a.getAllocationType().name(), a.getRateOrAmount().toPlainString(),
                    a.getTarget().toPlainString(), a.getActual().toPlainString(),
                    a.getCreatedAt().format(DT), a.getUpdatedAt().format(DT)};
        }
        allocationsFile.store(rows);
    }

    public void saveMappings(CategoryMappingStore store) {
        CategoryMapping[] items = store.all();
        String[][] rows = new String[items.length][];
        for (int i = 0; i < items.length; i++) {
            CategoryMapping m = items[i];
            rows[i] = new String[]{
                    m.getId(), m.getTransactionCategoryId(), m.getBudgetCategoryId(),
                    m.getActiveFrom().toString(),
                    m.getActiveTo() == null ? null : m.getActiveTo().toString(),
                    m.getCreatedAt().format(DT)};
        }
        mappingsFile.store(rows);
    }

    public void saveAlerts(BudgetAlertStore store) {
        BudgetAlert[] items = store.all();
        String[][] rows = new String[items.length][];
        for (int i = 0; i < items.length; i++) {
            BudgetAlert a = items[i];
            rows[i] = new String[]{
                    a.getId(), a.getBudgetPeriodId(), a.getCategoryId(),
                    a.getThresholdPercent().toPlainString(),
                    a.getTriggeredAt().format(DT), a.getStatus().name(),
                    a.getMessage() == null ? null : a.getMessage()};
        }
        alertsFile.store(rows);
    }

    public void saveThresholdStates(AlertThresholdStateStore store) {
        AlertThresholdState[] items = store.all();
        String[][] rows = new String[items.length][];
        for (int i = 0; i < items.length; i++) {
            AlertThresholdState st = items[i];
            rows[i] = new String[]{st.getBudgetPeriodId(), st.getCategoryId(),
                    st.getThresholdKey(), Boolean.toString(st.isTriggered())};
        }
        thresholdStatesFile.store(rows);
    }

    public void saveRevisions(BudgetRevisionStore store) {
        BudgetRevision[] items = store.all();
        String[][] rows = new String[items.length][];
        for (int i = 0; i < items.length; i++) {
            BudgetRevision r = items[i];
            rows[i] = new String[]{
                    r.getId(), r.getEntityType(), r.getEntityId(), r.getChangeType().name(),
                    r.getPreviousValue() == null ? null : r.getPreviousValue(),
                    r.getNewValue() == null ? null : r.getNewValue(),
                    r.getChangeGroupId() == null ? null : r.getChangeGroupId(),
                    r.getChangedAt().format(DT)};
        }
        revisionsFile.store(rows);
    }

    /**
     * Convenience: persist every entity file (used after multi-entity user
     * actions).
     *
     * NOT transactionally atomic: each file is written atomically
     * individually, but a failure between two files can leave the persisted
     * set inconsistent, exactly as disclosed in the technical design (Section
     * 6, multi-file atomicity). Cross-file staging, intent markers and
     * recovery reconciliation belong to the project-wide Persistence
     * Coordinator decision; this method intentionally does not define a
     * competing mechanism and remains compatible with its future integration.
     * Callers must treat a thrown exception as "persisted state may be
     * partially advanced" and reconcile via reload before continuing.
     */
    public void saveAll(BudgetCategoryStore categories,
                        BudgetPeriodStore periods,
                        CategoryBudgetStore budgets,
                        IncomeAllocationStore allocations,
                        CategoryMappingStore mappings,
                        BudgetAlertStore alerts,
                        AlertThresholdStateStore thresholdStates,
                        BudgetRevisionStore revisions) {
        saveCategories(categories);
        savePeriods(periods);
        saveBudgets(budgets);
        saveAllocations(allocations);
        saveMappings(mappings);
        saveAlerts(alerts);
        saveThresholdStates(thresholdStates);
        saveRevisions(revisions);
    }
}
