package com.errorocc8.smartstudentbudgettracker.frontend;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;

import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

import com.errorocc8.smartstudentbudgettracker.advisor.action.ActionPlanFileStore;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryFacade;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryGuidanceRequest;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryGuidanceResult;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryRequest;
import com.errorocc8.smartstudentbudgettracker.advisor.application.Feature3ApplicationLifecycle;
import com.errorocc8.smartstudentbudgettracker.advisor.application.InsightEvaluationService;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentResult;
import com.errorocc8.smartstudentbudgettracker.advisor.goal.GoalLifecycleState;
import com.errorocc8.smartstudentbudgettracker.advisor.goal.GoalManagementService;
import com.errorocc8.smartstudentbudgettracker.advisor.goal.GoalRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightPersistenceService;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.PersistedAssessmentRecord;

/**
 * Advisor (Feature 3): AI chat with disclosed fallback, the financial health
 * check, financial goals, detected insights and action plans. Advisory
 * only — every figure and decision comes from the Feature 3 services, and
 * changes to records are executed by the owning feature after explicit
 * confirmation.
 */
public class AdvisorView extends VBox {

    private final AppLauncher.Backend backend;
    private final BudgetTrackerApp app;
    private final GoalManagementService goals;
    private final AdvisoryFacade facade;
    private final Feature3ApplicationLifecycle lifecycle;

    private String guidanceSessionId;
    private final VBox chatList = new VBox();
    private final ScrollPane chatScroll = new ScrollPane(chatList);
    private final TextField questionField = new TextField();
    private final ComboBox<String> consentBox = new ComboBox<>();
    private final ComboBox<String> monthBox = new ComboBox<>();
    private final VBox scoreArea = new VBox(10);
    private final VBox goalCard = Fx.card();
    private final VBox insightCard = Fx.card();
    private final VBox planCard = Fx.card();

    public AdvisorView(AppLauncher.Backend backend, BudgetTrackerApp app) {
        this.backend = backend;
        this.app = app;
        this.goals = backend.goals;
        this.facade = backend.advisoryFacade;
        this.lifecycle = backend.f3Lifecycle;
        getStyleClass().add("page");

        getChildren().addAll(
                Fx.pageHeader("Advisor",
                        "Ask money questions and check your financial health. Suggestions only — "
                                + "the Advisor never changes your records."),
                buildTopRow(), buildMiddleRow(), planCard);
    }

    // ------------------------------------------------------------------
    // Layout
    // ------------------------------------------------------------------

