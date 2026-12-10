package com.errorocc8.smartstudentbudgettracker.frontend;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetCategory;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.model.BudgetPeriod;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.service.BudgetPlannerService;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.service.BudgetPlannerService.UtilisationResult;
import com.errorocc8.smartstudentbudgettracker.model.Category;

/**
 * Budget Planner (Feature 2): this month's plan, per-category progress with
 * clear "on track / getting close / over" states, and the links between
 * transaction categories and budget categories. Every figure (utilisation,
 * remaining, excess, derived group totals) comes from BudgetPlannerService.
 */
public class BudgetView extends VBox {

    private final AppLauncher.Backend backend;
    private final BudgetTrackerApp app;
    public BudgetView(AppLauncher.Backend backend, BudgetTrackerApp app) {
        this.backend = backend;
        this.app = app;
        getStyleClass().add("page");
    }

    // ------------------------------------------------------------------
    // Read model shared with the Overview (display only, backend values)
    // ------------------------------------------------------------------

    /** One budget line: the category and its backend utilisation result. */
    record Line(BudgetCategory category, UtilisationResult result) {

        /** "good", "warn" or "bad" using the backend's alert thresholds. */
        String tone() {
            if (result.zeroSpendingBudget) {
                return result.grossExpenses.signum() > 0 ? "bad" : "good";
            }
            if (result.utilisationPercent == null) {
                return "neutral";
            }
            if (result.budgetExcess != null && result.budgetExcess.signum() > 0) {
                return "bad";
            }
            return result.utilisationPercent.compareTo(BudgetPlannerService.DEFAULT_THRESHOLDS[1]) >= 0
                    ? "warn" : "good";
        }

        String statusText() {
            if (result.zeroSpendingBudget) {
                return result.grossExpenses.signum() > 0 ? "Spent on a no-spend category" : "No-spend · on track";
            }
            if (result.unbudgeted) {
                return "No budget set";
            }
            if (result.budgetExcess != null && result.budgetExcess.signum() > 0) {
                return "Over by " + Fx.myr(result.budgetExcess);
            }
            return switch (tone()) {
                case "warn" -> "Getting close";
                default -> "On track";
            };
        }
    }

    /** This month's plan as read from the backend; period may be null. */
    record Snapshot(BudgetPeriod period, Line[] lines, BigDecimal overallPercent) {

        int needingAttention() {
            int count = 0;
            for (Line line : lines) {
                if (!"good".equals(line.tone()) && !"neutral".equals(line.tone())) {
                    count++;
                }
            }
            return count;
        }
    }

    static Snapshot read(AppLauncher.Backend backend, YearMonth month) {
        BudgetPlannerService bp = backend.budgetPlanner;
        BudgetPeriod period = bp.getPeriods().findByYearMonth(month.toString());
        if (period == null) {
            return new Snapshot(null, new Line[0], null);
        }
        BudgetCategory[] ranked = bp.getPriorityRanking();
        Line[] lines = new Line[ranked.length];
        int count = 0;
        for (BudgetCategory category : ranked) {
            if (bp.getBudgets().find(period.getId(), category.getId()) == null) {
                continue; // only categories budgeted this month
            }
            lines[count++] = new Line(category, bp.computeUtilisation(period.getId(), category.getId()));
        }
        Line[] exact = new Line[count];
        System.arraycopy(lines, 0, exact, 0, count);
        return new Snapshot(period, exact, bp.computeAggregateBUR(period.getId()));
    }

    // ------------------------------------------------------------------
    // Rendering
    // ------------------------------------------------------------------

    public void refresh() {
        try {
            YearMonth month = YearMonth.now();
            Snapshot snapshot = read(backend, month);
            Button addCategory = Fx.primary("Add category", Icons.PLUS);
            addCategory.setOnAction(event -> showAddCategoryDialog(snapshot.period()));
            addCategory.setDisable(snapshot.period() == null);
            getChildren().setAll(Fx.pageHeader("Budget",
                    "Plan how much to spend in each category this month and watch your progress.",
                    Fx.label(Fx.monthName(month), "month-chip"), addCategory));

            if (snapshot.period() == null) {
                Button create = Fx.primary("Create " + Fx.monthName(month) + " budget", Icons.PLUS);
                create.setOnAction(event -> createPeriod(month));
                getChildren().add(Fx.card(Fx.emptyState(Icons.PIE, "No budget for this month yet",
                        "A budget sets a spending limit for each category, like Food or Transport. "
                                + "Penny Wise then compares your spending with it and shows when "
                                + "a category gets close to or goes over its limit.", create)));
                return;
            }
            if (snapshot.lines().length == 0) {
                Button add = Fx.primary("Add your first category", Icons.PLUS);
                add.setOnAction(event -> showAddCategoryDialog(snapshot.period()));
                getChildren().add(Fx.card(Fx.emptyState(Icons.PIE, "Your budget is ready — add categories",
                        "Add a category such as \"Food & drinks\", give it a monthly limit, and link it "
                                + "to the spending categories you use when recording transactions.", add)));
                return;
            }
            renderPlan(snapshot);
        } catch (Exception failure) {
            Fx.showError("The budget could not be loaded.", failure);
        }
    }

