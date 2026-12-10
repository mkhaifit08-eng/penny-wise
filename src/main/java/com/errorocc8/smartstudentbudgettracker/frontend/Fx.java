package com.errorocc8.smartstudentbudgettracker.frontend;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.StageStyle;

/**
 * Shared JavaFX helpers for all screens: MYR formatting, friendly labels,
 * reusable visual building blocks (cards, pills, empty states, progress
 * bars) and the single custom-styled modal used for every popup. Purely
 * presentational — no financial logic lives here.
 */
public final class Fx {

    public static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;
    public static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy");

    /** Stylesheet location shared by the main scene and all modal dialogs. */
    public static final String STYLESHEET =
            "/com/errorocc8/smartsttudentbudgettracker/styles.css";

    private Fx() {
    }

    // ------------------------------------------------------------------
    // Formatting
    // ------------------------------------------------------------------

    /** Formats an amount as "RM 1,234.56" from the backend BigDecimal. */
    public static String myr(BigDecimal amount) {
        return myrGrouped(amount);
    }

    /** Formats an amount with thousands separators for hero displays. */
    public static String myrGrouped(BigDecimal amount) {
        if (amount == null) {
            return "—";
        }
        java.text.NumberFormat format = java.text.NumberFormat.getNumberInstance(Locale.US);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return "RM " + format.format(amount.setScale(2, RoundingMode.HALF_UP));
    }

    /** "December 2026" for a YearMonth. */
    public static String monthName(YearMonth month) {
        return month.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + month.getYear();
    }

    /** Copy of the months sorted newest first (display order only). */
    public static YearMonth[] newestFirst(YearMonth[] months) {
        YearMonth[] copy = months.clone();
        java.util.Arrays.sort(copy, java.util.Comparator.reverseOrder());
        return copy;
    }

    /** Turns an enum-style constant (EDUCATION_LOAN) into "Education loan". */
    public static String pretty(Object constant) {
        if (constant == null) {
            return "—";
        }
        String raw = constant.toString().replace('_', ' ').replace('-', ' ').toLowerCase(Locale.ROOT).trim();
        if (raw.isEmpty()) {
            return raw;
        }
        raw = raw.replace("bnpl", "BNPL").replace("duitnow qr", "DuitNow QR");
        return Character.toUpperCase(raw.charAt(0)) + raw.substring(1);
    }

