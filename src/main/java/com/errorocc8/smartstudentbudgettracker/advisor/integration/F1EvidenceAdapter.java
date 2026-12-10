package com.errorocc8.smartstudentbudgettracker.advisor.integration;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import com.errorocc8.smartstudentbudgettracker.advisor.exception.AdvisoryValidationException;
import com.errorocc8.smartstudentbudgettracker.advisor.exception.StateIntegrityException;
import com.errorocc8.smartstudentbudgettracker.model.DebtAccount;
import com.errorocc8.smartstudentbudgettracker.model.DebtHistoryEntry;
import com.errorocc8.smartstudentbudgettracker.model.DebtPaymentAllocation;
import com.errorocc8.smartstudentbudgettracker.model.FinancialAdjustment;
import com.errorocc8.smartstudentbudgettracker.model.FinancialSummary;
import com.errorocc8.smartstudentbudgettracker.model.PayLaterInstallment;
import com.errorocc8.smartstudentbudgettracker.model.SavingsMovement;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTarget;
import com.errorocc8.smartstudentbudgettracker.model.Subscription;
import com.errorocc8.smartstudentbudgettracker.model.Transaction;
import com.errorocc8.smartstudentbudgettracker.model.TransactionRole;
import com.errorocc8.smartstudentbudgettracker.service.AccountBookService;
import com.errorocc8.smartstudentbudgettracker.service.DebtAccountService;
import com.errorocc8.smartstudentbudgettracker.service.DebtCommitmentService;
import com.errorocc8.smartstudentbudgettracker.service.DebtPaymentAllocationService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialAdjustmentService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialSummaryService;
import com.errorocc8.smartstudentbudgettracker.service.PayLaterInstallmentService;
import com.errorocc8.smartstudentbudgettracker.service.SavingsService;
import com.errorocc8.smartstudentbudgettracker.service.SubscriptionService;
import com.errorocc8.smartstudentbudgettracker.service.TransactionService;

/**
 * The F3 implementation of {@link Feature3EvidenceRetriever} over Feature 1's
 * public service boundaries (WP06-03 + CP-01 corrections, per the
 * WP06-03-TP-01 report + Addenda and the eight approved owner decisions).
 *
 * <p>Contract-following principle: every value is consumed verbatim — no
 * F1-owned computation is reproduced. The adapter receives already-loaded
 * services and never calls {@code loadExisting}/{@code initializeEmpty}
 * (decision 8).</p>
 *
 * <p>CP-01 corrections applied:</p>
 * <ul>
 *   <li><b>CP01-01:</b> period scoping follows the actual semantics of each
 *       family — F1_TRANSACTIONS and F1_PERIOD_SUMMARY are month-scoped
 *       requests (transactions filtered to the requested month; other-month
 *       rows never leak); savings/balance/debt/subscription families are
 *       current-position or entity-level evidence and carry NO period
 *       stamp.</li>
 *   <li><b>CP01-02:</b> one {@code TransactionService.getAll()} capture per
 *       request, shared by F1_TRANSACTIONS, F1_PERIOD_SUMMARY and
 *       F1_AVAILABLE_BALANCE; derived arrays are copies, the original
 *       capture is never modified.</li>
 *   <li><b>CP01-03:</b> FinancialAdjustmentService is a mandatory
 *       supporting dependency of F1_AVAILABLE_BALANCE — an absent service
 *       yields an UNAVAILABLE retrieval issue, never a substituted empty
 *       array or an authoritative balance.</li>
 *   <li><b>CP01-04:</b> the real opening-balance boundary date is read via
 *       {@code AccountBookService.getOpeningBalance().getStartDate()}
 *       (sanctioned public read) and disclosed in the period-summary and
 *       balance payloads.</li>
 *   <li><b>CP01-05:</b> no frequency is treated as verified — F1 exposes no
 *       authoritative frequency vocabulary (free string, no enum, no
 *       owner-confirmed list), so every commitment frequency yields
 *       INSUFFICIENT with the raw value preserved and disclosed.</li>
 * </ul>
 */