    private void renderPlan(Snapshot snapshot) {
        // Attention banner (alert state).
        int attention = snapshot.needingAttention();
        if (attention > 0) {
            StringBuilder names = new StringBuilder();
            for (Line line : snapshot.lines()) {
                if ("bad".equals(line.tone()) || "warn".equals(line.tone())) {
                    if (names.length() > 0) {
                        names.append(", ");
                    }
                    names.append(line.category().getName());
                }
            }
            boolean anyOver = false;
            for (Line line : snapshot.lines()) {
                anyOver |= "bad".equals(line.tone());
            }
            getChildren().add(Fx.banner(anyOver ? "bad" : "warn",
                    attention + (attention == 1 ? " category needs" : " categories need") + " attention",
                    names + ". Consider slowing down spending here for the rest of the month.", null));
        }

        // Overall usage card.
        BigDecimal overall = snapshot.overallPercent();
        String overallTone = overall == null ? null
                : overall.compareTo(new BigDecimal("100")) > 0 ? "bad"
                : overall.compareTo(BudgetPlannerService.DEFAULT_THRESHOLDS[1]) >= 0 ? "warn" : "good";
        Label pct = Fx.label(overall == null ? "—" : overall.setScale(0, RoundingMode.HALF_UP) + "%", "big-number");
        Label pctCaption = Fx.label("of your planned spending used so far", "text-muted");
        HBox pctRow = new HBox(10, pct, pctCaption);
        pctRow.setAlignment(Pos.BASELINE_LEFT);
        VBox overallCard = Fx.card(Fx.label("OVERALL THIS MONTH", "overline"), pctRow,
                Fx.progress(overall == null ? 0 : overall.doubleValue() / 100.0, overallTone));
        overallCard.getChildren().get(2).getStyleClass().add("progress-thick");
        HBox.setHgrow(overallCard, Priority.ALWAYS);

        int over = 0;
        int close = 0;
        for (Line line : snapshot.lines()) {
            if ("bad".equals(line.tone())) {
                over++;
            } else if ("warn".equals(line.tone())) {
                close++;
            }
        }
        VBox counts = Fx.statCard(Icons.PIE, "accent", "Categories", String.valueOf(snapshot.lines().length),
                over + " over · " + close + " getting close");
        counts.setPrefWidth(260);
        HBox top = new HBox(20, overallCard, counts);

        // Per-category rows, grouped under their parent with its derived total.
        VBox rows = new VBox(4);
        rows.getChildren().add(categoryHeader());
        String currentParent = null;
        for (Line line : snapshot.lines()) {
            String parentId = line.category().getParentId();
            if (parentId != null && !parentId.equals(currentParent)) {
                currentParent = parentId;
                BudgetCategory parent = backend.budgetPlanner.getCategories().findById(parentId);
                BigDecimal groupTotal = backend.budgetPlanner.deriveParentBudget(
                        snapshot.period().getId(), parentId);
                Label group = Fx.label((parent == null ? "Group" : parent.getName()).toUpperCase()
                        + "  ·  " + Fx.myr(groupTotal) + " planned", "overline");
                group.setPadding(new javafx.geometry.Insets(10, 12, 2, 12));
                rows.getChildren().add(group);
            }
            rows.getChildren().add(categoryRow(snapshot.period(), line));
        }
        VBox listCard = Fx.card(Fx.cardHeader("Spending by category",
                "Spending is counted from your Transactions using the category links below.", null), rows);

        getChildren().addAll(top, listCard, buildMappingsCard());
    }

