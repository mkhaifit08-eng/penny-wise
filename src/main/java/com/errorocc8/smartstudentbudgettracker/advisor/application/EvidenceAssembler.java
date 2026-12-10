package com.errorocc8.smartstudentbudgettracker.advisor.application;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentInput;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MnriResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.EvidenceFamily;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.EvidenceItem;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.EvidencePayload;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.EvidenceRequest;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.EvidenceResult;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.Feature3EvidenceRetriever;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.SourceAvailability;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;

/**
 * The evidence assembly pipeline (WP06-04, CP-01 corrected): retrieves the
 * minimum F1/F2 evidence, validates it, maps it through
 * {@link AssessmentStatusMapper} into the {@link AssessmentInput} Builder
 * and builds the validated input. Scoring and snapshot capture are
 * deliberately NOT implemented (D-3 Option B binding): the pipeline stops
 * after successful construction and never touches the WP04 coordinator.
 *
 * <p>CP-01 corrections applied:</p>
 * <ul>
 *   <li><b>B01:</b> every evidence status translation routes through
 *       {@link AssessmentStatusMapper}; all six retrieval states stay
 *       distinct; UNAVAILABLE maps to MISSING-with-reason only; non-AVAILABLE
 *       slot values stay null (Builder {@code checked()} contract).</li>
 *   <li><b>B02:</b> the F1 available balance is mapped into its slot (never
 *       discarded); savings slots are mapped only from semantically
 *       corresponding values (liquid from the emergency balance; actual
 *       emergency savings stays MISSING — the payload exposes no
 *       emergency-specific actual and no duplication is fabricated); the
 *       F2 BUR ratio survives assembly verbatim in
 *       {@link SupplementalEvidence} for the scoring stage.</li>
 *   <li><b>B03:</b> multi-month aggregation — period-level financial slots
 *       aggregate across ALL retrieved months (income, expenses, refunds),
 *       never just the first month; an essential missing month downgrades
 *       the aggregate status with its reason; observation counts aggregate
 *       across all months.</li>
 *   <li><b>B04:</b> source provenance collects from every consumed
 *       identity-bearing item (F1 and F2, any availability, preserving the
 *       provenance's own lifecycle status), with dynamic growth via
 *       {@code System.arraycopy} — no silent truncation. Zero identity
 *       sources still fails assembly (D-6, never synthetic).</li>
 *   <li><b>B05:</b> D-7's provisional/full rule is PRESERVED in
 *       {@link SupplementalEvidence} (PROVISIONAL state exists for 1–2
 *       established months) while honestly unreachable today because F1
 *       provides no completeness mechanism; the {@code AssessmentInput}
 *       contract cannot represent a provisional AME, so no status is
 *       misused — AME stays INSUFFICIENT-null today.</li>
 *   <li><b>B06:</b> D-1 — the raw commitment frequency texts disclosed by
 *       the adapter's {@code INSUFFICIENT} {@code NoPayload} items are
 *       preserved verbatim in {@link SupplementalEvidence};
 *       {@code monthlyDebtCommitments} stays INSUFFICIENT-null; no
 *       vocabulary, no conversion, and no invented
 *       {@code F1DebtCommitmentPayload}.</li>
 *   <li><b>B07:</b> retrieval validation — every returned item's family must
 *       have been requested, the owner must match, month-scoped items must
 *       belong to the exact requested month, non-scoped items must not carry
 *       a period, every requested family must be accounted for (items or a
 *       disclosed issue), and duplicate single-valued items are rejected.
 *       Failures abort with clear stages; no exception swallowing.</li>
 * </ul>
 *
 * <p>Plain arrays and explicit counters only; no Java Collections
 * (WIX1002 §4.2).</p>
 */
public final class EvidenceAssembler {

    private static final int MAX_AME_MONTHS = 3;

    private final Feature3EvidenceRetriever f1;
    private final Feature3EvidenceRetriever f2;

    /**
     * @param f1 the F1 retrieval adapter (already wired to ready services)
     * @param f2 the F2 retrieval adapter (over the frozen F2ReadAdapter)
     */
    public EvidenceAssembler(Feature3EvidenceRetriever f1,
            Feature3EvidenceRetriever f2) {
        if (f1 == null || f2 == null) {
            throw new IllegalArgumentException(
                    "Both F1 and F2 retrievers are required.");
        }
        this.f1 = f1;
        this.f2 = f2;
    }

    /**
     * The outcome of one assembly operation: the validated input plus the
     * supplemental F3-owned evidence for the future scoring stage. A
     * failure carries the stage and reason; no partial input exists.
     */
    public record AssemblyOutcome(AssessmentInput input,
            SupplementalEvidence supplemental, String failedStage,
            String failureReason,
            java.math.BigDecimal[] monthlyNetCashFlow,
            java.time.YearMonth[] monthlyNetCashFlowPeriods) {

        public boolean isSuccess() {
            return input != null;
        }

        /** Backward-compatible 4-field constructor (null NCF arrays). */
        public AssemblyOutcome(AssessmentInput input,
                SupplementalEvidence supplemental, String failedStage,
                String failureReason) {
            this(input, supplemental, failedStage, failureReason, null, null);
        }
    }

