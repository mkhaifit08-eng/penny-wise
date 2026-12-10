package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import java.math.BigDecimal;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus;

/**
 * The immutable terminal output of one Financial Assessment run.
 *
 * <p>Carries the four FHS domain results as a fixed plain array with a
 * separate counter, the contextual Financial Stability evidence (Spending
 * Trend, ESA, NCF, ABC) as a fixed-capacity plain array with its own
 * counter, the overall FHS value-or-absent with its status, rule versions
 * and generation timestamp (F3-TD-01 §2.2). Snapshot-ready per spec §19.3;
 * persistence mapping is a later task.</p>
 */
public final class FinancialAssessmentResult {

    /** Fixed number of FHS domains per spec §3.1. */
    public static final int DOMAIN_CAPACITY = 4;

    /** Fixed capacity for contextual evidence: SPENDING_TREND, ESA, NCF, ABC. */
    public static final int CONTEXTUAL_EVIDENCE_CAPACITY = 4;

    private final AssessmentDomainResult[] domains;
    private final int domainCount;
    private final ContextualEvidence[] contextualEvidence;
    private final int contextualEvidenceCount;
    private final BigDecimal fhsValue;
    private final FhsStatus fhsStatus;
    private final String metricRuleVersion;
    private final String scoringRuleVersion;
    private final String generatedAt;
    private final SourceReference[] sources;
    private final int sourceCount;

