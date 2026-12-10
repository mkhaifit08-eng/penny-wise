package com.errorocc8.smartstudentbudgettracker.frontend;

import javafx.scene.Node;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.FillRule;
import javafx.scene.shape.SVGPath;

/**
 * Original vector icon set (24×24 design grid) drawn with SVGPath so icons
 * render crisply on every platform — no emoji or bundled icon font. Icon
 * colour comes from the stylesheet via the "icon" style class.
 */
public final class Icons {

    private Icons() {
    }

    public static final String HOME =
            "M3 11.2 L12 3.5 L21 11.2 L21 20.5 Q21 21 20.5 21 L14.5 21 L14.5 15 L9.5 15 L9.5 21 "
            + "L3.5 21 Q3 21 3 20.5 Z";
    public static final String LIST =
            "M4 5 H6.5 V7.5 H4 Z M9 5 H20 V7.5 H9 Z M4 10.8 H6.5 V13.3 H4 Z M9 10.8 H20 V13.3 H9 Z "
            + "M4 16.6 H6.5 V19.1 H4 Z M9 16.6 H17 V19.1 H9 Z";
    public static final String PIE =
            "M11 3.1 A9 9 0 1 0 20.9 13 L11 13 Z M13 1.5 L13 11 L22.5 11 A9.5 9.5 0 0 0 13 1.5 Z";
    public static final String JAR =
            "M8 2.5 H16 V5 H8 Z M7 6.5 H17 Q20 6.5 20 9.5 V19 Q20 22 17 22 H7 Q4 22 4 19 V9.5 "
            + "Q4 6.5 7 6.5 Z M10.6 10 V11.1 Q8.8 11.5 8.8 13.1 Q8.8 14.7 11 15.1 L12.8 15.5 "
            + "Q13.5 15.7 13.5 16.2 Q13.5 16.9 12.2 16.9 Q10.9 16.9 10.6 16 L8.8 16.4 Q9.2 17.9 "
            + "10.6 18.2 V19.2 H13 V18.2 Q15.2 17.8 15.2 16.1 Q15.2 14.5 13 14.1 L11.3 13.7 "
            + "Q10.5 13.5 10.5 13 Q10.5 12.4 11.7 12.4 Q12.7 12.4 13 13.1 L14.8 12.7 Q14.4 11.4 "
            + "13 11.1 V10 Z";
    public static final String SPARKLE =
            "M10 2 L12 8.5 L18.5 10.5 L12 12.5 L10 19 L8 12.5 L1.5 10.5 L8 8.5 Z "
            + "M18.5 13 L19.6 16.4 L23 17.5 L19.6 18.6 L18.5 22 L17.4 18.6 L14 17.5 L17.4 16.4 Z";
    public static final String CLOCK =
            "M12 2 A10 10 0 1 1 11.99 2 Z M11 6 V12.6 L15.8 15.4 L16.8 13.7 L13 11.5 V6 Z";
    public static final String PLUS = "M10.6 4 H13.4 V10.6 H20 V13.4 H13.4 V20 H10.6 V13.4 H4 V10.6 H10.6 Z";
    public static final String ARROW_UP = "M12 4 L19 11 L17 13 L13.4 9.4 V20 H10.6 V9.4 L7 13 L5 11 Z";
    public static final String ARROW_DOWN = "M12 20 L5 13 L7 11 L10.6 14.6 V4 H13.4 V14.6 L17 11 L19 13 Z";
    public static final String WALLET =
            "M5 5 H18 V7.5 H5.5 Q4.5 7.5 4.5 8.5 V8.6 Q5 8.5 5.5 8.5 H19 Q21 8.5 21 10.5 V18 "
            + "Q21 20 19 20 H5 Q3 20 3 18 V7 Q3 5 5 5 Z M15.5 12.6 A1.6 1.6 0 1 0 15.51 12.6 Z";
    public static final String ALERT =
            "M12 2.5 L22.5 20.5 H1.5 Z M10.8 9 V14.5 H13.2 V9 Z M10.8 16 V18.4 H13.2 V16 Z";
    public static final String PENCIL =
            "M15.2 4.2 L19.8 8.8 L9 19.6 L3.6 20.4 L4.4 15 Z M16.6 2.8 L18 1.4 Q18.8 0.6 19.6 1.4 "
            + "L22.6 4.4 Q23.4 5.2 22.6 6 L21.2 7.4 Z";
    public static final String TRASH =
            "M9 2.5 H15 V4.5 H20 V7 H4 V4.5 H9 Z M5.5 8.5 H18.5 L17.5 20 Q17.4 21.5 15.9 21.5 "
            + "H8.1 Q6.6 21.5 6.5 20 Z";
    public static final String SEARCH =
            "M10.5 3 A7.5 7.5 0 1 1 10.49 3 Z M10.5 5.6 A4.9 4.9 0 1 0 10.51 5.6 Z "
            + "M15.6 17.4 L17.4 15.6 L21.8 20 L20 21.8 Z";
    public static final String CHECK = "M9.5 16.2 L5.3 12 L3.5 13.8 L9.5 19.8 L20.5 8.8 L18.7 7 Z";
    public static final String SEND = "M2.5 3.5 L22 12 L2.5 20.5 L4.6 13.2 L14 12 L4.6 10.8 Z";
    public static final String SHIELD =
            "M12 2 L20 5 V11 Q20 18 12 22 Q4 18 4 11 V5 Z M10.8 15.4 L7.5 12.1 L9.1 10.5 "
            + "L10.8 12.2 L15 8 L16.6 9.6 Z";
    public static final String CARD =
            "M4 5 H20 Q22 5 22 7 V17 Q22 19 20 19 H4 Q2 19 2 17 V7 Q2 5 4 5 Z M2 8.5 V11 H22 V8.5 Z "
            + "M5 14 V16 H10 V14 Z";