    /**
     * Assembles the full assessment input for the given period.
     *
     * @param period the F3 domain period; a multi-month period triggers
     *        per-month retrieval of month-scoped families with F3-layer
     *        aggregation
     * @param f2BudgetPeriodIds the F2 budget-period record id per month key
     *        ({@code YearMonth.toString()}) — the caller's month-key
     *        discipline (CR-03 Option A rule 2)
     * @return the outcome; never null
     */
    public AssemblyOutcome assemble(DataPeriod period,
            java.util.function.Function<YearMonth, String> f2BudgetPeriodIds) {
        if (period == null) {
            throw new IllegalArgumentException("period is required.");
        }
        if (f2BudgetPeriodIds == null) {
            throw new IllegalArgumentException(
                    "f2BudgetPeriodIds is required (month-key discipline).");
        }
        // Stage 1: period validation
        if (period.getEndPeriod().isBefore(period.getStartPeriod())) {
            throw new IllegalArgumentException("Invalid period: end before start.");
        }

        // Stage 2: minimum evidence (approved full-assessment set)
        EvidenceRequirement[] requirements = EvidenceRequirement.fullAssessment();
        EvidenceFamily[] f1Families = familiesFor(requirements, "F1");
        EvidenceFamily[] f2Families = familiesFor(requirements, "F2");

        // Stage 3: retrieval — month-scoped F1 families per month (parallel
        // arrays, contiguous months), non-scoped families once, F2 once
        EvidenceResult f1NonScoped = retrieve(f1,
                request(nonScoped(f1Families), period, null));
        EvidenceFamily[] monthScoped = monthScoped(f1Families);
        int monthCount = monthsBetween(period.getStartPeriod(), period.getEndPeriod());
        EvidenceResult[] f1PerMonth = new EvidenceResult[monthCount];
        if (monthScoped.length > 0) {
            YearMonth month = period.getStartPeriod();
            for (int i = 0; i < monthCount; i++) {
                f1PerMonth[i] = retrieve(f1,
                        request(monthScoped, singleMonth(month), null));
                month = month.plusMonths(1);
            }
        }
        // WS-A3 (WP08 full-lifecycle): BUDGET_UTILISATION is month-scoped
        // evidence for BOF's category-month aggregation — retrieve it per
        // month over the assessment period (each with its own F2
        // budget-period id from the caller's month-key discipline), while
        // the non-utilisation F2 families (AGGREGATE_BUR etc.) stay on the
        // approved single-period request (design requirement E). Plain
        // arrays; no Collections.
        EvidenceFamily[] f2PeriodFamilies = nonScoped(f2Families);
        EvidenceFamily[] f2Utilisation = monthScoped(f2Families);
        EvidenceResult f2Result = retrieve(f2,
                request(f2PeriodFamilies.length > 0 ? f2PeriodFamilies : f2Families,
                        singleMonth(period.getStartPeriod()),
                        f2BudgetPeriodIds.apply(period.getStartPeriod())));
        EvidenceResult[] f2PerMonth = new EvidenceResult[monthCount];
        if (f2Utilisation.length > 0) {
            YearMonth f2Month = period.getStartPeriod();
            for (int i = 0; i < monthCount; i++) {
                f2PerMonth[i] = retrieve(f2,
                        request(f2Utilisation, singleMonth(f2Month),
                                f2BudgetPeriodIds.apply(f2Month)));
                f2Month = f2Month.plusMonths(1);
            }
        }

        // Stage 4 (B07): family/owner/period-alignment validation — each
        // result is validated against the families its own request carried
        String violation = validateRetrieval(f1NonScoped, nonScoped(f1Families),
                "F1", period, false);
        if (violation != null) {
            return new AssemblyOutcome(null, null, "retrieval-validation", violation);
        }
        YearMonth month = period.getStartPeriod();
        for (int i = 0; i < monthCount; i++) {
            if (f1PerMonth[i] != null) {
                violation = validateRetrieval(f1PerMonth[i], monthScoped, "F1",
                        singleMonth(month), true);
                if (violation != null) {
                    return new AssemblyOutcome(null, null, "retrieval-validation",
                            violation);
                }
            }
            month = month.plusMonths(1);
        }
        violation = validateRetrieval(f2Result, f2PeriodFamilies.length > 0
                ? f2PeriodFamilies : f2Families, "F2",
                singleMonth(period.getStartPeriod()), false);
        if (violation != null) {
            return new AssemblyOutcome(null, null, "retrieval-validation", violation);
        }
        month = period.getStartPeriod();
        for (int i = 0; i < monthCount; i++) {
            if (f2PerMonth[i] != null) {
                violation = validateRetrieval(f2PerMonth[i], f2Utilisation, "F2",
                        singleMonth(month), true);
                if (violation != null) {
                    return new AssemblyOutcome(null, null, "retrieval-validation",
                            violation);
                }
            }
            month = month.plusMonths(1);
        }

        // Stage 5 (B01): mapping through the authorised mapper + build
        return mapAndBuild(period, f1NonScoped, f1PerMonth, f2Result, f2PerMonth);
    }

    // ==================== retrieval helpers ====================

    private static EvidenceRequest request(EvidenceFamily[] families,
            DataPeriod period, String f2BudgetPeriodId) {
        if (families.length == 0) {
            return null;
        }
        return new EvidenceRequest(families, period, f2BudgetPeriodId, null);
    }

