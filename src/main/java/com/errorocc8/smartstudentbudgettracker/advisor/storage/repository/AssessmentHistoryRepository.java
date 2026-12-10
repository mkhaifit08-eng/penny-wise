package com.errorocc8.smartstudentbudgettracker.advisor.storage.repository;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.format.DateTimeParseException;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentDomainResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.ContextualEvidence;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.IndicatorResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MetricResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.PersistedAssessmentRecord;

import java.time.LocalDateTime;

/**
 * TXT repository for {@code f3_assessments.txt} (schema version 1,
 * WP04-03B/03C): maps {@link PersistedAssessmentRecord}s to pipe-delimited
 * records via the existing {@code TxtRecordCodec} and the approved nested
 * serialisation grammar (D-4): fixed field order, count-then-elements
 * nested records, strict field-count validation at every level,
 * scale-preserving BigDecimal encoding. Linear-search lookups. This
 * repository never commits assessment/snapshot pairs independently — the
 * {@code AssessmentTransactionCoordinator} owns the transaction boundary.
 *
 * <p>Record layout (F3_ASSESSMENTS, 8 top-level fields):
 * {@code assessmentId | snapshotId | generatedAt | fhsValue(\N when absent)
 * | fhsStatus | metricRuleVersion | scoringRuleVersion | 4|<domain>|<domain>|<domain>|<domain>}
 * where each domain record is
 * {@code code|status|score(\N)|coverage|reasons-count|reason…|indicators-count|<indicator>…}
 * and each indicator record is
 * {@code kind|indicator|availability|value(\N)|score-or-reason|sources-count|<source>…}.</p>
 */
public final class AssessmentHistoryRepository {

    /** Approved entity name and schema version. */
    public static final String ENTITY_NAME = "F3_ASSESSMENTS";
    public static final int SCHEMA_VERSION = 1;
    /** Structural bound: fixed four-domain model (spec §3.1). */
    private static final int DOMAIN_COUNT = 4;

    private PersistedAssessmentRecord[] records;
    private int recordCount;
    private final Path filePath;

    /** Creates a repository bound to the given file. */
    public AssessmentHistoryRepository(Path filePath, int initialCapacity) {
        if (filePath == null) {
            throw new IllegalArgumentException("filePath is required.");
        }
        this.filePath = filePath;
        this.records = new PersistedAssessmentRecord[Math.max(1, initialCapacity)];
        this.recordCount = 0;
    }

    /** @return the bound file path */
    public Path getFilePath() {
        return filePath;
    }

    public int getRecordCount() {
        return recordCount;
    }

    /** @return a defensive copy of the persisted records in append order */
    public PersistedAssessmentRecord[] getAll() {
        PersistedAssessmentRecord[] copy = new PersistedAssessmentRecord[recordCount];
        System.arraycopy(records, 0, copy, 0, recordCount);
        return copy;
    }

    /** Finds a record by AssessmentID (linear search). */
    public PersistedAssessmentRecord findByAssessmentId(String assessmentId) {
        if (assessmentId == null) {
            return null;
        }
        for (int i = 0; i < recordCount; i++) {
            if (records[i].getAssessmentId().equals(assessmentId)) {
                return records[i];
            }
        }
        return null;
    }

    /** Finds a record by its paired SnapshotID (linear search). */
    public PersistedAssessmentRecord findBySnapshotId(String snapshotId) {
        if (snapshotId == null) {
            return null;
        }
        for (int i = 0; i < recordCount; i++) {
            if (records[i].getSnapshotId().equals(snapshotId)) {
                return records[i];
            }
        }
        return null;
    }

    /**
     * Appends a record to the in-memory register. Duplication of an
     * AssessmentID or SnapshotID is rejected (I-2).
     *
     * @throws IllegalArgumentException on null record or duplicate ID
     */
    public void append(PersistedAssessmentRecord record) {
        if (record == null) {
            throw new IllegalArgumentException("record must not be null.");
        }
        if (findByAssessmentId(record.getAssessmentId()) != null
                || findBySnapshotId(record.getSnapshotId()) != null) {
            throw new IllegalArgumentException("Duplicate AssessmentID or SnapshotID.");
        }
        if (recordCount == records.length) {
            grow();
        }
        records[recordCount] = record;
        recordCount++;
    }