    /** Parses monetary input; backend still validates authoritatively. */
    public static BigDecimal parseAmount(String text) {
        BigDecimal value = new BigDecimal(text.trim().replace(",", "").replace("RM", "").trim());
        if (value.signum() < 0) {
            throw new NumberFormatException("Amount cannot be negative.");
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }

    // ------------------------------------------------------------------
    // Visual building blocks
    // ------------------------------------------------------------------

    public static Label label(String text, String... classes) {
        Label label = new Label(text);
        label.getStyleClass().addAll(classes);
        return label;
    }

    public static Region grow() {
        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        VBox.setVgrow(spacer, Priority.ALWAYS);
        return spacer;
    }

    public static VBox card(Node... children) {
        VBox card = new VBox(children);
        card.getStyleClass().add("card");
        return card;
    }

    /** Card title row with an optional caption and trailing action. */
    public static HBox cardHeader(String title, String caption, Node trailing) {
        VBox text = new VBox(2, label(title, "card-title"));
        if (caption != null) {
            Label cap = label(caption, "card-caption");
            cap.setWrapText(true);
            text.getChildren().add(cap);
        }
        HBox row = new HBox(12, text, grow());
        row.setAlignment(Pos.CENTER_LEFT);
        if (trailing != null) {
            row.getChildren().add(trailing);
        }
        return row;
    }

    /** Page title + one-line explanation of what the page is for. */
    public static HBox pageHeader(String title, String subtitle, Node... trailing) {
        VBox text = new VBox(4, label(title, "page-title"), label(subtitle, "page-subtitle"));
        HBox row = new HBox(12, text, grow());
        row.getChildren().addAll(trailing);
        row.getStyleClass().add("page-header");
        return row;
    }

    public static Label pill(String text, String tone) {
        Label pill = new Label(text);
        pill.getStyleClass().addAll("pill", "pill-" + tone);
        pill.setMinWidth(Region.USE_PREF_SIZE);
        return pill;
    }

    public static Button primary(String text, String iconPath) {
        Button button = new Button(text);
        if (iconPath != null) {
            button.setGraphic(Icons.icon(iconPath, 16));
        }
        return button;
    }

    public static Button secondary(String text, String iconPath) {
        Button button = primary(text, iconPath);
        button.getStyleClass().add("button-secondary");
        return button;
    }

    public static Button iconButton(String iconPath, String tooltip, boolean danger) {
        Button button = new Button();
        button.setGraphic(Icons.icon(iconPath, 16));
        button.getStyleClass().setAll("icon-button");
        if (danger) {
            button.getStyleClass().add("danger");
        }
        button.setTooltip(new Tooltip(tooltip));
        return button;
    }

    /** Rounded square holding an icon on a soft tint. */
    public static StackPane iconTile(String iconPath, String tone) {
        StackPane tile = new StackPane(Icons.icon(iconPath, 20, "icon-" + tone));
        tile.getStyleClass().addAll("stat-icon", "tint-" + tone);
        return tile;
    }

    /** Letter tile for a category, colour picked deterministically from its name. */
    public static StackPane categoryTile(String name) {
        String text = name == null || name.isBlank() ? "?" : name.substring(0, 1).toUpperCase(Locale.ROOT);
        StackPane tile = new StackPane(new Label(text));
        int tone = name == null ? 0 : Math.abs(name.hashCode()) % 6;
        tile.getStyleClass().addAll("cat-tile", "tile-" + tone);
        return tile;
    }

    /** Small stat card: tinted icon, caption, big value and optional note. */
    public static VBox statCard(String iconPath, String tone, String caption, String value, String note) {
        HBox top = new HBox(12, iconTile(iconPath, tone), label(caption, "card-caption"));
        top.setAlignment(Pos.CENTER_LEFT);
        VBox card = card(top, label(value, "mid-number"));
        if (note != null) {
            Label n = label(note, "text-faint");
            n.setWrapText(true);
            card.getChildren().add(n);
        }
        card.getStyleClass().add("stat-card");
        return card;
    }

    /** Progress bar whose colour reflects the state ("good", "warn", "bad" or accent). */
    public static ProgressBar progress(double ratio, String tone) {
        ProgressBar bar = new ProgressBar(Math.max(0, Math.min(1, ratio)));
        bar.setMaxWidth(Double.MAX_VALUE);
        if (tone != null) {
            bar.getStyleClass().add("progress-" + tone);
        }
        return bar;
    }

    /** Ratio for display only (bar width) — never a stored or authoritative figure. */
    public static double ratio(BigDecimal part, BigDecimal whole) {
        if (part == null || whole == null || whole.signum() <= 0) {
            return 0;
        }
        return part.doubleValue() / whole.doubleValue();
    }

    /** Friendly empty state: icon bubble, title, explanation, optional action. */
    public static VBox emptyState(String iconPath, String title, String message, Button action) {
        StackPane bubble = new StackPane(Icons.icon(iconPath, 28, "icon-accent"));
        bubble.getStyleClass().add("empty-icon");
        Label body = label(message, "empty-state");
        body.setWrapText(true);
        body.setMaxWidth(380);
        VBox box = new VBox(bubble, label(title, "empty-title"), body);
        if (action != null) {
            VBox.setMargin(action, new Insets(6, 0, 0, 0));
            box.getChildren().add(action);
        }
        box.getStyleClass().add("empty-box");
        return box;
    }

    /** Coloured banner (tone: warn, bad, info) with icon, title and message. */
    public static HBox banner(String tone, String title, String message, Node trailing) {
        String iconTone = "info".equals(tone) ? "accent" : tone;
        VBox text = new VBox(2, label(title, "banner-title"));
        if (message != null) {
            Label m = label(message, "text-muted");
            m.setWrapText(true);
            text.getChildren().add(m);
        }
        HBox.setHgrow(text, Priority.ALWAYS);
        HBox row = new HBox(Icons.icon(Icons.ALERT, 20, "icon-" + iconTone), text);
        if (trailing != null) {
            row.getChildren().add(trailing);
        }
        row.getStyleClass().addAll("banner", "banner-" + tone);
        return row;
    }

    /** Vertical scroll container with transparent chrome. */
    public static ScrollPane scroll(Node content) {
        ScrollPane scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        return scroll;
    }

    public static Region divider() {
        Region line = new Region();
        line.getStyleClass().add("row-divider");
        return line;
    }

    // ------------------------------------------------------------------
    // Form fields
    // ------------------------------------------------------------------

    /** A stacked field: label above a full-width styled input. */
    public static VBox field(String labelText, TextField editor) {
        return field(labelText, (Node) editor);
    }

    /** A stacked combo field. */
    public static VBox field(String labelText, ComboBox<String> editor) {
        return field(labelText, (Node) editor);
    }

    /** Generic stacked field for any input control. */
    public static VBox field(String labelText, Node editor) {
        Label label = new Label(labelText);
        label.getStyleClass().add("field-label");
        if (editor instanceof Region region) {
            region.setMaxWidth(Double.MAX_VALUE);
        }
        VBox stack = new VBox(6, label, editor);
        stack.getStyleClass().add("field-stack");
        return stack;
    }

    /** Stacked field with a small hint line under the input. */
    public static VBox field(String labelText, Node editor, String hint) {
        VBox stack = field(labelText, editor);
        Label h = new Label(hint);
        h.getStyleClass().add("field-hint");
        h.setWrapText(true);
        stack.getChildren().add(h);
        return stack;
    }

    // ------------------------------------------------------------------
    // Custom modal dialog (replaces every native Alert)
    // ------------------------------------------------------------------

    /** Header style and icon by dialog kind. */
    private enum ModalKind {
        ERROR("modal-header-strip-error", "Something went wrong", Icons.ALERT, "icon-bad"),
        WARNING("modal-header-strip-warn", "Please confirm", Icons.ALERT, "icon-warn"),
        INFO("modal-header-strip-info", "Notice", Icons.SHIELD, "icon-accent");

        final String stripClass;
        final String defaultTitle;
        final String icon;
        final String iconClass;

        ModalKind(String stripClass, String defaultTitle, String icon, String iconClass) {
            this.stripClass = stripClass;
            this.defaultTitle = defaultTitle;
            this.icon = icon;
            this.iconClass = iconClass;
        }
    }

    private static HBox modalHeader(Stage stage, ModalKind kind, String title) {
        Label titleLabel = new Label(title);
        titleLabel.getStyleClass().add("modal-title");
        titleLabel.setWrapText(true);
        HBox headerStrip = new HBox(10, Icons.icon(kind.icon, 20, kind.iconClass), titleLabel);
        headerStrip.getStyleClass().add(kind.stripClass);
        headerStrip.setPadding(new Insets(18, 24, 16, 24));
        headerStrip.setAlignment(Pos.CENTER_LEFT);
        // Click-drag support for the undecorated window.
        final double[] dragOffset = new double[2];
        headerStrip.setOnMousePressed(event -> {
            dragOffset[0] = stage.getX() - event.getScreenX();
            dragOffset[1] = stage.getY() - event.getScreenY();
        });
        headerStrip.setOnMouseDragged(event -> {
            stage.setX(event.getScreenX() + dragOffset[0]);
            stage.setY(event.getScreenY() + dragOffset[1]);
        });
        return headerStrip;
    }

    private static Scene modalScene(VBox card) {
        VBox root = new VBox(card);
        root.getStyleClass().add("modal-root");
        Appearance.apply(root);
        Scene scene = new Scene(root, Color.TRANSPARENT);
        var stylesheet = Fx.class.getResource(STYLESHEET);
        if (stylesheet != null) {
            scene.getStylesheets().add(stylesheet.toExternalForm());
        }
        return scene;
    }

    /**
     * Shows a themed modal and blocks until dismissed.
     *
     * @return true when the user pressed the primary (OK/Apply) button
     */
    public static boolean showModal(ModalKind kind, String title, String message,
            String okText, boolean showCancel) {
        Stage stage = new Stage(StageStyle.TRANSPARENT);
        stage.initModality(Modality.APPLICATION_MODAL);

        HBox headerStrip = modalHeader(stage,
                kind, title == null || title.isBlank() ? kind.defaultTitle : title);

        Label body = new Label(message == null ? "" : message);
        body.getStyleClass().add("modal-body");
        body.setWrapText(true);
        body.setMaxWidth(Double.MAX_VALUE);

        Button ok = new Button(okText == null || okText.isBlank() ? "OK" : okText);
        if (kind == ModalKind.ERROR) {
            ok.getStyleClass().add("button-danger");
        }
        AtomicBoolean accepted = new AtomicBoolean(false);
        ok.setOnAction(event -> {
            accepted.set(true);
            stage.close();
        });
        ok.setDefaultButton(true);

        HBox buttonBar = new HBox(10);
        buttonBar.getStyleClass().add("modal-button-bar");
        if (showCancel) {
            Button cancel = new Button("Cancel");
            cancel.getStyleClass().add("button-secondary");
            cancel.setCancelButton(true);
            cancel.setOnAction(event -> stage.close());
            buttonBar.getChildren().add(cancel);
        }
        buttonBar.getChildren().add(ok);

        VBox bodyBlock = new VBox(body);
        bodyBlock.setPadding(new Insets(18, 24, 18, 24));

        VBox card = new VBox(headerStrip, bodyBlock, buttonBar);
        card.getStyleClass().add("modal-card");
        card.setPrefWidth(440);
        card.setMaxWidth(440);

        stage.setScene(modalScene(card));
        stage.sizeToScene();
        stage.centerOnScreen();
        stage.showAndWait();
        return accepted.get();
    }

    /** Themed error modal. */
    public static void showError(String userMessage, Exception failure) {
        String text = userMessage != null && !userMessage.isBlank()
                ? userMessage
                : "The operation could not be completed.";
        showModal(ModalKind.ERROR, "Something went wrong", text, "OK", false);
        if (failure != null) {
            System.err.println("[UI] " + failure);
            for (StackTraceElement frame : failure.getStackTrace()) {
                System.err.println("[UI]   at " + frame);
            }
        }
    }

    /** Themed confirmation modal (OK + Cancel). */
    public static boolean confirm(String message, String title) {
        return showModal(ModalKind.INFO,
                title == null || title.isBlank() ? "Please confirm" : title,
                message, "Confirm", true);
    }

    /** Themed informational modal (OK only). */
    public static void info(String message, String title) {
        showModal(ModalKind.INFO,
                title == null || title.isBlank() ? "Notice" : title,
                message, "OK", false);
    }

    /** Themed warning modal (Continue + Cancel). */
    public static boolean warn(String message, String title) {
        return showModal(ModalKind.WARNING,
                title == null || title.isBlank() ? "Warning" : title,
                message, "Continue", true);
    }

    // ------------------------------------------------------------------
    // Form dialog (same themed modal, form content inside)
    // ------------------------------------------------------------------

    /** Builder for themed modal data-entry dialogs. */
    public static FormDialog form(String title) {
        return new FormDialog(title, "Save");
    }

    /** Builder with a custom primary-button label (e.g. "Add transaction"). */
    public static FormDialog form(String title, String applyText) {
        return new FormDialog(title, applyText);
    }

    public static final class FormDialog {

        private final Stage stage;
        private final VBox content = new VBox(14);
        private final AtomicBoolean submitted = new AtomicBoolean(false);

        FormDialog(String title, String applyText) {
            stage = new Stage(StageStyle.TRANSPARENT);
            stage.initModality(Modality.APPLICATION_MODAL);

            HBox headerStrip = modalHeader(stage, ModalKind.INFO, title == null ? "Input" : title);
            content.setPadding(new Insets(18, 24, 18, 24));

            Button apply = new Button(applyText == null ? "Save" : applyText);
            apply.setDefaultButton(true);
            apply.setOnAction(event -> {
                submitted.set(true);
                stage.close();
            });
            Button cancel = new Button("Cancel");
            cancel.getStyleClass().add("button-secondary");
            cancel.setCancelButton(true);
            cancel.setOnAction(event -> stage.close());
            HBox buttonBar = new HBox(10, cancel, apply);
            buttonBar.getStyleClass().add("modal-button-bar");

            VBox card = new VBox(headerStrip, content, buttonBar);
            card.getStyleClass().add("modal-card");
            card.setPrefWidth(460);
            card.setMaxWidth(460);
            stage.setScene(modalScene(card));
        }

        public FormDialog add(Node node) {
            content.getChildren().add(node);
            return this;
        }

        public FormDialog addNote(String text) {
            Label note = new Label(text);
            note.getStyleClass().add("text-muted");
            note.setWrapText(true);
            content.getChildren().add(note);
            return this;
        }

        /** Shows modally; true only when the user pressed the primary button. */
        public boolean show() {
            stage.sizeToScene();
            stage.centerOnScreen();
            stage.showAndWait();
            return submitted.get();
        }
    }
}