    private EvidenceResult retrieve(Feature3EvidenceRetriever retriever,
            EvidenceRequest request) {
        if (request == null) {
            return new EvidenceResult(new EvidenceItem[0],
                    new com.errorocc8.smartstudentbudgettracker.advisor.integration
                            .RetrievalIssue[0]);
        }
        return retriever.retrieve(request);
    }

    private static EvidenceFamily[] familiesFor(EvidenceRequirement[] requirements,
            String owner) {
        EvidenceFamily[] out = new EvidenceFamily[requirements.length];
        int n = 0;
        for (EvidenceRequirement requirement : requirements) {
            if (requirement.owner().equals(owner)) {
                boolean duplicate = false;
                for (int i = 0; i < n; i++) {
                    if (out[i] == requirement.family()) {
                        duplicate = true;
                        break;
                    }
                }
                if (!duplicate) {
                    out[n++] = requirement.family();
                }
            }
        }
        EvidenceFamily[] exact = new EvidenceFamily[n];
        System.arraycopy(out, 0, exact, 0, n);
        return exact;
    }

    private static EvidenceFamily[] nonScoped(EvidenceFamily[] families) {
        return filterScoped(families, false);
    }

    private static EvidenceFamily[] monthScoped(EvidenceFamily[] families) {
        return filterScoped(families, true);
    }

    private static EvidenceFamily[] filterScoped(EvidenceFamily[] families,
            boolean scoped) {
        EvidenceFamily[] out = new EvidenceFamily[families.length];
        int n = 0;
        for (EvidenceFamily family : families) {
            boolean isScoped = family.isF1MonthScopedRequest();
            if (isScoped == scoped) {
                out[n++] = family;
            }
        }
        EvidenceFamily[] exact = new EvidenceFamily[n];
        System.arraycopy(out, 0, exact, 0, n);
        return exact;
    }

    private static DataPeriod singleMonth(YearMonth month) {
        return new DataPeriod(month, month);
    }

    private static int monthsBetween(YearMonth start, YearMonth end) {
        return (end.getYear() - start.getYear()) * 12
                + (end.getMonthValue() - start.getMonthValue()) + 1;
    }

    /**
     * B07: validates family/owner/period alignment and family accounting.
     * Returns null when valid, otherwise a precise reason.
     */
    private static String validateRetrieval(EvidenceResult result,
            EvidenceFamily[] requestedFamilies, String expectedOwner,
            DataPeriod requestedPeriod, boolean monthScopedRequest) {
        if (result == null) {
            return null;
        }
        // (1) every returned family must have been requested
        for (EvidenceItem item : result.items()) {
            boolean requested = false;
            for (EvidenceFamily family : requestedFamilies) {
                if (family == item.family()) {
                    requested = true;
                    break;
                }
            }
            if (!requested) {
                return expectedOwner + " retrieval returned an unrequested "
                        + "family " + item.family();
            }
            // (2) owner must match
            if (!expectedOwner.equals(item.provenance().ownerFeature())) {
                return expectedOwner + " retrieval returned an item owned by "
                        + item.provenance().ownerFeature() + " (family "
                        + item.family() + ")";
            }
            // (3)/(4) period alignment: per-family scoping — a period-scoped
            // family's item must belong to the exact requested month; a
            // current-position/entity family's item must not carry an
            // artificial period
            YearMonth itemPeriod = item.period();
            boolean familyScoped = item.family().isF2PeriodScoped()
                    || item.family().isF1MonthScopedRequest();
            if (familyScoped) {
                if (!requestedPeriod.getStartPeriod().equals(itemPeriod)) {
                    return expectedOwner + " retrieval returned family "
                            + item.family() + " for month " + itemPeriod
                            + " but month " + requestedPeriod.getStartPeriod()
                            + " was requested";
                }
            } else if (itemPeriod != null) {
                return expectedOwner + " retrieval returned family "
                        + item.family() + " with an artificial period stamp "
                        + itemPeriod + " (current-position/entity evidence)";
            }
        }
        // (5) every requested family accounted for (items or a disclosed issue)
        for (EvidenceFamily family : requestedFamilies) {
            if (!result.represents(family)) {
                return expectedOwner + " retrieval returned no evidence and "
                        + "no disclosed issue for requested family " + family;
            }
        }
        // (6) duplicates for single-valued families are incompatible
        EvidenceFamily[] singleValued = new EvidenceFamily[] {
                EvidenceFamily.F1_PERIOD_SUMMARY, EvidenceFamily.F1_SAVINGS,
                EvidenceFamily.F1_AVAILABLE_BALANCE, EvidenceFamily.AGGREGATE_BUR };
        for (EvidenceFamily family : singleValued) {
            boolean requestedHere = false;
            for (EvidenceFamily requested : requestedFamilies) {
                if (requested == family) {
                    requestedHere = true;
                    break;
                }
            }
            if (requestedHere && count(result, family) > 1) {
                return expectedOwner + " retrieval returned duplicate items "
                        + "for single-valued family " + family;
            }
        }
        return null;
    }

    private static int count(EvidenceResult result, EvidenceFamily family) {
        int n = 0;
        for (EvidenceItem item : result.items()) {
            if (item.family() == family) {
                n++;
            }
        }
        return n;
    }

