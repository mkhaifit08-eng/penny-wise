package com.errorocc8.smartstudentbudgettracker.frontend;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import com.errorocc8.smartstudentbudgettracker.model.AdjustmentBucket;
import com.errorocc8.smartstudentbudgettracker.model.DebtAccount;
import com.errorocc8.smartstudentbudgettracker.model.DebtAccountStatus;
import com.errorocc8.smartstudentbudgettracker.model.DebtCategory;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTarget;

/**
 * Savings &amp; Debt: savings totals, goal progress cards, debt accounts and
 * the balance-correction (adjustment) log. All balances, achievement
 * percentages and remaining amounts come from the backend services.
 */
public class SavingsDebtView extends VBox {

    private final AppLauncher.Backend backend;
    private final BudgetTrackerApp app;

    public SavingsDebtView(AppLauncher.Backend backend, BudgetTrackerApp app) {
        this.backend = backend;
        this.app = app;
        getStyleClass().add("page");
    }

    /** Reloads savings progress, debt accounts and adjustments from the backend. */
    public void refresh() {
        try {
            Button newTarget = Fx.primary("New savings goal", Icons.PLUS);
            newTarget.setOnAction(event -> showNewTargetDialog());
            Button newDebt = Fx.secondary("Add debt", null);
            newDebt.setOnAction(event -> showNewDebtDialog());
            Button adjust = Fx.secondary("Correct a balance", null);
            adjust.setOnAction(event -> showAdjustDialog(backend, app));

            getChildren().setAll(Fx.pageHeader("Savings & debt",
                    "What you've set aside, what you owe, and corrections to your balances.",
                    adjust, newDebt, newTarget));

            VBox total = Fx.statCard(Icons.JAR, "good", "Total savings",
                    Fx.myr(backend.savings.getTotalActualSavings()), "Everything you've saved so far");
            VBox emergency = Fx.statCard(Icons.SHIELD, "accent", "Emergency fund",
                    Fx.myr(backend.savings.getEmergencyBalance()), "For unexpected costs");
            VBox other = Fx.statCard(Icons.WALLET, "warn", "Not yet assigned",
                    Fx.myr(backend.savings.getUnallocatedBalance()), "Savings not linked to a goal");
            HBox stats = new HBox(20, total, emergency, other);
            for (var node : stats.getChildren()) {
                HBox.setHgrow(node, Priority.ALWAYS);
                ((VBox) node).setMaxWidth(Double.MAX_VALUE);
                ((VBox) node).setPrefWidth(10);
            }

            VBox goals = buildGoals();
            VBox debts = buildDebts();
            HBox.setHgrow(goals, Priority.ALWAYS);
            HBox.setHgrow(debts, Priority.ALWAYS);
            goals.setPrefWidth(10);
            debts.setPrefWidth(10);
            HBox columns = new HBox(20, goals, debts);

            getChildren().addAll(stats, columns, buildAdjustments());
        } catch (Exception failure) {
            Fx.showError("Savings and debt data could not be loaded.", failure);
        }
    }

    // ------------------------------------------------------------------
    // Savings goals
    // ------------------------------------------------------------------

    private VBox buildGoals() {
        VBox card = Fx.card(Fx.cardHeader("Savings goals", "Progress toward the things you're saving for.", null));
        int shown = 0;
        for (SavingsTarget target : backend.savings.getTargets()) {
            if (!target.active()) {
                continue;
            }
            BigDecimal balance = backend.savings.getTargetBalance(target.id());
            BigDecimal percent = backend.savings.getTargetAchievementPercent(target.id());
            BigDecimal remaining = backend.savings.getTargetRemaining(target.id());

            Label name = Fx.label(target.name(), "tx-description");
            Label pct = Fx.pill(percent.setScale(0, RoundingMode.HALF_UP) + "%",
                    percent.compareTo(new BigDecimal("100")) >= 0 ? "good" : "accent");
            HBox top = new HBox(12, Fx.categoryTile(target.name()), name, Fx.grow(), pct);
            top.setAlignment(Pos.CENTER_LEFT);
            Label amounts = Fx.label(Fx.myr(balance) + " of " + Fx.myr(target.targetAmount()), "tx-meta");
            Label left = Fx.label(remaining.signum() <= 0 ? "Goal reached!" : Fx.myr(remaining) + " to go",
                    "tx-meta");
            HBox bottom = new HBox(amounts, Fx.grow(), left);
            VBox goal = new VBox(10, top, Fx.progress(percent.doubleValue() / 100.0, "good"), bottom);
            goal.getStyleClass().add("tx-row");
            goal.setStyle("-fx-padding: 12;");
            if (shown > 0) {
                card.getChildren().add(Fx.divider());
            }
            card.getChildren().add(goal);
            shown++;
        }
        if (shown == 0) {
            Button create = Fx.primary("Create a goal", Icons.PLUS);
            create.setOnAction(event -> showNewTargetDialog());
            card.getChildren().add(Fx.emptyState(Icons.JAR, "No savings goals yet",
                    "Pick something you want — a laptop, a trip, a safety cushion — and track how close you are.",
                    create));
        }
        return card;
    }

