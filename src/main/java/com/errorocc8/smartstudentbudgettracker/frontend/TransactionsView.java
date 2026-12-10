package com.errorocc8.smartstudentbudgettracker.frontend;

import java.time.LocalDate;
import java.time.YearMonth;

import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import com.errorocc8.smartstudentbudgettracker.model.Category;
import com.errorocc8.smartstudentbudgettracker.model.FinancialSummary;
import com.errorocc8.smartstudentbudgettracker.model.PaymentMethod;
import com.errorocc8.smartstudentbudgettracker.model.Transaction;
import com.errorocc8.smartstudentbudgettracker.model.TransactionRole;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;

/**
 * Transactions (account book): month picker, money-in/out filter and search
 * over a table-style list with edit/delete, plus the month's summary from
 * the backend. Add/edit forms use a date picker and plain category names;
 * the backend validates and stores every change.
 */
public class TransactionsView extends VBox {

    private static final int PAGE_SIZE = 12;

    private final AppLauncher.Backend backend;
    private final BudgetTrackerApp app;
    private final ComboBox<String> monthBox = new ComboBox<>();
    private YearMonth[] monthValues = new YearMonth[0];
    private final ToggleGroup typeGroup = new ToggleGroup();
    private final TextField searchField = new TextField();
    private final VBox listBody = new VBox(2);
    private final HBox summaryStrip = new HBox(20);
    private final Label pageInfo = new Label("");
    private final Label countLabel = new Label("");
    private int page = 1;
    private boolean refreshing;

    public TransactionsView(AppLauncher.Backend backend, BudgetTrackerApp app) {
        this.backend = backend;
        this.app = app;
        getStyleClass().add("page");

        Button add = Fx.primary("Add transaction", Icons.PLUS);
        add.setOnAction(event -> showAddDialog(app, backend));

        // Filters
        HBox segments = new HBox(segment("All", "ALL"), segment("Money in", "INCOME"),
                segment("Money out", "EXPENSE"));
        segments.getStyleClass().add("segmented");
        typeGroup.getToggles().get(0).setSelected(true);
        typeGroup.selectedToggleProperty().addListener((obs, old, val) -> {
            if (val == null) {
                old.setSelected(true); // keep one segment selected
                return;
            }
            page = 1;
            render();
        });
        searchField.setPromptText("Search transactions");
        HBox search = new HBox(Icons.icon(Icons.SEARCH, 16), searchField);
        search.getStyleClass().add("search-box");
        HBox.setHgrow(searchField, Priority.ALWAYS);
        HBox.setHgrow(search, Priority.ALWAYS);
        search.setMaxWidth(340);
        monthBox.setPrefWidth(190);
        monthBox.valueProperty().addListener((obs, old, val) -> {
            if (!refreshing) {
                page = 1;
                render();
            }
        });
        searchField.textProperty().addListener((obs, old, val) -> { page = 1; render(); });

        HBox toolbar = new HBox(12, monthBox, segments, Fx.grow(), search);
        toolbar.setAlignment(Pos.CENTER_LEFT);

        Button prev = Fx.secondary("Previous", null);
        prev.setOnAction(event -> { if (page > 1) { page--; render(); } });
        Button next = Fx.secondary("Next", null);
        next.setOnAction(event -> { page++; render(); });
        pageInfo.getStyleClass().add("text-muted");
        countLabel.getStyleClass().add("text-muted");
        HBox pager = new HBox(10, countLabel, Fx.grow(), prev, pageInfo, next);
        pager.setAlignment(Pos.CENTER_LEFT);

        VBox listCard = Fx.card(toolbar, listBody, pager);
        for (var node : segments.getChildren()) {
            ((ToggleButton) node).setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        }

        getChildren().addAll(Fx.pageHeader("Transactions",
                "Every ringgit in and out. Use the pencil to fix a mistake.", add), summaryStrip, listCard);
    }

    private ToggleButton segment(String text, String value) {
        ToggleButton button = new ToggleButton(text);
        button.setUserData(value);
        button.setToggleGroup(typeGroup);
        button.getStyleClass().setAll("segment");
        return button;
    }

    /** Rebuilds the month dropdown and renders the current page. */
    public void refresh() {
        refreshMonths();
        render();
    }