    /**
     * Creates an assessment result.
     *
     * <p>The overall FHS status is validated against the four domain results
     * per spec §3.5: eligible domains are those with status ASSESSED or
     * PROVISIONAL; four eligible domains require {@code FhsStatus.ASSESSED},
     * two or three require {@code PROVISIONAL}, and fewer than two require
     * {@code NOT_PRODUCED} with no value. The FHS value presence follows the
     * same relationship.</p>
     *
     * @param domains exactly the four FHS domain results, one per
     *        {@link DomainCode}, in SPENDING, BUDGET, SAVINGS, DEBT order;
     *        elements non-null
     * @param contextualEvidence the Financial Stability context records;
     *        may be null, otherwise elements non-null and indicators unique
     * @param fhsValue the overall FHS value or null when no FHS is produced
     * @param fhsStatus the overall FHS status; required and consistent with
     *        the domain eligibility counts
     * @param metricRuleVersion the metric rule version used (spec §3.8)
     * @param scoringRuleVersion the scoring rule version used (spec §3.8)
     * @param generatedAt the generation timestamp, parseable as ISO-8601
     * @param sources aggregate provenance; may be null, elements non-null
     * @throws IllegalArgumentException on any invariant violation, including
     *         a wrong domain set, an FHS status inconsistent with the
     *         eligible-domain count, an FHS value/status inconsistency, a
     *         timestamp that is not a parseable ISO-8601 value, or blank
     *         rule versions
     */
    public FinancialAssessmentResult(AssessmentDomainResult[] domains,
            ContextualEvidence[] contextualEvidence, BigDecimal fhsValue, FhsStatus fhsStatus,
            String metricRuleVersion, String scoringRuleVersion, String generatedAt,
            SourceReference[] sources) {
        if (domains == null || domains.length != DOMAIN_CAPACITY) {
            throw new IllegalArgumentException(
                    "Exactly " + DOMAIN_CAPACITY + " domain results are required.");
        }
        DomainCode[] expected =
                {DomainCode.SPENDING, DomainCode.BUDGET, DomainCode.SAVINGS, DomainCode.DEBT};
        for (int i = 0; i < DOMAIN_CAPACITY; i++) {
            if (domains[i] == null) {
                throw new IllegalArgumentException("Domain results must not be null.");
            }
            if (domains[i].getDomain() != expected[i]) {
                throw new IllegalArgumentException(
                        "Domain results must cover SPENDING, BUDGET, SAVINGS, DEBT in order; "
                                + "position " + i + " holds " + domains[i].getDomain() + ".");
            }
        }
        if (contextualEvidence != null && contextualEvidence.length > CONTEXTUAL_EVIDENCE_CAPACITY) {
            throw new IllegalArgumentException("At most " + CONTEXTUAL_EVIDENCE_CAPACITY
                    + " contextual evidence records are supported.");
        }
        if (contextualEvidence != null) {
            for (ContextualEvidence evidence : contextualEvidence) {
                if (evidence == null) {
                    throw new IllegalArgumentException(
                            "Contextual evidence records must not be null.");
                }
                if (evidence.getIndicator().isCalibrated()) {
                    throw new IllegalArgumentException(
                            "Contextual evidence must not carry a calibrated indicator.");
                }
            }
            for (int i = 0; i < contextualEvidence.length; i++) {
                for (int j = i + 1; j < contextualEvidence.length; j++) {
                    if (contextualEvidence[i].getIndicator()
                            == contextualEvidence[j].getIndicator()) {
                        throw new IllegalArgumentException(
                                "Duplicate contextual indicator "
                                        + contextualEvidence[i].getIndicator() + ".");
                    }
                }
            }
        }
        if (fhsStatus == null) {
            throw new IllegalArgumentException("fhsStatus is required.");
        }
        if (fhsValue != null
                && (fhsValue.signum() < 0 || fhsValue.compareTo(BigDecimal.valueOf(100)) > 0)) {
            throw new IllegalArgumentException("FHS values must be within 0–100.");
        }
        if (fhsStatus == FhsStatus.NOT_PRODUCED && fhsValue != null) {
            throw new IllegalArgumentException(
                    "A NOT_PRODUCED FHS must not carry a value.");
        }
        if (fhsStatus != FhsStatus.NOT_PRODUCED && fhsValue == null) {
            throw new IllegalArgumentException(
                    "An " + fhsStatus + " FHS requires a value.");
        }
        FhsStatus requiredStatus = expectedFhsStatus(domains);
        if (fhsStatus != requiredStatus) {
            throw new IllegalArgumentException("With " + eligibleDomainCount(domains)
                    + " eligible domains the FHS status must be " + requiredStatus + ", got "
                    + fhsStatus + " (spec §3.5).");
        }
        if (metricRuleVersion == null || metricRuleVersion.isBlank()) {
            throw new IllegalArgumentException("metricRuleVersion is required.");
        }
        if (scoringRuleVersion == null || scoringRuleVersion.isBlank()) {
            throw new IllegalArgumentException("scoringRuleVersion is required.");
        }
        if (generatedAt == null) {
            throw new IllegalArgumentException("generatedAt is required.");
        }
        try {
            java.time.OffsetDateTime.parse(generatedAt);
        } catch (java.time.format.DateTimeParseException exception) {
            try {
                java.time.LocalDateTime.parse(generatedAt);
            } catch (java.time.format.DateTimeParseException alsoLocal) {
                throw new IllegalArgumentException(
                        "generatedAt must be a parseable ISO-8601 timestamp.", alsoLocal);
            }
        }

        this.domains = new AssessmentDomainResult[DOMAIN_CAPACITY];
        System.arraycopy(domains, 0, this.domains, 0, DOMAIN_CAPACITY);
        this.domainCount = DOMAIN_CAPACITY;
        if (contextualEvidence == null) {
            this.contextualEvidence = new ContextualEvidence[0];
            this.contextualEvidenceCount = 0;
        } else {
            this.contextualEvidence = new ContextualEvidence[contextualEvidence.length];
            System.arraycopy(contextualEvidence, 0, this.contextualEvidence, 0,
                    contextualEvidence.length);
            this.contextualEvidenceCount = contextualEvidence.length;
        }
        this.fhsValue = fhsValue;
        this.fhsStatus = fhsStatus;
        this.metricRuleVersion = metricRuleVersion;
        this.scoringRuleVersion = scoringRuleVersion;
        this.generatedAt = generatedAt;
        if (sources == null) {
            this.sources = new SourceReference[0];
            this.sourceCount = 0;
        } else {
            for (SourceReference source : sources) {
                if (source == null) {
                    throw new IllegalArgumentException("Source references must not be null.");
                }
            }
            this.sources = new SourceReference[sources.length];
            System.arraycopy(sources, 0, this.sources, 0, sources.length);
            this.sourceCount = sources.length;
        }
    }