    private void showNewTargetDialog() {
        TextField name = new TextField();
        name.setPromptText("e.g. New laptop");
        TextField amount = new TextField();
        amount.setPromptText("0.00");
        if (!Fx.form("New savings goal", "Create goal")
                .add(Fx.field("What are you saving for?", name))
                .add(Fx.field("Goal amount (RM)", amount))
                .show()) {
            return;
        }
        try {
            backend.savings.createTarget(name.getText().trim(), Fx.parseAmount(amount.getText()));
            app.refreshAll();
        } catch (NumberFormatException bad) {
            Fx.showError("Please enter the goal amount as a number, e.g. 1500.00.", bad);
        } catch (Exception failure) {
            Fx.showError("The savings goal could not be created: " + failure.getMessage(), failure);
        }
    }

    // ------------------------------------------------------------------
    // Debt
    // ------------------------------------------------------------------

    private VBox buildDebts() {
        VBox card = Fx.card(Fx.cardHeader("Debts", "Loans and money you owe, with what's still outstanding.", null));
        DebtAccount[] accounts = backend.debtAccounts.getAll();
        if (accounts.length == 0) {
            Button add = Fx.secondary("Add a debt", Icons.PLUS);
            add.setOnAction(event -> showNewDebtDialog());
            card.getChildren().add(Fx.emptyState(Icons.CARD, "No debts recorded",
                    "If you have a study loan, credit card or pay-later plan, add it here to keep an eye on it.",
                    add));
            return card;
        }
        for (DebtAccount account : accounts) {
            Label name = Fx.label(account.accountName(), "tx-description");
            Label category = Fx.label(Fx.pretty(account.category()), "tx-meta");
            VBox text = new VBox(2, name, category);
            Label status = Fx.pill(Fx.pretty(account.status()),
                    account.status() == DebtAccountStatus.OPEN ? "warn" : "neutral");
            VBox amount = new VBox(2, Fx.label(Fx.myr(account.currentOutstanding()), "amount-out"),
                    Fx.label("outstanding", "text-faint"));
            amount.setAlignment(Pos.CENTER_RIGHT);
            Button update = Fx.iconButton(Icons.PENCIL, "Update outstanding amount", false);
            update.setOnAction(event -> showUpdateOutstandingDialog(account));
            HBox row = new HBox(12, Fx.iconTile(Icons.CARD, "warn"), text, Fx.grow(), status, amount, update);
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("tx-row");
            card.getChildren().add(row);
        }
        return card;
    }

    private void showNewDebtDialog() {
        ComboBox<String> categoryBox = new ComboBox<>();
        for (DebtCategory category : DebtCategory.values()) {
            categoryBox.getItems().add(Fx.pretty(category));
        }
        categoryBox.getSelectionModel().selectFirst();
        TextField name = new TextField();
        name.setPromptText("e.g. PTPTN study loan");
        TextField outstanding = new TextField();
        outstanding.setPromptText("0.00");

        if (!Fx.form("Add a debt", "Add debt")
                .add(Fx.field("Type of debt", categoryBox))
                .add(Fx.field("Name", name))
                .add(Fx.field("Amount still owed (RM)", outstanding))
                .show()) {
            return;
        }
        try {
            backend.debtAccounts.create(
                    DebtCategory.values()[categoryBox.getSelectionModel().getSelectedIndex()],
                    name.getText().trim(), null,
                    Fx.parseAmount(outstanding.getText()), "initial entry",
                    LocalDate.now());
            app.refreshAll();
        } catch (NumberFormatException bad) {
            Fx.showError("Please enter the amount as a number, e.g. 4800.00.", bad);
        } catch (Exception failure) {
            Fx.showError("The debt could not be added: " + failure.getMessage(), failure);
        }
    }