    private HBox buildTopRow() {
        // Chat
        chatList.getStyleClass().add("chat-list");
        chatList.setFillWidth(true);
        chatScroll.setFitToWidth(true);
        chatScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        chatScroll.getStyleClass().add("chat-scroll");
        chatScroll.setPrefHeight(330);
        chatScroll.setMinHeight(260);
        appendAi("Hi! I can help you think through spending, saving and budgeting. "
                + "Ask me anything about your finances.", false);

        FlowPane starters = new FlowPane(8, 8);
        for (String q : new String[] { "How can I spend less on food?",
                "Is my emergency fund big enough?", "How do I start saving for a laptop?" }) {
            Button chip = new Button(q);
            chip.getStyleClass().setAll("pill", "pill-accent");
            chip.setStyle("-fx-cursor: hand; -fx-padding: 6 12 6 12;");
            chip.setOnAction(event -> {
                questionField.setText(q);
                questionField.requestFocus();
            });
            starters.getChildren().add(chip);
        }

        consentBox.getItems().addAll(
                "Keep my education level private",
                "My level: Beginner",
                "My level: Intermediate",
                "My level: Advanced");
        consentBox.getSelectionModel().selectFirst();
        consentBox.setPrefWidth(310);
        questionField.setPromptText("Type your question…");
        questionField.setOnAction(event -> sendQuestion());
        HBox.setHgrow(questionField, Priority.ALWAYS);
        Button send = Fx.primary("Ask", Icons.SEND);
        send.setOnAction(event -> sendQuestion());
        HBox askRow = new HBox(10, questionField, send);
        askRow.setAlignment(Pos.CENTER_LEFT);
        HBox privacy = new HBox(10, Fx.label("Tailor answers:", "text-muted"), consentBox);
        privacy.setAlignment(Pos.CENTER_LEFT);

        VBox chatCard = Fx.card(
                Fx.cardHeader("Ask the Advisor", "AI-assisted guidance. Answers are suggestions, not "
                        + "financial records.", Fx.iconTile(Icons.SPARKLE, "accent")),
                chatScroll, starters, askRow, privacy);
        HBox.setHgrow(chatCard, Priority.ALWAYS);

        // Health check
        YearMonth now = YearMonth.now();
        for (int back = 0; back < 6; back++) {
            monthBox.getItems().add(Fx.monthName(now.minusMonths(back)));
        }
        monthBox.getSelectionModel().selectFirst();
        monthBox.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(monthBox, Priority.ALWAYS);
        Button assess = Fx.primary("Check", null);
        assess.setOnAction(event -> runAssessment(now.minusMonths(monthBox.getSelectionModel().getSelectedIndex())));
        HBox assessRow = new HBox(10, monthBox, assess);
        scoreArea.getChildren().setAll(Fx.label("Not checked yet", "mid-number"),
                Fx.label("Pick a month and press Check to see a score out of 100 "
                        + "with a breakdown of what's going well.", "text-muted"));
        ((Label) scoreArea.getChildren().get(1)).setWrapText(true);
        VBox healthCard = Fx.card(
                Fx.cardHeader("Financial health check", "Scores a month using your records and budget.",
                        null),
                assessRow, scoreArea);
        healthCard.setPrefWidth(360);
        healthCard.setMinWidth(320);

        return new HBox(20, chatCard, healthCard);
    }

    private HBox buildMiddleRow() {
        HBox.setHgrow(goalCard, Priority.ALWAYS);
        HBox.setHgrow(insightCard, Priority.ALWAYS);
        goalCard.setPrefWidth(10);
        insightCard.setPrefWidth(10);
        return new HBox(20, goalCard, insightCard);
    }

    /** Reloads goals, insights, action plans and assessment history. */
    public void refresh() {
        try {
            renderGoals();
            renderInsights();
            renderPlans();
            renderLastPublished();
        } catch (Exception failure) {
            Fx.showError("Advisor data could not be loaded.", failure);
        }
    }

    // ------------------------------------------------------------------
    // Goals
    // ------------------------------------------------------------------

    private void renderGoals() {
        Button newGoal = Fx.secondary("New goal", Icons.PLUS);
        newGoal.setOnAction(event -> showNewGoalDialog());
        goalCard.getChildren().setAll(Fx.cardHeader("Financial goals",
                "Bigger plans the Advisor helps you follow.", newGoal));
        GoalRecord[] all = goals.getAllGoals();
        if (all.length == 0) {
            goalCard.getChildren().add(Fx.label("No goals yet. A goal can be linked to one of your "
                    + "savings goals so its progress is tracked for you.", "text-muted"));
            ((Label) goalCard.getChildren().get(1)).setWrapText(true);
            return;
        }
        for (GoalRecord goal : all) {
            goalCard.getChildren().add(goalRow(goal));
        }
    }

    private HBox goalRow(GoalRecord goal) {
        Label title = Fx.label(goal.getTitle(), "tx-description");
        Label meta = Fx.label(Fx.pretty(goal.getType()) + " · target " + Fx.myr(goal.getTargetAmount())
                + " · " + linkedBalanceText(goal), "tx-meta");
        meta.setWrapText(true);
        VBox text = new VBox(2, title, meta);
        HBox.setHgrow(text, Priority.ALWAYS);
        String tone = switch (goal.getState()) {
            case ACTIVE -> "good";
            case PAUSED -> "warn";
            default -> "neutral";
        };
        HBox row = new HBox(10, Fx.categoryTile(goal.getTitle()), text, Fx.pill(Fx.pretty(goal.getState()), tone));
        String transition = transitionLabel(goal.getState());
        if (transition != null) {
            Button move = new Button(transition);
            move.getStyleClass().add("link-button");
            move.setOnAction(event -> showTransitionDialog(goal));
            row.getChildren().add(move);
        }
        Button progress = new Button("Log progress");
        progress.getStyleClass().add("link-button");
        progress.setOnAction(event -> showProgressDialog(goal));
        row.getChildren().add(progress);
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("tx-row");
        return row;
    }