public final class F1EvidenceAdapter implements Feature3EvidenceRetriever {

    private final TransactionService transactions;                 // required
    private final FinancialSummaryService summaryService;          // required
    private final AccountBookService accountBook;                  // required
    private final FinancialAdjustmentService adjustments;          // required dependency of F1_AVAILABLE_BALANCE (CP01-03)
    private final SavingsService savings;                          // optional
    private final DebtAccountService debtAccounts;                 // optional
    private final DebtCommitmentService debtCommitments;           // optional
    private final DebtPaymentAllocationService debtAllocations;    // optional
    private final PayLaterInstallmentService payLaterInstallments; // optional
    private final SubscriptionService subscriptions;               // optional

    /**
     * @param transactions required: source of the single per-request capture
     * @param summaryService required: F1's own period-summary computation
     * @param accountBook required: F1's own available-balance computation and
     *        opening-balance boundary read
     * @param adjustments required supporting dependency of
     *        F1_AVAILABLE_BALANCE (CP01-03). When null, that family's
     *        retrieval is disclosed UNAVAILABLE — no balance is reported.
     * @param savings optional; {@code null} = family disclosed UNAVAILABLE
     * @param debtAccounts optional; {@code null} = family disclosed UNAVAILABLE
     * @param debtCommitments optional; {@code null} = family disclosed UNAVAILABLE
     * @param debtAllocations optional; {@code null} = family disclosed UNAVAILABLE
     * @param payLaterInstallments optional; {@code null} = family disclosed UNAVAILABLE
     * @param subscriptions optional; {@code null} = family disclosed UNAVAILABLE
     */
    public F1EvidenceAdapter(TransactionService transactions,
            FinancialSummaryService summaryService,
            AccountBookService accountBook,
            FinancialAdjustmentService adjustments,
            SavingsService savings,
            DebtAccountService debtAccounts,
            DebtCommitmentService debtCommitments,
            DebtPaymentAllocationService debtAllocations,
            PayLaterInstallmentService payLaterInstallments,
            SubscriptionService subscriptions) {
        if (transactions == null || summaryService == null || accountBook == null) {
            throw new IllegalArgumentException(
                    "transactions, summaryService and accountBook services are required.");
        }
        this.transactions = transactions;
        this.summaryService = summaryService;
        this.accountBook = accountBook;
        this.adjustments = adjustments;
        this.savings = savings;
        this.debtAccounts = debtAccounts;
        this.debtCommitments = debtCommitments;
        this.debtAllocations = debtAllocations;
        this.payLaterInstallments = payLaterInstallments;
        this.subscriptions = subscriptions;
    }

    /**
     * C-6: supported readiness accessor for downstream consumers. Reports
     * the lifecycle state of the wired mandatory F1 services without
     * touching evidence: READY (all mandatory services loaded/initialised),
     * UNAVAILABLE (a mandatory service is absent or not ready — never to be
     * interpreted as zero-valued financial evidence), or INVALID (a ready
     * guard fired during the probe: the service is initialised but its
     * integrity rejected the read).
     */
    public enum F1Readiness { READY, UNAVAILABLE, INVALID }

