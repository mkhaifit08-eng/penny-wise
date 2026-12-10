package com.errorocc8.smartstudentbudgettracker.advisor.storage.repository;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.ContextualEvidence;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MetricResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MnriResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.array.AssessmentSnapshotStore;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.AssessmentSnapshot;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.RelevantValues;

/**
 * TXT repository for {@code f3_assessment_snapshots.txt} (schema version 1,
 * WP04-03B/03C): maps {@link AssessmentSnapshot}s to pipe-delimited records
 * via the existing codec and the D-4 nested grammar. Status updates are
 * coordinated through the transaction coordinator — this repository never
 * commits snapshot status mutations independently.
 *
 * <p>Record layout (F3_ASSESSMENT_SNAPSHOTS, 13 top-level fields):
 * {@code snapshotId | recordType | assessmentId | generatedTimestamp |
 * metricRuleVersion | aggregateSourceStatus | snapshotPurpose |
 * dataStart | dataEnd | sourceCount | <source>… | evidenceCount |
 * <evidence>} where the source record is {@code id|owner|status} and the
 * evidence record is {@code etir|trend|bur|bof|esc|esa|ame|ameStatus|
 * dcri|pas|odti|mnri-amount|mnri-eligibility|mnri-observations|
 * mnri-exclusions|ncf|abc}, each of those being a nested metric/context
 * record {@code indicator|availability|value(\N)|desc-or-score|sources-count|<source>…}
 * (MNRI: {@code amount(\N)|eligibility|observations|exclusions|sources-count|…}).</p>
 */
public final class AssessmentSnapshotRepository {

    /** Approved entity name and schema version. */
    public static final String ENTITY_NAME = "F3_ASSESSMENT_SNAPSHOTS";
    public static final int SCHEMA_VERSION = 1;
    /** Structural bound: five evidence groups per snapshot (WP04-02A). */
    private static final int EVIDENCE_GROUP_COUNT = 5;
    /** Structural bound: 14 evidence fields per snapshot (§ layout). */
    private static final int EVIDENCE_FIELD_COUNT = 14;

    private AssessmentSnapshotStore store;
    private final Path filePath;

    /**
     * Deterministic failure-injection hook for tests (F-04): when set, the
     * named failure points throw instead of performing the real operation.
     * Production code never sets a hook. Points: {@code TEMP_WRITE},
     * {@code TEMP_FORCE}, {@code ATOMIC_MOVE}, {@code DESTINATION_VERIFY}.
     */
    private String injectedFailurePoint;

    /** Sets (or clears with null) the deterministic failure-injection point. */
    void setInjectedFailurePoint(String failurePoint) {
        this.injectedFailurePoint = failurePoint;
    }

    private void injectFailure(String point) throws IOException {
        if (point.equals(injectedFailurePoint)) {
            throw new IOException("Injected failure at " + point + " (test-controlled).");
        }
    }

    /** Creates a repository bound to the given file, backed by {@link AssessmentSnapshotStore}. */
    public AssessmentSnapshotRepository(Path filePath, int initialCapacity) {
        if (filePath == null) {
            throw new IllegalArgumentException("filePath is required.");
        }
        this.filePath = filePath;
        this.store = new AssessmentSnapshotStore(Math.max(1, initialCapacity));
    }

    public Path getFilePath() {
        return filePath;
    }

    public int getSnapshotCount() {
        return store.size();
    }

    /** @return a defensive copy of the snapshots in append order */
    public AssessmentSnapshot[] getAll() {
        return store.getAll();
    }

    /** Finds a snapshot by SnapshotID (linear search). */
    public AssessmentSnapshot findBySnapshotId(String snapshotId) {
        return store.findBySnapshotId(snapshotId);
    }

    /** @return the position of the snapshot with the given ID, or -1 */
    public int indexOfSnapshotId(String snapshotId) {
        return store.indexOfSnapshotId(snapshotId);
    }

