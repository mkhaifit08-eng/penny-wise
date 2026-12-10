package com.errorocc8.smartstudentbudgettracker.advisor.storage.codec;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Verifies TxtRecordCodec against the approved WP04-01 contract: escaping,
 * null/empty/literal-{@code \N} distinction, header validation, UTF-8 file
 * I/O with LF endings, and the round-trip invariant.
 */
class TxtRecordCodecTest {

    @TempDir
    Path tempDir;

    // ---------- Encoding (section 8: encoding scenarios) ----------

    @Test
    void encodesOrdinaryTextWithoutEscapes() {
        assertEquals("field1|field2", TxtRecordCodec.encodeRecord(new String[] {"field1", "field2"}));
    }

    @Test
    void encodesPipeAsEscapedPipe() {
        assertEquals("a\\|b", TxtRecordCodec.encodeRecord(new String[] {"a|b"}));
    }

    @Test
    void encodesBackslashAsDoubleBackslash() {
        assertEquals("a\\\\b", TxtRecordCodec.encodeRecord(new String[] {"a\\b"}));
    }

    @Test
    void encodesLineFeedAndCarriageReturn() {
        assertEquals("a\\nb\\rc", TxtRecordCodec.encodeRecord(new String[] {"a\nb\rc"}));
    }

    @Test
    void encodesNullAsExactNullToken() {
        assertEquals("\\N", TxtRecordCodec.encodeRecord(new String[] {null}));
    }

    @Test
    void encodesEmptyStringAsEmptyField() {
        assertEquals("", TxtRecordCodec.encodeRecord(new String[] {""}));
    }

    @Test
    void encodesLiteralNullTokenAsEscapedBackslashN() {
        // Literal "\N" text must become "\\N", distinguishable from null.
        assertEquals("\\\\N", TxtRecordCodec.encodeRecord(new String[] {"\\N"}));
    }

    @Test
    void encodesMultipleFieldsInOrder() {
        assertEquals("one|two|three",
                TxtRecordCodec.encodeRecord(new String[] {"one", "two", "three"}));
    }

    @Test
    void encodesEmptyFirstAndTrailingFields() {
        assertEquals("|middle|", TxtRecordCodec.encodeRecord(new String[] {"", "middle", ""}));
    }

    @Test
    void encodeRecordRejectsNullArray() {
        assertThrows(IllegalArgumentException.class, () -> TxtRecordCodec.encodeRecord(null));
    }

    @Test
    void encodedRecordCarriesNoLineTerminator() {
        String record = TxtRecordCodec.encodeRecord(new String[] {"a", "b"});
        assertTrue(!record.endsWith("\n") && !record.endsWith("\r"));
    }

    // ---------- Decoding (section 8: decoding scenarios) ----------

    @Test
    void decodesEverySupportedEscapeSequence() throws PersistenceFormatException {
        assertArrayEquals(new String[] {"a|b", "c\\d", "e\nf", "g\rh"},
                TxtRecordCodec.decodeRecord("a\\|b|c\\\\d|e\\nf|g\\rh"));
    }

    @Test
    void decodesExactNullTokenToJavaNull() throws PersistenceFormatException {
        String[] fields = TxtRecordCodec.decodeRecord("\\N");
        assertEquals(1, fields.length);
        assertNull(fields[0]);
    }

    @Test
    void decodesEmptyFieldsIncludingTrailing() throws PersistenceFormatException {
        assertArrayEquals(new String[] {"", "middle", ""},
                TxtRecordCodec.decodeRecord("|middle|"));
    }

    @Test
    void decodesMultipleDelimitersAsSeparators() throws PersistenceFormatException {
        assertArrayEquals(new String[] {"a", "", "b", "", "c"},
                TxtRecordCodec.decodeRecord("a||b||c"));
    }

    @Test
    void decodeRecordRejectsNullInput() {
        assertThrows(IllegalArgumentException.class, () -> TxtRecordCodec.decodeRecord(null));
    }

    @Test
    void invalidEscapeSequenceIsRejected() {
        assertThrows(PersistenceFormatException.class,
                () -> TxtRecordCodec.decodeRecord("a\\tb"));
    }