    /** Linked balance is disclosed honestly: null = unavailable, never RM0. */
    private String linkedBalanceText(GoalRecord goal) {
        if (goal.getLinkedF1TargetId() == null) {
            return "not linked to savings";
        }
        BigDecimal balance = goals.readLinkedBalance(goal.getGoalId());
        if (balance == null) {
            return "linked savings balance unavailable";
        }
        return "linked savings " + Fx.myr(balance);
    }

    private String transitionLabel(GoalLifecycleState state) {
        return switch (state) {
            case DRAFT -> "Activate";
            case ACTIVE -> "Pause";
            case PAUSED -> "Resume";
            default -> null;
        };
    }

    private void showNewGoalDialog() {
        ComboBox<String> typeBox = new ComboBox<>();
        for (GoalRecord.GoalType type : GoalRecord.GoalType.values()) {
            typeBox.getItems().add(Fx.pretty(type));
        }
        typeBox.getSelectionModel().selectFirst();
        TextField title = new TextField();
        title.setPromptText("e.g. Build an emergency fund");
        TextField amount = new TextField();
        amount.setPromptText("0.00");

        // OBS-002: SAVINGS goals require a real linked F1 target; offer the
        // actual existing targets (by name) instead of free-text IDs.
        ComboBox<String> linkBox = new ComboBox<>();
        linkBox.getItems().add("Don't link");
        var f1Targets = backend.savings.getTargets();
        String[] targetIds = new String[f1Targets.length];
        int targetCount = 0;
        for (var target : f1Targets) {
            if (target.active()) {
                targetIds[targetCount++] = target.id();
                linkBox.getItems().add(target.name());
            }
        }
        linkBox.getSelectionModel().select(targetCount > 0 ? 1 : 0);

        if (!Fx.form("New financial goal", "Create goal")
                .add(Fx.field("Type", typeBox))
                .add(Fx.field("Goal title", title))
                .add(Fx.field("Target amount (RM)", amount))
                .add(Fx.field("Link to a savings goal", linkBox,
                        "Savings-type goals must be linked to one of your savings goals."))
                .show()) {
            return;
        }
        int linkIndex = linkBox.getSelectionModel().getSelectedIndex();
        finishGoalCreation(GoalRecord.GoalType.values()[typeBox.getSelectionModel().getSelectedIndex()],
                title, amount, linkIndex <= 0 ? "" : targetIds[linkIndex - 1]);
    }

    /**
     * OBS-002: validates the SAVINGS linked-target input against the real
     * F1 targets BEFORE submission, then performs goal creation, persistence
     * and UI refresh as separated steps (GAP-001).
     */
    private void finishGoalCreation(GoalRecord.GoalType type, TextField title, TextField amount, String linked) {
        try {
            String titleText = title.getText() == null ? "" : title.getText().trim();
            BigDecimal target;
            try {
                target = Fx.parseAmount(amount.getText() == null ? "" : amount.getText().trim());
            } catch (NumberFormatException malformed) {
                Fx.showError("Please enter the target amount as a number, e.g. 250.00.", malformed);
                return;
            }
            if (target.signum() <= 0) {
                Fx.showError("The target amount must be above zero.", null);
                return;
            }
            if (type == GoalRecord.GoalType.SAVINGS && linked.isEmpty()) {
                Fx.showError("A savings goal needs to be linked to one of your savings goals. "
                        + "Create one on the Savings & debt page first.", null);
                return;
            }
            goals.createGoal(type, titleText, target, linked.isEmpty() ? null : linked);
            try {
                app.refreshAll();
            } catch (RuntimeException refreshFailure) {
                Fx.showError("The goal was created, but the screen could not be refreshed. "
                        + "Reopen the Advisor page.", refreshFailure);
                return;
            }
            Fx.info("Goal \"" + titleText + "\" was created and saved.", "Goal created");
        } catch (Exception failure) {
            Fx.showError("The goal could not be created: " + failure.getMessage(), failure);
        }
    }