    /**
     * Probes the wired mandatory F1 services (transactions, summary,
     * account book; adjustments when wired as a mandatory supporting
     * dependency). Read-only: no evidence is retrieved, no state mutated.
     *
     * @return READY only when every wired mandatory service accepts reads;
     *         never throws for unready services (UNAVAILABLE) — callers must
     *         not treat UNAVAILABLE as zero-valued financial evidence
     */
    public F1Readiness readiness() {
        // C-6 1.2: ALL mandatory services are probed — TransactionService,
        // FinancialSummaryService (mandatory monthly summary evidence) and
        // AccountBookService. Optional FinancialAdjustmentService is NOT
        // probed: its absence does not invalidate global readiness.
        boolean anyWired = false;
        java.util.function.Supplier<Boolean>[] probes =
                new java.util.function.Supplier[] {
                        transactions != null
                                ? () -> probe(transactions::getAll) : null,
                        summaryService != null
                                ? () -> probe(() -> summaryService.calculate(
                                        java.time.YearMonth.now(), EMPTY_TRANSACTIONS))
                                : null,
                        accountBook != null
                                ? () -> probe(accountBook::getOpeningBalance) : null
                };
        for (java.util.function.Supplier<Boolean> probeCall : probes) {
            if (probeCall == null) {
                continue;
            }
            anyWired = true;
            try {
                if (!probeCall.get()) {
                    return F1Readiness.INVALID;
                }
            } catch (com.errorocc8.smartstudentbudgettracker.advisor.exception
                    .StateIntegrityException integrity) {
                // C-6 1.1: the SPECIFIC handler must precede its superclass —
                // StateIntegrityException extends IllegalStateException, so
                // integrity failures classify as INVALID, never UNAVAILABLE.
                return F1Readiness.INVALID;
            } catch (IllegalStateException notReady) {
                return F1Readiness.UNAVAILABLE;
            }
        }
        return anyWired ? F1Readiness.READY : F1Readiness.UNAVAILABLE;
    }

    /** Empty transaction array for the read-only summary probe. */
    private static final com.errorocc8.smartstudentbudgettracker.model
            .Transaction[] EMPTY_TRANSACTIONS =
            new com.errorocc8.smartstudentbudgettracker.model.Transaction[0];

    /**
     * Runs one read probe DIRECTLY (not through {@link #guardReady}), so the
     * original exception type survives: an ordinary not-ready
     * {@link IllegalStateException} from the service's readiness guard stays
     * UNAVAILABLE-classified, while a genuine {@code StateIntegrityException}
     * (raised by F1 integrity machinery, or by guardReady inside service
     * reads) classifies as INVALID.
     */
    private boolean probe(java.util.function.Supplier<?> read) {
        read.get();
        return true;
    }

    @Override
    public EvidenceResult retrieve(EvidenceRequest request) {
        if (request == null) {
            throw new IllegalArgumentException("request must not be null.");
        }
        // CP01-01: single-month enforcement applies only to the two
        // month-scoped request families; current-position/entity families
        // are not month measurements and accept any period.
        boolean requestsMonthScopedFamily = false;
        for (EvidenceFamily family : request.requiredFamilies()) {
            if (family.isF1MonthScopedRequest()) {
                requestsMonthScopedFamily = true;
                break;
            }
        }
        if (requestsMonthScopedFamily
                && !request.period().getStartPeriod()
                        .equals(request.period().getEndPeriod())) {
            throw new AdvisoryValidationException(
                    "Multi-month DataPeriod with F1 month-scoped families "
                    + "violates the single-month retrieval rule (CR-03 "
                    + "Option A, rule 3): retrieve each month separately.");
        }
        YearMonth month = request.period().getStartPeriod();

        // CP01-02: exactly one transaction capture per retrieval request,
        // shared by every transaction-consuming family. The original array
        // is never modified; derived views are new exact-size arrays.
        Transaction[] capture = null;
        boolean captureNeeded = false;
        for (EvidenceFamily family : request.requiredFamilies()) {
            if (family == EvidenceFamily.F1_TRANSACTIONS
                    || family == EvidenceFamily.F1_PERIOD_SUMMARY
                    || family == EvidenceFamily.F1_AVAILABLE_BALANCE) {
                captureNeeded = true;
                break;
            }
        }
        if (captureNeeded) {
            capture = guardReady(transactions::getAll);
        }

        EvidenceItem[] items = new EvidenceItem[0];
        RetrievalIssue[] issues = new RetrievalIssue[0];
        int itemCount = 0;
        int issueCount = 0;
        for (EvidenceFamily family : request.requiredFamilies()) {
            FamilyOutcome outcome = switch (family) {
                case F1_TRANSACTIONS -> transactions(capture, month);
                case F1_PERIOD_SUMMARY -> periodSummary(capture, month);
                case F1_AVAILABLE_BALANCE -> availableBalance(capture);
                case F1_SAVINGS -> savingsEvidence();
                case F1_DEBT_ACCOUNTS -> debtAccounts();
                case F1_DEBT_COMMITMENTS -> debtCommitments();
                case F1_DEBT_PAYMENT_ALLOCATIONS -> debtAllocations();
                case F1_PAYLATER_INSTALLMENTS -> payLaterInstallments();
                case F1_SUBSCRIPTIONS -> subscriptions();
                default -> throw new IllegalArgumentException(
                        "Family " + family + " is not served by the F1 adapter.");
            };
            items = append(items, itemCount, outcome.items);
            itemCount += outcome.items.length;
            if (outcome.items.length == 0 && outcome.issues.length == 0) {
                // CR-01 pattern: an empty family is disclosed, never silent
                // (families that already carry their own disclosure issue,
                // e.g. an unwired optional service, are not double-disclosed)
                issues = append(issues, issueCount,
                        new RetrievalIssue[] { new RetrievalIssue(family,
                                "No F1 evidence returned for " + family) });
                issueCount++;
            }
            issues = append(issues, issueCount, outcome.issues);
            issueCount += outcome.issues.length;
        }
        return new EvidenceResult(items, issues);
    }