    @Test
    void incompleteEscapeSequenceAtEndIsRejected() {
        assertThrows(PersistenceFormatException.class,
                () -> TxtRecordCodec.decodeRecord("abc\\"));
    }

    @Test
    void neverSubstitutesEmptyStringForMalformedData() {
        // The malformed input must fail loudly, never yield a quiet value.
        assertThrows(PersistenceFormatException.class,
                () -> TxtRecordCodec.decodeRecord("x|y\\q|z"));
    }

    @Test
    void escapedNullTokenDecodesToLiteralBackslashN() throws PersistenceFormatException {
        String[] fields = TxtRecordCodec.decodeRecord("\\\\N");
        assertEquals(1, fields.length);
        assertEquals("\\N", fields[0]);
    }

    @Test
    void nullTokenInsideEscapedContextIsLiteralText() throws PersistenceFormatException {
        // "x\\Ny" contains an escaped backslash then 'N': literal "\Ny",
        // NOT a null value and not a bare "\N" token.
        String[] fields = TxtRecordCodec.decodeRecord("x\\\\Ny");
        assertEquals("x\\Ny", fields[0]);
    }

    @Test
    void escapedPipeDoesNotSplitFields() throws PersistenceFormatException {
        assertArrayEquals(new String[] {"a|b", "c"},
                TxtRecordCodec.decodeRecord("a\\|b|c"));
    }

    // ---------- Round-trip invariant (section 8: round-trip) ----------

    @Test
    void roundTripReproducesOrdinaryArrays() throws PersistenceFormatException {
        String[] original = {"alpha", "beta", "gamma"};
        assertArrayEquals(original, TxtRecordCodec.decodeRecord(
                TxtRecordCodec.encodeRecord(original)));
    }

    @Test
    void roundTripPreservesNullEmptyEscapedAndUnicodeTogether()
            throws PersistenceFormatException {
        String[] original = {
                null,
                "",
                "pipe|inside",
                "back\\slash",
                "line\nbreak",
                "return\rchar",
                "literal \\N token",
                "Unicode: 中文 € €— ✓",
                "M\u00fcller",
                "",
                null};
        String[] decoded =
                TxtRecordCodec.decodeRecord(TxtRecordCodec.encodeRecord(original));
        assertArrayEquals(original, decoded);
        assertNull(decoded[0]);
        assertNull(decoded[10]);
        assertEquals("", decoded[1]);
    }

    @Test
    void roundTripHoldsForEveryAcceptedInputArray() throws PersistenceFormatException {
        // Zero-field arrays are rejected (outside the accepted domain);
        // every accepted array round-trips exactly, including null, empty,
        // escaped and Unicode values in the same array.
        String[][] cases = {
                new String[] {""},
                new String[] {null},
                new String[] {"a"},
                new String[] {"", ""},
                new String[] {"a", null, "", "\\N", "b"},
                {"中文", "", null, "x|y", "z\\w"}};
        for (String[] original : cases) {
            assertArrayEquals(original,
                    TxtRecordCodec.decodeRecord(TxtRecordCodec.encodeRecord(original)));
        }
    }

    @Test
    void roundTripHandlesOnlyNulls() throws PersistenceFormatException {
        String[] original = {null, null};
        String[] decoded =
                TxtRecordCodec.decodeRecord(TxtRecordCodec.encodeRecord(original));
        assertNull(decoded[0]);
        assertNull(decoded[1]);
    }

    // ---------- Header and schema-version validation (section 5) ----------

    @Test
    void encodeHeaderProducesApprovedSyntax() {
        assertEquals("#F3_ASSESSMENTS|schemaVersion=1",
                TxtRecordCodec.encodeHeader("F3_ASSESSMENTS", 1));
    }

    @Test
    void validateHeaderAcceptsCorrectEntityAndVersion() throws PersistenceFormatException {
        TxtRecordCodec.validateHeader("#F3_ASSESSMENTS|schemaVersion=1", "F3_ASSESSMENTS", 1);
    }