    private void showTransitionDialog(GoalRecord goal) {
        GoalLifecycleState next = switch (goal.getState()) {
            case DRAFT -> GoalLifecycleState.ACTIVE;
            case ACTIVE -> GoalLifecycleState.PAUSED;
            case PAUSED -> GoalLifecycleState.ACTIVE;
            default -> null;
        };
        if (next == null) {
            Fx.info("\"" + goal.getTitle() + "\" is " + Fx.pretty(goal.getState()).toLowerCase()
                    + " and can't be changed any more.", "Goal can't be changed");
            return;
        }
        if (!Fx.confirm("Change \"" + goal.getTitle() + "\" from " + Fx.pretty(goal.getState()).toLowerCase()
                + " to " + Fx.pretty(next).toLowerCase() + "?", "Change goal status?")) {
            return;
        }
        try {
            goals.transitionGoal(goal.getGoalId(), next);
            app.refreshAll();
        } catch (Exception failure) {
            Fx.showError("The goal status could not be changed: " + failure.getMessage(), failure);
        }
    }

    private void showProgressDialog(GoalRecord goal) {
        TextField value = new TextField();
        value.setPromptText("e.g. 250.00");
        TextField note = new TextField();
        note.setPromptText("e.g. moved money into savings");
        if (!Fx.form("Log progress — " + goal.getTitle(), "Log progress")
                .add(Fx.field("Progress amount (RM)", value))
                .add(Fx.field("Note", note))
                .show()) {
            return;
        }
        try {
            goals.recordProgress(goal.getGoalId(), Fx.parseAmount(value.getText()),
                    java.time.Instant.now(), note.getText().trim());
            app.refreshAll();
        } catch (NumberFormatException bad) {
            Fx.showError("Please enter the amount as a number, e.g. 250.00.", bad);
        } catch (Exception failure) {
            Fx.showError("Progress could not be recorded: " + failure.getMessage(), failure);
        }
    }

    // ------------------------------------------------------------------
    // Insights
    // ------------------------------------------------------------------

    private void renderInsights() throws IOException,
            com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException {
        insightCard.getChildren().setAll(Fx.cardHeader("Insights",
                "Patterns found when your health is checked.", null));
        InsightRecord[] records = new InsightPersistenceService(
                InsightPersistenceService.DEFAULT_INSIGHTS_PATH).loadAll();
        if (records.length == 0) {
            Label empty = Fx.label("No insights yet. Run a financial health check and anything "
                    + "worth knowing will show up here.", "text-muted");
            empty.setWrapText(true);
            insightCard.getChildren().add(empty);
            return;
        }
        int from = Math.max(0, records.length - 6);
        for (int i = records.length - 1; i >= from; i--) {
            InsightRecord insight = records[i];
            String severity = String.valueOf(insight.getSeverity());
            String tone = severity.contains("HIGH") || severity.contains("CRIT") ? "bad"
                    : severity.contains("MED") || severity.contains("WARN") ? "warn" : "accent";
            Label title = Fx.label(Fx.pretty(insight.getFingerprint().getCategory()), "tx-description");
            Label meta = Fx.label(Fx.pretty(insight.getLifecycle()) + " · seen "
                    + insight.getOccurrenceNumber() + (insight.getOccurrenceNumber() == 1 ? " time" : " times"),
                    "tx-meta");
            VBox text = new VBox(2, title, meta);
            HBox.setHgrow(text, Priority.ALWAYS);
            HBox row = new HBox(10, Fx.iconTile(Icons.SPARKLE, "warn".equals(tone) ? "warn"
                    : "bad".equals(tone) ? "bad" : "accent"), text, Fx.pill(Fx.pretty(severity), tone));
            row.setAlignment(Pos.CENTER_LEFT);
            row.getStyleClass().add("tx-row");
            insightCard.getChildren().add(row);
        }
    }

    // ------------------------------------------------------------------
    // Action plans
    // ------------------------------------------------------------------