    // ==================== family implementations ====================

    /**
     * CP01-01: period-filtered evidence — items contain ONLY transactions of
     * the requested month; other-month rows never leak in. The capture is
     * read-only; the derived array is a new exact-size array.
     */
    private FamilyOutcome transactions(Transaction[] capture, YearMonth month) {
        Transaction[] monthRows = new Transaction[capture.length];
        int n = 0;
        for (Transaction t : capture) {
            if (YearMonth.from(t.getDate()).equals(month)) {
                monthRows[n++] = t;
            }
        }
        Transaction[] exact = new Transaction[n];
        System.arraycopy(monthRows, 0, exact, 0, n);
        EvidenceItem[] items = new EvidenceItem[n];
        for (int i = 0; i < n; i++) {
            Transaction t = exact[i];
            items[i] = new EvidenceItem(EvidenceFamily.F1_TRANSACTIONS,
                    SourceAvailability.AVAILABLE,
                    new EvidenceProvenance("F1", "Transaction", t.getId(), null,
                            EvidenceProvenance.LIFECYCLE_CURRENT),
                    month,
                    new EvidencePayload.F1TransactionPayload(
                            t.getId(), t.getDate(), t.getDescription(),
                            t.getAmount(), t.getType().name(),
                            t.getRole().name(), t.getCategoryId(),
                            t.getRelatedTransactionId()));
        }
        return new FamilyOutcome(items, new RetrievalIssue[0]);
    }

