package com.errorocc8.smartstudentbudgettracker.frontend;

import java.math.BigDecimal;

import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

/**
 * JavaFX application shell for Penny Wise: a resizable desktop window with
 * a left sidebar (grouped navigation + always-visible "Add transaction")
 * and a scrollable content area that swaps between the feature screens.
 *
 * <p>Backend wiring lives in {@link AppLauncher}; every screen consumes
 * ready backend services and performs no financial logic itself.</p>
 */
public class BudgetTrackerApp extends Application {

    private static final int WIDTH = 1280;
    private static final int HEIGHT = 820;

    AppLauncher.Backend backend;
    private AppLauncher.BootResult bootState;
    private Stage stage;
    private HomeView homeView;
    private TransactionsView transactionsView;
    private BudgetView budgetView;
    private SavingsDebtView savingsDebtView;
    private HistoryView historyView;
    private AdvisorView advisorView;
    private AppearanceView appearanceView;
    private Runnable modeToggleSync;
    private BorderPane root;
    private final ScrollPane content = new ScrollPane();
    private Button[] navButtons;

    @Override
    public void init() throws Exception {
        // Backend boot happens off the FX thread; detects first-time setup.
        bootState = AppLauncher.prepare();
        backend = bootState.backend;
    }

    @Override
    public void start(Stage stage) {
        this.stage = stage;
        root = new BorderPane();

        Scene scene = new Scene(root, WIDTH, HEIGHT);
        var stylesheet = getClass().getResource(Fx.STYLESHEET);
        if (stylesheet != null) {
            scene.getStylesheets().add(stylesheet.toExternalForm());
        }
        Appearance.load();
        Appearance.attachMain(root);
        setWindowIcon(stage, scene);
        stage.setTitle("Penny Wise — Smart Student Budget Tracker");
        stage.setMinWidth(1080);
        stage.setMinHeight(700);
        stage.setScene(scene);
        stage.show();

        if (bootState.setupPending) {
            showOnboarding();
        } else {
            buildMainViews();
        }
    }

    /** Renders the logo mark once to use as the window/taskbar icon. */
    private void setWindowIcon(Stage stage, Scene scene) {
        try {
            javafx.scene.Node mark = Icons.logo(64);
            javafx.scene.layout.StackPane holder = new javafx.scene.layout.StackPane(mark);
            holder.setStyle("-fx-background-color: transparent;");
            Scene iconScene = new Scene(holder, javafx.scene.paint.Color.TRANSPARENT);
            iconScene.getStylesheets().setAll(scene.getStylesheets());
            Appearance.apply(holder);
            javafx.scene.SnapshotParameters params = new javafx.scene.SnapshotParameters();
            params.setFill(javafx.scene.paint.Color.TRANSPARENT);
            stage.getIcons().setAll(holder.snapshot(params, null));
        } catch (RuntimeException iconFailure) {
            System.err.println("[UI] Window icon not set: " + iconFailure.getMessage());
        }
    }

    // ------------------------------------------------------------------
    // First-run onboarding
    // ------------------------------------------------------------------