    private void renderPlans() throws IOException,
            com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException {
        planCard.getChildren().setAll(Fx.cardHeader("Suggested actions",
                "Changes the Advisor proposes. Nothing happens until you review and confirm.", null));
        ActionPlanFileStore.Snapshot[] plans = new ActionPlanFileStore(
                ActionPlanFileStore.DEFAULT_ACTION_PLANS_PATH).loadAll();
        if (plans.length == 0) {
            planCard.getChildren().add(Fx.label("No suggestions right now.", "text-muted"));
            return;
        }
        for (ActionPlanFileStore.Snapshot plan : plans) {
            planCard.getChildren().add(planRow(plan));
        }
    }

    private static String ownerName(String owner) {
        if (owner == null) {
            return "—";
        }
        return owner.startsWith("F1") ? "Financial Tracker" : owner.startsWith("F2") ? "Budget Planner" : owner;
    }

    private static String actionName(String actionType) {
        return Fx.pretty(actionType == null ? "Action" : actionType.replace("-PROPOSED", ""));
    }

    private HBox planRow(ActionPlanFileStore.Snapshot plan) {
        Label title = Fx.label(actionName(plan.request.actionType()), "tx-description");
        String outcome;
        if (plan.dispatchUnresolved) {
            outcome = "Result unknown — check reference " + plan.request.actionId()
                    + " before trying again.";
        } else if (plan.latestResponse != null) {
            outcome = "Last result: " + Fx.pretty(plan.latestResponse.responseCode()) + " / "
                    + Fx.pretty(plan.latestResponse.executionStatus())
                    + (plan.latestResponse.detail() == null || plan.latestResponse.detail().isBlank()
                            ? "" : " — " + plan.latestResponse.detail());
        } else {
            outcome = "Handled by " + ownerName(plan.request.ownerModule()) + " · not sent yet";
        }
        Label meta = Fx.label(outcome, "tx-meta");
        meta.setWrapText(true);
        VBox text = new VBox(2, title, meta);
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox row = new HBox(10, Fx.iconTile(Icons.CHECK, "accent"), text, Fx.pill(Fx.pretty(plan.lifecycle), "neutral"));
        if (plan.lifecycle == com.errorocc8.smartstudentbudgettracker.advisor.action
                .ActionPlanLifecycle.DRAFT) {
            Button review = Fx.secondary("Review", null);
            String familyId = plan.insightFamilyId;
            String period = plan.assessmentPeriod;
            String actionType = plan.request.actionType();
            String owner = plan.request.ownerModule();
            review.setOnAction(event -> confirmAndDispatchDraft(familyId, period, actionType, owner));
            row.getChildren().add(review);
        }
        row.setAlignment(Pos.CENTER_LEFT);
        row.getStyleClass().add("tx-row");
        return row;
    }

