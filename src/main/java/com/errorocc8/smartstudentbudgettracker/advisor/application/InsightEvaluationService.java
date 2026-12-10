package com.errorocc8.smartstudentbudgettracker.advisor.application;

import java.math.BigDecimal;
import java.time.Instant;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentInput;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentEngine;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MetricResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightCategory;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightDetectionOrchestrator;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightDetector;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightRecord;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightTriggerType;
import com.errorocc8.smartstudentbudgettracker.advisor.insight.TriggerFingerprint;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;

/**
 * G03-01 — the production, evidence-based Financial Insight trigger
 * integration (spec §4.1–§4.5): consumes **validated financial evidence**
 * from an assembled {@link AssessmentInput} and its
 * {@code SupplementalEvidence} — never conversational queries, user
 * requests, or AI output (CF-02: AI explains; Java detects).
 *
 * <p>Evidence discipline (work order G03-02): every trigger requires its
 * evidence slots to be {@code AVAILABLE}; missing, stale, insufficient or
 * invalid evidence yields **no insight** — values are never zero-substituted
 * (BR-06). Duplicate suppression, recurrence-after-RESOLVED, the
 * dismissed-record §13.2 rules and persistence are delegated to the wired
 * {@link InsightDetectionOrchestrator} (spec §13.2, §4.5, §4.7).</p>
 *
 * <p>CR02 correction (evidence integrity): callers do not supply booleans or
 * ID arrays as "verified" F1 evidence. The DPPI trigger is driven by the
 * {@code AssessmentInput} debt evidence itself —
 * {@code monthlyDebtCommitments}/{@code totalOutstandingDebt} slot
 * availability — which was assembled from Feature 1 through the approved
 * evidence boundary. Caller-supplied facts are never accepted as
 * independently verified evidence.</p>
 *
 * <p>CR02 storage correction: all evaluation bookkeeping uses plain Java
 * arrays and separate counters — no Java Collections Framework (WIX1002
 * §4.2). Java remains authoritative (CF-01); severity is deterministic
 * (§4.4); detection is separate from notification (§4.6); persistence
 * failures are surfaced — never silently reported as success (CF-10).</p>
 */
public final class InsightEvaluationService {

    /** Metric Rule Version used for insight evidence provenance (spec §3.8). */
    public static final String METRIC_RULE_VERSION =
            FinancialAssessmentEngine.METRIC_RULE_VERSION;

    private final InsightDetectionOrchestrator orchestrator;

    /**
     * @param orchestrator the wired detection → lifecycle → persistence
     *        pipeline; must not be null
     */
    public InsightEvaluationService(InsightDetectionOrchestrator orchestrator) {
        if (orchestrator == null) {
            throw new IllegalArgumentException(
                    "orchestrator is required (production insight integration).");
        }
        this.orchestrator = orchestrator;
    }

    /** The result of one evidence evaluation. */
    public static final class EvaluationOutcome {
        private final InsightRecord[] generated;
        private final String[] skippedReasons;

        EvaluationOutcome(InsightRecord[] generated, String[] skippedReasons) {
            this.generated = generated;
            this.skippedReasons = skippedReasons;
        }

        /** @return the insights generated from genuine evidence (may be empty) */
        public InsightRecord[] getGenerated() {
            return generated;
        }

        /** @return the reasons each candidate trigger was skipped (evidence
         *        insufficient etc.); empty when all evaluated triggers fired */
        public String[] getSkippedReasons() {
            return skippedReasons;
        }

        /** @return true when at least one insight was generated */
        public boolean hasGeneratedInsights() {
            return generated.length > 0;
        }
    }

    private static InsightRecord[] emptyRecords() {
        return new InsightRecord[0];
    }

    private static String[] emptyStrings() {
        return new String[0];
    }