    @Test
    void validateHeaderRejectsIncorrectEntity() {
        assertThrows(PersistenceFormatException.class, () -> TxtRecordCodec.validateHeader(
                "#F3_SNAPSHOTS|schemaVersion=1", "F3_ASSESSMENTS", 1));
    }

    @Test
    void validateHeaderRejectsUnsupportedVersion() {
        assertThrows(PersistenceFormatException.class, () -> TxtRecordCodec.validateHeader(
                "#F3_ASSESSMENTS|schemaVersion=2", "F3_ASSESSMENTS", 1));
    }

    @Test
    void validateHeaderRejectsMalformedHeader() {
        assertThrows(PersistenceFormatException.class, () -> TxtRecordCodec.validateHeader(
                "F3_ASSESSMENTS,schemaVersion=1", "F3_ASSESSMENTS", 1));
        assertThrows(PersistenceFormatException.class, () -> TxtRecordCodec.validateHeader(
                "#F3_ASSESSMENTS", "F3_ASSESSMENTS", 1));
        assertThrows(PersistenceFormatException.class, () -> TxtRecordCodec.validateHeader(
                "#F3_ASSESSMENTS|schemaVersion=abc", "F3_ASSESSMENTS", 1));
        assertThrows(PersistenceFormatException.class, () -> TxtRecordCodec.validateHeader(
                "", "F3_ASSESSMENTS", 1));
    }

    @Test
    void validateHeaderRejectsNullHeader() {
        assertThrows(PersistenceFormatException.class, () -> TxtRecordCodec.validateHeader(
                null, "F3_ASSESSMENTS", 1));
    }

    @Test
    void validateHeaderRejectsBlankExpectedEntityOrNonPositiveVersion() {
        assertThrows(IllegalArgumentException.class, () -> TxtRecordCodec.validateHeader(
                "#X|schemaVersion=1", " ", 1));
        assertThrows(IllegalArgumentException.class, () -> TxtRecordCodec.validateHeader(
                "#X|schemaVersion=1", "X", 0));
        assertThrows(IllegalArgumentException.class, () -> TxtRecordCodec.validateHeader(
                "#X|schemaVersion=1", "X", -1));
    }

    @Test
    void encodeHeaderRejectsBlankEntityOrNonPositiveVersion() {
        assertThrows(IllegalArgumentException.class, () -> TxtRecordCodec.encodeHeader(null, 1));
        assertThrows(IllegalArgumentException.class, () -> TxtRecordCodec.encodeHeader(" ", 1));
        assertThrows(IllegalArgumentException.class, () -> TxtRecordCodec.encodeHeader("E", 0));
        assertThrows(IllegalArgumentException.class, () -> TxtRecordCodec.encodeHeader("E", -2));
    }

    // ---------- UTF-8 file I/O (section 6) ----------

    @Test
    void writeAndReadLinesRoundTripWithUtf8() throws IOException {
        Path file = tempDir.resolve("records.txt");
        String[] lines = {"#F3_ASSESSMENTS|schemaVersion=1", "one|two", "", "中文|✓", "\\N|text"};
        TxtRecordCodec.writeLines(file, lines);
        assertArrayEquals(lines, TxtRecordCodec.readLines(file));
    }

    @Test
    void writtenFileUsesLfLineEndingsOnly() throws IOException {
        Path file = tempDir.resolve("lf.txt");
        TxtRecordCodec.writeLines(file, new String[] {"a", "b", "c"});
        byte[] raw = Files.readAllBytes(file);
        for (byte b : raw) {
            if (b == '\r') {
                throw new AssertionError("Carriage return found in output; LF-only required.");
            }
        }
        assertEquals("a\nb\nc", new String(raw, StandardCharsets.UTF_8));
    }

    @Test
    void writeFileTruncatesExistingContent() throws IOException {
        Path file = tempDir.resolve("truncate.txt");
        Files.write(file, "stale content that is much longer".getBytes(StandardCharsets.UTF_8));
        TxtRecordCodec.writeLines(file, new String[] {"fresh"});
        assertArrayEquals(new String[] {"fresh"}, TxtRecordCodec.readLines(file));
    }