    private void refreshMonths() {
        refreshing = true;
        try {
            YearMonth selected = selectedMonth();
            YearMonth[] months = backend.accountBook.getAvailableMonths(YearMonth.now());
            if (months.length == 0) {
                months = new YearMonth[] { YearMonth.now() };
            }
            // Newest first (spec §6.6); default to the newest month.
            monthValues = Fx.newestFirst(months);
            String[] labels = new String[monthValues.length];
            for (int i = 0; i < monthValues.length; i++) {
                labels[i] = Fx.monthName(monthValues[i]);
            }
            monthBox.getItems().setAll(labels);
            int index = 0;
            for (int i = 0; i < monthValues.length; i++) {
                if (monthValues[i].equals(selected)) {
                    index = i;
                }
            }
            monthBox.getSelectionModel().select(index);
        } finally {
            refreshing = false;
        }
    }

    private YearMonth selectedMonth() {
        int index = monthBox.getSelectionModel().getSelectedIndex();
        return index < 0 || index >= monthValues.length ? null : monthValues[index];
    }

    private void render() {
        try {
            YearMonth month = selectedMonth();
            if (month == null) {
                month = YearMonth.now();
            }
            renderSummary(month);
            listBody.getChildren().clear();
            String typeFilter = typeGroup.getSelectedToggle() == null ? "ALL"
                    : String.valueOf(typeGroup.getSelectedToggle().getUserData());
            String search = searchField.getText() == null ? "" : searchField.getText().trim().toLowerCase();

            Transaction[] all = backend.transactions.getAll();
            Transaction[] filtered = new Transaction[all.length];
            int count = 0;
            for (int i = all.length - 1; i >= 0; i--) { // newest first
                Transaction tx = all[i];
                if (!YearMonth.from(tx.getDate()).equals(month)) {
                    continue;
                }
                if (!"ALL".equals(typeFilter) && !typeFilter.equals(tx.getType().name())) {
                    continue;
                }
                if (!search.isEmpty() && !tx.getDescription().toLowerCase().contains(search)
                        && !TxCards.categoryLabel(tx, backend).toLowerCase().contains(search)) {
                    continue;
                }
                filtered[count++] = tx;
            }

            int totalPages = Math.max(1, (count + PAGE_SIZE - 1) / PAGE_SIZE);
            page = Math.max(1, Math.min(page, totalPages));
            int start = (page - 1) * PAGE_SIZE;
            int end = Math.min(count, start + PAGE_SIZE);

            if (count == 0) {
                boolean filteredOut = !search.isEmpty() || !"ALL".equals(typeFilter);
                Button add = filteredOut ? null : Fx.primary("Add transaction", Icons.PLUS);
                if (add != null) {
                    add.setOnAction(event -> showAddDialog(app, backend));
                }
                listBody.getChildren().add(Fx.emptyState(Icons.LIST,
                        filteredOut ? "No matching transactions" : "Nothing recorded for " + Fx.monthName(month),
                        filteredOut ? "Try a different search or switch the filter back to All."
                                : "Add income you receive or something you bought, and it will appear here.",
                        add));
            } else {
                listBody.getChildren().add(TxCards.header(true));
                for (int i = start; i < end; i++) {
                    listBody.getChildren().add(TxCards.txRow(filtered[i], backend, actionsFor(filtered[i])));
                }
            }
            countLabel.setText(count == 0 ? "" : "Showing " + (start + 1) + "–" + end + " of " + count);
            pageInfo.setText("Page " + page + " of " + totalPages);
        } catch (Exception failure) {
            Fx.showError("The transaction list could not be loaded.", failure);
        }
    }

