package com.errorocc8.smartstudentbudgettracker.frontend;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import com.errorocc8.smartstudentbudgettracker.model.FinancialSummary;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTarget;
import com.errorocc8.smartstudentbudgettracker.model.Transaction;

/**
 * Overview dashboard: big available-balance hero with this month's money
 * in/out, budget and savings summary cards, budget alerts, recent
 * transactions and a getting-started checklist for new users. All figures
 * come from the backend summary, budget and savings services.
 */
public class HomeView extends VBox {

    private final AppLauncher.Backend backend;
    private final BudgetTrackerApp app;

    public HomeView(AppLauncher.Backend backend, BudgetTrackerApp app) {
        this.backend = backend;
        this.app = app;
        getStyleClass().add("page");
    }

    /** Pulls the month summary, budget and savings state from the backend. */
    public void refresh() {
        try {
            YearMonth month = YearMonth.now();
            Transaction[] all = backend.transactions.getAll();
            FinancialSummary summary = backend.summary.calculate(month, all);
            BudgetView.Snapshot budget = BudgetView.read(backend, month);

            Button add = Fx.primary("Add transaction", Icons.PLUS);
            add.setOnAction(event -> TransactionsView.showAddDialog(app, backend));
            getChildren().setAll(Fx.pageHeader("Overview",
                    "Your money at a glance for " + Fx.monthName(month) + ".",
                    Fx.label(Fx.monthName(month), "month-chip"), add));

            if (budget.needingAttention() > 0) {
                Button review = Fx.secondary("Review budget", null);
                review.setOnAction(event -> app.showBudget());
                getChildren().add(Fx.banner(attentionTone(budget),
                        budget.needingAttention() + (budget.needingAttention() == 1
                                ? " budget category needs" : " budget categories need") + " attention",
                        attentionNames(budget), review));
            }

            VBox hero = buildHero(summary);
            HBox.setHgrow(hero, Priority.ALWAYS);
            VBox side = new VBox(20, buildBudgetCard(budget), buildSavingsCard());
            side.setPrefWidth(340);
            side.setMinWidth(300);
            HBox top = new HBox(20, hero, side);

            VBox recent = buildRecent(all);
            HBox.setHgrow(recent, Priority.ALWAYS);
            HBox bottom = new HBox(20, recent);
            VBox steps = buildGettingStarted(all.length > 0, budget, hasTarget());
            if (steps != null) {
                steps.setPrefWidth(340);
                steps.setMinWidth(300);
                bottom.getChildren().add(steps);
            }
            getChildren().addAll(top, bottom);
        } catch (Exception failure) {
            Fx.showError("The overview could not be refreshed.", failure);
        }
    }

    private VBox buildHero(FinancialSummary summary) {
        Label caption = Fx.label("Available balance", "hero-label");
        Label balance = Fx.label(Fx.myrGrouped(summary.availableBalance()), "hero-balance");
        Label hint = Fx.label("Money you can spend right now", "hero-label");
        hint.setStyle("-fx-font-size: 13px; -fx-opacity: 0.7;");

        boolean positive = summary.netCashFlow().signum() >= 0;
        HBox stats = new HBox(12,
                heroStat(Icons.ARROW_UP, "Money in this month", Fx.myr(summary.totalIncome())),
                heroStat(Icons.ARROW_DOWN, "Spent this month", Fx.myr(summary.grossExpenses())),
                heroStat(Icons.WALLET, "Net this month",
                        (positive ? "+" : "−") + Fx.myr(summary.netCashFlow().abs())));

        VBox hero = new VBox(caption, balance, hint, Fx.grow(), stats);
        VBox.setMargin(stats, new javafx.geometry.Insets(18, 0, 0, 0));
        hero.getStyleClass().add("hero-card");
        hero.setMinHeight(250);
        return hero;
    }

    private VBox heroStat(String icon, String caption, String value) {
        HBox top = new HBox(6, Icons.icon(icon, 14, "icon-white"), Fx.label(caption, "hero-stat-caption"));
        top.setAlignment(Pos.CENTER_LEFT);
        VBox stat = new VBox(4, top, Fx.label(value, "hero-stat-value"));
        stat.getStyleClass().add("hero-stat");
        HBox.setHgrow(stat, Priority.ALWAYS);
        stat.setPrefWidth(10);
        stat.setMaxWidth(Double.MAX_VALUE);
        return stat;
    }

    private VBox buildBudgetCard(BudgetView.Snapshot budget) {
        Button open = new Button(budget.period() == null ? "Set up" : "View");
        open.getStyleClass().add("link-button");
        open.setOnAction(event -> app.showBudget());
        HBox head = new HBox(12, Fx.iconTile(Icons.PIE, "accent"), Fx.label("Budget used", "card-caption"),
                Fx.grow(), open);
        head.setAlignment(Pos.CENTER_LEFT);
        if (budget.period() == null || budget.overallPercent() == null) {
            Label none = Fx.label("No budget yet", "mid-number");
            Label hint = Fx.label("Set monthly limits to see how much is left.", "text-faint");
            return Fx.card(head, none, hint);
        }
        BigDecimal pct = budget.overallPercent();
        String tone = pct.compareTo(new BigDecimal("100")) > 0 ? "bad"
                : pct.compareTo(com.errorocc8.smartstudentbudgettracker.budgetplanner.service
                        .BudgetPlannerService.DEFAULT_THRESHOLDS[1]) >= 0 ? "warn" : "good";
        Label value = Fx.label(pct.setScale(0, RoundingMode.HALF_UP) + "%", "mid-number");
        Label note = Fx.label("of this month's planned spending", "text-faint");
        return Fx.card(head, new HBox(8, value), Fx.progress(pct.doubleValue() / 100.0, tone), note);
    }