    /**
     * CR11-C confirmation flow for one Draft Action Plan. The user supplies
     * the concrete values before any financial execution; the owner feature
     * validates and executes, and its authoritative response is disclosed
     * verbatim — including rejection, failure or unavailability.
     */
    private void confirmAndDispatchDraft(String familyId, String period,
            String actionType, String owner) {
        TextField value1 = new TextField();
        TextField value2 = new TextField();

        String firstLabel = switch (actionType) {
            case "SAVINGS-TRANSFER-PROPOSED" -> "Savings goal ID";
            case "BUDGET-ADJUST-PROPOSED", "SPEND-CAP-PROPOSED",
                 "BUDGET-SET-PROPOSED" -> "Category ID";
            default -> "Reference ID";
        };
        String secondLabel = switch (actionType) {
            case "SAVINGS-TRANSFER-PROPOSED" -> "Amount to move (RM)";
            case "SPEND-CAP-PROPOSED", "BUDGET-SET-PROPOSED" -> "New budget amount (RM)";
            case "BUDGET-ADJUST-PROPOSED" -> "Change (+/- RM)";
            default -> "Amount (RM)";
        };
        value1.setPromptText(firstLabel);
        value2.setPromptText(secondLabel);

        if (!Fx.form("Review: " + actionName(actionType), "Continue")
                .addNote("This will be handled by the " + ownerName(owner) + ", which checks it "
                        + "and makes the change. You'll see its exact result, including if it's rejected.")
                .add(Fx.field(firstLabel, value1))
                .add(Fx.field(secondLabel, value2))
                .show()) {
            return;
        }
        try {
            String id = value1.getText() == null ? "" : value1.getText().trim();
            String amt = value2.getText() == null ? "" : value2.getText().trim();
            if (id.isEmpty() || amt.isEmpty()) {
                Fx.showError("Both values are needed before this can be sent.", null);
                return;
            }
            String payload = switch (actionType) {
                case "SAVINGS-TRANSFER-PROPOSED" -> "targetId=" + id + ";amount=" + amt;
                case "BUDGET-ADJUST-PROPOSED" -> payloadForBudgetAdjust(id, amt);
                case "SPEND-CAP-PROPOSED" -> "transactionCategoryId=" + id + ";amount=" + amt;
                case "BUDGET-SET-PROPOSED" -> "categoryId=" + id + ";amount=" + amt;
                default -> "reference=" + id + ";amount=" + amt;
            };
            if (payload == null) {
                return; // error already shown for malformed budget payload
            }
            if (!Fx.confirm("Send this " + actionName(actionType).toLowerCase() + " to the "
                    + ownerName(owner) + "? It will change your records: " + payload + ".",
                    "Confirm action")) {
                return;
            }
            var response = lifecycle.getProductionActionDispatchService()
                    .confirmAndDispatch(familyId, period, payload, null);
            Fx.info("Result: " + Fx.pretty(response.responseCode()) + " / "
                    + Fx.pretty(response.executionStatus())
                    + (response.detail() == null ? "" : "\n\n" + response.detail()),
                    "Action result");
            app.refreshAll();
        } catch (Exception failure) {
            Fx.showError("The action could not be completed: " + failure.getMessage(), failure);
        }
    }

    /** Budget adjust needs the F2 period id for the current month. */
    private String payloadForBudgetAdjust(String categoryIdOrTxId, String amountText) {
        try {
            Fx.parseAmount(amountText.startsWith("-") ? amountText.substring(1) : amountText);
        } catch (NumberFormatException malformed) {
            Fx.showError("Please enter the change as a number, e.g. 50.00 or -20.00.", malformed);
            return null;
        }
        var budgetPeriod = backend.budgetPlanner.getPeriods().findByYearMonth(YearMonth.now().toString());
        if (budgetPeriod == null) {
            Fx.showError("There's no budget for " + Fx.monthName(YearMonth.now())
                    + " yet. Create one on the Budget page first.", null);
            return null;
        }
        return "periodId=" + budgetPeriod.getId() + ";categoryId=" + categoryIdOrTxId
                + ";delta=" + amountText;
    }

    // ------------------------------------------------------------------
    // Financial health check
    // ------------------------------------------------------------------

    /** Full assessment via the facade; rendered in memory only (C-4 gate). */
    private void runAssessment(YearMonth month) {
        try {
            var budgetPeriod = backend.budgetPlanner.getPeriods().findByYearMonth(month.toString());
            if (budgetPeriod == null) {
                Fx.info("There's no budget for " + Fx.monthName(month) + ", so this month can't be "
                        + "checked yet.\n\nCreate a budget on the Budget page first, or pick a month "
                        + "that has one.", "Health check unavailable");
                return;
            }
            AdvisoryRequest request = new AdvisoryRequest(new DataPeriod(month, month),
                    m -> budgetPeriod.getId());
            InsightEvaluationService insights = lifecycle.getInsightEvaluationService();
            var outcome = facade.requestFullAssessment(request, insights, java.time.Instant.now(), null);
            if (!outcome.isScored()) {
                Fx.info("The check couldn't finish (step: " + outcome.failedStage() + ").\n"
                        + outcome.failureReason()
                        + "\n\nTip: record more income and spending first.", "Health check incomplete");
                return;
            }
            renderResult(outcome.result());
            renderInsights();
            renderPlans();
        } catch (Exception failure) {
            Fx.showError("The health check could not be run: " + failure.getMessage(), failure);
        }
    }