    /**
     * CP01-02/CP01-04: uses the shared capture; filters by month, then by
     * F1's opening-balance boundary, then by role (SAVINGS_INTEREST).
     * Cases: (1) no rows in the month → MISSING; (2) rows exist but all are
     * SAVINGS_INTEREST → INSUFFICIENT; (3) rows exist but all fall before
     * the opening-balance boundary → MISSING with the explicit boundary
     * reason; (4) eligible rows → F1's calculate() verbatim. An
     * evidence-free period is never reported as zero income or zero
     * expenses.
     */
    private FamilyOutcome periodSummary(Transaction[] capture, YearMonth month) {
        LocalDate boundary = openingBoundary();
        Transaction[] monthRows = new Transaction[capture.length];
        int periodCount = 0;
        int savingsInterestCount = 0;
        int preOpeningCount = 0;
        for (Transaction t : capture) {
            if (!YearMonth.from(t.getDate()).equals(month)) {
                continue;
            }
            if (t.getDate().isBefore(boundary)) {
                preOpeningCount++;
                continue; // F1's calculate() skips these rows
            }
            monthRows[periodCount++] = t;
            if (t.getRole() == TransactionRole.SAVINGS_INTEREST) {
                savingsInterestCount++;
            }
        }
        if (periodCount == 0) {
            if (preOpeningCount > 0) {
                // Case 3: rows exist but F1's boundary excludes them all
                return new FamilyOutcome(new EvidenceItem[] {
                        new EvidenceItem(EvidenceFamily.F1_PERIOD_SUMMARY,
                                SourceAvailability.MISSING, identityless(), month,
                                new EvidencePayload.NoPayload("All " + preOpeningCount
                                        + " transactions in period " + month
                                        + " precede F1's opening-balance start date "
                                        + boundary + " and are excluded by F1's own "
                                        + "summary computation")) },
                        new RetrievalIssue[0]);
            }
            // Case 1: no original transactions for the period
            return new FamilyOutcome(new EvidenceItem[] {
                    new EvidenceItem(EvidenceFamily.F1_PERIOD_SUMMARY,
                            SourceAvailability.MISSING, identityless(), month,
                            new EvidencePayload.NoPayload(
                                    "No F1 transaction evidence for period " + month)) },
                    new RetrievalIssue[0]);
        }
        // eligible rows: exclude SAVINGS_INTEREST before calling calculate()
        Transaction[] eligible = new Transaction[periodCount];
        int e = 0;
        for (int i = 0; i < periodCount; i++) {
            if (monthRows[i].getRole() != TransactionRole.SAVINGS_INTEREST) {
                eligible[e++] = monthRows[i];
            }
        }
        if (e == 0) {
            // Case 2: rows exist but all are excluded SAVINGS_INTEREST
            return new FamilyOutcome(new EvidenceItem[] {
                    new EvidenceItem(EvidenceFamily.F1_PERIOD_SUMMARY,
                            SourceAvailability.INSUFFICIENT, identityless(), month,
                            new EvidencePayload.NoPayload("All " + savingsInterestCount
                                    + " transactions in period " + month
                                    + " are SAVINGS_INTEREST; F1 cannot produce a "
                                    + "summary slice for them")) },
                    new RetrievalIssue[0]);
        }
        Transaction[] filtered = new Transaction[e];
        System.arraycopy(eligible, 0, filtered, 0, e);
        // Case 4: F1's own computation, consumed verbatim
        FinancialSummary summary =
                guardReady(() -> summaryService.calculate(month, filtered));
        return new FamilyOutcome(new EvidenceItem[] {
                new EvidenceItem(EvidenceFamily.F1_PERIOD_SUMMARY,
                        SourceAvailability.AVAILABLE, identityless(), month,
                        new EvidencePayload.F1PeriodSummaryPayload(
                                summary.period(), summary.totalIncome(),
                                summary.grossExpenses(), summary.refundReceived(),
                                summary.netExpenses(), summary.netCashFlow(),
                                filtered.length, savingsInterestCount, boundary)) },
                new RetrievalIssue[0]);
    }