    // ==================== mapping + build ====================

    private AssemblyOutcome mapAndBuild(DataPeriod period,
            EvidenceResult f1NonScoped, EvidenceResult[] f1PerMonth,
            EvidenceResult f2Result, EvidenceResult[] f2PerMonth) {
        AssessmentInput.Builder builder = new AssessmentInput.Builder();
        // B04: dynamic-growth source collection (plain arrays + arraycopy)
        SourceBuffer buffer = new SourceBuffer(new SourceReference[16], 0);

        // ---- B02: available balance mapped into its slot ----
        EvidenceItem balanceItem = find(f1NonScoped, EvidenceFamily.F1_AVAILABLE_BALANCE);
        if (balanceItem != null) {
            AssessmentStatusMapper.SlotStatus status = AssessmentStatusMapper
                    .fromSourceAvailability(balanceItem.availability(),
                            noPayloadReason(balanceItem));
            builder.availableBalance(slotValue(balanceItem, status), status.status());
            buffer = addIdentitySource(buffer, balanceItem);
        } else {
            builder.availableBalance(null, AvailabilityStatus.MISSING);
        }

        // ---- B02: savings slots mapped only from corresponding values ----
        EvidenceItem savingsItem = find(f1NonScoped, EvidenceFamily.F1_SAVINGS);
        if (savingsItem != null
                && savingsItem.payload() instanceof EvidencePayload.F1SavingsPayload sp
                && savingsItem.availability() == SourceAvailability.AVAILABLE) {
            // liquid emergency savings: the payload's emergencyBalance
            builder.liquidEmergencySavings(sp.emergencyBalance(),
                    AvailabilityStatus.AVAILABLE);
            // actual emergency savings: the payload exposes NO
            // emergency-specific actual (only totalActualSavings — a
            // different concept); the limitation is preserved, no
            // duplication fabricated
            builder.actualEmergencySavings(null, AvailabilityStatus.MISSING);
            builder.emergencySavingsTarget(null, AvailabilityStatus.MISSING);
            String[] targetIds = sp.targetIds();
            for (String targetId : targetIds) {
                buffer = addSource(buffer, new SourceReference(targetId, "F1",
                        provenanceLifecycle(savingsItem)));
            }
        } else if (savingsItem != null) {
            AssessmentStatusMapper.SlotStatus status = AssessmentStatusMapper
                    .fromSourceAvailability(savingsItem.availability(),
                            noPayloadReason(savingsItem));
            builder.liquidEmergencySavings(null, status.status());
            builder.actualEmergencySavings(null, status.status());
            builder.emergencySavingsTarget(null, AvailabilityStatus.MISSING);
            buffer = addIdentitySource(buffer, savingsItem);
        } else {
            builder.liquidEmergencySavings(null, AvailabilityStatus.MISSING);
            builder.actualEmergencySavings(null, AvailabilityStatus.MISSING);
            builder.emergencySavingsTarget(null, AvailabilityStatus.MISSING);
        }

        // ---- debt applicability (CP-01 additional finding) ----
        buffer = mapDebtAccounts(builder, buffer, f1NonScoped);

        // ---- D-1 (B06): commitments from adapter INSUFFICIENT disclosures ----
        EvidenceItem[] commitments = items(f1NonScoped,
                EvidenceFamily.F1_DEBT_COMMITMENTS);
        String[] frequencyTexts = new String[commitments.length];
        int frequencyCount = 0;
        for (EvidenceItem commitment : commitments) {
            if (commitment.payload() instanceof EvidencePayload.NoPayload no) {
                // adapter-disclosed unverified item: quoted text from reason
                frequencyTexts[frequencyCount++] = extractQuoted(no.reason());
            }
            buffer = addIdentitySource(buffer, commitment);
        }
        if (commitments.length == 0) {
            builder.monthlyDebtCommitments(null, AvailabilityStatus.MISSING);
        } else {
            // WS-C2 (WP08): the accepted D-1 contract deliberately carries
            // no factual commitment payload while F1 lacks an authoritative
            // frequency vocabulary (pinned by the WP09-03R1 contract test).
            // The authorised mapper rule stands: unverified frequency =>
            // INSUFFICIENT, no monthly amount inferred. The proposed
            // canonical vocabulary for owner approval (spec basis: F1 spec
            // §11 "weekly, monthly, yearly or user-defined interval"; F3
            // spec §27 "known periodic expenses may be normalised monthly
            // as amount / interval months") is WEEKLY ×52/12, MONTHLY ×1,
            // QUARTERLY /3, YEARLY /12 — implemented in
            // monthlyCommitmentAmount and ready to activate once the owner
            // approves the vocabulary and the payload contract.
            String firstFrequency = frequencyCount > 0 ? frequencyTexts[0] : "";
            AssessmentStatusMapper.SlotStatus status =
                    AssessmentStatusMapper.unverifiedFrequency(firstFrequency);
            builder.monthlyDebtCommitments(null, status.status());
        }

        // ---- B02: BUR ratio verbatim; denominator never fabricated ----
        BigDecimal burRatio = null;
        String burNote = null;
        EvidenceItem burItem = find(f2Result, EvidenceFamily.AGGREGATE_BUR);
        if (burItem != null
                && burItem.payload() instanceof EvidencePayload.AggregateBurPayload bp
                && burItem.availability() == SourceAvailability.AVAILABLE) {
            burRatio = bp.bur(); // verbatim F2 value, preserved for scoring
        } else if (burItem != null) {
            burNote = "F2 aggregate BUR not computable ("
                    + burItem.availability() + ")";
        }
        // the ratio is consumed verbatim (SupplementalEvidence); the
        // aggregate-budget DENOMINATOR is not exposed by F2 — the slot
        // carries INSUFFICIENT (available-ratio case) or the mapped
        // non-AVAILABLE status, never AVAILABLE-without-a-value
        AssessmentStatusMapper.SlotStatus burSlot = burItem != null
                && burItem.availability() == SourceAvailability.AVAILABLE
                ? new AssessmentStatusMapper.SlotStatus(
                        AvailabilityStatus.INSUFFICIENT,
                        "F2 computes the BUR ratio verbatim; the aggregate "
                        + "eligible monthly budgets denominator is F2-internal "
                        + "and not exposed through the read boundary")
                : (burItem != null
                        ? AssessmentStatusMapper.fromSourceAvailability(
                                burItem.availability(), noPayloadReason(burItem))
                        : new AssessmentStatusMapper.SlotStatus(
                                AvailabilityStatus.MISSING,
                                "F2 aggregate BUR not retrieved"));
        builder.aggregateEligibleMonthlyBudgets(null, burSlot.status());
        // aggregate eligible net expenses: F2's internal eligibility basis
        // is not exposed — INSUFFICIENT, never zero
        builder.aggregateEligibleNetExpenses(null, AvailabilityStatus.INSUFFICIENT);
        // BOF: BLOCKED definition — MISSING (truthful)
        // ---- WS-A3 (WP08): BOF category-month aggregation from F2
        // utilisation evidence. Spec §3.2 C: BOF = Overrun Category-Months /
        // Eligible Budgeted Category-Months × 100%, minimum three eligible
        // complete category-month observations; eligibility follows the F2
        // contract — unbudgeted and zero-spending-budget categories are
        // never counted, and a row is eligible only when F2 reports it
        // AVAILABLE with a positive monthly budget. A row overruns when its
        // netExpenses exceed its monthlyBudget (F2's own verbatim values).
        // Plain arrays; no Collections.
        int eligibleCategoryMonths = 0;
        int overrunCategoryMonths = 0;
        if (f2PerMonth != null) {
            for (int i = 0; i < f2PerMonth.length; i++) {
                if (f2PerMonth[i] == null) {
                    continue;
                }
                EvidenceItem[] utilisationRows = items(f2PerMonth[i],
                        EvidenceFamily.BUDGET_UTILISATION);
                for (EvidenceItem row : utilisationRows) {
                    if (row.availability() == SourceAvailability.AVAILABLE
                            && row.payload() instanceof EvidencePayload.BudgetUtilisationPayload up
                            && !up.unbudgeted() && !up.zeroSpendingBudget()
                            && up.monthlyBudget() != null
                            && up.monthlyBudget().signum() > 0) {
                        eligibleCategoryMonths++;
                        if (up.netExpenses() != null
                                && up.netExpenses().compareTo(up.monthlyBudget()) > 0) {
                            overrunCategoryMonths++;
                        }
                    }
                }
            }
        }
        if (eligibleCategoryMonths >= 3) {
            builder.overrunCategoryMonths(
                    java.math.BigDecimal.valueOf(overrunCategoryMonths),
                    AvailabilityStatus.AVAILABLE);
            builder.eligibleBudgetedCategoryMonths(
                    java.math.BigDecimal.valueOf(eligibleCategoryMonths),
                    AvailabilityStatus.AVAILABLE);
        } else {
            builder.overrunCategoryMonths(null, AvailabilityStatus.INSUFFICIENT);
            builder.eligibleBudgetedCategoryMonths(null,
                    AvailabilityStatus.INSUFFICIENT);
        }
        buffer = addIdentitySource(buffer, burItem);

        // ---- B03: multi-month aggregation across ALL retrieved months ----
        BigDecimal totalIncome = BigDecimal.ZERO;
        BigDecimal totalGross = BigDecimal.ZERO;
        BigDecimal totalRefunds = BigDecimal.ZERO;
        int monthsAggregated = 0;
        int monthsMissing = 0;
        String firstMissingReason = null;
        int incomeObservations = 0;
        int monthsWithTransactionEvidence = 0;
        // G-03-A3: production monthly Net Cash Flow — F1's own
        // FinancialSummary.netCashFlow per month, consumed verbatim (Java
        // authoritative; no caller-supplied observations). Plain arrays.
        java.math.BigDecimal[] monthlyNcf =
                new java.math.BigDecimal[f1PerMonth.length];
        java.time.YearMonth[] monthlyNcfPeriods =
                new java.time.YearMonth[f1PerMonth.length];
        int monthlyNcfCount = 0;
        for (int i = 0; i < f1PerMonth.length; i++) {
            EvidenceItem summaryItem = find(f1PerMonth[i],
                    EvidenceFamily.F1_PERIOD_SUMMARY);
            if (summaryItem == null
                    || summaryItem.availability() != SourceAvailability.AVAILABLE
                    || !(summaryItem.payload() instanceof EvidencePayload.F1PeriodSummaryPayload p)) {
                monthsMissing++;
                if (firstMissingReason == null) {
                    firstMissingReason = noPayloadReason(summaryItem);
                }
                // the month's transactions still contribute identity sources
                // even when the summary is not available (B04: any consumed
                // identity-bearing item is provenance)
                for (EvidenceItem tx : items(f1PerMonth[i],
                        EvidenceFamily.F1_TRANSACTIONS)) {
                    buffer = addIdentitySource(buffer, tx);
                }
                continue;
            }
            monthsAggregated++;
            monthlyNcf[monthlyNcfCount] = p.netCashFlow();
            monthlyNcfPeriods[monthlyNcfCount] = p.period();
            monthlyNcfCount++;
            totalIncome = totalIncome.add(p.totalIncome());
            totalGross = totalGross.add(p.grossExpenses());
            totalRefunds = totalRefunds.add(p.refundReceived());
            // B03(7): observation counts aggregate across all months
            incomeObservations += p.sourceTransactionCount();
            // D-7 observation basis (NOT completeness)
            if (p.sourceTransactionCount() > 0) {
                monthsWithTransactionEvidence++;
            }
            // this month's transactions contribute identity sources
            for (EvidenceItem tx : items(f1PerMonth[i], EvidenceFamily.F1_TRANSACTIONS)) {
                buffer = addIdentitySource(buffer, tx);
            }
        }
        boolean periodComplete = f1PerMonth.length > 0 && monthsMissing == 0;
        BigDecimal aggregateNet = totalGross.subtract(totalRefunds).max(BigDecimal.ZERO);
        if (f1PerMonth.length == 0) {
            builder.totalIncome(null, AvailabilityStatus.MISSING);
            builder.grossExpenses(null, AvailabilityStatus.MISSING);
            builder.netExpenses(null, AvailabilityStatus.MISSING);
            builder.refundsReceived(null, AvailabilityStatus.MISSING);
        } else if (periodComplete && monthsAggregated > 0) {
            builder.totalIncome(totalIncome, AvailabilityStatus.AVAILABLE);
            builder.grossExpenses(totalGross, AvailabilityStatus.AVAILABLE);
            builder.refundsReceived(totalRefunds, AvailabilityStatus.AVAILABLE);
            builder.netExpenses(aggregateNet, AvailabilityStatus.AVAILABLE);
        } else {
            // B03(5)/(6): incomplete requested evidence — the aggregate is
            // never presented as complete; the missing month's reason kept
            builder.totalIncome(null, AvailabilityStatus.INSUFFICIENT);
            builder.grossExpenses(null, AvailabilityStatus.INSUFFICIENT);
            builder.netExpenses(null, AvailabilityStatus.INSUFFICIENT);
            builder.refundsReceived(null, AvailabilityStatus.INSUFFICIENT);
        }
        String aggregateReason = periodComplete ? null
                : ("multi-month aggregate incomplete: " + monthsMissing
                        + " of " + f1PerMonth.length + " months not AVAILABLE"
                        + (firstMissingReason != null
                                ? " (first: " + firstMissingReason + ")" : ""));

        // ---- AME (D-7/B05, WP08 pre-finalisation correction): AME is
        // "Feature 1 derived average using eligible recent months" (F1 spec
        // §9.3), and an eligible month is a COMPLETE calendar month whose
        // authoritative transaction history has been entirely captured. F1
        // exposes NO completeness mechanism: an AVAILABLE F1_PERIOD_SUMMARY
        // proves only that F1 computed a summary from the transactions
        // currently stored — not that the month's full history was read, and
        // transaction existence is not completeness evidence. Verified
        // against the F1 model/services: TransactionRole carries no
        // completeness concept, the opening-balance start date bounds only
        // the account's observable period (never capture completeness), and
        // FinancialSummaryService.calculate() runs on whatever rows exist.
        // Per the authorised D-7 mapping rule the caller must therefore
        // never claim completeness it cannot evidence: AME fails safe as
        // INSUFFICIENT with the exact upstream dependency recorded. The
        // provisional/full rule remains preserved in SupplementalEvidence
        // (unreachable today) and in
        // AssessmentStatusMapper.averageMonthlyExpensesEligibility, ready
        // to activate when F1 ships an explicit completeness contract.
        // Plain arrays; no Collections.
        AssessmentStatusMapper.SlotStatus ameStatus =
                AssessmentStatusMapper.averageMonthlyExpensesEligibility(
                        false, 0);
        builder.averageMonthlyExpenses(null, ameStatus.status());

        // ---- MNRI (WP08 pre-finalisation correction): Monthly Normalised
        // Recurring Income excludes one-off income, refunds, savings
        // interest and internal transfers (spec §3.2/§19.1). F1 exposes NO
        // authoritative recurrence indicator: TransactionRole is
        // STANDARD/REFUND/SAVINGS_INTEREST only, STANDARD is the ordinary
        // transaction role (not recurrence evidence), and recurrence must
        // never be inferred from descriptions, category labels or income
        // appearing in multiple months. Treating STANDARD INCOME as
        // recurring would also misclassify one-off income, refunds carried
        // as income rows and expense-only months. Per the approved rule,
        // MNRI fails safe as INSUFFICIENT with 0 observations and the exact
        // F1 dependency recorded: an authoritative recurring-income
        // classification (F1 field or contract) is required before any
        // normalisation. Plain arrays; no Collections.
        builder.mnri(new MnriResult(null, AvailabilityStatus.INSUFFICIENT,
                0,
                "recurring income requires authoritative recurrence evidence"
                        + " that F1 does not provide: TransactionRole.STANDARD"
                        + " is the ordinary role, not recurrence evidence, and"
                        + " recurrence is never inferred from descriptions,"
                        + " categories or income in multiple months (one-off"
                        + " income, refunds and savings interest excluded per"
                        + " spec); F1 dependency: an explicit recurring-income"
                        + " classification; no monthly amount is inferred",
                new SourceReference[0]));

        // ---- B04/D-6: zero identity sources fails; never synthetic ----
        if (buffer.count == 0) {
            return new AssemblyOutcome(null, null, "source-validation",
                    "No identity-bearing source evidence was retrieved; "
                    + "AssessmentInput requires at least one source "
                    + "reference and none may be fabricated");
        }
        SourceReference[] exactSources = new SourceReference[buffer.count];
        System.arraycopy(buffer.sources, 0, exactSources, 0, buffer.count);
        builder.sources(exactSources);

        // ---- Stage: build — all-or-nothing; no snapshot (D-3 Option B) ----
        try {
            AssessmentInput input = builder.build();
            SupplementalEvidence supplemental = new SupplementalEvidence(
                    burRatio, burNote, trim(frequencyTexts, frequencyCount),
                    monthsWithTransactionEvidence, 0);
            java.math.BigDecimal[] exactNcf = new java.math.BigDecimal[monthlyNcfCount];
            java.time.YearMonth[] exactNcfPeriods =
                    new java.time.YearMonth[monthlyNcfCount];
            System.arraycopy(monthlyNcf, 0, exactNcf, 0, monthlyNcfCount);
            System.arraycopy(monthlyNcfPeriods, 0, exactNcfPeriods, 0, monthlyNcfCount);
            return new AssemblyOutcome(input, supplemental, null, aggregateReason,
                    exactNcf, exactNcfPeriods);
        } catch (IllegalArgumentException buildFailure) {
            return new AssemblyOutcome(null, null, "input-build",
                    "AssessmentInput validation failed: "
                    + buildFailure.getMessage());
        }
    }