    private void renderResult(FinancialAssessmentResult result) {
        String status = String.valueOf(result.getFhsStatus());
        Label score = Fx.label(result.getFhsValue() == null ? "—"
                : result.getFhsValue().setScale(0, RoundingMode.HALF_UP).toPlainString(), "big-number");
        HBox scoreRow = new HBox(8, score, Fx.label("/ 100", "text-muted"), Fx.grow(),
                Fx.pill(Fx.pretty(status), toneFor(status)));
        scoreRow.setAlignment(Pos.BASELINE_LEFT);
        scoreArea.getChildren().setAll(scoreRow, Fx.progress(result.getFhsValue() == null ? 0
                : result.getFhsValue().doubleValue() / 100.0, toneFor(status)));
        for (int i = 0; i < result.getDomainCount(); i++) {
            var domain = result.getDomains()[i];
            Label name = Fx.label(Fx.pretty(domain.getDomain()), "tx-meta");
            Label value = Fx.label(domain.getDomainScore() == null ? "—"
                    : domain.getDomainScore().setScale(0, RoundingMode.HALF_UP).toPlainString(), "tx-description");
            HBox line = new HBox(8, name, Fx.grow(), value);
            scoreArea.getChildren().add(line);
        }
    }

    private void renderLastPublished() {
        PersistedAssessmentRecord[] published = lifecycle.getPublishedAssessments();
        if (published == null || published.length == 0 || scoreArea.getChildren().size() > 2) {
            return;
        }
        var last = published[published.length - 1].getResult();
        if (last != null) {
            renderResult(last);
        }
    }

    private static String toneFor(String status) {
        String s = status.toUpperCase();
        if (s.contains("CRIT") || s.contains("POOR") || s.contains("WEAK") || s.contains("AT_RISK")) {
            return "bad";
        }
        if (s.contains("FAIR") || s.contains("MODERATE") || s.contains("NEEDS")) {
            return "warn";
        }
        return "good";
    }

    // ------------------------------------------------------------------
    // AI chat
    // ------------------------------------------------------------------

    private void sendQuestion() {
        String query = questionField.getText();
        if (query == null || query.isBlank()) {
            return;
        }
        appendUser(query.trim());
        questionField.clear();
        questionField.setDisable(true);
        try {
            if (guidanceSessionId == null) {
                guidanceSessionId = facade.startGuidanceSession();
            }
            boolean consent = consentBox.getSelectionModel().getSelectedIndex() > 0;
            String level = consent
                    ? String.valueOf(consentBox.getValue()).replace("My level: ", "")
                    : null;
            AdvisoryGuidanceResult reply = facade.requestGuidance(new AdvisoryGuidanceRequest(
                    guidanceSessionId, query.trim(), consent, level, null));
            switch (reply.outcome()) {
                case ANSWERED -> appendAi(reply.message(), false);
                case REJECTED_OUT_OF_SCOPE -> appendAi(
                        "That question is outside what I can help with. " + reply.message(), true);
                case FALLBACK_AI_UNAVAILABLE -> appendAi(
                        "The AI advisor is unavailable right now — everything else in Penny Wise "
                                + "still works. " + reply.message(), true);
                default -> appendAi("The reply couldn't be shown. Please try again later. "
                        + reply.message(), true);
            }
        } catch (Exception failure) {
            Fx.showError("Your question could not be sent: " + failure.getMessage(), failure);
        } finally {
            questionField.setDisable(false);
            questionField.requestFocus();
        }
    }

    private void appendUser(String text) {
        Label bubble = new Label(text);
        bubble.setWrapText(true);
        bubble.getStyleClass().add("bubble-user");
        bubble.setMaxWidth(460);
        HBox row = new HBox(Fx.grow(), bubble);
        chatList.getChildren().add(row);
        scrollChat();
    }

    private void appendAi(String text, boolean note) {
        Label bubble = new Label(text);
        bubble.setWrapText(true);
        bubble.getStyleClass().add("bubble-ai");
        bubble.setMaxWidth(520);
        HBox row = new HBox(10, Fx.iconTile(Icons.SPARKLE, "accent"), bubble);
        if (note) {
            bubble.getStyleClass().add("bubble-note");
        }
        chatList.getChildren().add(row);
        scrollChat();
    }

    private void scrollChat() {
        Platform.runLater(() -> chatScroll.setVvalue(1.0));
    }
}