    /**
     * CP01-03: FinancialAdjustmentService is a mandatory supporting
     * dependency — no substitution of an empty array, no authoritative
     * balance without it.
     */
    private FamilyOutcome availableBalance(Transaction[] capture) {
        if (adjustments == null) {
            return new FamilyOutcome(new EvidenceItem[0],
                    new RetrievalIssue[] { new RetrievalIssue(
                            EvidenceFamily.F1_AVAILABLE_BALANCE,
                            "UNAVAILABLE: FinancialAdjustmentService (required "
                            + "supporting dependency) is not wired; no "
                            + "authoritative balance is reported") });
        }
        FinancialAdjustment[] consumed = guardReady(adjustments::getAll);
        // CP01-03: disclose only the adjustments F1's computation actually
        // consumes — records carrying AVAILABLE_BALANCE-bucket entries.
        String[] adjustmentIds = new String[consumed.length];
        int c = 0;
        for (FinancialAdjustment adjustment : consumed) {
            if (consumedByBalance(adjustment)) {
                adjustmentIds[c++] = adjustment.id();
            }
        }
        String[] exactIds = new String[c];
        System.arraycopy(adjustmentIds, 0, exactIds, 0, c);
        // F1's own computation — never recalculated in F3
        BigDecimal balance = guardReady(() ->
                accountBook.currentAvailableBalance(capture, consumed));
        LocalDate boundary = openingBoundary();
        return new FamilyOutcome(new EvidenceItem[] {
                new EvidenceItem(EvidenceFamily.F1_AVAILABLE_BALANCE,
                        SourceAvailability.AVAILABLE, identityless(), null,
                        new EvidencePayload.F1AvailableBalancePayload(
                                balance, LocalDate.now(),
                                exactIds, c,
                                "F1's computation skips transactions before its "
                                + "opening-balance start date " + boundary)) },
                new RetrievalIssue[0]);
    }

    /** Whether the adjustment participates in the available-balance
     * computation (F1: entries in the AVAILABLE_BALANCE bucket). */
    private static boolean consumedByBalance(FinancialAdjustment adjustment) {
        var entries = adjustment.entries();
        for (var entry : entries) {
            if (entry.bucket() == com.errorocc8.smartstudentbudgettracker.model
                    .AdjustmentBucket.AVAILABLE_BALANCE) {
                return true;
            }
        }
        return false;
    }

    /** CP01-04: the actual F1 boundary via the sanctioned public read. */
    private LocalDate openingBoundary() {
        return guardReady(() ->
                accountBook.getOpeningBalance().getStartDate());
    }

    private FamilyOutcome savingsEvidence() {
        if (savings == null) {
            return issue("F1_SAVINGS",
                    "SavingsService is not wired (optional service absent).");
        }
        BigDecimal emergency = guardReady(savings::getEmergencyBalance);
        BigDecimal totalActual = guardReady(savings::getTotalActualSavings);
        SavingsTarget[] targets = guardReady(savings::getTargets);
        SavingsMovement[] movements = guardReady(savings::getMovements);
        String[] targetIds = new String[targets.length];
        for (int i = 0; i < targets.length; i++) {
            targetIds[i] = targets[i].id();
        }
        // CP01-01: current-position evidence — no month stamp
        return new FamilyOutcome(new EvidenceItem[] {
                new EvidenceItem(EvidenceFamily.F1_SAVINGS,
                        SourceAvailability.AVAILABLE, identityless(), null,
                        new EvidencePayload.F1SavingsPayload(
                                emergency, totalActual,
                                targetIds, targets.length, movements.length)) },
                new RetrievalIssue[0]);
    }

    private FamilyOutcome debtAccounts() {
        if (debtAccounts == null) {
            return issue("F1_DEBT_ACCOUNTS",
                    "DebtAccountService is not wired (optional service absent).");
        }
        DebtAccount[] accounts = guardReady(debtAccounts::getAll);
        DebtHistoryEntry[] history = guardReady(debtAccounts::getHistory);
        EvidenceItem[] items = new EvidenceItem[accounts.length];
        int n = 0;
        for (DebtAccount account : accounts) {
            int sequence = 0;
            for (DebtHistoryEntry entry : history) {
                if (entry.accountId().equals(account.id())
                        && entry.sequence() > sequence) {
                    sequence = entry.sequence();
                }
            }
            SourceAvailability availability =
                    account.currentOutstanding() == null
                            ? SourceAvailability.INSUFFICIENT
                            : SourceAvailability.AVAILABLE;
            EvidenceProvenance provenance = new EvidenceProvenance("F1",
                    "DebtAccount", account.id(),
                    sequence > 0 ? String.valueOf(sequence) : null,
                    EvidenceProvenance.LIFECYCLE_CURRENT);
            EvidencePayload payload = availability == SourceAvailability.AVAILABLE
                    ? new EvidencePayload.F1DebtAccountPayload(
                            account.id(), account.category().name(),
                            account.status().name(), account.baselineOutstanding(),
                            account.currentOutstanding(), account.balanceContext(),
                            account.lastUpdatedDate(), sequence)
                    : new EvidencePayload.NoPayload("Debt account " + account.id()
                            + " has no verified outstanding balance (null, "
                            + "never zero)");
            // CP01-01: entity-level evidence — no month stamp
            items[n++] = new EvidenceItem(EvidenceFamily.F1_DEBT_ACCOUNTS,
                    availability, provenance, null, payload);
        }
        return new FamilyOutcome(items, new RetrievalIssue[0]);
    }

