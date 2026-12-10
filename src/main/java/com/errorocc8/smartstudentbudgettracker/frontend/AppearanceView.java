package com.errorocc8.smartstudentbudgettracker.frontend;

import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;

/**
 * Appearance: pick light or dark mode and one of four accent colours.
 * Changes apply instantly to the whole app (and its dialogs) and are
 * remembered for next time. Cosmetic only — no financial data involved.
 */
public class AppearanceView extends VBox {

    private final BudgetTrackerApp app;

    public AppearanceView(BudgetTrackerApp app) {
        this.app = app;
        getStyleClass().add("page");
    }

    public void refresh() {
        // Mode
        HBox modes = new HBox(20,
                modeCard(false, "Light", "Bright and clean — great for daytime."),
                modeCard(true, "Dark", "Easy on the eyes at night."));

        // Accent
        HBox swatches = new HBox(16);
        for (Appearance.Accent accent : Appearance.Accent.values()) {
            swatches.getChildren().add(accentCard(accent));
        }

        getChildren().setAll(
                Fx.pageHeader("Appearance",
                        "Make Penny Wise yours. Changes apply straight away and are remembered on this computer."),
                Fx.card(Fx.cardHeader("Mode", "Choose a light or dark look.", null), modes),
                Fx.card(Fx.cardHeader("Accent colour",
                        "Used for buttons, highlights, your balance card and the logo.", null), swatches),
                Fx.card(Fx.cardHeader("Preview", "A peek at how things look with your choices.", null),
                        buildPreview()));
    }

    private void choose(boolean dark, Appearance.Accent accent) {
        Appearance.set(dark, accent);
        app.appearanceChanged();
        refresh();
    }

    // ------------------------------------------------------------------
    // Mode cards: a tiny drawing of the app in that mode (fixed colours so
    // each card always shows its own look, whatever is currently active)
    // ------------------------------------------------------------------

    private VBox modeCard(boolean dark, String title, String text) {
        String bg = dark ? "#0E1120" : "#F4F6FB";
        String side = dark ? "#171B2D" : "#FFFFFF";
        String card = dark ? "#1C2136" : "#FFFFFF";
        String line = dark ? "#2A3050" : "#E3E7F1";
        String accent = Appearance.accent().hex;

        Region sidebar = block(side, 54, 118, 8);
        Region navA = block(accent, 34, 8, 4);
        Region navB = block(line, 30, 6, 3);
        Region navC = block(line, 26, 6, 3);
        VBox sideContent = new VBox(8, navA, navB, navC);
        sideContent.setStyle("-fx-padding: 14 0 0 10;");
        StackPane sideStack = new StackPane(sidebar, sideContent);
        StackPane.setAlignment(sideContent, Pos.TOP_LEFT);

        Region hero = block(accent, 150, 44, 8);
        HBox cards = new HBox(8, block(card, 71, 52, 8), block(card, 71, 52, 8));
        VBox main = new VBox(10, hero, cards);
        main.setStyle("-fx-padding: 10;");
        HBox screen = new HBox(sideStack, main);
        screen.setStyle("-fx-background-color: " + bg + "; -fx-background-radius: 12; -fx-border-color: "
                + line + "; -fx-border-radius: 12;");
        screen.setMaxWidth(Region.USE_PREF_SIZE);

        boolean selected = Appearance.isDark() == dark;
        HBox caption = new HBox(10, Icons.icon(dark ? Icons.MOON : Icons.SUN, 18, "icon-accent"),
                new VBox(2, Fx.label(title, "tx-description"), Fx.label(text, "tx-meta")), Fx.grow());
        caption.setAlignment(Pos.CENTER_LEFT);
        if (selected) {
            caption.getChildren().add(Fx.pill("In use", "accent"));
        }
        VBox box = new VBox(12, screen, caption);
        box.getStyleClass().add("choice-card");
        if (selected) {
            box.getStyleClass().add("selected");
        }
        box.setOnMouseClicked(event -> choose(dark, Appearance.accent()));
        HBox.setHgrow(box, Priority.ALWAYS);
        box.setMaxWidth(Double.MAX_VALUE);
        return box;
    }

    private static Region block(String color, double w, double h, double radius) {
        Region r = new Region();
        r.setMinSize(w, h);
        r.setPrefSize(w, h);
        r.setMaxSize(w, h);
        r.setStyle("-fx-background-color: " + color + "; -fx-background-radius: " + radius + ";");
        return r;
    }

    private VBox accentCard(Appearance.Accent accent) {
        boolean selected = Appearance.accent() == accent;
        Circle dot = new Circle(20);
        dot.setStyle("-fx-fill: " + accent.hex + ";");
        dot.getStyleClass().add("swatch");
        Circle ring = new Circle(25);
        ring.getStyleClass().add("swatch-ring");
        StackPane swatch = new StackPane(ring, dot);
        if (selected) {
            swatch.getChildren().add(Icons.icon(Icons.CHECK, 20, "icon-white"));
        }
        VBox box = new VBox(10, swatch, Fx.label(accent.displayName, "tx-description"));
        box.setAlignment(Pos.CENTER);
        box.getStyleClass().add("choice-card");
        box.setStyle("-fx-padding: 18 12 16 12;");
        if (selected) {
            box.getStyleClass().add("selected");
        }
        box.setOnMouseClicked(event -> choose(Appearance.isDark(), accent));
        HBox.setHgrow(box, Priority.ALWAYS);
        box.setMaxWidth(Double.MAX_VALUE);
        box.setPrefWidth(10);
        return box;
    }

    // ------------------------------------------------------------------
    // Live preview built from the real components (sample values only)
    // ------------------------------------------------------------------

    private Node buildPreview() {
        HBox brand = new HBox(10, Icons.logo(40),
                new HBox(0, Fx.label("Penny", "brand-name"), Fx.label("Wise", "brand-name-accent")));
        brand.setAlignment(Pos.CENTER_LEFT);

        VBox hero = new VBox(4, Fx.label("Sample balance", "hero-label"),
                Fx.label("RM 1,234.56", "hero-balance"));
        hero.getStyleClass().add("hero-card");
        hero.setStyle("-fx-padding: 18 22 18 22;");
        ((Label) hero.getChildren().get(1)).setStyle("-fx-font-size: 32px;");
        HBox.setHgrow(hero, Priority.ALWAYS);

        HBox buttons = new HBox(10, Fx.primary("Primary button", Icons.PLUS), Fx.secondary("Secondary", null));
        HBox pills = new HBox(8, Fx.pill("On track", "good"), Fx.pill("Getting close", "warn"),
                Fx.pill("Over", "bad"), Fx.pill("Info", "accent"));
        VBox controls = new VBox(14, brand, buttons, pills, Fx.progress(0.62, null));
        controls.setPrefWidth(380);
        controls.setMinWidth(320);

        HBox row = new HBox(24, hero, controls);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }
}