    /**
     * Evaluates the evidence-based BPI trigger: Budget Performance Insight —
     * a THRESHOLD trigger firing when the aggregate BUR crosses the approved
     * 100% boundary (spec §4.1 THRESHOLD_BASED; §3.2 B; §3.3 binary mapping).
     * Requires the BUR ratio to be available to scoring
     * ({@code SupplementalEvidence.burAvailableToScoring()}); missing,
     * insufficient or non-computable BUR evidence produces no insight.
     *
     * @param input the assembled, validated assessment evidence
     * @param supplemental the F3-owned supplemental evidence (BUR ratio)
     * @param period the evidence period (provenance)
     * @param detectedAt detection timestamp
     * @param insightId the identifier to use if a fresh record is created
     * @return the evaluation outcome for this trigger
     * @throws IOException when persistence fails (surfaced, never silently
     *         reported as success — CF-10)
     * @throws PersistenceFormatException on codec failure
     */
    public EvaluationOutcome evaluateBudgetPerformanceThreshold(
            AssessmentInput input, SupplementalEvidence supplemental,
            DataPeriod period, Instant detectedAt, String insightId)
            throws java.io.IOException, PersistenceFormatException {
        if (input == null || supplemental == null || period == null
                || detectedAt == null || insightId == null || insightId.isBlank()) {
            throw new IllegalArgumentException("input, supplemental, period,"
                    + " detectedAt and insightId are required.");
        }
        // Evidence eligibility (G03-02): BUR must be available to scoring.
        if (!supplemental.burAvailableToScoring() || supplemental.burRatio() == null) {
            return new EvaluationOutcome(emptyRecords(),
                    new String[] {"BPI THRESHOLD skipped: BUR evidence is not"
                            + " available to scoring"
                            + (supplemental.burNote() != null
                                    ? " (" + supplemental.burNote() + ")" : "")
                            + " — insufficient evidence produces no insight"
                            + " (spec §4.1)."});
        }
        BigDecimal bur = supplemental.burRatio();
        BigDecimal boundary = BigDecimal.valueOf(100);
        boolean crossed = bur.compareTo(boundary) > 0;
        if (!InsightDetector.thresholdTrigger(bur, boundary, crossed)) {
            return new EvaluationOutcome(emptyRecords(),
                    new String[] {"BPI THRESHOLD skipped: BUR " + bur.toPlainString()
                            + "% does not cross the 100% boundary."});
        }
        TriggerFingerprint fingerprint = new TriggerFingerprint(
                InsightCategory.BUDGET_PERFORMANCE_INSIGHT,
                InsightTriggerType.THRESHOLD,
                "Aggregate Budget Utilisation Ratio exceeds 100% of eligible"
                        + " monthly spending budgets",
                period.getStartPeriod().toString(),
                "BUR > 100% (F2 eligibility contract, D-5 verbatim ratio)");
        InsightRecord record = orchestrator.detectAndPersist(fingerprint,
                insightId, detectedAt,
                "BUR " + bur.toPlainString() + "% for period "
                        + period.getStartPeriod() + " (F2 verbatim ratio, "
                        + METRIC_RULE_VERSION + ")",
                InsightDetector.severity(true, 1, false, true));
        return new EvaluationOutcome(new InsightRecord[] {record}, emptyStrings());
    }

    /**
     * Evaluates the evidence-based FSI trigger: Financial Stability Insight —
     * a TREND trigger firing when negative net cash flow persists across at
     * least three eligible complete months (spec §4.1 TREND_BASED; §4.3
     * minimum trend history). Requires an assembled multi-month
     * {@code AssessmentInput} with at least three monthly NCF observations;
     * fewer observations → no insight (never fabricated).
     *
     * @param monthlyNetCashFlow per-month NCF observations, ordered oldest →
     *        newest; each element is one eligible complete month
     * @param detectedAt detection timestamp
     * @param insightId the identifier to use if a fresh record is created
     * @return the evaluation outcome for this trigger
     * @throws IOException when persistence fails (surfaced — CF-10)
     * @throws PersistenceFormatException on codec failure
     */
    public EvaluationOutcome evaluateFinancialStabilityTrend(
            BigDecimal[] monthlyNetCashFlow, Instant detectedAt, String insightId)
            throws java.io.IOException, PersistenceFormatException {
        if (monthlyNetCashFlow == null) {
            return new EvaluationOutcome(emptyRecords(),
                    new String[] {"FSI TREND skipped: no monthly NCF evidence"
                            + " supplied."});
        }
        boolean[] negativePerMonth = new boolean[monthlyNetCashFlow.length];
        for (int i = 0; i < monthlyNetCashFlow.length; i++) {
            BigDecimal ncf = monthlyNetCashFlow[i];
            if (ncf == null) {
                // Missing evidence for a month: the trend cannot be asserted —
                // treated as not-held for that month (no fabrication).
                negativePerMonth[i] = false;
                continue;
            }
            negativePerMonth[i] = ncf.signum() < 0;
        }
        if (!InsightDetector.trendTrigger(negativePerMonth)) {
            return new EvaluationOutcome(emptyRecords(),
                    new String[] {"FSI TREND skipped: negative net cash flow has"
                            + " not persisted across the minimum "
                            + InsightDetector.MIN_TREND_MONTHS
                            + " eligible months (spec §4.3)."});
        }
        TriggerFingerprint fingerprint = new TriggerFingerprint(
                InsightCategory.FINANCIAL_STABILITY_INSIGHT,
                InsightTriggerType.TREND,
                "Negative net cash flow persists across three or more eligible"
                        + " complete months",
                "NET_CASH_FLOW",
                "NCF < 0 for each of the last " + monthlyNetCashFlow.length
                        + " eligible months");
        InsightRecord record = orchestrator.detectAndPersist(fingerprint,
                insightId, detectedAt,
                "Negative NCF persisted across " + monthlyNetCashFlow.length
                        + " eligible months (F1-verified evidence, "
                        + METRIC_RULE_VERSION + ")",
                InsightDetector.severity(true, monthlyNetCashFlow.length, false,
                        true));
        return new EvaluationOutcome(new InsightRecord[] {record}, emptyStrings());
    }