    /** Two-panel welcome shown only on first launch (no opening balance yet). */
    private void showOnboarding() {
        TextField available = new TextField();
        available.setPromptText("0.00");
        TextField emergency = new TextField();
        emergency.setPromptText("0.00");
        TextField unallocated = new TextField();
        unallocated.setPromptText("0.00");
        TextField customName = new TextField();
        customName.setPromptText("e.g. New laptop (optional)");
        TextField customGoal = new TextField();
        customGoal.setPromptText("0.00");
        TextField customAllocation = new TextField();
        customAllocation.setPromptText("0.00");

        Button begin = Fx.primary("Start using Penny Wise", Icons.CHECK);
        begin.setMaxWidth(Double.MAX_VALUE);
        begin.setDefaultButton(true);
        begin.setOnAction(event -> {
            try {
                BigDecimal ab = amountOrZero(available);
                BigDecimal es = amountOrZero(emergency);
                BigDecimal us = amountOrZero(unallocated);
                BigDecimal cg = amountOrZero(customGoal);
                BigDecimal ca = amountOrZero(customAllocation);
                String name = customName.getText() == null ? "" : customName.getText().trim();
                if (cg.signum() > 0 && name.isEmpty()) {
                    Fx.showError("Give your savings goal a name, or leave its goal amount empty.", null);
                    return;
                }
                if (cg.signum() == 0 && ca.signum() > 0) {
                    Fx.showError("Money already saved for a goal needs a named goal with a goal amount above 0.", null);
                    return;
                }
                if (ca.compareTo(cg) > 0) {
                    Fx.showError("The amount already saved cannot be more than the goal amount.", null);
                    return;
                }
                backend = AppLauncher.finishSetup(bootState, ab, es, us, name, cg, ca);
                buildMainViews();
            } catch (NumberFormatException bad) {
                Fx.showError("Please enter amounts like 250.00 (numbers only, no negative values).", bad);
            } catch (Exception failure) {
                Fx.showError("Setup could not be saved: " + failure.getMessage(), failure);
            }
        });

        // Left: friendly explanation of what the app does.
        StackPane mark = new StackPane(Icons.logo(46));
        mark.setStyle("-fx-background-color: white; -fx-background-radius: 18;");
        mark.setMinSize(64, 64);
        mark.setMaxSize(64, 64);
        Label welcome = Fx.label("Welcome to Penny Wise", "text-heading");
        welcome.setWrapText(true);
        Label pitch = Fx.label("Let's set your starting point. It takes about a minute, "
                + "and you can change things later with an adjustment.", "page-subtitle");
        pitch.setWrapText(true);
        pitch.setStyle("-fx-text-fill: rgba(255,255,255,0.85);");
        VBox art = new VBox(mark, welcome, pitch,
                onboardPoint("1", "Track", "Record your income and spending."),
                onboardPoint("2", "Plan", "Set monthly budgets per category and see what's left."),
                onboardPoint("3", "Save", "Save toward goals and ask the Advisor for guidance."));
        art.getStyleClass().add("onboard-art");
        art.setPrefWidth(400);
        art.setMinWidth(360);

        // Right: the setup form.
        GridPane savingsGrid = new GridPane();
        savingsGrid.setHgap(14);
        savingsGrid.setVgap(14);
        savingsGrid.add(Fx.field("Emergency savings (RM)", emergency), 0, 0);
        savingsGrid.add(Fx.field("Other savings (RM)", unallocated), 1, 0);
        savingsGrid.add(Fx.field("Goal amount (RM)", customGoal), 0, 1);
        savingsGrid.add(Fx.field("Already saved for it (RM)", customAllocation), 1, 1);
        javafx.scene.layout.ColumnConstraints half = new javafx.scene.layout.ColumnConstraints();
        half.setPercentWidth(50);
        savingsGrid.getColumnConstraints().addAll(half, half);

        VBox form = new VBox(16,
                Fx.label("Your starting point", "card-title"),
                Fx.field("Money you can spend right now (RM)", available,
                        "Cash + bank balance today. Saved as your opening balance, not as income."),
                Fx.divider(),
                Fx.label("Savings you already have", "field-label"),
                Fx.field("Savings goal name", customName),
                savingsGrid,
                Fx.label("Leave anything you don't have as empty or 0.", "text-faint"),
                begin);
        form.getStyleClass().add("card");
        form.setPadding(new Insets(28));
        form.setPrefWidth(500);

        HBox panels = new HBox(24, art, form);
        panels.setAlignment(Pos.CENTER);
        panels.setMaxWidth(980);
        panels.setMaxHeight(javafx.scene.layout.Region.USE_PREF_SIZE);
        StackPane centre = new StackPane(panels);
        centre.setPadding(new Insets(40));
        centre.getStyleClass().add("onboard-bg");
        root.setLeft(null);
        root.setCenter(centre);
    }

    private static BigDecimal amountOrZero(TextField field) {
        String text = field.getText();
        return text == null || text.isBlank() ? BigDecimal.ZERO.setScale(2) : Fx.parseAmount(text);
    }

