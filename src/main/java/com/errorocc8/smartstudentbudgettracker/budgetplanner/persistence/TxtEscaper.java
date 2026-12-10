
package com.errorocc8.smartstudentbudgettracker.budgetplanner.persistence;

/**
 * TXT field escaping per the approved TR-05 conventions (technical design §5):
 * backslash escaping so that a literal pipe, a literal backslash and a
 * newline inside a field survive serialisation; null is written as \N while
 * an empty string is an empty field. Unescape reverses in the safe order.
 */
public final class TxtEscaper {

    private static final String NULL_TOKEN = "\\N";

    private TxtEscaper() {
    }

    public static String escape(String value) {
        if (value == null) {
            return NULL_TOKEN;
        }
        return value
                .replace("\\", "\\\\")
                .replace("|", "\\|")
                .replace("\n", "\\n");
    }

    public static String unescape(String field) {
        if (field == null) {
            return null;
        }
        if (NULL_TOKEN.equals(field)) {
            return null;
        }
        StringBuilder out = new StringBuilder(field.length());
        for (int i = 0; i < field.length(); i++) {
            char c = field.charAt(i);
            if (c == '\\' && i + 1 < field.length()) {
                char next = field.charAt(++i);
                switch (next) {
                    case '\\' -> out.append('\\');
                    case '|' -> out.append('|');
                    case 'n' -> out.append('\n');
                    default -> {
                        // not a recognised escape: keep both characters
                        out.append(c).append(next);
                    }
                }
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }
}