    /**
     * Evaluates the evidence-based DPPI trigger: Debt and PayLater Pressure
     * Insight — an EVENT trigger firing when the **AssessmentInput debt
     * evidence** (assembled from Feature 1 through the approved evidence
     * boundary) shows verified outstanding debt with unverified or missing
     * commitment evidence — i.e. a real debt-pressure condition supported by
     * the assembled evidence, never a caller-asserted boolean (CR02
     * correction: caller-supplied booleans and ID arrays are not
     * independently verified F1 evidence).
     *
     * <p>Trigger conditions from the assembled evidence:</p>
     * <ul>
     *   <li>{@code totalOutstandingDebt} AVAILABLE with a positive value
     *       (verified debt exists — assembled from F1 through the approved
     *       boundary);</li>
     *   <li>{@code monthlyDebtCommitments} not AVAILABLE (commitments
     *       unverified — D-1 unresolved), so the pressure cannot be
     *       calibrated but the outstanding debt is real and verified.</li>
     * </ul>
     *
     * @param input the assembled, validated assessment evidence (debt slots
     *        assembled from F1)
     * @param period the evidence period (provenance)
     * @param detectedAt detection timestamp
     * @param insightId the identifier to use if a fresh record is created
     * @return the evaluation outcome for this trigger
     * @throws IOException when persistence fails (surfaced — CF-10)
     * @throws PersistenceFormatException on codec failure
     */
    public EvaluationOutcome evaluateDebtPressureEvent(AssessmentInput input,
            DataPeriod period, Instant detectedAt, String insightId)
            throws java.io.IOException, PersistenceFormatException {
        if (input == null || period == null || detectedAt == null
                || insightId == null || insightId.isBlank()) {
            throw new IllegalArgumentException("input, period, detectedAt and"
                    + " insightId are required.");
        }
        // Evidence eligibility from the assembled AssessmentInput debt slots.
        boolean verifiedDebtExists =
                input.getTotalOutstandingDebtStatus() == AvailabilityStatus.AVAILABLE
                && input.getTotalOutstandingDebt() != null
                && input.getTotalOutstandingDebt().signum() > 0;
        boolean commitmentsUnverified =
                input.getMonthlyDebtCommitmentsStatus()
                        != AvailabilityStatus.AVAILABLE;
        if (!verifiedDebtExists) {
            return new EvaluationOutcome(emptyRecords(),
                    new String[] {"DPPI EVENT skipped: no verified outstanding"
                            + " debt evidence (spec §4.1 — missing evidence is"
                            + " neither arrears nor no-arrears)."});
        }
        if (!commitmentsUnverified) {
            return new EvaluationOutcome(emptyRecords(),
                    new String[] {"DPPI EVENT skipped: debt commitments are"
                            + " verified; pressure is measurable by DCRI/ODTI"
                            + " rather than an uncalibrated pressure event."});
        }
        TriggerFingerprint fingerprint = new TriggerFingerprint(
                InsightCategory.DEBT_PAYLATER_PRESSURE_INSIGHT,
                InsightTriggerType.EVENT,
                "Verified outstanding debt with unverified monthly commitments"
                        + " (pressure uncalibratable)",
                period.getStartPeriod().toString(),
                "Total Outstanding Debt > 0 AVAILABLE with commitments"
                        + " unverified (D-1)");
        InsightRecord record = orchestrator.detectAndPersist(fingerprint,
                insightId, detectedAt,
                "Verified outstanding debt " + input.getTotalOutstandingDebt()
                        .toPlainString() + " with unverified monthly commitments"
                        + " for period " + period.getStartPeriod() + " ("
                        + METRIC_RULE_VERSION + ")",
                InsightDetector.severity(true, 1, true, false));
        return new EvaluationOutcome(new InsightRecord[] {record}, emptyStrings());
    }