    /**
     * Appends a snapshot to the in-memory register; duplicate SnapshotID is
     * rejected (I-2).
     */
    public void append(AssessmentSnapshot snapshot) {
        if (snapshot == null) {
            throw new IllegalArgumentException("snapshot must not be null.");
        }
        if (store.findBySnapshotId(snapshot.getSnapshotId()) != null) {
            throw new IllegalArgumentException("Duplicate SnapshotID.");
        }
        store.append(snapshot);
    }

    /** Replaces the snapshot at the position with the approved replacement. */
    public void replace(int index, AssessmentSnapshot replacement) {
        store.replace(index, replacement);
    }

    /** Replaces the in-memory register with the candidate array (publication). */
    public void publish(AssessmentSnapshot[] candidateSnapshots) {
        if (candidateSnapshots == null) {
            throw new IllegalArgumentException("candidateSnapshots must not be null.");
        }
        AssessmentSnapshotStore replacement =
                new AssessmentSnapshotStore(Math.max(1, candidateSnapshots.length));
        for (int i = 0; i < candidateSnapshots.length; i++) {
            AssessmentSnapshot candidate = candidateSnapshots[i];
            if (candidate == null) {
                throw new IllegalArgumentException(
                        "candidateSnapshots must not contain null entries.");
            }
            if (replacement.findBySnapshotId(candidate.getSnapshotId()) != null) {
                throw new IllegalArgumentException(
                        "Duplicate SnapshotID in candidateSnapshots: "
                                + candidate.getSnapshotId() + ".");
            }
            replacement.append(candidate);
        }
        this.store = replacement;
    }