    // ==================== mapping helpers ====================

    private SourceBuffer mapDebtAccounts(AssessmentInput.Builder builder,
            SourceBuffer buffer, EvidenceResult f1NonScoped) {
        // CP-01 debt applicability:
        // (1) verified OPEN with RM0 outstanding => AVAILABLE RM0
        // (2) verified OPEN positive => AVAILABLE verified aggregate
        // (3) any OPEN unverified => INSUFFICIENT (no partial aggregate)
        // (4) no OPEN accounts after successful retrieval (empty collection
        //     or CLOSED/ARCHIVED-only) => slot MISSING: an empty collection
        //     is NOT proof of a verified zero balance; the ODTI
        //     NOT_APPLICABLE decision belongs to scoring per the approved
        //     rule
        EvidenceItem[] accounts = items(f1NonScoped, EvidenceFamily.F1_DEBT_ACCOUNTS);
        BigDecimal total = BigDecimal.ZERO;
        int openAccounts = 0;
        int unverifiedOpen = 0;
        for (EvidenceItem account : accounts) {
            if (account.payload() instanceof EvidencePayload.F1DebtAccountPayload p
                    && "OPEN".equals(p.status())) {
                openAccounts++;
                if (p.currentOutstanding() != null
                        && account.availability() == SourceAvailability.AVAILABLE) {
                    total = total.add(p.currentOutstanding());
                    buffer = addSource(buffer, new SourceReference(
                            p.debtAccountId(), "F1", provenanceLifecycle(account)));
                } else {
                    unverifiedOpen++;
                }
            } else if (account.payload() instanceof EvidencePayload.NoPayload no
                    && no.reason().contains("no verified outstanding balance")) {
                // adapter INSUFFICIENT item: an OPEN account whose balance
                // is unverified — the exact poison case, never skipped
                openAccounts++;
                unverifiedOpen++;
                // B04: the account's identity is still relevant to
                // explaining the assessment (provenance from the item)
                buffer = addIdentitySource(buffer, account);
            }
        }
        if (openAccounts == 0) {
            builder.totalOutstandingDebt(null, AvailabilityStatus.MISSING);
        } else if (unverifiedOpen > 0) {
            builder.totalOutstandingDebt(null, AvailabilityStatus.INSUFFICIENT);
        } else {
            builder.totalOutstandingDebt(total.setScale(2, RoundingMode.HALF_UP),
                    AvailabilityStatus.AVAILABLE);
        }
        return buffer;
    }