    /**
     * Evaluates the evidence-based SPI trigger: Savings Progress Insight —
     * a THRESHOLD trigger firing when the emergency-savings coverage (ESC)
     * is below the approved low-coverage boundary, computed only when both
     * savings and AME evidence are AVAILABLE.
     *
     * @param input the assembled, validated assessment evidence
     * @param period the evidence period (provenance)
     * @param detectedAt detection timestamp
     * @param insightId the identifier to use if a fresh record is created
     * @return the evaluation outcome for this trigger
     * @throws IOException when persistence fails (surfaced — CF-10)
     * @throws PersistenceFormatException on codec failure
     */
    public EvaluationOutcome evaluateSavingsProgressThreshold(
            AssessmentInput input, DataPeriod period, Instant detectedAt,
            String insightId)
            throws java.io.IOException, PersistenceFormatException {
        if (input == null || period == null || detectedAt == null
                || insightId == null || insightId.isBlank()) {
            throw new IllegalArgumentException("input, period, detectedAt and"
                    + " insightId are required.");
        }
        if (input.getLiquidEmergencySavingsStatus() != AvailabilityStatus.AVAILABLE
                || input.getAverageMonthlyExpensesStatus()
                        != AvailabilityStatus.AVAILABLE) {
            return new EvaluationOutcome(emptyRecords(),
                    new String[] {"SPI THRESHOLD skipped: savings and AME"
                            + " evidence must both be AVAILABLE (spec §3.2 D)."});
        }
        BigDecimal ame = input.getAverageMonthlyExpenses();
        if (ame == null || input.getLiquidEmergencySavings() == null) {
            return new EvaluationOutcome(emptyRecords(),
                    new String[] {"SPI THRESHOLD skipped: savings and AME"
                            + " evidence must both be AVAILABLE (spec §3.2 D)."});
        }
        if (ame.signum() <= 0) {
            return new EvaluationOutcome(emptyRecords(),
                    new String[] {"SPI THRESHOLD skipped: AME is zero — coverage"
                            + " in months is INSUFFICIENT_DATA."});
        }
        BigDecimal escMonths = input.getLiquidEmergencySavings()
                .divide(ame, FinancialAssessmentEngine.DIVISION_CONTEXT);
        // Approved low-coverage boundary: below 1 month of coverage (spec §13.1 SPI;
        // O-1 owner-approved correction). Evaluated directly on the low side
        // (ESC < 1 month) to match evaluateSavingsProgressThresholdFromMetric,
        // preserving InsightDetector.thresholdTrigger's accepted high-side contract.
        BigDecimal boundary = BigDecimal.ONE;
        if (escMonths.compareTo(boundary) >= 0) {
            return new EvaluationOutcome(emptyRecords(),
                    new String[] {"SPI THRESHOLD skipped: ESC "
                            + escMonths.toPlainString()
                            + " months is at or above the 1-month low-coverage"
                            + " boundary."});
        }
        TriggerFingerprint fingerprint = new TriggerFingerprint(
                InsightCategory.SAVINGS_PROGRESS_INSIGHT,
                InsightTriggerType.THRESHOLD,
                "Emergency savings coverage falls below one month of expenses",
                period.getStartPeriod().toString(),
                "ESC < 1 month (Liquid Emergency Savings / AME)");
        InsightRecord record = orchestrator.detectAndPersist(fingerprint,
                insightId, detectedAt,
                "ESC " + escMonths.toPlainString() + " months for period "
                        + period.getStartPeriod() + " (" + METRIC_RULE_VERSION
                        + ")",
                InsightDetector.severity(true, 1, false, true));
        return new EvaluationOutcome(new InsightRecord[] {record}, emptyStrings());
    }