    /**
     * CP01-05: F1 exposes no authoritative frequency vocabulary —
     * DebtCommitment.frequency is a free string with no enum, no
     * owner-confirmed value list, and no documented legal values (verified
     * against the F1 specification and service source). Therefore NO
     * frequency is treated as verified, including the string "MONTHLY":
     * treating it as canonical merely because a test fixture uses it would
     * be a guess. Every commitment yields INSUFFICIENT with the raw value
     * preserved and disclosed; no vocabulary is invented, nothing is
     * normalised.
     */
    private FamilyOutcome debtCommitments() {
        if (debtCommitments == null) {
            return issue("F1_DEBT_COMMITMENTS",
                    "DebtCommitmentService is not wired (optional service absent).");
        }
        var commitments = guardReady(debtCommitments::getAll);
        EvidenceItem[] items = new EvidenceItem[commitments.length];
        int n = 0;
        for (var c : commitments) {
            items[n++] = new EvidenceItem(EvidenceFamily.F1_DEBT_COMMITMENTS,
                    SourceAvailability.INSUFFICIENT,
                    new EvidenceProvenance("F1", "DebtCommitment", c.id(), null,
                            EvidenceProvenance.LIFECYCLE_CURRENT),
                    null,
                    new EvidencePayload.NoPayload("Debt commitment " + c.id()
                            + " frequency \"" + c.frequency()
                            + "\" is unverified: F1 defines no authoritative "
                            + "frequency vocabulary (free string); no value is "
                            + "treated as canonical"));
        }
        return new FamilyOutcome(items, new RetrievalIssue[0]);
    }

    private FamilyOutcome debtAllocations() {
        if (debtAllocations == null) {
            return issue("F1_DEBT_PAYMENT_ALLOCATIONS",
                    "DebtPaymentAllocationService is not wired (optional service absent).");
        }
        DebtPaymentAllocation[] allocations = guardReady(debtAllocations::getAll);
        EvidenceItem[] items = new EvidenceItem[allocations.length];
        int n = 0;
        for (DebtPaymentAllocation a : allocations) {
            items[n++] = new EvidenceItem(EvidenceFamily.F1_DEBT_PAYMENT_ALLOCATIONS,
                    SourceAvailability.AVAILABLE,
                    new EvidenceProvenance("F1", "DebtPaymentAllocation", a.id(),
                            null, EvidenceProvenance.LIFECYCLE_CURRENT),
                    null,
                    new EvidencePayload.F1DebtPaymentAllocationPayload(
                            a.id(), a.transactionId(), a.debtAccountId(),
                            a.installmentId(), a.amount()));
        }
        return new FamilyOutcome(items, new RetrievalIssue[0]);
    }

