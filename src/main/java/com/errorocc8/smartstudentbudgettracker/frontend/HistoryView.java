package com.errorocc8.smartstudentbudgettracker.frontend;

import java.time.YearMonth;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import com.errorocc8.smartstudentbudgettracker.model.FinancialSummary;

/**
 * Monthly history: each recorded month's money in, money out, refunds and
 * net result side by side, newest first. Every figure comes from the
 * backend FinancialSummaryService.
 */
public class HistoryView extends VBox {

    private static final int MONTHS_SHOWN = 12;

    private final AppLauncher.Backend backend;
    private final BudgetTrackerApp app;

    public HistoryView(AppLauncher.Backend backend, BudgetTrackerApp app) {
        this.backend = backend;
        this.app = app;
        getStyleClass().add("page");
    }

    public void refresh() {
        try {
            getChildren().setAll(Fx.pageHeader("Monthly history",
                    "How each month went, side by side. Newest month first."));
            YearMonth[] months = Fx.newestFirst(backend.accountBook.getAvailableMonths(YearMonth.now()));
            var transactions = backend.transactions.getAll();
            if (months.length == 0 || transactions.length == 0) {
                getChildren().add(Fx.card(Fx.emptyState(Icons.CLOCK, "No history yet",
                        "Once you've recorded transactions, each month's totals will appear here.", null)));
                return;
            }

            FinancialSummary[] summaries = new FinancialSummary[Math.min(MONTHS_SHOWN, months.length)];
            for (int i = 0; i < summaries.length; i++) {
                summaries[i] = backend.summary.calculate(months[i], transactions);
            }
            // Largest single in/out figure, used only to scale the bars.
            double scale = 0;
            for (FinancialSummary s : summaries) {
                scale = Math.max(scale, Math.max(s.totalIncome().doubleValue(), s.grossExpenses().doubleValue()));
            }

            VBox rows = new VBox(2, header());
            for (FinancialSummary s : summaries) {
                rows.getChildren().add(monthRow(s, scale));
            }
            getChildren().add(Fx.card(Fx.cardHeader("Month by month",
                    "Green bar = money in, dark bar = money out.", null), rows));
        } catch (Exception failure) {
            Fx.showError("History could not be loaded.", failure);
        }
    }

    private HBox header() {
        Label month = new Label("MONTH");
        month.setPrefWidth(170);
        Label bars = new Label("IN VS OUT");
        HBox.setHgrow(bars, Priority.ALWAYS);
        bars.setMaxWidth(Double.MAX_VALUE);
        HBox row = new HBox(16, month, bars, col("MONEY IN"), col("MONEY OUT"), col("REFUNDS"), col("NET"));
        row.getStyleClass().add("list-header");
        return row;
    }

    private static Label col(String text) {
        Label label = new Label(text);
        label.setPrefWidth(120);
        label.setAlignment(Pos.CENTER_RIGHT);
        return label;
    }

    private HBox monthRow(FinancialSummary s, double scale) {
        Label month = Fx.label(Fx.monthName(s.period()), "tx-description");
        month.setPrefWidth(170);
        month.setMinWidth(150);

        VBox bars = new VBox(5,
                Fx.progress(scale <= 0 ? 0 : s.totalIncome().doubleValue() / scale, "good"),
                Fx.progress(scale <= 0 ? 0 : s.grossExpenses().doubleValue() / scale, null));
        bars.getChildren().get(1).getStyleClass().add("progress-dark");
        bars.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(bars, Priority.ALWAYS);
        bars.setMinWidth(160);

        boolean positive = s.netCashFlow().signum() >= 0;
        HBox row = new HBox(16, month, bars,
                value(Fx.myr(s.totalIncome()), "amount-in"),
                value(Fx.myr(s.grossExpenses()), "amount-out"),
                value(Fx.myr(s.refundReceived()), "tx-meta"),
                value((positive ? "+" : "−") + Fx.myr(s.netCashFlow().abs()),
                        positive ? "amount-in" : "text-bad"));
        row.getStyleClass().add("tx-row");
        row.setStyle("-fx-padding: 14 12 14 12;");
        return row;
    }

    private static Node value(String text, String style) {
        Label label = Fx.label(text, style);
        if ("text-bad".equals(style)) {
            label.getStyleClass().add("tx-description");
        }
        HBox box = new HBox(label);
        box.setAlignment(Pos.CENTER_RIGHT);
        box.setPrefWidth(120);
        box.setMinWidth(110);
        return box;
    }
}