    /**
     * G03-A1 (additive): evaluates the evidence-based triggers from an
     * actual {@link FinancialAssessmentResult} produced by the G-02 scoring
     * engine over a validated {@link AssessmentInput}. The result's domain
     * indicator metrics (computed only from AVAILABLE evidence by the G-02
     * engine) are the authoritative evidence source for the BPI, SPI and
     * DPPI triggers; the FSI TREND trigger still requires per-month NCF
     * observations (externally supplied evidence — identified as such, not
     * production F1 aggregation). No assessment result is fabricated; no
     * query/AI content is accepted as evidence.
     */
    public EvaluationOutcome evaluateFromAssessmentResult(
            FinancialAssessmentResult result, AssessmentInput input,
            DataPeriod period, Instant detectedAt, String insightId,
            BigDecimal[] monthlyNetCashFlow)
            throws java.io.IOException, PersistenceFormatException {
        if (result == null || input == null || period == null || detectedAt == null
                || insightId == null || insightId.isBlank()) {
            throw new IllegalArgumentException("result, input, period,"
                    + " detectedAt and insightId are required.");
        }
        MetricResult bur = metricOf(result,
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common
                        .DomainCode.BUDGET,
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common
                        .IndicatorCode.BUR);
        MetricResult esc = metricOf(result,
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common
                        .DomainCode.SAVINGS,
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common
                        .IndicatorCode.ESC);

        // Plain-array accumulation with separate counters (no JCF).
        InsightRecord[] generated = new InsightRecord[8];
        int generatedCount = 0;
        String[] skips = new String[16];
        int skipCount = 0;
        EvaluationOutcome outcome;

        // 1. BPI THRESHOLD from the result's BUR metric.
        if (bur != null && bur.getAvailability() == AvailabilityStatus.AVAILABLE
                && bur.getValue() != null) {
            outcome = evaluateBudgetPerformanceThresholdFromMetric(bur, period,
                    detectedAt, insightId);
            generatedCount = append(generated, generatedCount,
                    outcome.getGenerated());
            skipCount = append(skips, skipCount, outcome.getSkippedReasons());
        } else {
            skipCount = append(skips, skipCount, new String[] {
                    "BPI THRESHOLD skipped: BUR metric is not AVAILABLE in the"
                    + " assessment result."});
        }

        // 2. SPI THRESHOLD from the result's ESC metric.
        if (esc != null && esc.getAvailability() == AvailabilityStatus.AVAILABLE
                && esc.getValue() != null) {
            outcome = evaluateSavingsProgressThresholdFromMetric(esc, period,
                    detectedAt, derivedId(insightId, "SPI"));
            generatedCount = append(generated, generatedCount,
                    outcome.getGenerated());
            skipCount = append(skips, skipCount, outcome.getSkippedReasons());
        } else {
            skipCount = append(skips, skipCount, new String[] {
                    "SPI THRESHOLD skipped: ESC metric is not AVAILABLE in the"
                    + " assessment result."});
        }

        // 3. DPPI EVENT from the AssessmentInput debt slots (same evidence
        //    rule as the input-based path).
        outcome = evaluateDebtPressureEvent(input, period, detectedAt,
                derivedId(insightId, "DPPI"));
        generatedCount = append(generated, generatedCount, outcome.getGenerated());
        skipCount = append(skips, skipCount, outcome.getSkippedReasons());

        // 4. FSI TREND from the externally supplied monthly NCF observations
        //    (identified as caller-supplied evidence, not production F1
        //    aggregation).
        if (monthlyNetCashFlow != null) {
            outcome = evaluateFinancialStabilityTrend(monthlyNetCashFlow,
                    detectedAt, derivedId(insightId, "FSI"));
            generatedCount = append(generated, generatedCount,
                    outcome.getGenerated());
            skipCount = append(skips, skipCount, outcome.getSkippedReasons());
        } else {
            skipCount = append(skips, skipCount, new String[] {
                    "FSI TREND skipped: no monthly NCF observations supplied."});
        }

        String[] exactSkips = new String[skipCount];
        System.arraycopy(skips, 0, exactSkips, 0, skipCount);
        InsightRecord[] exactGenerated = new InsightRecord[generatedCount];
        System.arraycopy(generated, 0, exactGenerated, 0, generatedCount);
        return new EvaluationOutcome(exactGenerated, exactSkips);
    }