    private void showUpdateOutstandingDialog(DebtAccount account) {
        TextField amount = new TextField(account.currentOutstanding().toPlainString());
        TextField context = new TextField();
        context.setPromptText("e.g. checked against my latest statement");
        if (!Fx.form("Update " + account.accountName(), "Update")
                .add(Fx.field("Amount still owed (RM)", amount))
                .add(Fx.field("Where does this number come from?", context))
                .show()) {
            return;
        }
        try {
            if (!Fx.confirm("Set the outstanding amount for " + account.accountName()
                    + " to RM " + amount.getText().trim() + "?", "Update debt?")) {
                return;
            }
            backend.debtAccounts.updateOutstanding(account.id(),
                    Fx.parseAmount(amount.getText()), context.getText().trim(), true,
                    LocalDate.now());
            app.refreshAll();
        } catch (NumberFormatException bad) {
            Fx.showError("Please enter the amount as a number, e.g. 4500.00.", bad);
        } catch (Exception failure) {
            Fx.showError("The outstanding amount was not updated: " + failure.getMessage(), failure);
        }
    }

    // ------------------------------------------------------------------
    // Adjustments
    // ------------------------------------------------------------------

    private VBox buildAdjustments() {
        VBox card = Fx.card(Fx.cardHeader("Balance corrections",
                "A record of every time a balance was corrected to match reality. History is never rewritten.",
                null));
        var adjustments = backend.adjustments.getAll();
        if (adjustments.length == 0) {
            card.getChildren().add(Fx.label("No corrections yet. Use \"Correct a balance\" if your cash or "
                    + "savings in the app don't match what you really have.", "text-muted"));
            return card;
        }
        for (int i = adjustments.length - 1; i >= 0; i--) {
            var adjustment = adjustments[i];
            HBox row = new HBox(12, Fx.label(Fx.DAY.format(adjustment.date()), "tx-meta"),
                    Fx.label(adjustment.reason(), "tx-description"));
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("tx-row");
            card.getChildren().add(row);
        }
        return card;
    }

    /** Financial Adjustment form: cash or savings buckets, backend-validated. */
    static void showAdjustDialog(AppLauncher.Backend backend, BudgetTrackerApp app) {
        ComboBox<String> bucketBox = new ComboBox<>();
        bucketBox.getItems().addAll("Available balance (spending money)", "Savings (not yet assigned)");
        bucketBox.getSelectionModel().selectFirst();
        TextField amount = new TextField();
        amount.setPromptText("e.g. 50.00 or -20.00");
        TextField reason = new TextField();
        reason.setPromptText("e.g. Counted my cash");

        if (!Fx.form("Correct a balance", "Review correction")
                .addNote("Use this when the app's number doesn't match reality. It's recorded with "
                        + "today's date; past transactions are not changed.")
                .add(Fx.field("Which balance?", bucketBox))
                .add(Fx.field("Change by (RM)", amount, "Positive adds money, negative (e.g. -20.00) removes it."))
                .add(Fx.field("Reason", reason))
                .show()) {
            return;
        }
        try {
            BigDecimal delta = new BigDecimal(amount.getText().trim().replace(",", ""));
            boolean available = bucketBox.getSelectionModel().getSelectedIndex() == 0;
            boolean confirmed = Fx.warn((delta.signum() >= 0 ? "Add " : "Remove ")
                    + Fx.myr(delta.abs()) + (delta.signum() >= 0 ? " to " : " from ")
                    + (available ? "your available balance" : "your unassigned savings")
                    + "?", "Confirm correction");
            if (!confirmed) {
                return;
            }
            if (available) {
                backend.adjustments.adjustAvailable(delta, reason.getText().trim(),
                        null, LocalDate.now(), backend.transactions.getAll(), true);
            } else {
                backend.adjustments.adjustSavings(
                        new com.errorocc8.smartstudentbudgettracker.model.AdjustmentEntry[] {
                                new com.errorocc8.smartstudentbudgettracker.model.AdjustmentEntry(
                                        AdjustmentBucket.UNALLOCATED_SAVINGS, null, delta) },
                        reason.getText().trim(), null, LocalDate.now(), true);
            }
            app.refreshAll();
        } catch (NumberFormatException bad) {
            Fx.showError("Please enter the change as a number, e.g. 50.00 or -20.00.", bad);
        } catch (Exception failure) {
            Fx.showError("The correction was not applied: " + failure.getMessage(), failure);
        }
    }
}