    private VBox buildSavingsCard() {
        Button open = new Button("View");
        open.getStyleClass().add("link-button");
        open.setOnAction(event -> app.showSavingsDebt());
        HBox head = new HBox(12, Fx.iconTile(Icons.JAR, "good"), Fx.label("Total savings", "card-caption"),
                Fx.grow(), open);
        head.setAlignment(Pos.CENTER_LEFT);
        VBox card = Fx.card(head, Fx.label(Fx.myr(backend.savings.getTotalActualSavings()), "mid-number"));
        for (SavingsTarget target : backend.savings.getTargets()) {
            if (!target.active()) {
                continue;
            }
            BigDecimal percent = backend.savings.getTargetAchievementPercent(target.id());
            Label name = Fx.label(target.name(), "tx-meta");
            Label pct = Fx.label(percent.setScale(0, RoundingMode.HALF_UP) + "%", "tx-meta");
            HBox line = new HBox(name, Fx.grow(), pct);
            card.getChildren().addAll(line,
                    Fx.progress(percent.doubleValue() / 100.0, "good"));
            break; // the first active goal keeps the card compact
        }
        return card;
    }

    private VBox buildRecent(Transaction[] all) {
        Button seeAll = new Button("See all");
        seeAll.getStyleClass().add("link-button");
        seeAll.setOnAction(event -> app.showTransactions());
        VBox card = Fx.card(Fx.cardHeader("Recent transactions", "Your latest income and spending.", seeAll));
        if (all.length == 0) {
            Button add = Fx.primary("Add your first transaction", Icons.PLUS);
            add.setOnAction(event -> TransactionsView.showAddDialog(app, backend));
            card.getChildren().add(Fx.emptyState(Icons.LIST, "No transactions yet",
                    "Record money you receive (like allowance) and money you spend "
                            + "(like food or transport). Your balance updates automatically.", add));
            return card;
        }
        VBox rows = new VBox(2, TxCards.header(false));
        int shown = 0;
        for (int i = all.length - 1; i >= 0 && shown < 6; i--, shown++) {
            rows.getChildren().add(TxCards.txRow(all[i], backend, null));
        }
        card.getChildren().add(rows);
        return card;
    }

    /** New-user checklist; disappears once every step is done. */
    private VBox buildGettingStarted(boolean hasTransactions, BudgetView.Snapshot budget, boolean hasTarget) {
        boolean hasBudget = budget.period() != null && budget.lines().length > 0;
        if (hasTransactions && hasBudget && hasTarget) {
            return null;
        }
        VBox card = Fx.card(Fx.cardHeader("Getting started", "Three steps to set up Penny Wise.", null),
                step(1, "Record a transaction", "Add your allowance or a purchase.", hasTransactions,
                        () -> TransactionsView.showAddDialog(app, backend)),
                step(2, "Plan this month's budget", "Set limits for categories like Food.", hasBudget,
                        app::showBudget),
                step(3, "Create a savings goal", "Save toward something you want.", hasTarget,
                        app::showSavingsDebt));
        return card;
    }

    private Node step(int number, String title, String text, boolean done, Runnable action) {
        Node badge;
        if (done) {
            javafx.scene.layout.StackPane tick = new javafx.scene.layout.StackPane(
                    Icons.icon(Icons.CHECK, 16, "icon-good"));
            tick.getStyleClass().addAll("step-number", "tint-good");
            badge = tick;
        } else {
            badge = Fx.label(String.valueOf(number), "step-number");
        }
        Label t = Fx.label(title, "tx-description");
        if (done) {
            t.setStyle("-fx-text-fill: -pw-faint; -fx-strikethrough: true;");
        }
        VBox textBox = new VBox(2, t, Fx.label(text, "tx-meta"));
        HBox row = new HBox(badge, textBox);
        row.getStyleClass().add("step-row");
        if (!done) {
            row.setOnMouseClicked(event -> action.run());
            row.setStyle("-fx-cursor: hand;");
        }
        return row;
    }

    private boolean hasTarget() {
        for (SavingsTarget target : backend.savings.getTargets()) {
            if (target.active()) {
                return true;
            }
        }
        return false;
    }

    private static String attentionTone(BudgetView.Snapshot budget) {
        for (BudgetView.Line line : budget.lines()) {
            if ("bad".equals(line.tone())) {
                return "bad";
            }
        }
        return "warn";
    }

    private static String attentionNames(BudgetView.Snapshot budget) {
        StringBuilder text = new StringBuilder();
        for (BudgetView.Line line : budget.lines()) {
            if ("bad".equals(line.tone()) || "warn".equals(line.tone())) {
                if (text.length() > 0) {
                    text.append("  ·  ");
                }
                text.append(line.category().getName()).append(" — ").append(line.statusText());
            }
        }
        return text.toString();
    }
}