    /** Extracts a metric result by indicator from the result's domain carriers. */
    private static MetricResult metricOf(FinancialAssessmentResult result,
            com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode
                    domain,
            com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode
                    indicator) {
        com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                .AssessmentDomainResult domainResult = result.getDomain(domain);
        for (com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment
                .IndicatorResult indicatorResult : domainResult.getIndicators()) {
            if (indicatorResult.getKind()
                    == com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.IndicatorResult.IndicatorKind.CALIBRATED
                    && indicatorResult.getMetric() != null
                    && indicatorResult.getMetric().getIndicator() == indicator) {
                return indicatorResult.getMetric();
            }
        }
        return null;
    }

    /**
     * BPI THRESHOLD evaluation from an already-validated BUR metric (G03-A1).
     */
    private EvaluationOutcome evaluateBudgetPerformanceThresholdFromMetric(
            MetricResult bur, DataPeriod period, Instant detectedAt,
            String insightId) throws java.io.IOException,
            PersistenceFormatException {
        BigDecimal boundary = BigDecimal.valueOf(100);
        boolean crossed = bur.getValue().compareTo(boundary) > 0;
        if (!InsightDetector.thresholdTrigger(bur.getValue(), boundary, crossed)) {
            return new EvaluationOutcome(emptyRecords(),
                    new String[] {"BPI THRESHOLD skipped: BUR "
                    + bur.getValue().toPlainString()
                    + "% does not cross the 100% boundary."});
        }
        TriggerFingerprint fingerprint = new TriggerFingerprint(
                InsightCategory.BUDGET_PERFORMANCE_INSIGHT,
                InsightTriggerType.THRESHOLD,
                "Aggregate Budget Utilisation Ratio exceeds 100% of eligible"
                + " monthly spending budgets",
                period.getStartPeriod().toString(),
                "BUR > 100% (assessment-result metric, D-5 verbatim ratio)");
        InsightRecord record = orchestrator.detectAndPersist(fingerprint,
                insightId, detectedAt,
                "BUR " + bur.getValue().toPlainString() + "% for period "
                + period.getStartPeriod() + " (assessment-result metric, "
                + METRIC_RULE_VERSION + ")",
                InsightDetector.severity(true, 1, false, true));
        return new EvaluationOutcome(new InsightRecord[] {record}, emptyStrings());
    }

    /**
     * SPI THRESHOLD evaluation from an already-validated ESC metric (G03-A1).
     */
    private EvaluationOutcome evaluateSavingsProgressThresholdFromMetric(
            MetricResult esc, DataPeriod period, Instant detectedAt,
            String insightId) throws java.io.IOException,
            PersistenceFormatException {
        BigDecimal boundary = BigDecimal.ONE;
        // Low-side crossing: the approved InsightDetector.thresholdTrigger
        // contract expresses high-side crossings only (value above boundary),
        // so the low-coverage SPI direction is evaluated directly here
        // against the same approved 1-month threshold (spec §13.1 SPI).
        if (esc.getValue().compareTo(boundary) >= 0) {
            return new EvaluationOutcome(emptyRecords(),
                    new String[] {"SPI THRESHOLD skipped: ESC "
                    + esc.getValue().toPlainString()
                    + " months is at or above the 1-month low-coverage boundary."});
        }
        TriggerFingerprint fingerprint = new TriggerFingerprint(
                InsightCategory.SAVINGS_PROGRESS_INSIGHT,
                InsightTriggerType.THRESHOLD,
                "Emergency savings coverage falls below one month of expenses",
                period.getStartPeriod().toString(),
                "ESC < 1 month (assessment-result metric)");
        InsightRecord record = orchestrator.detectAndPersist(fingerprint,
                insightId, detectedAt,
                "ESC " + esc.getValue().toPlainString() + " months for period "
                + period.getStartPeriod() + " (assessment-result metric, "
                + METRIC_RULE_VERSION + ")",
                InsightDetector.severity(true, 1, false, true));
        return new EvaluationOutcome(new InsightRecord[] {record}, emptyStrings());
    }