    private HBox categoryHeader() {
        Label name = new Label("CATEGORY");
        HBox.setHgrow(name, Priority.ALWAYS);
        name.setMaxWidth(Double.MAX_VALUE);
        Label progress = new Label("PROGRESS");
        progress.setPrefWidth(320);
        Label left = new Label("LEFT");
        left.setPrefWidth(120);
        left.setAlignment(Pos.CENTER_RIGHT);
        Label status = new Label("STATUS");
        status.setPrefWidth(190);
        HBox row = new HBox(16, name, progress, left, status, new Region());
        ((Region) row.getChildren().get(4)).setPrefWidth(34);
        row.getStyleClass().add("list-header");
        return row;
    }

    private HBox categoryRow(BudgetPeriod period, Line line) {
        UtilisationResult r = line.result();
        Label name = Fx.label(line.category().getName(), "tx-description");
        Label planned = Fx.label(r.monthlyBudget == null ? "No limit" : Fx.myr(r.monthlyBudget) + " budget",
                "tx-meta");
        HBox who = new HBox(12, Fx.categoryTile(line.category().getName()), new VBox(2, name, planned));
        who.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(who, Priority.ALWAYS);
        who.setMaxWidth(Double.MAX_VALUE);

        String tone = line.tone();
        double ratio = Fx.ratio(r.netExpenses, r.monthlyBudget);
        Label spent = Fx.label(Fx.myr(r.netExpenses) + " spent"
                + (r.utilisationPercent == null ? "" : "  ·  " + r.utilisationPercent.setScale(0, RoundingMode.HALF_UP) + "%"),
                "tx-meta");
        VBox progress = new VBox(6, Fx.progress(r.zeroSpendingBudget && r.grossExpenses.signum() > 0 ? 1 : ratio,
                "neutral".equals(tone) ? null : tone), spent);
        progress.setPrefWidth(320);
        progress.setMinWidth(220);
        progress.setAlignment(Pos.CENTER_LEFT);

        BigDecimal remaining = r.remainingBudget;
        Label left = Fx.label(remaining == null ? "—"
                : remaining.signum() < 0 ? Fx.myr(BigDecimal.ZERO) : Fx.myr(remaining), "amount-out");
        HBox leftBox = new HBox(left);
        leftBox.setAlignment(Pos.CENTER_RIGHT);
        leftBox.setPrefWidth(120);
        leftBox.setMinWidth(100);

        HBox statusBox = new HBox(Fx.pill(line.statusText(), "neutral".equals(tone) ? "neutral" : tone));
        statusBox.setAlignment(Pos.CENTER_LEFT);
        statusBox.setPrefWidth(190);
        statusBox.setMinWidth(150);

        Button edit = Fx.iconButton(Icons.PENCIL, "Change this month's limit", false);
        edit.setOnAction(event -> showEditLimitDialog(period, line));

        HBox row = new HBox(16, who, progress, leftBox, statusBox, edit);
        row.getStyleClass().add("tx-row");
        return row;
    }

    private VBox buildMappingsCard() {
        VBox list = new VBox(2);
        var mappings = backend.budgetPlanner.getMappings();
        var records = mappings.snapshot(new com.errorocc8.smartstudentbudgettracker
                .budgetplanner.model.CategoryMapping[mappings.getCount()]);
        int shown = 0;
        for (var mapping : records) {
            if (mapping.getActiveTo() != null) {
                continue;
            }
            Category txCategory = backend.categoryStore.findById(mapping.getTransactionCategoryId());
            BudgetCategory budgetCategory = backend.budgetPlanner.getCategories()
                    .findById(mapping.getBudgetCategoryId());
            Label from = Fx.pill(txCategory == null ? mapping.getTransactionCategoryId() : txCategory.getName(),
                    "neutral");
            Label arrow = Fx.label("counts toward", "text-faint");
            Label to = Fx.pill(budgetCategory == null ? mapping.getBudgetCategoryId() : budgetCategory.getName(),
                    "accent");
            HBox row = new HBox(10, from, arrow, to);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("tx-row");
            list.getChildren().add(row);
            shown++;
        }
        if (shown == 0) {
            list.getChildren().add(Fx.label("No links yet. Link a spending category when you add a budget category.",
                    "text-muted"));
        }
        return Fx.card(Fx.cardHeader("Category links",
                "Which transaction categories count toward each budget category.", null), list);
    }

    // ------------------------------------------------------------------
    // Actions (all validated and executed by BudgetPlannerService)
    // ------------------------------------------------------------------