    private void renderSummary(YearMonth month) {
        FinancialSummary s = backend.summary.calculate(month, backend.transactions.getAll());
        boolean positive = s.netCashFlow().signum() >= 0;
        String m = Fx.monthName(month);
        VBox net = Fx.statCard(Icons.WALLET, positive ? "good" : "bad", "Net for the month",
                (positive ? "+" : "−") + Fx.myr(s.netCashFlow().abs()), "Money in minus spending after refunds");
        if (!positive) {
            net.getChildren().get(1).getStyleClass().add("text-bad");
        }
        summaryStrip.getChildren().setAll(
                Fx.statCard(Icons.ARROW_UP, "good", "Money in", Fx.myr(s.totalIncome()), null),
                Fx.statCard(Icons.ARROW_DOWN, "accent", "Money out", Fx.myr(s.grossExpenses()), null),
                Fx.statCard(Icons.CHECK, "warn", "Refunds received", Fx.myr(s.refundReceived()), null),
                net);
        for (var node : summaryStrip.getChildren()) {
            HBox.setHgrow(node, Priority.ALWAYS);
            ((VBox) node).setPrefWidth(10);
            ((VBox) node).setMaxWidth(Double.MAX_VALUE);
        }
    }

    private HBox actionsFor(Transaction tx) {
        HBox actions = new HBox(2);
        actions.setAlignment(Pos.CENTER_RIGHT);
        if (tx.getRole() == TransactionRole.STANDARD) {
            Button edit = Fx.iconButton(Icons.PENCIL, "Edit", false);
            edit.setOnAction(event -> showEditDialog(tx));
            Button delete = Fx.iconButton(Icons.TRASH, "Delete", true);
            delete.setOnAction(event -> delete(tx));
            actions.getChildren().addAll(edit, delete);
        }
        return actions;
    }

    private void delete(Transaction tx) {
        if (!Fx.confirm("Delete \"" + tx.getDescription() + "\" (" + Fx.myr(tx.getAmount()) + " on "
                + Fx.DAY.format(tx.getDate()) + ")? This cannot be undone.", "Delete transaction?")) {
            return;
        }
        try {
            backend.transactions.delete(tx.getId(), true);
            app.refreshAll();
        } catch (Exception failure) {
            Fx.showError("The transaction could not be deleted: " + failure.getMessage(), failure);
        }
    }

    // ------------------------------------------------------------------
    // Add / edit dialog (shared with the sidebar and Overview)
    // ------------------------------------------------------------------

    private static ComboBox<String> methodBox(PaymentMethod selected) {
        ComboBox<String> box = new ComboBox<>();
        box.getItems().add("Not specified");
        for (PaymentMethod method : PaymentMethod.values()) {
            box.getItems().add(Fx.pretty(method));
        }
        box.getSelectionModel().select(selected == null ? 0 : selected.ordinal() + 1);
        return box;
    }

    private static PaymentMethod selectedMethod(ComboBox<String> box) {
        int index = box.getSelectionModel().getSelectedIndex();
        return index <= 0 ? null : PaymentMethod.values()[index - 1];
    }