    /**
     * Full evaluation over the mandated trigger set for one assessment
     * evidence snapshot (G03-01/02): evaluates **all four** evidence-based
     * triggers — BPI THRESHOLD, SPI THRESHOLD, DPPI EVENT (from the
     * assembled debt evidence) and FSI TREND (from the caller-supplied
     * per-month NCF observations) — against genuine AVAILABLE evidence;
     * insufficient evidence yields the skip reasons and no insight.
     *
     * <p>Storage: plain arrays and counters for all accumulation — no Java
     * Collections (WIX1002 §4.2, CR02 correction).</p>
     *
     * @param input the assembled, validated assessment evidence
     * @param supplemental the F3-owned supplemental evidence
     * @param period the evidence period
     * @param monthlyNetCashFlow per-month NCF observations for the FSI TREND
     *        trigger (from validated F1 evidence; may be null — the FSI
     *        trigger is then skipped as insufficient)
     * @param detectedAt detection timestamp
     * @param insightId the identifier for a fresh record (consumed by the
     *        first trigger that fires; later triggers receive derived ids)
     * @return the combined evaluation outcome
     * @throws IOException when persistence fails (surfaced — CF-10)
     * @throws PersistenceFormatException on codec failure
     */
    public EvaluationOutcome evaluateAll(AssessmentInput input,
            SupplementalEvidence supplemental, DataPeriod period,
            BigDecimal[] monthlyNetCashFlow, Instant detectedAt,
            String insightId)
            throws java.io.IOException, PersistenceFormatException {
        if (input == null || supplemental == null || period == null
                || detectedAt == null || insightId == null || insightId.isBlank()) {
            throw new IllegalArgumentException("input, supplemental, period,"
                    + " detectedAt and insightId are required.");
        }
        // Plain-array accumulation with separate counters (no JCF).
        InsightRecord[] generated = new InsightRecord[8];
        int generatedCount = 0;
        String[] skips = new String[16];
        int skipCount = 0;

        EvaluationOutcome outcome;

        // 1. BPI THRESHOLD (BUR > 100%, F2 verbatim).
        outcome = evaluateBudgetPerformanceThreshold(input, supplemental,
                period, detectedAt, insightId);
        generatedCount = append(generated, generatedCount, outcome.getGenerated());
        skipCount = append(skips, skipCount, outcome.getSkippedReasons());

        // 2. SPI THRESHOLD (ESC < 1 month).
        outcome = evaluateSavingsProgressThreshold(input, period, detectedAt,
                derivedId(insightId, "SPI"));
        generatedCount = append(generated, generatedCount, outcome.getGenerated());
        skipCount = append(skips, skipCount, outcome.getSkippedReasons());

        // 3. DPPI EVENT (from the assembled debt evidence).
        outcome = evaluateDebtPressureEvent(input, period, detectedAt,
                derivedId(insightId, "DPPI"));
        generatedCount = append(generated, generatedCount, outcome.getGenerated());
        skipCount = append(skips, skipCount, outcome.getSkippedReasons());

        // 4. FSI TREND (NCF < 0 across ≥3 eligible months).
        outcome = evaluateFinancialStabilityTrend(monthlyNetCashFlow, detectedAt,
                derivedId(insightId, "FSI"));
        generatedCount = append(generated, generatedCount, outcome.getGenerated());
        skipCount = append(skips, skipCount, outcome.getSkippedReasons());

        // Deduplicate skip reasons (plain-array, counter-based).
        String[] uniqueSkips = new String[skipCount];
        int uniqueCount = 0;
        for (int i = 0; i < skipCount; i++) {
            boolean seen = false;
            for (int j = 0; j < uniqueCount; j++) {
                if (uniqueSkips[j].equals(skips[i])) {
                    seen = true;
                    break;
                }
            }
            if (!seen) {
                uniqueSkips[uniqueCount++] = skips[i];
            }
        }
        String[] exactSkips = new String[uniqueCount];
        System.arraycopy(uniqueSkips, 0, exactSkips, 0, uniqueCount);

        InsightRecord[] exactGenerated = new InsightRecord[generatedCount];
        System.arraycopy(generated, 0, exactGenerated, 0, generatedCount);
        return new EvaluationOutcome(exactGenerated, exactSkips);
    }

    private static String derivedId(String insightId, String trigger) {
        return insightId + "-" + trigger;
    }

    /** Appends additions into the target array at the given count; returns
     * the new count (array must have capacity; grown by the caller). */
    private static int append(InsightRecord[] target, int count,
            InsightRecord[] additions) {
        for (InsightRecord addition : additions) {
            target[count++] = addition;
        }
        return count;
    }

    private static int append(String[] target, int count, String[] additions) {
        for (String addition : additions) {
            target[count++] = addition;
        }
        return count;
    }
}