    /** B04: preserves the provenance's own lifecycle status, never forcing
     * CURRENT when the evidence reports another lifecycle state. */
    private static String provenanceLifecycle(EvidenceItem item) {
        String lifecycle = item.provenance().lifecycleStatus();
        return lifecycle != null ? lifecycle : SourceReference.STATUS_CURRENT;
    }

    /** B04: adds the identity source of one consumed item (any availability
     * — identity is relevant to explaining the assessment). */
    private static SourceBuffer addIdentitySource(SourceBuffer buffer,
            EvidenceItem item) {
        if (item == null) {
            return buffer;
        }
        String entityId = item.provenance().entityId();
        if (entityId == null || entityId.isBlank()) {
            return buffer; // identityless: no honest reference exists
        }
        return addSource(buffer, new SourceReference(entityId,
                item.provenance().ownerFeature(), provenanceLifecycle(item)));
    }

    /** B04: duplicate-prevention probe on the current buffer. */
    private static boolean containsSource(SourceReference[] sources,
            int sourceCount, SourceReference reference) {
        for (int i = 0; i < sourceCount; i++) {
            if (sources[i].getSourceId().equals(reference.getSourceId())
                    && sources[i].getOwnerFeature().equals(
                            reference.getOwnerFeature())) {
                return true;
            }
        }
        return false;
    }

