package com.errorocc8.smartstudentbudgettracker.advisor.storage.codec;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * UTF-8, pipe-delimited TXT record codec for Feature 3 persistence
 * (Architecture v1.0 §4.4 {@code TxtRecordCodec}; conventions per
 * README §7 / IA §10 and the approved WP04-01 contract).
 *
 * <p>Escaping is deterministic and character-by-character — never chained
 * string replacements, which would double-escape previously encoded
 * sequences:</p>
 *
 * <table>
 * <tr><th>Original</th><th>Encoded</th></tr>
 * <tr><td>{@code \}</td><td>{@code \\}</td></tr>
 * <tr><td>{@code |}</td><td>{@code \|}</td></tr>
 * <tr><td>line feed</td><td>{@code \n}</td></tr>
 * <tr><td>carriage return</td><td>{@code \r}</td></tr>
 * </table>
 *
 * <p>Null handling: Java {@code null} encodes to the exact token
 * {@code \N}; an empty string encodes to an empty field; a literal
 * {@code \N} encodes as {@code \\N}. The decoder recognises the exact raw
 * null token before ordinary escape decoding, so the three states are
 * always distinguishable and round-trip exactly. This class is a basic
 * serialisation utility only: it provides no atomic file replacement,
 * transaction guarantees, crash recovery, or durability — those belong to
 * later WP-04 tasks.</p>
 */
public final class TxtRecordCodec {

    private static final char FIELD_DELIMITER = '|';
    private static final char ESCAPE = '\\';
    private static final String NULL_TOKEN = "\\N";

    private TxtRecordCodec() {
        // Static utility class; no instances.
    }