    @Test
    void writeFileCreatesNewFile() throws IOException {
        Path file = tempDir.resolve("created.txt");
        TxtRecordCodec.writeLines(file, new String[] {"content"});
        assertTrue(Files.isRegularFile(file));
    }

    @Test
    void writeFileWithEmptyLinesArrayProducesEmptyFile() throws IOException {
        Path file = tempDir.resolve("empty.txt");
        TxtRecordCodec.writeLines(file, new String[] {});
        assertTrue(Files.isRegularFile(file));
        assertEquals(0, Files.size(file));
        assertArrayEquals(new String[0], TxtRecordCodec.readLines(file));
    }

    @Test
    void readFileOnMissingFileThrowsIoException() {
        Path missing = tempDir.resolve("does-not-exist.txt");
        assertThrows(IOException.class, () -> TxtRecordCodec.readLines(missing));
    }

    @Test
    void writeLinesRejectsNullArguments() {
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.writeLines(null, new String[] {"x"}));
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.writeLines(tempDir.resolve("f.txt"), null));
    }

    @Test
    void readLinesRejectsNullPath() {
        assertThrows(IllegalArgumentException.class, () -> TxtRecordCodec.readLines(null));
    }

    @Test
    void writeToMissingParentDirectoryFailsWithIoException() {
        // Parent directories are not created automatically (contract §6.2).
        Path noParent = tempDir.resolve("missing-dir").resolve("file.txt");
        assertThrows(IOException.class, () -> TxtRecordCodec.writeLines(noParent,
                new String[] {"x"}));
    }

    // ---------- F-01 regression (Option A): zero-field records invalid ----------

    @Test
    void encodeRecordRejectsZeroFieldArray() {
        // Owner decision (F-01 Option A): a zero-field record is invalid.
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.encodeRecord(new String[0]));
    }

    @Test
    void emptyRecordDecodesToSingleEmptyField() throws PersistenceFormatException {
        // Owner decision (F-01 Option A): the empty string is a valid
        // single empty field, so encode({""}) == "" and
        // decode("") == {""} — the round-trip holds.
        assertArrayEquals(new String[] {""}, TxtRecordCodec.decodeRecord(""));
        assertArrayEquals(new String[] {""}, TxtRecordCodec.decodeRecord(
                TxtRecordCodec.encodeRecord(new String[] {""})));
    }

    // ---------- F-02 regression (Option B): entity-name grammar [A-Z][A-Z0-9_]* ----------

    @Test
    void encodeHeaderAcceptsApprovedEntityNames() {
        // Valid per the approved grammar: start with A-Z, then A-Z/0-9/_.
        assertEquals("#F3_ASSESSMENTS|schemaVersion=1",
                TxtRecordCodec.encodeHeader("F3_ASSESSMENTS", 1));
        assertEquals("#F3_ASSESSMENT_SNAPSHOTS|schemaVersion=1",
                TxtRecordCodec.encodeHeader("F3_ASSESSMENT_SNAPSHOTS", 1));
        assertEquals("#ASSESSMENT_V2|schemaVersion=1",
                TxtRecordCodec.encodeHeader("ASSESSMENT_V2", 1));
    }

    @Test
    void entityNameMayContainConsecutiveAndTrailingUnderscores() {
        // The grammar permits consecutive and trailing underscores; no
        // extra restrictions may be added.
        assertEquals("#A__B_|schemaVersion=1", TxtRecordCodec.encodeHeader("A__B_", 1));
        assertEquals("#F3_|schemaVersion=1", TxtRecordCodec.encodeHeader("F3_", 1));
    }

    @Test
    void encodeHeaderRejectsLeadingUnderscoreOrDigit() {
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.encodeHeader("_F3_ASSESSMENTS", 1));
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.encodeHeader("3_F3_ASSESSMENTS", 1));
    }

    @Test
    void encodeHeaderRejectsLowercase() {
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.encodeHeader("f3_assessments", 1));
    }

    @Test
    void encodeHeaderRejectsDelimiterEscapeAndLineTerminators() {
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.encodeHeader("F3|EVIL", 1));
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.encodeHeader("F3\\EVIL", 1));
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.encodeHeader("F3\nEVIL", 1));
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.encodeHeader("F3\rEVIL", 1));
    }

    @Test
    void encodeHeaderRejectsHyphenWhitespaceAndOtherCharacters() {
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.encodeHeader("F3-ASSESSMENTS", 1));
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.encodeHeader("F3 ASSESSMENTS", 1));
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.encodeHeader("F3=ASSESSMENTS", 1));
    }

    @Test
    void encodeHeaderRejectsEmptyAndNullEntityNames() {
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.encodeHeader("", 1));
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.encodeHeader(null, 1));
    }

    @Test
    void validateHeaderAppliesTheSameEntityGrammar() {
        // Valid grammar in the expected-name argument is accepted.
        assertDoesNotThrow(() -> TxtRecordCodec.validateHeader(
                "#F3_ASSESSMENT_SNAPSHOTS|schemaVersion=1", "F3_ASSESSMENT_SNAPSHOTS", 1));
        // Invalid grammar is rejected by the same rule in both entry points.
        assertThrows(IllegalArgumentException.class, () -> TxtRecordCodec.validateHeader(
                "#F3|EVIL|schemaVersion=1", "F3|EVIL", 1));
        assertThrows(IllegalArgumentException.class, () -> TxtRecordCodec.validateHeader(
                "#F3_ASSESSMENTS|schemaVersion=1", "_F3_ASSESSMENTS", 1));
        assertThrows(IllegalArgumentException.class, () -> TxtRecordCodec.validateHeader(
                "#F3_ASSESSMENTS|schemaVersion=1", "f3_assessments", 1));
        assertThrows(IllegalArgumentException.class, () -> TxtRecordCodec.validateHeader(
                "#F3_ASSESSMENTS|schemaVersion=1", "F3\rEVIL", 1));
        assertThrows(IllegalArgumentException.class, () -> TxtRecordCodec.validateHeader(
                "#F3_ASSESSMENTS|schemaVersion=1", "", 1));
        assertThrows(IllegalArgumentException.class, () -> TxtRecordCodec.validateHeader(
                "#F3_ASSESSMENTS|schemaVersion=1", null, 1));
    }

    // ---------- F-03 regression: writeLines element validation ----------

    @Test
    void writeLinesRejectsNullLineElement() {
        Path file = tempDir.resolve("null-line.txt");
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.writeLines(file, new String[] {"a", null, "c"}));
    }

    @Test
    void writeLinesRejectsEmbeddedLineFeedInElement() {
        Path file = tempDir.resolve("lf-line.txt");
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.writeLines(file, new String[] {"a\nb"}));
    }

    @Test
    void writeLinesRejectsEmbeddedCarriageReturnInElement() {
        Path file = tempDir.resolve("cr-line.txt");
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.writeLines(file, new String[] {"a\rb"}));
    }

    @Test
    void rejectedLineElementLeavesFileUnwritten() throws IOException {
        // Validation happens before the file is opened: a rejected element
        // must not truncate or create the target file.
        Path file = tempDir.resolve("guard.txt");
        Files.write(file, "existing".getBytes(StandardCharsets.UTF_8));
        assertThrows(IllegalArgumentException.class,
                () -> TxtRecordCodec.writeLines(file, new String[] {"ok", null}));
        assertArrayEquals(new String[] {"existing"}, TxtRecordCodec.readLines(file));
    }

    // ---------- Exception behaviour (section 7) ----------

    @Test
    void persistenceFormatExceptionSupportsMessageAndCause() {
        PersistenceFormatException withMessage = new PersistenceFormatException("bad record");
        assertEquals("bad record", withMessage.getMessage());

        RuntimeException cause = new RuntimeException("root");
        PersistenceFormatException withCause =
                new PersistenceFormatException("bad record", cause);
        assertEquals("bad record", withCause.getMessage());
        assertSame(cause, withCause.getCause());
    }

    private static void assertSame(Object expected, Object actual) {
        org.junit.jupiter.api.Assertions.assertSame(expected, actual);
    }
}