    /**
     * Loads and validates the file, returning candidate snapshots. A
     * missing file is reported (not treated as empty history).
     */
    public AssessmentSnapshot[] loadCandidates() throws IOException,
            PersistenceFormatException {
        if (!Files.isRegularFile(filePath)) {
            throw new PersistenceFormatException(
                    "Required file is missing: " + filePath + ".");
        }
        String[] lines = TxtRecordCodec.readLines(filePath);
        if (lines.length == 0) {
            throw new PersistenceFormatException("Missing schema header.");
        }
        TxtRecordCodec.validateHeader(lines[0], ENTITY_NAME, SCHEMA_VERSION);
        AssessmentSnapshot[] candidates = new AssessmentSnapshot[lines.length - 1];
        int loaded = 0;
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].isEmpty()) {
                throw new PersistenceFormatException(
                        "Empty record line at file line " + (i + 1) + ".");
            }
            candidates[loaded++] = decodeRecord(lines[i]);
        }
        AssessmentSnapshot[] result = new AssessmentSnapshot[loaded];
        System.arraycopy(candidates, 0, result, 0, loaded);
        return result;
    }

    /** Persists every snapshot: header plus one encoded record per entry. */
    public void persistAll() throws IOException {
        AssessmentSnapshot[] all = store.getAll();
        String[] lines = new String[all.length + 1];
        lines[0] = TxtRecordCodec.encodeHeader(ENTITY_NAME, SCHEMA_VERSION);
        for (int i = 0; i < all.length; i++) {
            lines[i + 1] = encodeRecord(all[i]);
        }
        TxtRecordCodec.writeLines(filePath, lines);
    }

    /** Appends one encoded snapshot line and forces it to durable storage. */
    public void appendRecordLine(String encodedRecord) throws IOException {
        // The schema header is written before the first record when the
        // file does not yet exist (project convention: explicit headers).
        String line = "";
        if (!Files.isRegularFile(filePath)) {
            line = TxtRecordCodec.encodeHeader(ENTITY_NAME, SCHEMA_VERSION) + "\n";
        }
        line = line + encodedRecord + "\n";
        Files.write(filePath, line.getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.APPEND);
        force();
    }

    /** Forces file contents and metadata to durable storage. */
    public void force() throws IOException {
        try (java.nio.channels.FileChannel channel =
                java.nio.channels.FileChannel.open(filePath, StandardOpenOption.WRITE)) {
            channel.force(true);
        }
    }

    /**
     * Persists the candidate snapshot array with a crash-safe replacement
     * strategy (F-01): the candidate content is written to a unique
     * temporary file in the same directory, the temporary file is forced to
     * durable storage, and the destination is replaced with an atomic move
     * where the filesystem supports it (falling back to a non-atomic move
     * followed by a force of the destination, documented as the safe
     * fallback policy). The old destination is preserved whenever the
     * candidate write, force or replacement fails; the temporary file is
     * cleaned up in every outcome. Durability is best-effort at the
     * filesystem/OS level — hardware-level durability is not claimed.
     *
     * <p>The published in-memory register is not touched by this method;
     * the coordinator publishes the candidate array only after transaction
     * completion.</p>
     */
    public void persistCandidateArray(AssessmentSnapshot[] candidateSnapshots)
            throws IOException {
        if (candidateSnapshots == null) {
            throw new IllegalArgumentException("candidateSnapshots must not be null.");
        }
        String[] lines = new String[candidateSnapshots.length + 1];
        lines[0] = TxtRecordCodec.encodeHeader(ENTITY_NAME, SCHEMA_VERSION);
        for (int i = 0; i < candidateSnapshots.length; i++) {
            lines[i + 1] = encodeRecord(candidateSnapshots[i]);
        }
        replaceDestinationSafely(lines);
    }

    /**
     * Crash-safe destination replacement (F-01): write a unique temp file
     * in the destination's directory, force it, then atomically move it
     * over the destination. On any failure — including a filesystem that
     * does not support atomic replacement — the original destination is
     * untouched and the temp file is deleted. Unsupported atomic
     * replacement fails closed with a clear {@link IOException}: no
     * non-atomic fallback is attempted, because a plain move cannot
     * guarantee the original destination survives a crash mid-replacement.
     */
    private void replaceDestinationSafely(String[] lines) throws IOException {
        Path parent = filePath.toAbsolutePath().getParent();
        if (parent == null) {
            parent = filePath.toAbsolutePath();
        }
        Path temp = Files.createTempFile(parent, "snapshots", ".tmp");
        boolean moved = false;
        try {
            injectFailure("TEMP_WRITE");
            StringBuilder content = new StringBuilder();
            for (int i = 0; i < lines.length; i++) {
                if (i > 0) {
                    content.append('\n');
                }
                content.append(lines[i]);
            }
            Files.write(temp, content.toString().getBytes(StandardCharsets.UTF_8),
                    StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
            injectFailure("TEMP_FORCE");
            try (java.nio.channels.FileChannel channel =
                    java.nio.channels.FileChannel.open(temp, StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            injectFailure("ATOMIC_MOVE");
            try {
                Files.move(temp, filePath, StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
                moved = true;
            } catch (java.nio.file.AtomicMoveNotSupportedException atomicUnsupported) {
                // Fail closed: atomic replacement is unavailable, so a
                // crash-safe replacement cannot be guaranteed. The original
                // destination is preserved and the failure is propagated.
                throw new IOException("Atomic replacement is not supported for "
                        + filePath + "; the destination was left unchanged"
                        + " (fail closed).", atomicUnsupported);
            }
        } finally {
            if (!moved) {
                // The original destination is untouched; clean the temp file.
                Files.deleteIfExists(temp);
            }
        }
    }

    /**
     * Replaces the record line carrying the given SnapshotID in the
     * destination file, in place (same position, same count — never a
     * second record with the same SnapshotID). Idempotent when the line
     * is already the replacement.
     *
     * <p>Strict validation before any modification (F-02): the schema
     * header is validated; every record is decoded and validated; exactly
     * one existing record must carry the requested SnapshotID (duplicate
     * or missing identities fail closed); and the replacement record's
     * SnapshotID must equal the requested one. Record count and ordering
     * are preserved. On any validation failure the destination is left
     * untouched.</p>
     */
    public void replaceRecordLineInPlace(String snapshotId, String replacementLine)
            throws IOException, PersistenceFormatException {
        if (snapshotId == null || snapshotId.isBlank()) {
            throw new IllegalArgumentException("snapshotId is required.");
        }
        if (!Files.isRegularFile(filePath)) {
            throw new IOException("Snapshot destination file is missing: " + filePath + ".");
        }
        String[] lines = TxtRecordCodec.readLines(filePath);
        // Validate the schema header before touching the file.
        TxtRecordCodec.validateHeader(lines[0], ENTITY_NAME, SCHEMA_VERSION);
        // Decode and validate every record; find the target position and
        // reject duplicate identities before modification.
        int replaceIndex = -1;
        String[] seenIds = new String[lines.length];
        int seenCount = 0;
        for (int i = 1; i < lines.length; i++) {
            AssessmentSnapshot snapshot = decodeRecord(lines[i]);
            String id = snapshot.getSnapshotId();
            for (int j = 0; j < seenCount; j++) {
                if (seenIds[j].equals(id)) {
                    throw new PersistenceFormatException(
                            "Duplicate SnapshotID " + id + " in destination (fail closed).");
                }
            }
            seenIds[seenCount++] = id;
            if (id.equals(snapshotId)) {
                replaceIndex = i;
            }
        }
        if (replaceIndex < 0) {
            throw new IOException("Snapshot " + snapshotId
                    + " not found in destination during recovery replay (fail closed).");
        }
        // The replacement record must carry the requested SnapshotID.
        AssessmentSnapshot replacement = decodeRecord(replacementLine);
        if (!replacement.getSnapshotId().equals(snapshotId)) {
            throw new PersistenceFormatException("Replacement record SnapshotID "
                    + replacement.getSnapshotId() + " does not equal the requested "
                    + snapshotId + " (fail closed).");
        }
        if (lines[replaceIndex].equals(replacementLine)) {
            return; // idempotent: the replacement is already applied
        }
        // Same record count, same positions — only the target line changes.
        String[] updatedLines = new String[lines.length];
        System.arraycopy(lines, 0, updatedLines, 0, lines.length);
        updatedLines[replaceIndex] = replacementLine;
        replaceDestinationSafely(updatedLines);
    }

    // ---------- Encoding ----------

    /** Encodes one snapshot record. */
    public String encodeRecord(AssessmentSnapshot snapshot) {
        StringBuilder line = new StringBuilder();
        line.append(snapshot.getSnapshotId()).append('|')
                .append(snapshot.getRecordType()).append('|')
                .append(snapshot.getAssessmentId()).append('|')
                .append(snapshot.getGeneratedTimestamp()).append('|')
                .append(snapshot.getMetricRuleVersion()).append('|')
                .append(snapshot.getAggregateSourceStatus()).append('|')
                .append(escapeField(snapshot.getSnapshotPurpose())).append('|')
                .append(formatMonth(snapshot.getDataPeriod().getStartPeriod())).append('|')
                .append(formatMonth(snapshot.getDataPeriod().getEndPeriod())).append('|')
                .append(snapshot.getSourceReferenceCount());
        SourceReference[] sources = snapshot.getSourceReferences();
        for (SourceReference source : sources) {
            line.append('|').append(escapeField(encodeSource(source)));
        }
        line.append('|').append(EVIDENCE_GROUP_COUNT);
        // One nested evidence record covering all five groups.
        line.append('|').append(escapeField(encodeEvidence(snapshot.getRelevantValues())));
        return line.toString();
    }

    private String encodeSource(SourceReference source) {
        return source.getSourceId() + "|" + source.getOwnerFeature() + "|"
                + source.getSourceStatus();
    }

    private String encodeEvidence(RelevantValues values) {
        StringBuilder evidence = new StringBuilder();
        // Each metric/context/MNRI record is one escaped field (D-4).
        // Spending: ETIR, Spending Trend
        evidence.append(escapeField(encodeMetric(values.getSpending().getEtir()))).append('|')
                .append(escapeField(encodeContext(values.getSpending().getSpendingTrend())))
                .append('|');
        // Budget: BUR, BOF
        evidence.append(escapeField(encodeMetric(values.getBudget().getBur()))).append('|')
                .append(escapeField(encodeMetric(values.getBudget().getBof()))).append('|');
        // Savings: ESC, ESA, AME, AME status
        evidence.append(escapeField(encodeMetric(values.getSavings().getEsc()))).append('|')
                .append(escapeField(encodeContext(values.getSavings().getEsa()))).append('|')
                .append(valueOrToken(values.getSavings().getAverageMonthlyExpenses()))
                .append('|')
                .append(values.getSavings().getAverageMonthlyExpensesStatus().name())
                .append('|');
        // Debt: DCRI, PAS, ODTI, MNRI
        evidence.append(escapeField(encodeMetric(values.getDebt().getDcri()))).append('|')
                .append(escapeField(encodeMetric(values.getDebt().getPas()))).append('|')
                .append(escapeField(encodeMetric(values.getDebt().getOdti()))).append('|')
                .append(escapeField(encodeMnri(values.getDebt().getMnri()))).append('|');
        // Stability: NCF, ABC
        evidence.append(escapeField(encodeContext(values.getStability().getNcf())))
                .append('|')
                .append(escapeField(encodeContext(values.getStability().getAbc())));
        return evidence.toString();
    }

    private String encodeMetric(MetricResult metric) {
        StringBuilder field = new StringBuilder();
        field.append(metric.getIndicator().name()).append('|')
                .append(metric.getAvailability().name()).append('|')
                .append(valueOrToken(metric.getValue())).append('|')
                .append(metric.getSourceCount());
        SourceReference[] sources = metric.getSources();
        for (SourceReference source : sources) {
            field.append('|').append(escapeField(encodeSource(source)));
        }
        return field.toString();
    }

    private String encodeContext(ContextualEvidence context) {
        StringBuilder field = new StringBuilder();
        field.append(context.getIndicator().name()).append('|')
                .append(context.getAvailability().name()).append('|')
                .append(valueOrToken(context.getValue())).append('|')
                .append(escapeField(context.getDescription())).append('|')
                .append(context.getSourceCount());
        SourceReference[] sources = context.getSources();
        for (SourceReference source : sources) {
            field.append('|').append(escapeField(encodeSource(source)));
        }
        return field.toString();
    }

    private String encodeMnri(MnriResult mnri) {
        StringBuilder field = new StringBuilder();
        field.append(valueOrToken(mnri.getMonthlyAmount())).append('|')
                .append(mnri.getEligibility().name()).append('|')
                .append(mnri.getObservationCount()).append('|')
                .append(escapeField(mnri.getExclusionsApplied())).append('|')
                .append(mnri.getSourceCount());
        SourceReference[] sources = mnri.getSources();
        for (SourceReference source : sources) {
            field.append('|').append(escapeField(encodeSource(source)));
        }
        return field.toString();
    }

    private String valueOrToken(BigDecimal value) {
        return value == null ? "\\N" : value.toPlainString();
    }

    private String escapeField(String value) {
        return TxtRecordCodec.encodeRecord(new String[] {value});
    }

    private String formatMonth(YearMonth month) {
        return month.toString();
    }

    // ---------- Decoding ----------

    /** Decodes one snapshot record line. */
    public AssessmentSnapshot decodeRecord(String line) throws PersistenceFormatException {
        String[] f = TxtRecordCodec.decodeRecord(line);
        // 9 scalars + 1 source count + sources + 1 evidence count + evidence
        int sourceCountIndex = 9;
        if (f.length < sourceCountIndex + 2) {
            throw new PersistenceFormatException(
                    "Insufficient fields in snapshot record (sources section).");
        }
        int sourceCount = parseCount(f[sourceCountIndex], "sources", ENTITY_NAME);
        int evidenceCountIndex = sourceCountIndex + 1 + sourceCount;
        if (f.length < evidenceCountIndex + 1) {
            throw new PersistenceFormatException(
                    "Insufficient fields in snapshot record (evidence section).");
        }
        int evidenceGroupCount = parseCount(f[evidenceCountIndex], "evidence groups",
                ENTITY_NAME);
        if (evidenceGroupCount != EVIDENCE_GROUP_COUNT) {
            throw new PersistenceFormatException("Snapshot must carry exactly "
                    + EVIDENCE_GROUP_COUNT + " evidence groups, got " + evidenceGroupCount);
        }
        expectFieldCount(f, evidenceCountIndex + 1 + 1,
                ENTITY_NAME);
        SourceReference[] sources = new SourceReference[sourceCount];
        String[] sourceIds = new String[sourceCount];
        for (int i = 0; i < sourceCount; i++) {
            String[] s = TxtRecordCodec.decodeRecord(f[sourceCountIndex + 1 + i]);
            expectFieldCount(s, 3, "source reference");
            sources[i] = new SourceReference(s[0], s[1], s[2]);
            sourceIds[i] = s[0];
        }
        RelevantValues values = decodeEvidence(f[evidenceCountIndex + 1]);
        DataPeriod period = decodePeriod(f[7], f[8]);
        return new AssessmentSnapshot(f[0], f[1], sourceIds, f[3], values, period,
                f[4], f[5], sources, f[6], f[2]);
    }

    private RelevantValues decodeEvidence(String nested) throws PersistenceFormatException {
        String[] f = TxtRecordCodec.decodeRecord(nested);
        expectFieldCount(f, EVIDENCE_FIELD_COUNT, "relevant values");
        try {
            RelevantValues.SpendingEvidence spending = new RelevantValues.SpendingEvidence(
                    decodeMetric(f[0]), decodeContext(f[1]));
            RelevantValues.BudgetEvidence budget = new RelevantValues.BudgetEvidence(
                    decodeMetric(f[2]), decodeMetric(f[3]));
            RelevantValues.SavingsEvidence savings = new RelevantValues.SavingsEvidence(
                    decodeMetric(f[4]), decodeContext(f[5]),
                    decodeBigDecimalOrNull(f[6], "AME"),
                    AvailabilityStatus.valueOf(f[7]));
            RelevantValues.DebtEvidence debt = new RelevantValues.DebtEvidence(
                    decodeMetric(f[8]), decodeMetric(f[9]), decodeMetric(f[10]),
                    decodeMnri(f[11]));
            RelevantValues.StabilityEvidence stability =
                    new RelevantValues.StabilityEvidence(
                            decodeContext(f[12]), decodeContext(f[13]));
            return new RelevantValues(spending, budget, savings, debt, stability);
        } catch (IllegalArgumentException exception) {
            throw new PersistenceFormatException(
                    "Snapshot evidence failed domain validation: " + exception.getMessage(),
                    exception);
        }
    }

    private MetricResult decodeMetric(String nested) throws PersistenceFormatException {
        String[] f = TxtRecordCodec.decodeRecord(nested);
        int sourceCountIndex = 3;
        if (f.length < sourceCountIndex + 1) {
            throw new PersistenceFormatException(
                    "Insufficient fields in metric record (sources section).");
        }
        int sourceCount = parseCount(f[sourceCountIndex], "sources", f[0]);
        expectFieldCount(f, sourceCountIndex + 1 + sourceCount, "metric " + f[0]);
        SourceReference[] sources = new SourceReference[sourceCount];
        for (int i = 0; i < sourceCount; i++) {
            sources[i] = decodeSource(f[sourceCountIndex + 1 + i]);
        }
        return new MetricResult(IndicatorCode.valueOf(f[0]),
                decodeBigDecimalOrNull(f[2], "metric value"),
                AvailabilityStatus.valueOf(f[1]), sources);
    }

    private ContextualEvidence decodeContext(String nested)
            throws PersistenceFormatException {
        String[] f = TxtRecordCodec.decodeRecord(nested);
        int sourceCountIndex = 4;
        if (f.length < sourceCountIndex + 1) {
            throw new PersistenceFormatException(
                    "Insufficient fields in context record (sources section).");
        }
        int sourceCount = parseCount(f[sourceCountIndex], "sources", f[0]);
        expectFieldCount(f, sourceCountIndex + 1 + sourceCount, "context " + f[0]);
        SourceReference[] sources = new SourceReference[sourceCount];
        for (int i = 0; i < sourceCount; i++) {
            sources[i] = decodeSource(f[sourceCountIndex + 1 + i]);
        }
        return new ContextualEvidence(IndicatorCode.valueOf(f[0]),
                decodeBigDecimalOrNull(f[2], "context value"), f[3],
                AvailabilityStatus.valueOf(f[1]), sources);
    }

    private MnriResult decodeMnri(String nested) throws PersistenceFormatException {
        String[] f = TxtRecordCodec.decodeRecord(nested);
        int sourceCountIndex = 4;
        if (f.length < sourceCountIndex + 1) {
            throw new PersistenceFormatException(
                    "Insufficient fields in MNRI record (sources section).");
        }
        int sourceCount = parseCount(f[sourceCountIndex], "sources", "MNRI");
        expectFieldCount(f, sourceCountIndex + 1 + sourceCount, "MNRI");
        SourceReference[] sources = new SourceReference[sourceCount];
        for (int i = 0; i < sourceCount; i++) {
            sources[i] = decodeSource(f[sourceCountIndex + 1 + i]);
        }
        try {
            return new MnriResult(decodeBigDecimalOrNull(f[0], "MNRI amount"),
                    AvailabilityStatus.valueOf(f[1]),
                    Integer.parseInt(f[2]), f[3], sources);
        } catch (IllegalArgumentException exception) {
            throw new PersistenceFormatException(
                    "MNRI record failed domain validation: " + exception.getMessage(),
                    exception);
        }
    }

    private SourceReference decodeSource(String nested) throws PersistenceFormatException {
        String[] f = TxtRecordCodec.decodeRecord(nested);
        expectFieldCount(f, 3, "source reference");
        return new SourceReference(f[0], f[1], f[2]);
    }

    private DataPeriod decodePeriod(String start, String end)
            throws PersistenceFormatException {
        try {
            return new DataPeriod(YearMonth.parse(start), YearMonth.parse(end));
        } catch (DateTimeParseException | IllegalArgumentException exception) {
            throw new PersistenceFormatException(
                    "DataPeriod is invalid: " + start + ".." + end, exception);
        }
    }

    private BigDecimal decodeBigDecimalOrNull(String value, String field)
            throws PersistenceFormatException {
        if (value == null) {
            return null; // the codec already decoded the null token
        }
        return decodeBigDecimal(value, field);
    }

    private BigDecimal decodeBigDecimal(String value, String field)
            throws PersistenceFormatException {
        try {
            // Scale-preserving: no rounding or rescaling is applied (D-4).
            return new BigDecimal(value);
        } catch (NumberFormatException exception) {
            throw new PersistenceFormatException(
                    field + " is not a valid decimal: " + value, exception);
        }
    }

    private int parseCount(String value, String what, String context)
            throws PersistenceFormatException {
        long count;
        try {
            count = Long.parseLong(value);
        } catch (NumberFormatException exception) {
            throw new PersistenceFormatException(
                    what + " count is not a valid integer in " + context + ".", exception);
        }
        if (count < 0 || count > Integer.MAX_VALUE) {
            throw new PersistenceFormatException(
                    what + " count out of range in " + context + ": " + value);
        }
        return (int) count;
    }

    private void expectFieldCount(String[] fields, int expected, String what)
            throws PersistenceFormatException {
        if (fields.length != expected) {
            throw new PersistenceFormatException(what + " record has " + fields.length
                    + " fields; expected " + expected + ".");
        }
    }
}