    private HBox onboardPoint(String number, String title, String text) {
        Label n = new Label(number);
        n.setStyle("-fx-background-color: rgba(255,255,255,0.18); -fx-background-radius: 999;"
                + "-fx-min-width: 30; -fx-min-height: 30; -fx-alignment: center; -fx-font-weight: bold;");
        Label t = Fx.label(title, "card-title");
        Label d = new Label(text);
        d.setWrapText(true);
        d.setStyle("-fx-opacity: 0.85;");
        VBox col = new VBox(2, t, d);
        HBox row = new HBox(12, n, col);
        row.setAlignment(Pos.TOP_LEFT);
        VBox.setMargin(row, new Insets(6, 0, 0, 0));
        return row;
    }

    // ------------------------------------------------------------------
    // Main shell
    // ------------------------------------------------------------------

    /** Constructs the main views once the backend is fully ready. */
    private void buildMainViews() {
        homeView = new HomeView(backend, this);
        transactionsView = new TransactionsView(backend, this);
        budgetView = new BudgetView(backend, this);
        savingsDebtView = new SavingsDebtView(backend, this);
        historyView = new HistoryView(backend, this);
        advisorView = new AdvisorView(backend, this);
        appearanceView = new AppearanceView(this);

        content.setFitToWidth(true);
        content.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        root.setLeft(buildSidebar());
        root.setCenter(content);
        showHome();

        if (backend.startupWarning != null) {
            Fx.showError("Some saved data could not be loaded and was skipped:\n\n"
                    + backend.startupWarning
                    + "\n\nAffected functions may be limited. Other features continue to work.",
                    null);
        }
    }

    @Override
    public void stop() {
        if (backend == null) {
            return;
        }
        saveBudgetPlan(false);
        try {
            backend.f3Lifecycle.shutdown();
        } catch (RuntimeException shutdownFailure) {
            System.err.println("[EXIT] Feature 3 shutdown warning: " + shutdownFailure.getMessage());
        }
    }

    private VBox buildSidebar() {
        HBox wordmark = new HBox(0, Fx.label("Penny", "brand-name"), Fx.label("Wise", "brand-name-accent"));
        VBox name = new VBox(0, wordmark, Fx.label("Student budget buddy", "brand-tag"));
        Button modeToggle = new Button();
        modeToggle.getStyleClass().setAll("mode-toggle");
        modeToggle.setTooltip(new javafx.scene.control.Tooltip("Switch light / dark mode"));
        Runnable syncToggle = () -> modeToggle.setGraphic(
                Icons.icon(Appearance.isDark() ? Icons.SUN : Icons.MOON, 16));
        syncToggle.run();
        modeToggle.setOnAction(event -> {
            Appearance.set(!Appearance.isDark(), Appearance.accent());
            appearanceChanged();
            if (appearanceView != null && content.getContent() == appearanceView) {
                appearanceView.refresh();
            }
        });
        HBox brand = new HBox(Icons.logo(42), name);
        brand.getStyleClass().add("brand");
        this.modeToggleSync = syncToggle;

        navButtons = new Button[] {
                navButton("Overview", Icons.HOME, "home"),
                navButton("Transactions", Icons.LIST, "transactions"),
                navButton("Budget", Icons.PIE, "budget"),
                navButton("Savings & debt", Icons.JAR, "savings"),
                navButton("Advisor", Icons.SPARKLE, "advisor"),
                navButton("Monthly history", Icons.CLOCK, "history"),
                navButton("Appearance", Icons.PALETTE, "appearance")
        };
        navButtons[0].setOnAction(event -> showHome());
        navButtons[1].setOnAction(event -> showTransactions());
        navButtons[2].setOnAction(event -> showBudget());
        navButtons[3].setOnAction(event -> showSavingsDebt());
        navButtons[4].setOnAction(event -> showAdvisor());
        navButtons[5].setOnAction(event -> showHistory());
        navButtons[6].setOnAction(event -> showAppearance());

        Button add = Fx.primary("Add transaction", Icons.PLUS);
        add.setMaxWidth(Double.MAX_VALUE);
        add.setOnAction(event -> TransactionsView.showAddDialog(this, backend));

        Label noteTitle = Fx.label("Saved on this computer", "field-label");
        Label noteText = Fx.label("Your records are kept in local text files. "
                + "The Advisor gives suggestions only and never changes them.", "text-faint");
        noteText.setWrapText(true);
        VBox note = new VBox(noteTitle, noteText);
        note.getStyleClass().add("sidebar-note");

        VBox sidebar = new VBox(brand,
                Fx.label("TRACK & PLAN", "overline", "nav-section"),
                navButtons[0], navButtons[1], navButtons[2], navButtons[3],
                Fx.label("INSIGHTS", "overline", "nav-section"),
                navButtons[4], navButtons[5],
                Fx.label("PERSONALIZE", "overline", "nav-section"),
                personalizeRow(navButtons[6], modeToggle),
                Fx.grow(), add, note);
        VBox.setMargin(add, new Insets(0, 0, 12, 0));
        sidebar.getStyleClass().add("sidebar");
        return sidebar;
    }