    private void createPeriod(YearMonth month) {
        try {
            BudgetPeriod period = backend.budgetPlanner.createPeriod(month.toString());
            backend.budgetPlanner.activatePeriod(period.getId());
            app.refreshAll();
        } catch (Exception failure) {
            Fx.showError("The budget could not be created: " + failure.getMessage(), failure);
        }
    }

    private void showAddCategoryDialog(BudgetPeriod period) {
        if (period == null) {
            return;
        }
        TextField name = new TextField();
        name.setPromptText("e.g. Food & drinks");
        TextField limit = new TextField();
        limit.setPromptText("e.g. 300.00");
        ComboBox<String> link = new ComboBox<>();
        link.getItems().add("Don't link now");
        // Only offer transaction categories that are not already counted
        // toward another budget category (the backend allows one active link).
        Category[] allExpense = backend.categoryStore.getExpenseCategories(true);
        Category[] expenseCategories = new Category[allExpense.length];
        int free = 0;
        for (Category category : allExpense) {
            if (!isActivelyLinked(category.getId())) {
                expenseCategories[free++] = category;
                link.getItems().add(category.getName());
            }
        }
        link.getSelectionModel().select(free > 0 ? 1 : 0);
        String linkHint = free == 0
                ? "Every spending category is already linked to a budget category."
                : "Expenses recorded in this transaction category will count toward this budget.";

        if (!Fx.form("Add budget category", "Add category")
                .add(Fx.field("Category name", name))
                .add(Fx.field("Monthly limit (RM)", limit, "Use 0.00 for a \"no-spend\" category."))
                .add(Fx.field("Count spending from", link, linkHint))
                .show()) {
            return;
        }
        try {
            String text = name.getText() == null ? "" : name.getText().trim();
            if (text.isEmpty()) {
                Fx.showError("Please give the category a name.", null);
                return;
            }
            BigDecimal amount = Fx.parseAmount(limit.getText() == null || limit.getText().isBlank()
                    ? "0" : limit.getText());
            BudgetPlannerService bp = backend.budgetPlanner;
            String parentId = null;
            for (BudgetCategory existing : bp.getCategories().all()) {
                if (existing.getType() == BudgetCategory.CategoryType.PARENT) {
                    parentId = existing.getId();
                    break;
                }
            }
            if (parentId == null) {
                parentId = bp.createParentCategory("Monthly spending").getId();
            }
            BudgetCategory child = bp.createChildCategory(parentId, text, bp.getPriorityRanking().length + 1);
            bp.setCategoryBudget(period.getId(), child.getId(), amount);
            int linkIndex = link.getSelectionModel().getSelectedIndex();
            if (linkIndex > 0) {
                bp.addMapping(expenseCategories[linkIndex - 1].getId(), child.getId(), LocalDate.now());
            }
            app.refreshAll();
        } catch (NumberFormatException bad) {
            Fx.showError("Please enter the limit as a number, e.g. 300.00.", bad);
        } catch (Exception failure) {
            Fx.showError("The category could not be added: " + failure.getMessage(), failure);
            app.refreshAll(); // show whatever the backend did keep, so the screen never lies
        }
    }

    /** True when the transaction category already counts toward an active budget category. */
    private boolean isActivelyLinked(String transactionCategoryId) {
        var mappings = backend.budgetPlanner.getMappings();
        var records = mappings.snapshot(new com.errorocc8.smartstudentbudgettracker
                .budgetplanner.model.CategoryMapping[mappings.getCount()]);
        for (var mapping : records) {
            if (mapping.getActiveTo() == null
                    && transactionCategoryId.equals(mapping.getTransactionCategoryId())) {
                return true;
            }
        }
        return false;
    }

    private void showEditLimitDialog(BudgetPeriod period, Line line) {
        TextField limit = new TextField(line.result().monthlyBudget == null ? ""
                : line.result().monthlyBudget.toPlainString());
        if (!Fx.form("Change limit — " + line.category().getName(), "Save limit")
                .add(Fx.field("Monthly limit (RM)", limit, "This changes " + Fx.monthName(YearMonth.now())
                        + " only. Earlier months keep their own limits."))
                .show()) {
            return;
        }
        try {
            backend.budgetPlanner.setCategoryBudget(period.getId(), line.category().getId(),
                    Fx.parseAmount(limit.getText()));
            app.refreshAll();
        } catch (NumberFormatException bad) {
            Fx.showError("Please enter the limit as a number, e.g. 300.00.", bad);
        } catch (Exception failure) {
            Fx.showError("The limit could not be saved: " + failure.getMessage(), failure);
        }
    }
}