    private void grow() {
        long candidate = (long) records.length + ((long) records.length >> 1) + 1L;
        PersistedAssessmentRecord[] grown = new PersistedAssessmentRecord[(int) candidate];
        System.arraycopy(records, 0, grown, 0, recordCount);
        records = grown;
    }

    /** Replaces the in-memory register with the candidate array (publication). */
    public void publish(PersistedAssessmentRecord[] candidateRecords) {
        if (candidateRecords == null) {
            throw new IllegalArgumentException("candidateRecords must not be null.");
        }
        this.records = new PersistedAssessmentRecord[Math.max(1, candidateRecords.length)];
        System.arraycopy(candidateRecords, 0, this.records, 0, candidateRecords.length);
        this.recordCount = candidateRecords.length;
    }

    /**
     * Loads and validates the file, returning the candidate records.
     * A missing file is reported to the caller (not treated as empty
     * history); schema or data problems throw.
     *
     * @throws IOException on read failure
     * @throws PersistenceFormatException on missing/malformed header or data
     */
    public PersistedAssessmentRecord[] loadCandidates() throws IOException,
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
        PersistedAssessmentRecord[] candidates = new PersistedAssessmentRecord[lines.length - 1];
        int loaded = 0;
        for (int i = 1; i < lines.length; i++) {
            if (lines[i].isEmpty()) {
                throw new PersistenceFormatException(
                        "Empty record line at file line " + (i + 1) + ".");
            }
            candidates[loaded++] = decodeRecord(lines[i]);
        }
        PersistedAssessmentRecord[] result = new PersistedAssessmentRecord[loaded];
        System.arraycopy(candidates, 0, result, 0, loaded);
        return result;
    }

    /**
     * Persists every record: header line plus one encoded record per entry.
     * Truncate-and-write; the caller (coordinator) owns durability forcing.
     */
    public void persistAll() throws IOException {
        String[] lines = new String[recordCount + 1];
        lines[0] = TxtRecordCodec.encodeHeader(ENTITY_NAME, SCHEMA_VERSION);
        for (int i = 0; i < recordCount; i++) {
            lines[i + 1] = encodeRecord(records[i]);
        }
        TxtRecordCodec.writeLines(filePath, lines);
    }

    /**
     * Appends one record line to the file (used by the coordinator during
     * the destination-write phase) and forces it to durable storage.
     */
    public void appendRecordLine(String encodedRecord) throws IOException {
        // The schema header is written before the first record when the
        // file does not yet exist (project convention: explicit headers).
        String line = "";
        if (!Files.isRegularFile(filePath)) {
            line = TxtRecordCodec.encodeHeader(ENTITY_NAME, SCHEMA_VERSION) + "\n";
        }
        line = line + encodedRecord + "\n";
        Files.write(filePath,
                line.getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                StandardOpenOption.APPEND);
        force();
    }

    /** Forces file contents and metadata to durable storage. */
    public void force() throws IOException {
        try (java.nio.channels.FileChannel channel =
                java.nio.channels.FileChannel.open(filePath,
                        StandardOpenOption.WRITE)) {
            channel.force(true);
        }
    }

    // ---------- Encoding (D-4 grammar) ----------

    /** Encodes one persisted assessment record. */
    public String encodeRecord(PersistedAssessmentRecord record) {
        FinancialAssessmentResult result = record.getResult();
        StringBuilder line = new StringBuilder();
        line.append(record.getAssessmentId()).append('|')
                .append(record.getSnapshotId()).append('|')
                .append(result.getGeneratedAt()).append('|')
                .append(valueOrToken(result.getFhsValue())).append('|')
                .append(result.getFhsStatus().name()).append('|')
                .append(result.getMetricRuleVersion()).append('|')
                .append(result.getScoringRuleVersion()).append('|')
                .append(DOMAIN_COUNT);
        AssessmentDomainResult[] domains = result.getDomains();
        for (int i = 0; i < DOMAIN_COUNT; i++) {
            line.append('|').append(escapeField(encodeDomain(domains[i])));
        }
        return line.toString();
    }

    private String encodeDomain(AssessmentDomainResult domain) {
        StringBuilder field = new StringBuilder();
        field.append(domain.getDomain().name()).append('|')
                .append(domain.getStatus().name()).append('|')
                .append(valueOrToken(domain.getDomainScore())).append('|')
                .append(escapeField(domain.getCoverageDisplay())).append('|');
        String[] reasons = domain.getExclusionReasons();
        field.append(reasons.length);
        for (String reason : reasons) {
            field.append('|').append(escapeField(reason));
        }
        IndicatorResult[] indicators = domain.getIndicators();
        field.append('|').append(indicators.length);
        for (IndicatorResult indicator : indicators) {
            field.append('|').append(escapeField(encodeIndicator(indicator)));
        }
        return field.toString();
    }

    private String encodeIndicator(IndicatorResult indicator) {
        StringBuilder field = new StringBuilder();
        if (indicator.getKind() == IndicatorResult.IndicatorKind.CALIBRATED) {
            MetricResult metric = indicator.getMetric();
            field.append("CALIBRATED").append('|')
                    .append(metric.getIndicator().name()).append('|')
                    .append(metric.getAvailability().name()).append('|')
                    .append(valueOrToken(metric.getValue())).append('|');
            if (indicator.getScore() != null) {
                field.append(valueOrToken(indicator.getScore()));
            } else {
                field.append(escapeField(indicator.getExclusionReason()));
            }
        } else {
            ContextualEvidence context = indicator.getContext();
            field.append("CONTEXT").append('|')
                    .append(context.getIndicator().name()).append('|')
                    .append(context.getAvailability().name()).append('|')
                    .append(valueOrToken(context.getValue())).append('|')
                    .append(escapeField(context.getDescription()));
        }
        SourceReference[] sources = indicatorSourceReferences(indicator);
        field.append('|').append(sources.length);
        for (SourceReference source : sources) {
            field.append('|').append(escapeField(encodeSourceReference(source)));
        }
        return field.toString();
    }

    private SourceReference[] indicatorSourceReferences(IndicatorResult indicator) {
        if (indicator.getKind() == IndicatorResult.IndicatorKind.CALIBRATED) {
            return indicator.getMetric().getSources();
        }
        return indicator.getContext().getSources();
    }

    private String encodeSourceReference(SourceReference source) {
        return source.getSourceId() + "|" + source.getOwnerFeature() + "|"
                + source.getSourceStatus();
    }

    private String valueOrToken(BigDecimal value) {
        return value == null ? "\\N" : value.toPlainString();
    }

    private String escapeField(String value) {
        // Reuse the codec's escaping by encoding a single-field record and
        // taking its deterministic output.
        return TxtRecordCodec.encodeRecord(new String[] {value});
    }

    // ---------- Decoding (D-4 grammar, strict) ----------

    /** Decodes one persisted assessment record line. */
    public PersistedAssessmentRecord decodeRecord(String line)
            throws PersistenceFormatException {
        String[] f = TxtRecordCodec.decodeRecord(line);
        expectFieldCount(f, 8 + DOMAIN_COUNT, "F3_ASSESSMENTS");
        FinancialAssessmentResult result = new FinancialAssessmentResult(
                new AssessmentDomainResult[] {
                        decodeDomain(f[8]), decodeDomain(f[9]),
                        decodeDomain(f[10]), decodeDomain(f[11])},
                null, decodeBigDecimalOrNull(f[3], "fhsValue"), decodeFhsStatus(f[4]),
                f[5], f[6], decodeTimestamp(f[2]), null);
        return new PersistedAssessmentRecord(f[0], f[1], result);
    }

    private AssessmentDomainResult decodeDomain(String nested)
            throws PersistenceFormatException {
        String[] f = TxtRecordCodec.decodeRecord(nested);
        if (f.length < 5) {
            throw new PersistenceFormatException(
                    "Domain record has too few fields (" + f.length + ").");
        }
        DomainCode domain = decodeEnum(f[0], DomainCode.class, "domain code");
        // 4 scalars + 1 reasons-count + reasons + 1 indicator-count + indicators
        int reasonCount = parseCount(f[4], "exclusion reasons", domain);
        int indicatorIndex = 5 + reasonCount;
        if (f.length < indicatorIndex + 1) {
            throw new PersistenceFormatException(
                    "Insufficient fields in domain record (reasons section).");
        }
        int indicatorCount = parseCount(f[indicatorIndex], "indicators",
                DomainCode.valueOf(f[0]));
        expectFieldCount(f, indicatorIndex + 1 + indicatorCount,
                "domain " + f[0]);
        IndicatorResult[] indicators = new IndicatorResult[indicatorCount];
        for (int i = 0; i < indicatorCount; i++) {
            indicators[i] = decodeIndicator(f[indicatorIndex + 1 + i]);
        }
        String[] reasons = new String[reasonCount];
        for (int i = 0; i < reasonCount; i++) {
            reasons[i] = f[5 + i];
        }
        return new AssessmentDomainResult(domain, indicators,
                decodeBigDecimalOrNull(f[2], "domainScore"),
                decodeEnum(f[1], DomainStatus.class, "domain status"), f[3], reasons);
    }

    private IndicatorResult decodeIndicator(String nested)
            throws PersistenceFormatException {
        String[] f = TxtRecordCodec.decodeRecord(nested);
        if (f.length < 6) {
            throw new PersistenceFormatException(
                    "Indicator record has too few fields (" + f.length + ").");
        }
        IndicatorCode indicator = decodeEnum(f[1], IndicatorCode.class, "indicator code");
        int sourceCountIndex = 5;
        int sourceCount = parseCount(f[sourceCountIndex], "sources", indicator);
        expectFieldCount(f, sourceCountIndex + 1 + sourceCount, "indicator " + f[1]);
        SourceReference[] sources = new SourceReference[sourceCount];
        for (int i = 0; i < sourceCount; i++) {
            sources[i] = decodeSourceReference(f[sourceCountIndex + 1 + i]);
        }
        AvailabilityStatus availability =
                decodeEnum(f[2], AvailabilityStatus.class, "availability");
        // The codec decodes the null token to Java null already.
        BigDecimal value = decodeBigDecimalOrNull(f[3], "metric value");
        if ("CALIBRATED".equals(f[0])) {
            MetricResult metric = new MetricResult(indicator, value,
                    availability, sources);
            if (f[4] == null) {
                throw new PersistenceFormatException(
                        "Calibrated indicator requires a score or exclusion reason.");
            }
            return IndicatorResult.ofCalibrated(metric,
                    decodeBigDecimal(f[4], "indicator score"), null);
        }
        ContextualEvidence context = new ContextualEvidence(indicator,
                value, f[4], availability, sources);
        return IndicatorResult.ofContext(context);
    }

    private SourceReference decodeSourceReference(String nested)
            throws PersistenceFormatException {
        String[] f = TxtRecordCodec.decodeRecord(nested);
        expectFieldCount(f, 3, "source reference");
        return new SourceReference(f[0], f[1], f[2]);
    }

    private FhsStatus decodeFhsStatus(String value) throws PersistenceFormatException {
        return decodeEnum(value, FhsStatus.class, "FHS status");
    }

    /** Decodes an enum value, converting unknown names to fail-closed. */
    private static <E extends Enum<E>> E decodeEnum(String value, Class<E> type,
            String what) throws PersistenceFormatException {
        if (value == null) {
            throw new PersistenceFormatException(what + " is missing.");
        }
        try {
            return Enum.valueOf(type, value);
        } catch (IllegalArgumentException exception) {
            throw new PersistenceFormatException("Unknown " + what + ": " + value,
                    exception);
        }
    }

    private String decodeTimestamp(String value) throws PersistenceFormatException {
        try {
            LocalDateTime.parse(value);
        } catch (DateTimeParseException exception) {
            // Accept the offset form too.
            try {
                java.time.OffsetDateTime.parse(value);
            } catch (DateTimeParseException also) {
                throw new PersistenceFormatException(
                        "generatedAt is not a parseable ISO-8601 timestamp.", also);
            }
        }
        return value;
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

    private int parseCount(String value, String what, Object context)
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