    private FamilyOutcome payLaterInstallments() {
        if (payLaterInstallments == null) {
            return issue("F1_PAYLATER_INSTALLMENTS",
                    "PayLaterInstallmentService is not wired (optional service absent).");
        }
        PayLaterInstallment[] installments = guardReady(payLaterInstallments::getAll);
        EvidenceItem[] items = new EvidenceItem[installments.length];
        int n = 0;
        for (PayLaterInstallment i : installments) {
            items[n++] = new EvidenceItem(EvidenceFamily.F1_PAYLATER_INSTALLMENTS,
                    SourceAvailability.AVAILABLE,
                    new EvidenceProvenance("F1", "PayLaterInstallment", i.id(),
                            null, EvidenceProvenance.LIFECYCLE_CURRENT),
                    null,
                    new EvidencePayload.F1PayLaterInstallmentPayload(
                            i.id(), i.debtAccountId(), i.amount(), i.dueDate(),
                            i.outstandingAmount(), i.outstandingVerifiedAsOf(),
                            i.verificationNote()));
        }
        RetrievalIssue dpd = new RetrievalIssue(EvidenceFamily.F1_PAYLATER_INSTALLMENTS,
                "DPD/arrears assessment INSUFFICIENT: F1 exposes no authoritative "
                + "paymentsCompleteThrough evidence (WP06-03-TP-01 Clarification B); "
                + "assessArrears is not called with a fabricated completeness date");
        return new FamilyOutcome(items, new RetrievalIssue[] { dpd });
    }

    private FamilyOutcome subscriptions() {
        if (subscriptions == null) {
            return issue("F1_SUBSCRIPTIONS",
                    "SubscriptionService is not wired (optional service absent).");
        }
        Subscription[] subs = guardReady(subscriptions::getAll);
        EvidenceItem[] items = new EvidenceItem[subs.length];
        int n = 0;
        for (Subscription s : subs) {
            items[n++] = new EvidenceItem(EvidenceFamily.F1_SUBSCRIPTIONS,
                    SourceAvailability.AVAILABLE,
                    new EvidenceProvenance("F1", "Subscription", s.id(), null,
                            EvidenceProvenance.LIFECYCLE_CURRENT),
                    null,
                    new EvidencePayload.F1SubscriptionPayload(
                            s.id(), s.name(), s.expectedAmount(), s.frequency(),
                            s.nextRenewalDate(), s.status().name(),
                            s.trialEndDate()));
        }
        return new FamilyOutcome(items, new RetrievalIssue[0]);
    }

    // ==================== helpers ====================

    /** One family's retrieval outcome. */
    private static final class FamilyOutcome {
        final EvidenceItem[] items;
        final RetrievalIssue[] issues;

        FamilyOutcome(EvidenceItem[] items, RetrievalIssue[] issues) {
            this.items = items;
            this.issues = issues;
        }
    }

    private static FamilyOutcome issue(String family, String reason) {
        return new FamilyOutcome(new EvidenceItem[0],
                new RetrievalIssue[] { new RetrievalIssue(
                        EvidenceFamily.valueOf(family), reason) });
    }

    /**
     * Decision 7: a wired service failing its ready guard is an integrity
     * fault. The ready-guard IllegalStateException is converted to
     * StateIntegrityException with the original guard message preserved;
     * every other exception propagates unchanged.
     */
    private <T> T guardReady(java.util.function.Supplier<T> read) {
        try {
            return read.get();
        } catch (IllegalStateException readyGuard) {
            throw new StateIntegrityException(
                    "F1 service failed its ready guard during retrieval: "
                    + readyGuard.getMessage(), readyGuard);
        }
    }

    private static EvidenceProvenance identityless() {
        return new EvidenceProvenance("F1", null, null, null,
                EvidenceProvenance.LIFECYCLE_CURRENT);
    }

    private static <T> T[] append(T[] base, int baseCount, T[] additions) {
        if (additions.length == 0) {
            return base;
        }
        @SuppressWarnings("unchecked")
        T[] out = (T[]) java.lang.reflect.Array.newInstance(
                base.getClass().getComponentType(), baseCount + additions.length);
        System.arraycopy(base, 0, out, 0, baseCount);
        System.arraycopy(additions, 0, out, baseCount, additions.length);
        return out;
    }
}