    /** B04: dynamic array growth via System.arraycopy — no silent
     * truncation, no capacity failure. The (possibly grown) buffer is
     * returned together with the new count. */
    private static SourceBuffer addSource(SourceBuffer buffer,
            SourceReference reference) {
        if (containsSource(buffer.sources, buffer.count, reference)) {
            return buffer; // same source consumed twice: once only
        }
        if (buffer.count == buffer.sources.length) {
            SourceReference[] bigger = new SourceReference[buffer.sources.length * 2 + 1];
            System.arraycopy(buffer.sources, 0, bigger, 0, buffer.sources.length);
            buffer = new SourceBuffer(bigger, buffer.count);
        }
        buffer.sources[buffer.count++] = reference;
        return buffer;
    }

    /** Mutable buffer holder for the source collection. */
    private static final class SourceBuffer {
        SourceReference[] sources;
        int count;

        SourceBuffer(SourceReference[] sources, int count) {
            this.sources = sources;
            this.count = count;
        }
    }

    private static String[] trim(String[] source, int count) {
        String[] exact = new String[count];
        System.arraycopy(source, 0, exact, 0, count);
        return exact;
    }

    private static BigDecimal slotValue(EvidenceItem item,
            AssessmentStatusMapper.SlotStatus status) {
        if (status.status() != AvailabilityStatus.AVAILABLE) {
            return null; // checked(): non-AVAILABLE slots carry null
        }
        if (item.payload() instanceof EvidencePayload.F1AvailableBalancePayload p) {
            return p.balance();
        }
        return null;
    }