    /**
     * Encodes one record: every field escaped per the approved rules,
     * fields joined by unescaped pipe delimiters, order preserved, null
     * and empty fields preserved. The result carries no line terminator.
     * A zero-field array is invalid (Owner decision, WP04-01 F-01
     * Option A): a record must contain at least one field, while an empty
     * string is a valid single empty field — so the round-trip invariant
     * {@code decodeRecord(encodeRecord(fields)) == fields} holds for
     * every accepted input array.
     *
     * @param fields the field values; at least one required, elements may
     *        be null or empty
     * @return the encoded single-line record
     * @throws IllegalArgumentException if {@code fields} is null or has
     *         zero length
     */
    public static String encodeRecord(String[] fields) {
        if (fields == null) {
            throw new IllegalArgumentException("fields must not be null.");
        }
        if (fields.length == 0) {
            throw new IllegalArgumentException("A record must contain at least one field;"
                    + " zero-field arrays are invalid.");
        }
        StringBuilder record = new StringBuilder();
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                record.append(FIELD_DELIMITER);
            }
            encodeField(fields[i], record);
        }
        return record.toString();
    }

    /**
     * Decodes one record: splits only on unescaped pipe delimiters, decodes
     * all approved escape sequences, and converts the exact null token to
     * Java {@code null}. Empty fields — including trailing ones — are
     * preserved as empty strings. The empty record decodes to a single
     * empty field (Owner decision, WP04-01 F-01 Option A: an empty string
     * is a valid single empty field; a zero-field record is invalid).
     *
     * @param record the encoded single-line record
     * @return the decoded field values, in original order
     * @throws IllegalArgumentException if {@code record} is null
     * @throws PersistenceFormatException if the record contains an invalid
     *         or incomplete escape sequence
     */
    public static String[] decodeRecord(String record) throws PersistenceFormatException {
        if (record == null) {
            throw new IllegalArgumentException("record must not be null.");
        }
        // First pass: split on unescaped delimiters only, keeping the raw
        // (still-escaped) field text so the null token can be recognised
        // before ordinary escape decoding.
        String[] rawFields = splitOnUnescapedDelimiters(record);
        String[] fields = new String[rawFields.length];
        for (int i = 0; i < rawFields.length; i++) {
            fields[i] = rawFields[i].equals(NULL_TOKEN) ? null : decodeField(rawFields[i], i);
        }
        return fields;
    }

    /**
     * Encodes the approved header line:
     * {@code #<ENTITY_NAME>|schemaVersion=<n>}.
     *
     * @param entityName the entity name (uppercase identifier)
     * @param schemaVersion the schema version; must be positive
     * @return the encoded header line
     * @throws IllegalArgumentException if the entity name is null or blank,
     *         or the schema version is not positive
     */
    public static String encodeHeader(String entityName, int schemaVersion) {
        validateEntityName(entityName);
        validateSchemaVersion(schemaVersion);
        return "#" + entityName + FIELD_DELIMITER + "schemaVersion=" + schemaVersion;
    }

    /**
     * Validates a header line against the expected entity and supported
     * schema version. Null, malformed, missing, mismatched or unsupported
     * headers are rejected. Unsupported files are never migrated, reset or
     * rewritten by this codec.
     *
     * @param header the header line to validate
     * @param expectedEntityName the entity the caller expects
     * @param supportedSchemaVersion the single supported schema version
     * @throws IllegalArgumentException if {@code expectedEntityName} is null
     *         or blank, or the supported schema version is not positive
     * @throws PersistenceFormatException if the header is null, malformed,
     *         for a different entity, or carries an unsupported version
     */
    public static void validateHeader(String header, String expectedEntityName,
            int supportedSchemaVersion) throws PersistenceFormatException {
        validateEntityName(expectedEntityName);
        validateSchemaVersion(supportedSchemaVersion);
        if (header == null) {
            throw new PersistenceFormatException("Header line is missing.");
        }
        String prefix = "#" + expectedEntityName + FIELD_DELIMITER + "schemaVersion=";
        if (!header.startsWith(prefix)) {
            throw new PersistenceFormatException("Malformed or unexpected header: the line"
                    + " does not match the required syntax #<ENTITY>|schemaVersion=<n> for"
                    + " entity " + expectedEntityName + ".");
        }
        String versionText = header.substring(prefix.length());
        int version;
        try {
            version = Integer.parseInt(versionText);
        } catch (NumberFormatException exception) {
            throw new PersistenceFormatException(
                    "Header schema version is not a valid integer.", exception);
        }
        if (version != supportedSchemaVersion) {
            throw new PersistenceFormatException("Unsupported schema version " + version
                    + "; supported version is " + supportedSchemaVersion + ".");
        }
    }

    /**
     * Reads a UTF-8 text file and returns its physical lines in order,
     * without line terminators. Malformed or empty lines are returned as
     * they appear — nothing is skipped.
     *
     * @param filePath the file to read
     * @return the physical lines
     * @throws IllegalArgumentException if {@code filePath} is null
     * @throws IOException if reading fails
     */
    public static String[] readLines(Path filePath) throws IOException {
        if (filePath == null) {
            throw new IllegalArgumentException("filePath must not be null.");
        }
        // UTF-8 is the project standard; malformed input surfaces as an
        // IOException from the charset decoder rather than being skipped.
        return Files.readAllLines(filePath, StandardCharsets.UTF_8).toArray(new String[0]);
    }

    /**
     * Writes lines to a UTF-8 text file with LF ({@code \n}) line endings —
     * never platform-dependent separators. Creates a new file or truncates
     * an existing one; parent directories are not created automatically.
     * This is a basic write, not an atomic or crash-safe operation.
     *
     * <p>Element validation: null elements are rejected (never written as
     * the literal text "null"), and elements containing CR or LF are
     * rejected so that one array element can never inject additional
     * physical lines into the file. Line breaks belong to the array
     * structure, not to element content.</p>
     *
     * @param filePath the file to write
     * @param lines the lines to write, in order; may contain empty strings
     * @throws IllegalArgumentException if {@code filePath} or {@code lines}
     *         is null, or any element is null or contains CR/LF
     * @throws IOException if writing fails
     */
    public static void writeLines(Path filePath, String[] lines) throws IOException {
        if (filePath == null) {
            throw new IllegalArgumentException("filePath must not be null.");
        }
        if (lines == null) {
            throw new IllegalArgumentException("lines must not be null.");
        }
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line == null) {
                throw new IllegalArgumentException("Line at index " + i + " must not be null.");
            }
            if (line.indexOf('\n') >= 0 || line.indexOf('\r') >= 0) {
                throw new IllegalArgumentException("Line at index " + i + " must not contain"
                        + " line-break characters; one array element maps to one physical"
                        + " line.");
            }
        }
        StringBuilder content = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
                content.append('\n');
            }
            content.append(lines[i]);
        }
        Files.write(filePath, content.toString().getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.TRUNCATE_EXISTING);
    }

    /**
     * Deterministic character-by-character field encoding. The null token
     * is emitted for null; every backslash, pipe, LF and CR is escaped;
     * all other characters pass through unchanged.
     */
    private static void encodeField(String field, StringBuilder record) {
        if (field == null) {
            record.append(NULL_TOKEN);
            return;
        }
        for (int i = 0; i < field.length(); i++) {
            char current = field.charAt(i);
            switch (current) {
                case '\\' -> record.append("\\\\");
                case '|' -> record.append("\\|");
                case '\n' -> record.append("\\n");
                case '\r' -> record.append("\\r");
                default -> record.append(current);
            }
        }
    }

    /**
     * Splits the record on unescaped pipe delimiters. Empty fields —
     * including leading and trailing ones — are preserved. The raw,
     * still-escaped field text is returned.
     */
    private static String[] splitOnUnescapedDelimiters(String record) {
        // Count delimiters first to size the plain array (no collections).
        int delimiterCount = 0;
        for (int i = 0; i < record.length(); i++) {
            if (record.charAt(i) == FIELD_DELIMITER && !isEscaped(record, i)) {
                delimiterCount++;
            }
        }
        String[] rawFields = new String[delimiterCount + 1];
        StringBuilder current = new StringBuilder();
        int fieldIndex = 0;
        for (int i = 0; i < record.length(); i++) {
            char currentChar = record.charAt(i);
            if (currentChar == ESCAPE && i + 1 < record.length()) {
                // Keep escape sequences intact for the decode pass; the
                // escaped character can never be a delimiter.
                current.append(currentChar).append(record.charAt(i + 1));
                i++;
            } else if (currentChar == FIELD_DELIMITER && !isEscaped(record, i)) {
                rawFields[fieldIndex++] = current.toString();
                current.setLength(0);
            } else {
                current.append(currentChar);
            }
        }
        rawFields[fieldIndex] = current.toString();
        return rawFields;
    }

    /**
     * Whether the character at {@code index} is preceded by an odd number
     * of consecutive backslashes (i.e. escaped by the immediately preceding
     * backslash, which is itself not escaped).
     */
    private static boolean isEscaped(String text, int index) {
        int backslashes = 0;
        int scan = index - 1;
        while (scan >= 0 && text.charAt(scan) == ESCAPE) {
            backslashes++;
            scan--;
        }
        return backslashes % 2 == 1;
    }

    /**
     * Decodes the raw (still-escaped) field text. The caller has already
     * converted the exact null token; this method handles ordinary escape
     * sequences and rejects invalid or incomplete ones.
     */
    private static String decodeField(String raw, int fieldIndex)
            throws PersistenceFormatException {
        StringBuilder decoded = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char current = raw.charAt(i);
            if (current != ESCAPE) {
                decoded.append(current);
                continue;
            }
            if (i + 1 >= raw.length()) {
                throw new PersistenceFormatException(
                        "Incomplete escape sequence at the end of field " + fieldIndex + ".");
            }
            char escaped = raw.charAt(++i);
            switch (escaped) {
                case '\\' -> decoded.append('\\');
                case '|' -> decoded.append('|');
                case 'n' -> decoded.append('\n');
                case 'r' -> decoded.append('\r');
                default -> throw new PersistenceFormatException("Invalid escape sequence \\"
                        + escaped + " in field " + fieldIndex + ".");
            }
        }
        return decoded.toString();
    }

    private static void validateEntityName(String entityName) {
        // Approved grammar (WP04-01 F-02 Option B): [A-Z][A-Z0-9_]*.
        // At least one character, starting with an uppercase ASCII letter;
        // subsequent characters may be uppercase letters, digits or
        // underscores (consecutive and trailing underscores permitted).
        // This excludes the field delimiter '|', the escape character '\',
        // line terminators, lowercase letters, whitespace and every other
        // character that could corrupt the approved header syntax.
        if (entityName == null || entityName.isEmpty()) {
            throw new IllegalArgumentException("entityName must contain at least one"
                    + " character.");
        }
        char first = entityName.charAt(0);
        if (first < 'A' || first > 'Z') {
            throw new IllegalArgumentException("entityName must start with an uppercase"
                    + " ASCII letter (A-Z), got: " + describeFirstChar(first) + ".");
        }
        for (int i = 1; i < entityName.length(); i++) {
            char current = entityName.charAt(i);
            boolean valid = (current >= 'A' && current <= 'Z')
                    || (current >= '0' && current <= '9')
                    || current == '_';
            if (!valid) {
                throw new IllegalArgumentException("entityName must contain only uppercase"
                        + " letters, digits and underscores after the first character;"
                        + " invalid character at position " + i + ".");
            }
        }
    }

    private static String describeFirstChar(char first) {
        return Character.isISOControl(first) ? "control character" : "'" + first + "'";
    }

    private static void validateSchemaVersion(int schemaVersion) {
        if (schemaVersion <= 0) {
            throw new IllegalArgumentException(
                    "schemaVersion must be a positive integer, got " + schemaVersion + ".");
        }
    }
}