    public static final String MOON = "M14.5 2.5 A9.5 9.5 0 1 0 21.5 15.5 A7.5 7.5 0 1 1 14.5 2.5 Z";
    public static final String SUN =
            "M12 7 A5 5 0 1 1 11.99 7 Z M11 0.5 H13 V4 H11 Z M11 20 H13 V23.5 H11 Z M0.5 11 H4 V13 H0.5 Z "
            + "M20 11 H23.5 V13 H20 Z M3.5 5 L5 3.5 L7.5 6 L6 7.5 Z M16.5 18 L18 16.5 L20.5 19 L19 20.5 Z "
            + "M3.5 19 L6 16.5 L7.5 18 L5 20.5 Z M16.5 6 L19 3.5 L20.5 5 L18 7.5 Z";
    public static final String PALETTE =
            "M12 2 A10 10 0 0 0 12 22 Q14 22 14 20 Q14 19 13.3 18.2 Q12.7 17.5 13.5 16.8 Q14 16.5 15 16.5 "
            + "H17 A5 5 0 0 0 22 11.5 Q22 2 12 2 Z M7 8 A1.6 1.6 0 1 1 6.99 8 Z M10.5 4.6 A1.6 1.6 0 1 1 10.49 4.6 Z "
            + "M15 4.6 A1.6 1.6 0 1 1 14.99 4.6 Z M17.5 8.6 A1.6 1.6 0 1 1 17.49 8.6 Z";

    /**
     * The Penny Wise mark: an accent-coloured coin stamped with a "P", with a
     * little two-leaf sprout growing from the top — a penny that grows.
     * Drawn on a 44×46 grid and scaled to {@code size} px tall.
     */
    public static javafx.scene.Node logo(double size) {
        javafx.scene.shape.Circle coin = new javafx.scene.shape.Circle(22, 28, 16);
        coin.getStyleClass().add("logo-coin");
        javafx.scene.shape.Circle ring = new javafx.scene.shape.Circle(22, 28, 12.5);
        ring.getStyleClass().add("logo-ring");
        javafx.scene.control.Label letter = new javafx.scene.control.Label("P");
        letter.getStyleClass().add("logo-letter");
        StackPane face = new StackPane(letter);
        face.setLayoutX(6);
        face.setLayoutY(12);
        face.setPrefSize(32, 32);
        javafx.scene.shape.Line stem = new javafx.scene.shape.Line(22, 12.5, 22, 6.5);
        stem.getStyleClass().add("logo-stem");
        SVGPath leftLeaf = new SVGPath();
        leftLeaf.setContent("M22 7.5 C18.5 8 14.8 6 14.2 1.8 C18.4 1.4 21.6 3.8 22 7.5 Z");
        SVGPath rightLeaf = new SVGPath();
        rightLeaf.setContent("M22.4 6.2 C24.6 3.6 28.4 2.8 31.4 4.6 C29.6 8.2 25.6 8.8 22.4 6.2 Z");
        leftLeaf.getStyleClass().add("logo-leaf");
        rightLeaf.getStyleClass().add("logo-leaf");
        SVGPath sparkle = new SVGPath();
        sparkle.setContent("M13.5 19 L14.3 21.2 L16.5 22 L14.3 22.8 L13.5 25 L12.7 22.8 L10.5 22 L12.7 21.2 Z");
        sparkle.getStyleClass().add("logo-shine");

        javafx.scene.layout.Pane canvas = new javafx.scene.layout.Pane(coin, ring, face, stem, leftLeaf,
                rightLeaf, sparkle);
        canvas.setPrefSize(44, 46);
        canvas.setMinSize(44, 46);
        canvas.setMaxSize(44, 46);
        double scale = size / 46.0;
        canvas.setScaleX(scale);
        canvas.setScaleY(scale);
        return new javafx.scene.Group(canvas);
    }

    /** An icon node sized to {@code size} px, styled by CSS class "icon". */
    public static Node icon(String path, double size, String... extraClasses) {
        SVGPath svg = new SVGPath();
        svg.setContent(path);
        svg.setFillRule(FillRule.EVEN_ODD);
        svg.getStyleClass().add("icon");
        svg.getStyleClass().addAll(extraClasses);
        double scale = size / 24.0;
        svg.setScaleX(scale);
        svg.setScaleY(scale);
        StackPane box = new StackPane(svg);
        box.setMinSize(size, size);
        box.setPrefSize(size, size);
        box.setMaxSize(size, size);
        box.getStyleClass().add("icon-box");
        return box;
    }
}