    /** Modal add form; the backend validates everything on save. */
    static void showAddDialog(BudgetTrackerApp app, AppLauncher.Backend backend) {
        DatePicker datePicker = new DatePicker(LocalDate.now());
        TextField descriptionField = new TextField();
        descriptionField.setPromptText("e.g. Chicken rice, Monthly allowance");
        TextField amountField = new TextField();
        amountField.setPromptText("0.00");

        ToggleGroup typeGroup = new ToggleGroup();
        ToggleButton expense = new ToggleButton("Money out");
        ToggleButton income = new ToggleButton("Money in");
        for (ToggleButton b : new ToggleButton[] { expense, income }) {
            b.setToggleGroup(typeGroup);
            b.getStyleClass().setAll("segment");
            b.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(b, Priority.ALWAYS);
        }
        expense.setSelected(true);
        HBox typeSwitch = new HBox(expense, income);
        typeSwitch.getStyleClass().add("segmented");

        ComboBox<String> categoryBox = new ComboBox<>();
        Category[][] shown = new Category[1][];
        Runnable repopulate = () -> {
            boolean isIncome = income.isSelected();
            shown[0] = isIncome ? backend.categoryStore.getIncomeCategories(true)
                    : backend.categoryStore.getExpenseCategories(true);
            categoryBox.getItems().clear();
            for (Category category : shown[0]) {
                categoryBox.getItems().add(category.getName());
            }
            if (!categoryBox.getItems().isEmpty()) {
                categoryBox.getSelectionModel().selectFirst();
            }
        };
        typeGroup.selectedToggleProperty().addListener((obs, old, val) -> {
            if (val == null) {
                old.setSelected(true);
            } else {
                repopulate.run();
            }
        });
        repopulate.run();
        ComboBox<String> methodBox = methodBox(null);

        javafx.scene.layout.GridPane pair = new javafx.scene.layout.GridPane();
        pair.setHgap(14);
        pair.add(Fx.field("Amount (RM)", amountField), 0, 0);
        pair.add(Fx.field("Date", datePicker), 1, 0);
        javafx.scene.layout.ColumnConstraints half = new javafx.scene.layout.ColumnConstraints();
        half.setPercentWidth(50);
        pair.getColumnConstraints().addAll(half, half);

        Fx.FormDialog dialog = Fx.form("Add transaction", "Add transaction")
                .add(typeSwitch)
                .add(Fx.field("What was it?", descriptionField))
                .add(pair)
                .add(Fx.field("Category", categoryBox))
                .add(Fx.field("Paid with (optional)", methodBox));

        if (!dialog.show()) {
            return;
        }
        try {
            int categoryIndex = categoryBox.getSelectionModel().getSelectedIndex();
            String categoryId = categoryIndex < 0 ? null : shown[0][categoryIndex].getId();
            if (datePicker.getValue() == null) {
                Fx.showError("Please pick a date.", null);
                return;
            }
            backend.transactions.add(
                    datePicker.getValue(),
                    descriptionField.getText() == null ? "" : descriptionField.getText().trim(),
                    Fx.parseAmount(amountField.getText() == null ? "" : amountField.getText()),
                    income.isSelected() ? TransactionType.INCOME : TransactionType.EXPENSE,
                    categoryId,
                    selectedMethod(methodBox),
                    null, LocalDate.now());
            app.refreshAll();
        } catch (NumberFormatException bad) {
            Fx.showError("Please enter the amount as a number, e.g. 12.50.", bad);
        } catch (Exception failure) {
            Fx.showError("The transaction was not saved: " + failure.getMessage(), failure);
        }
    }

    /** Edit-in-place: prefilled form; the ID stays stable after editing. */
    private void showEditDialog(Transaction existing) {
        DatePicker datePicker = new DatePicker(existing.getDate());
        TextField descriptionField = new TextField(existing.getDescription());
        TextField amountField = new TextField(existing.getAmount().toPlainString());
        ComboBox<String> categoryBox = new ComboBox<>();
        ComboBox<String> methodBox = methodBox(existing.getPaymentMethod());

        boolean income = existing.getType() == TransactionType.INCOME;
        Category[] list = income
                ? backend.categoryStore.getIncomeCategories(false)
                : backend.categoryStore.getExpenseCategories(false);
        int selectIndex = 0;
        for (int i = 0; i < list.length; i++) {
            categoryBox.getItems().add(list[i].getName());
            if (list[i].getId().equals(existing.getCategoryId())) {
                selectIndex = i;
            }
        }
        if (!categoryBox.getItems().isEmpty()) {
            categoryBox.getSelectionModel().select(selectIndex);
        }

        Fx.FormDialog dialog = Fx.form("Edit transaction", "Save changes")
                .addNote(income ? "Money in" : "Money out")
                .add(Fx.field("What was it?", descriptionField))
                .add(Fx.field("Amount (RM)", amountField))
                .add(Fx.field("Date", datePicker))
                .add(Fx.field("Category", categoryBox))
                .add(Fx.field("Paid with (optional)", methodBox));

        if (!dialog.show()) {
            return;
        }
        try {
            int categoryIndex = categoryBox.getSelectionModel().getSelectedIndex();
            backend.transactions.edit(
                    existing.getId(),
                    datePicker.getValue(),
                    descriptionField.getText().trim(),
                    Fx.parseAmount(amountField.getText()),
                    existing.getType(),
                    categoryIndex < 0 ? existing.getCategoryId() : list[categoryIndex].getId(),
                    selectedMethod(methodBox),
                    existing.getNotes(), LocalDate.now());
            app.refreshAll();
        } catch (NumberFormatException bad) {
            Fx.showError("Please enter the amount as a number, e.g. 12.50.", bad);
        } catch (Exception failure) {
            Fx.showError("The transaction was not updated: " + failure.getMessage(), failure);
        }
    }
}
