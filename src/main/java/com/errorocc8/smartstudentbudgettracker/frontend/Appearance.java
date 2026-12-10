package com.errorocc8.smartstudentbudgettracker.frontend;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import javafx.scene.Parent;

/**
 * The user's look-and-feel choice (light/dark mode + accent colour). Purely
 * cosmetic, frontend-only state: it is applied as style classes on each
 * scene root (the stylesheet swaps its colour tokens accordingly) and is
 * remembered in a small UI-preferences text file next to the app data. It
 * never touches financial records.
 */
public final class Appearance {

    /** Available accent colours: id, display name, swatch hex. */
    public enum Accent {
        BLUE("blue", "Ocean blue", "#4361EE"),
        GREEN("green", "Mint green", "#0F9F75"),
        PURPLE("purple", "Grape purple", "#7C4DFF"),
        CORAL("coral", "Sunset coral", "#F0603F");

        public final String id;
        public final String displayName;
        public final String hex;

        Accent(String id, String displayName, String hex) {
            this.id = id;
            this.displayName = displayName;
            this.hex = hex;
        }

        static Accent fromId(String id) {
            for (Accent accent : values()) {
                if (accent.id.equalsIgnoreCase(id)) {
                    return accent;
                }
            }
            return BLUE;
        }
    }

    // PKG-04.3 WP04.3-B (B-01): lazy resolution (no eager AppPaths static).
    private static Path file() {
        return com.errorocc8.smartstudentbudgettracker.service.AppPaths.data("ui_appearance.txt");
    }
    private static final String HEADER = "PENNY_WISE|1|UI_APPEARANCE";

    private static boolean dark;
    private static Accent accent = Accent.BLUE;
    private static Parent mainRoot;

    private Appearance() {
    }

    public static boolean isDark() {
        return dark;
    }

    public static Accent accent() {
        return accent;
    }

    /** Loads the saved choice; falls back to light + blue if absent or unreadable. */
    public static void load() {
        try {
            if (!Files.exists(file())) {
                return;
            }
            for (String line : Files.readAllLines(file(), StandardCharsets.UTF_8)) {
                String[] parts = line.split("\\|");
                if (parts.length == 2 && "THEME".equals(parts[0])) {
                    dark = "dark".equalsIgnoreCase(parts[1].trim());
                } else if (parts.length == 2 && "ACCENT".equals(parts[0])) {
                    accent = Accent.fromId(parts[1].trim());
                }
            }
        } catch (IOException | RuntimeException unreadable) {
            System.err.println("[UI] Appearance preference ignored: " + unreadable.getMessage());
        }
    }

    /** Changes the look, re-styles the main window instantly and remembers it. */
    public static void set(boolean darkMode, Accent newAccent) {
        dark = darkMode;
        accent = newAccent == null ? Accent.BLUE : newAccent;
        if (mainRoot != null) {
            apply(mainRoot);
        }
        save();
    }

    /** Registers the main window root so later changes restyle it live. */
    public static void attachMain(Parent root) {
        mainRoot = root;
        apply(root);
    }

    /** Applies the current theme classes to a scene root (main window or dialog). */
    public static void apply(Parent root) {
        root.getStyleClass().removeIf(c -> c.startsWith("theme-") || c.startsWith("accent-"));
        root.getStyleClass().addAll(dark ? "theme-dark" : "theme-light", "accent-" + accent.id);
    }

    private static void save() {
        try {
            Files.createDirectories(file().getParent());
            Files.writeString(file(), HEADER + "\nTHEME|" + (dark ? "dark" : "light")
                    + "\nACCENT|" + accent.id + "\n", StandardCharsets.UTF_8);
        } catch (IOException failure) {
            System.err.println("[UI] Appearance preference not saved: " + failure.getMessage());
        }
    }
}
