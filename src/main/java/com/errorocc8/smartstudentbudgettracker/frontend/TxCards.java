package com.errorocc8.smartstudentbudgettracker.frontend;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import com.errorocc8.smartstudentbudgettracker.model.Transaction;
import com.errorocc8.smartstudentbudgettracker.model.TransactionRole;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;

/**
 * Transaction row factory shared by the Overview (recent list) and the
 * Transactions screen: category tile, description, category pill, date and
 * a signed amount (green for money in). Columns line up with
 * {@link #header(boolean)}.
 */
public final class TxCards {

    static final double CATEGORY_WIDTH = 190;
    static final double DATE_WIDTH = 110;
    static final double AMOUNT_WIDTH = 130;
    static final double ACTIONS_WIDTH = 76;

    private TxCards() {
    }

    /** Column header matching {@link #txRow}. */
    public static HBox header(boolean withActions) {
        Label what = new Label("TRANSACTION");
        HBox.setHgrow(what, Priority.ALWAYS);
        what.setMaxWidth(Double.MAX_VALUE);
        HBox row = new HBox(14, what, fixed(new Label("CATEGORY"), CATEGORY_WIDTH, Pos.CENTER_LEFT),
                fixed(new Label("DATE"), DATE_WIDTH, Pos.CENTER_LEFT),
                fixed(new Label("AMOUNT"), AMOUNT_WIDTH, Pos.CENTER_RIGHT));
        if (withActions) {
            row.getChildren().add(fixed(new Label(""), ACTIONS_WIDTH, Pos.CENTER_RIGHT));
        }
        row.getStyleClass().add("list-header");
        return row;
    }

    /** Builds one transaction row; {@code actions} may be null. */
    public static HBox txRow(Transaction tx, AppLauncher.Backend backend, Node actions) {
        String categoryName = categoryLabel(tx, backend);
        boolean moneyIn = tx.getType() == TransactionType.INCOME;

        Label description = new Label(tx.getDescription());
        description.getStyleClass().add("tx-description");
        String sub = tx.getPaymentMethod() == null ? (moneyIn ? "Money in" : "Money out")
                : Fx.pretty(tx.getPaymentMethod());
        if (tx.getRole() != null && tx.getRole() != TransactionRole.STANDARD) {
            sub = Fx.pretty(tx.getRole()) + " · " + sub;
        }
        Label meta = new Label(sub);
        meta.getStyleClass().add("tx-meta");
        VBox text = new VBox(2, description, meta);
        text.setMinWidth(0);

        HBox who = new HBox(12, Fx.categoryTile(categoryName.isEmpty() ? tx.getDescription() : categoryName), text);
        who.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(who, Priority.ALWAYS);
        who.setMaxWidth(Double.MAX_VALUE);

        Label pill = Fx.pill(categoryName.isEmpty() ? "Uncategorised" : categoryName,
                moneyIn ? "good" : "neutral");
        Label date = new Label(Fx.DAY.format(tx.getDate()));
        date.getStyleClass().add("tx-meta");

        Label amount = new Label((moneyIn ? "+" : "−") + Fx.myr(tx.getAmount()));
        amount.getStyleClass().add(moneyIn ? "amount-in" : "amount-out");

        HBox row = new HBox(14, who,
                fixed(pill, CATEGORY_WIDTH, Pos.CENTER_LEFT),
                fixed(date, DATE_WIDTH, Pos.CENTER_LEFT),
                fixed(amount, AMOUNT_WIDTH, Pos.CENTER_RIGHT));
        if (actions != null) {
            row.getChildren().add(fixed(actions, ACTIONS_WIDTH, Pos.CENTER_RIGHT));
        }
        row.getStyleClass().add("tx-row");
        return row;
    }

    /** Compact row (no category/date columns) for narrow cards. */
    public static HBox compactRow(Transaction tx, AppLauncher.Backend backend) {
        String categoryName = categoryLabel(tx, backend);
        boolean moneyIn = tx.getType() == TransactionType.INCOME;
        Label description = new Label(tx.getDescription());
        description.getStyleClass().add("tx-description");
        Label meta = new Label((categoryName.isEmpty() ? "" : categoryName + " · ")
                + Fx.DAY.format(tx.getDate()));
        meta.getStyleClass().add("tx-meta");
        VBox text = new VBox(2, description, meta);
        HBox.setHgrow(text, Priority.ALWAYS);
        Label amount = new Label((moneyIn ? "+" : "−") + Fx.myr(tx.getAmount()));
        amount.getStyleClass().add(moneyIn ? "amount-in" : "amount-out");
        amount.setMinWidth(Region.USE_PREF_SIZE);
        HBox row = new HBox(12, Fx.categoryTile(categoryName.isEmpty() ? tx.getDescription() : categoryName),
                text, amount);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("tx-row");
        return row;
    }

    private static HBox fixed(Node node, double width, Pos alignment) {
        HBox box = new HBox(node);
        box.setAlignment(alignment);
        box.setMinWidth(width);
        box.setPrefWidth(width);
        box.setMaxWidth(width);
        return box;
    }

    static String categoryLabel(Transaction tx, AppLauncher.Backend backend) {
        try {
            var category = backend.categoryStore.findById(tx.getCategoryId());
            return category == null ? "" : category.getName();
        } catch (RuntimeException unavailable) {
            return "";
        }
    }
}