    /**
     * Counts the domains eligible for FHS aggregation: those with status
     * ASSESSED or PROVISIONAL (spec §3.5 "eligible domains").
     */
    private static int eligibleDomainCount(AssessmentDomainResult[] domains) {
        int eligible = 0;
        for (AssessmentDomainResult domain : domains) {
            if (domain.getStatus() == DomainStatus.ASSESSED
                    || domain.getStatus() == DomainStatus.PROVISIONAL) {
                eligible++;
            }
        }
        return eligible;
    }

    /**
     * Derives the required FHS status from the eligible-domain count per
     * spec §3.5: 4 eligible → ASSESSED; 2–3 eligible → PROVISIONAL;
     * fewer than 2 → no FHS produced (NOT_PRODUCED representation).
     */
    private static FhsStatus expectedFhsStatus(AssessmentDomainResult[] domains) {
        int eligible = eligibleDomainCount(domains);
        if (eligible >= 4) {
            return FhsStatus.ASSESSED;
        }
        if (eligible >= 2) {
            return FhsStatus.PROVISIONAL;
        }
        return FhsStatus.NOT_PRODUCED;
    }

    /** @return a defensive copy of the four domain results */
    public AssessmentDomainResult[] getDomains() {
        AssessmentDomainResult[] copy = new AssessmentDomainResult[domainCount];
        System.arraycopy(domains, 0, copy, 0, domainCount);
        return copy;
    }

    /** @return the number of domain results retained (always 4) */
    public int getDomainCount() {
        return domainCount;
    }

    /**
     * @param domain the domain to retrieve
     * @return the domain result
     * @throws IllegalArgumentException if the domain is null
     * @throws java.util.NoSuchElementException if the domain is absent
     */
    public AssessmentDomainResult getDomain(DomainCode domain) {
        if (domain == null) {
            throw new IllegalArgumentException("domain is required.");
        }
        for (int i = 0; i < domainCount; i++) {
            if (domains[i].getDomain() == domain) {
                return domains[i];
            }
        }
        throw new java.util.NoSuchElementException("No result for domain " + domain + ".");
    }

    /** @return a defensive copy of the contextual evidence records */
    public ContextualEvidence[] getContextualEvidence() {
        ContextualEvidence[] copy = new ContextualEvidence[contextualEvidenceCount];
        System.arraycopy(contextualEvidence, 0, copy, 0, contextualEvidenceCount);
        return copy;
    }

    /** @return the number of contextual evidence records retained */
    public int getContextualEvidenceCount() {
        return contextualEvidenceCount;
    }

    /** @return the overall FHS value or null when no FHS was produced */
    public BigDecimal getFhsValue() {
        return fhsValue;
    }

    /** @return the overall FHS status */
    public FhsStatus getFhsStatus() {
        return fhsStatus;
    }

    /** @return the metric rule version used for this assessment */
    public String getMetricRuleVersion() {
        return metricRuleVersion;
    }

    /** @return the scoring rule version used for this assessment */
    public String getScoringRuleVersion() {
        return scoringRuleVersion;
    }

    /** @return the generation timestamp in ISO-8601 format */    public String getGeneratedAt() {
        return generatedAt;
    }

    /**
     * @return a defensive copy of the aggregate provenance references
     */
    public SourceReference[] getSources() {
        SourceReference[] copy = new SourceReference[sourceCount];
        System.arraycopy(sources, 0, copy, 0, sourceCount);
        return copy;
    }

    /** @return the number of retained provenance references */
    public int getSourceCount() {
        return sourceCount;
    }
}