    /** The Appearance nav item with the quick light/dark switch beside it. */
    private static HBox personalizeRow(Button appearanceNav, Button modeToggle) {
        appearanceNav.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(appearanceNav, javafx.scene.layout.Priority.ALWAYS);
        HBox row = new HBox(6, appearanceNav, modeToggle);
        row.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        return row;
    }

    private Button navButton(String text, String iconPath, String key) {
        Button button = new Button(text, Icons.icon(iconPath, 20));
        button.getStyleClass().setAll("nav-item");
        button.setUserData(key);
        button.setMaxWidth(Double.MAX_VALUE);
        return button;
    }

    private void activateNav(String key) {
        for (Button button : navButtons) {
            button.getStyleClass().remove("active");
            if (key.equals(button.getUserData())) {
                button.getStyleClass().add("active");
            }
        }
    }

    // ------------------------------------------------------------------
    // View switching (screens refresh from backend on every swap)
    // ------------------------------------------------------------------

    public void showHome() {
        homeView.refresh();
        show(homeView, "home");
    }

    public void showTransactions() {
        transactionsView.refresh();
        show(transactionsView, "transactions");
    }

    public void showBudget() {
        budgetView.refresh();
        show(budgetView, "budget");
    }

    public void showSavingsDebt() {
        savingsDebtView.refresh();
        show(savingsDebtView, "savings");
    }

    public void showAdvisor() {
        advisorView.refresh();
        show(advisorView, "advisor");
    }

    public void showHistory() {
        historyView.refresh();
        show(historyView, "history");
    }

    public void showAppearance() {
        appearanceView.refresh();
        show(appearanceView, "appearance");
    }

    /** Called by the Appearance page so the sidebar's sun/moon icon stays in sync. */
    void appearanceChanged() {
        if (modeToggleSync != null) {
            modeToggleSync.run();
        }
        setWindowIcon(stage, stage.getScene());
    }

    private void show(Parent view, String key) {
        content.setContent(view);
        content.setVvalue(0);
        activateNav(key);
    }

    /** Refreshes every view after a successful data change. */
    public void refreshAll() {
        // Every screen action that changes data ends with refreshAll(), so
        // this is the one place that keeps the budget plan saved to disk.
        saveBudgetPlan(true);
        homeView.refresh();
        transactionsView.refresh();
        budgetView.refresh();
        savingsDebtView.refresh();
        advisorView.refresh();
        historyView.refresh();
    }

    /** Writes the budget plan to its TXT files; reports a failure instead of hiding it. */
    private void saveBudgetPlan(boolean showErrors) {
        if (backend == null) {
            return;
        }
        try {
            backend.saveBudgetPlanner();
        } catch (RuntimeException saveFailure) {
            if (showErrors) {
                Fx.showError("Your budget changes could not be saved to disk: " + saveFailure.getMessage()
                        + ". They are still on screen, but may be lost when the app closes.", saveFailure);
            } else {
                System.err.println("[EXIT] Budget plan save failed: " + saveFailure.getMessage());
            }
        }
    }

    /** Lets screens grow to the window height (used by the Advisor chat). */
    static void fill(VBox page) {
        page.setFillWidth(true);
        VBox.setVgrow(page, Priority.ALWAYS);
    }
}