    private static String noPayloadReason(EvidenceItem item) {
        if (item == null) {
            return null;
        }
        if (item.payload() instanceof EvidencePayload.NoPayload no) {
            return no.reason();
        }
        return null;
    }

    /** B06: extracts the raw frequency text from the adapter's unverified-
     * commitment reason (quoted in the reason). */
    private static String extractQuoted(String reason) {
        if (reason == null) {
            return "";
        }
        int start = reason.indexOf('"');
        int end = reason.indexOf('"', start + 1);
        if (start >= 0 && end > start) {
            return reason.substring(start + 1, end);
        }
        return reason;
    }

    // ==================== item lookup helpers ====================

    private static EvidenceItem find(EvidenceResult result, EvidenceFamily family) {
        for (EvidenceItem item : result.items()) {
            if (item.family() == family) {
                return item;
            }
        }
        return null;
    }

    private static EvidenceItem[] items(EvidenceResult result, EvidenceFamily family) {
        EvidenceItem[] all = result.items();
        EvidenceItem[] out = new EvidenceItem[all.length];
        int n = 0;
        for (EvidenceItem item : all) {
            if (item.family() == family) {
                out[n++] = item;
            }
        }
        EvidenceItem[] exact = new EvidenceItem[n];
        System.arraycopy(out, 0, exact, 0, n);
        return exact;
    }

    /**
     * WS-C2 (WP08): normalises one debt commitment to a monthly amount
     * using the spec-approved periodic-expense method (amount / interval
     * months) over F1's documented frequency examples. Returns null when
     * the frequency is outside the canonical vocabulary — the caller fails
     * closed with the raw text (never silently interpreted). Effective-date
     * handling: the commitment record itself is the effective state as
     * retrieved by F1 (F1 returns only currently-effective commitments
     * through its read API); expired commitments are F1-filtered.
     */
    static java.math.BigDecimal monthlyCommitmentAmount(
            java.math.BigDecimal amount, String frequency) {
        if (amount == null || frequency == null) {
            return null;
        }
        String f = frequency.trim().toUpperCase(java.util.Locale.ROOT);
        return switch (f) {
            case "WEEKLY" -> amount.multiply(java.math.BigDecimal
                    .valueOf(52)).divide(java.math.BigDecimal.valueOf(12),
                    com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentEngine.DIVISION_CONTEXT);
            case "MONTHLY", "PER MONTH", "1 MONTH", "EVERY MONTH" -> amount;
            case "QUARTERLY", "EVERY 3 MONTHS", "3 MONTHS" -> amount.divide(
                    java.math.BigDecimal.valueOf(3),
                    com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentEngine.DIVISION_CONTEXT);
            case "YEARLY", "ANNUALLY", "ANNUAL" -> amount.divide(
                    java.math.BigDecimal.valueOf(12),
                    com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentEngine.DIVISION_CONTEXT);
            default -> null;
        };
    }
}
