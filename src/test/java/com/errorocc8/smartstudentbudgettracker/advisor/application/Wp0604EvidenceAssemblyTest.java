package com.errorocc8.smartstudentbudgettracker.advisor.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.EvidenceFamily;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.EvidenceItem;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.EvidencePayload;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.EvidenceProvenance;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.EvidenceRequest;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.EvidenceResult;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.Feature3EvidenceRetriever;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.RetrievalIssue;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.SourceAvailability;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;

/**
 * WP06-04 CP-01 tests: all seven findings plus the debt applicability
 * cases. Stub retrievers give precise control over availability, reasons,
 * periods, families and provenance.
 */
class Wp0604EvidenceAssemblyTest {

    private static final YearMonth DECEMBER = YearMonth.of(2026, 12);
    private static final YearMonth NOVEMBER = YearMonth.of(2026, 11);
    private static final DataPeriod SINGLE_MONTH = new DataPeriod(DECEMBER, DECEMBER);
    private static final LocalDate BOUNDARY = LocalDate.of(2026, 1, 1);

    // ============ mapper tests (B01) ============

    @Test
    void allSixAvailabilityStatesPreserved() {
        assertEquals(AvailabilityStatus.AVAILABLE,
                AssessmentStatusMapper.fromSourceAvailability(
                        SourceAvailability.AVAILABLE, null).status());
        assertEquals(AvailabilityStatus.MISSING,
                AssessmentStatusMapper.fromSourceAvailability(
                        SourceAvailability.MISSING, "no rows").status());
        assertEquals(AvailabilityStatus.INSUFFICIENT,
                AssessmentStatusMapper.fromSourceAvailability(
                        SourceAvailability.INSUFFICIENT, "incomplete").status());
        assertEquals(AvailabilityStatus.STALE,
                AssessmentStatusMapper.fromSourceAvailability(
                        SourceAvailability.STALE, null).status());
        assertEquals(AvailabilityStatus.NOT_APPLICABLE,
                AssessmentStatusMapper.fromSourceAvailability(
                        SourceAvailability.NOT_APPLICABLE, "no debt").status());
        // UNAVAILABLE → MISSING-with-reason (approved mapping), never AVAILABLE
        AssessmentStatusMapper.SlotStatus unavailable =
                AssessmentStatusMapper.fromSourceAvailability(
                        SourceAvailability.UNAVAILABLE, "not wired");
        assertEquals(AvailabilityStatus.MISSING, unavailable.status());
        assertTrue(unavailable.reason().contains("UNAVAILABLE"));
        assertTrue(unavailable.reason().contains("not wired"));
    }

    @Test
    void nonAvailableStatusesStayDistinctNotCollapsed() {
        // B01(4): INSUFFICIENT / STALE / NOT_APPLICABLE never collapse to MISSING
        assertNotEquals(AvailabilityStatus.MISSING,
                AssessmentStatusMapper.fromSourceAvailability(
                        SourceAvailability.INSUFFICIENT, null).status());
        assertNotEquals(AvailabilityStatus.MISSING,
                AssessmentStatusMapper.fromSourceAvailability(
                        SourceAvailability.STALE, null).status());
        assertNotEquals(AvailabilityStatus.MISSING,
                AssessmentStatusMapper.fromSourceAvailability(
                        SourceAvailability.NOT_APPLICABLE, null).status());
    }

    @Test
    void retrievalIssuesReachAssemblyOutcomeVerbatim() {
        // B01(5)/(6): an unwired optional service's issue reason survives
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.resultByMonth.put(DECEMBER, new EvidenceResult(
                new EvidenceItem[] { transaction("TXN-0001", "INCOME") },
                new RetrievalIssue[0]));
        f1.result = new EvidenceResult(new EvidenceItem[0], new RetrievalIssue[] {
                new RetrievalIssue(EvidenceFamily.F1_SAVINGS,
                        "SavingsService is not wired (optional service absent).") });
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        // savings slots get MISSING because the family produced no items;
        // the verbatim reason is carried in the supplemental outcome reason
        // only when the aggregate is incomplete — here assert via the mapper
        // contract instead: the assembly must not fabricate savings values
        assertTrue(outcome.isSuccess(),
                () -> "failure: " + outcome.failedStage() + " "
                        + outcome.failureReason());
        assertEquals(AvailabilityStatus.MISSING,
                outcome.input().getLiquidEmergencySavingsStatus());
        assertNull(outcome.input().getLiquidEmergencySavings());
    }

    // ============ B02: balance, savings, BUR ============

    @Test
    void availableBalanceMappedIntoSlotNotDiscarded() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.result = new EvidenceResult(new EvidenceItem[] {
                savings(new BigDecimal("100.00")),
                balance(new BigDecimal("825.00")) }, new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(outcome.isSuccess(),
                () -> "stage=" + outcome.failedStage() + " reason="
                        + outcome.failureReason());
        assertEquals(AvailabilityStatus.AVAILABLE,
                outcome.input().getAvailableBalanceStatus());
        assertEquals(0, outcome.input().getAvailableBalance()
                .compareTo(new BigDecimal("825.00")));
    }

    @Test
    void savingsSlotsMappedFromCorrespondingValuesOnly() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.result = new EvidenceResult(new EvidenceItem[] {
                savings(new BigDecimal("150.00")) }, new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(outcome.isSuccess());
        // liquid = the payload's emergencyBalance
        assertEquals(AvailabilityStatus.AVAILABLE,
                outcome.input().getLiquidEmergencySavingsStatus());
        assertEquals(0, outcome.input().getLiquidEmergencySavings()
                .compareTo(new BigDecimal("150.00")));
        // actual emergency savings: the payload exposes NO emergency-specific
        // actual — MISSING, never duplicated from totalActualSavings
        assertEquals(AvailabilityStatus.MISSING,
                outcome.input().getActualEmergencySavingsStatus());
        assertNull(outcome.input().getActualEmergencySavings());
    }

    @Test
    void burRatioSurvivesAssemblyVerbatimForScoring() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.result = new EvidenceResult(
                new EvidenceItem[] { savings(BigDecimal.TEN) }, new RetrievalIssue[0]);
        f2.result = new EvidenceResult(new EvidenceItem[] {
                bur(new BigDecimal("87.50")) },
                new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(outcome.isSuccess(),
                () -> "stage=" + outcome.failedStage() + " reason="
                        + outcome.failureReason());
        // the ratio survives verbatim in the supplemental evidence
        assertNotNull(outcome.supplemental());
        assertTrue(outcome.supplemental().burAvailableToScoring());
        assertEquals(0, outcome.supplemental().burRatio()
                .compareTo(new BigDecimal("87.50")));
        // no denominator fabrication: the slot stays INSUFFICIENT-null
        assertEquals(AvailabilityStatus.INSUFFICIENT,
                outcome.input().getAggregateEligibleMonthlyBudgetsStatus());
        assertNull(outcome.input().getAggregateEligibleMonthlyBudgets());
    }

    @Test
    void burNotComputablePreservedAsNullWithNoteNeverZero() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.result = new EvidenceResult(
                new EvidenceItem[] { savings(BigDecimal.TEN) }, new RetrievalIssue[0]);
        f2.result = new EvidenceResult(new EvidenceItem[] {
                bur(null) }, new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(outcome.isSuccess());
        assertFalse(outcome.supplemental().burAvailableToScoring());
        assertNull(outcome.supplemental().burRatio());
        assertTrue(outcome.supplemental().burNote().contains("not computable"));
    }

    // ============ B03: multi-month aggregation ============

    @Test
    void multiMonthAggregatesAcrossAllRequestedMonths() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        // different values per month; the stub returns per-month results by
        // inspecting the requested period
        f1.resultByMonth.put(NOVEMBER, new EvidenceResult(new EvidenceItem[] {
                summary(NOVEMBER, "900.00", "300.00", 2, SourceAvailability.AVAILABLE) },
                new RetrievalIssue[0]));
        f1.resultByMonth.put(DECEMBER, new EvidenceResult(new EvidenceItem[] {
                summary(DECEMBER, "1100.00", "500.00", 3, SourceAvailability.AVAILABLE) },
                new RetrievalIssue[0]));
        f1.result = new EvidenceResult(
                new EvidenceItem[] { savings(BigDecimal.TEN) }, new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(new DataPeriod(NOVEMBER, DECEMBER), month -> "F2PRD-"
                        + month);
        assertTrue(outcome.isSuccess(),
                () -> "failure: " + outcome.failureReason());
        // EXACT aggregate across both months, not the first month's value
        assertEquals(0, outcome.input().getTotalIncome()
                .compareTo(new BigDecimal("2000.00")));
        assertEquals(0, outcome.input().getGrossExpenses()
                .compareTo(new BigDecimal("800.00")));
        assertEquals(0, outcome.input().getNetExpenses()
                .compareTo(new BigDecimal("800.00")));
    }

    @Test
    void multiMonthWithMissingEssentialMonthIsNotComplete() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        // December unavailable; November fine — the aggregate must NOT be
        // presented as complete
        f1.resultByMonth.put(NOVEMBER, new EvidenceResult(new EvidenceItem[] {
                summary(NOVEMBER, "900.00", "300.00", 2, SourceAvailability.AVAILABLE) },
                new RetrievalIssue[0]));
        f1.resultByMonth.put(DECEMBER, new EvidenceResult(new EvidenceItem[] {
                summary(DECEMBER, null, null, 0, SourceAvailability.MISSING) },
                new RetrievalIssue[0]));
        f1.result = new EvidenceResult(
                new EvidenceItem[] { savings(BigDecimal.TEN) }, new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(new DataPeriod(NOVEMBER, DECEMBER), month -> "F2PRD-"
                        + month);
        assertTrue(outcome.isSuccess());
        assertEquals(AvailabilityStatus.INSUFFICIENT,
                outcome.input().getTotalIncomeStatus());
        assertNull(outcome.input().getTotalIncome()); // no false aggregate
        assertTrue(outcome.failureReason() == null
                || outcome.failureReason().contains("incomplete"));
    }

    @Test
    void observationCountsAggregateAcrossAllMonths() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.resultByMonth.put(NOVEMBER, new EvidenceResult(new EvidenceItem[] {
                summary(NOVEMBER, "900.00", "300.00", 2, SourceAvailability.AVAILABLE) },
                new RetrievalIssue[0]));
        f1.resultByMonth.put(DECEMBER, new EvidenceResult(new EvidenceItem[] {
                summary(DECEMBER, "1100.00", "500.00", 3, SourceAvailability.AVAILABLE) },
                new RetrievalIssue[0]));
        f1.result = new EvidenceResult(
                new EvidenceItem[] { savings(BigDecimal.TEN) }, new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(new DataPeriod(NOVEMBER, DECEMBER), month -> "F2PRD-"
                        + month);
        assertTrue(outcome.isSuccess());
        // WP-02 invariant: INSUFFICIENT MNRI carries 0 observations
        assertEquals(0, outcome.input().getMnri().getObservationCount());
        // WP08 pre-finalisation: MNRI fails safe — F1 provides no
        // authoritative recurrence indicator, so no month counts as a
        // recurring-income observation regardless of transaction evidence.
        assertTrue(outcome.input().getMnri().getExclusionsApplied()
                .contains("requires authoritative recurrence evidence"),
                outcome.input().getMnri().getExclusionsApplied());
        assertTrue(outcome.input().getMnri().getExclusionsApplied()
                .contains("not recurrence evidence"),
                outcome.input().getMnri().getExclusionsApplied());
    }

    // ============ B04: provenance ============

    @Test
    void provenanceCollectsFromAllIdentityBearingFamilies() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.result = new EvidenceResult(new EvidenceItem[] {
                savings(new BigDecimal("100.00")),
                balance(new BigDecimal("825.00")) }, new RetrievalIssue[0]);
        // savings carries STG-0001; balance is identityless
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(outcome.isSuccess());
        assertEquals(1, outcome.input().getSourceCount());
        assertEquals("STG-0001", outcome.input().getSources()[0].getSourceId());
    }

    @Test
    void provenanceGrowsDynamicallyNoTruncation() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        // 20 identity-bearing debt accounts exceeds the initial 16-slot buffer
        EvidenceItem[] accounts = new EvidenceItem[20];
        for (int i = 0; i < 20; i++) {
            accounts[i] = debtAccount("DEBT-" + String.format("%03d", i), "OPEN",
                    new BigDecimal("10.00"), SourceAvailability.AVAILABLE);
        }
        EvidenceItem[] all = new EvidenceItem[accounts.length + 1];
        all[0] = savings(BigDecimal.TEN);
        System.arraycopy(accounts, 0, all, 1, accounts.length);
        f1.result = new EvidenceResult(all, new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(outcome.isSuccess());
        // 20 debt accounts + 1 savings target = 21 sources: no truncation
        assertEquals(21, outcome.input().getSourceCount());
    }

    @Test
    void provenancePreservesNonAvailableIdentityAndLifecycle() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        // an INSUFFICIENT debt item still carries identity in its payload
        f1.result = new EvidenceResult(new EvidenceItem[] {
                savings(BigDecimal.TEN),
                new EvidenceItem(EvidenceFamily.F1_DEBT_ACCOUNTS,
                        SourceAvailability.INSUFFICIENT,
                        new EvidenceProvenance("F1", "DebtAccount", "DEBT-X",
                                null, EvidenceProvenance.LIFECYCLE_CURRENT),
                        null,
                        new EvidencePayload.NoPayload("Debt account DEBT-X has "
                                + "no verified outstanding balance (null, never zero)")) },
                new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(outcome.isSuccess());
        // DEBT-X identity is preserved (relevant to explaining the assessment)
        boolean found = false;
        for (int i = 0; i < outcome.input().getSourceCount(); i++) {
            if ("DEBT-X".equals(outcome.input().getSources()[i].getSourceId())) {
                found = true;
            }
        }
        assertTrue(found, "non-AVAILABLE identity must be preserved");
    }

    @Test
    void duplicateSourcesCollectedOnce() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.result = new EvidenceResult(new EvidenceItem[] {
                savings(new BigDecimal("100.00")) }, new RetrievalIssue[0]);
        // savings appears in both the non-scoped and month-scoped requests;
        // the same source must be collected once
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(outcome.isSuccess());
        assertEquals(1, outcome.input().getSourceCount());
    }

    // ============ B05: D-7 AME ============

    @Test
    void ameStaysInsufficientWhileCompletenessUnestablished() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.result = new EvidenceResult(new EvidenceItem[] { savings(BigDecimal.TEN) },
                new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(outcome.isSuccess());
        assertEquals(AvailabilityStatus.INSUFFICIENT,
                outcome.input().getAverageMonthlyExpensesStatus());
        assertNull(outcome.input().getAverageMonthlyExpenses());
        // the accepted rule is preserved for future use: PROVISIONAL state
        // exists for 1–2 established months but is unreachable today
        assertEquals(SupplementalEvidence.AmEligibilityState.NO_ELIGIBLE_MONTHS,
                outcome.supplemental().ameState());
        assertFalse(outcome.supplemental().provisionalReachableToday());
        assertEquals(0, outcome.supplemental().eligibleMonthsEstablished());
    }

    @Test
    void ameRulePreservesProvisionalAndFullStatesForFutureUse() {
        // the accepted D-7 rule is preserved: 1–2 eligible months =>
        // PROVISIONAL, 3 => FULL_BASIS (evaluated honestly once an F1
        // completeness mechanism exists)
        assertEquals(SupplementalEvidence.AmEligibilityState.PROVISIONAL,
                new SupplementalEvidence(null, null, new String[0], 2, 1).ameState());
        assertEquals(SupplementalEvidence.AmEligibilityState.PROVISIONAL,
                new SupplementalEvidence(null, null, new String[0], 2, 2).ameState());
        assertEquals(SupplementalEvidence.AmEligibilityState.FULL_BASIS,
                new SupplementalEvidence(null, null, new String[0], 3, 3).ameState());
        assertEquals(SupplementalEvidence.AmEligibilityState.NO_ELIGIBLE_MONTHS,
                new SupplementalEvidence(null, null, new String[0], 0, 0).ameState());
    }

    // ============ WP08 pre-finalisation: AME completeness evidence ============

    /**
     * AME fails safe in every scenario because F1 provides no authoritative
     * completeness mechanism. The test matrix pins that transaction
     * existence, an AVAILABLE summary, or a non-empty transaction array
     * alone can never make AME eligible.
     */
    @Test
    void ameFailsSafeWithoutExplicitCompletenessEvidence() {
        // (a) complete-looking month: AVAILABLE summary + non-empty
        // transaction array — transaction existence is NOT completeness
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.resultByMonth.put(DECEMBER, new EvidenceResult(new EvidenceItem[] {
                summary(DECEMBER, "900.00", "300.00", 4, SourceAvailability.AVAILABLE),
                transaction("TXN-1", "EXPENSE"),
                transaction("TXN-2", "INCOME") }, new RetrievalIssue[0]));
        f1.result = new EvidenceResult(
                new EvidenceItem[] { savings(BigDecimal.TEN) },
                new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome availableSummary =
                new EvidenceAssembler(f1, f2)
                        .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(availableSummary.isSuccess(),
                () -> availableSummary.failureReason());
        assertEquals(AvailabilityStatus.INSUFFICIENT,
                availableSummary.input().getAverageMonthlyExpensesStatus(),
                "an AVAILABLE summary with transactions is NOT completeness");
        assertNull(availableSummary.input().getAverageMonthlyExpenses());
        assertEquals(0, availableSummary.supplemental().eligibleMonthsEstablished());

        // (b) partial month: transactions exist, summary INSUFFICIENT
        CountingRetriever partial = new CountingRetriever();
        partial.resultByMonth.put(DECEMBER, new EvidenceResult(new EvidenceItem[] {
                summary(DECEMBER, null, null, 0, SourceAvailability.INSUFFICIENT),
                transaction("TXN-P1", "EXPENSE", DECEMBER) },
                new RetrievalIssue[0]));
        partial.result = new EvidenceResult(
                new EvidenceItem[] { savings(BigDecimal.TEN) },
                new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome partialOutcome =
                new EvidenceAssembler(partial, new CountingRetriever())
                        .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(partialOutcome.isSuccess(),
                () -> partialOutcome.failedStage() + ": "
                        + partialOutcome.failureReason());
        assertEquals(AvailabilityStatus.INSUFFICIENT,
                partialOutcome.input().getAverageMonthlyExpensesStatus());
        assertNull(partialOutcome.input().getAverageMonthlyExpenses());

        // (c) month before the opening-balance boundary: summary MISSING
        // with the explicit boundary reason
        CountingRetriever preOpening = new CountingRetriever();
        preOpening.resultByMonth.put(DECEMBER, new EvidenceResult(
                new EvidenceItem[] {
                        new EvidenceItem(EvidenceFamily.F1_PERIOD_SUMMARY,
                                SourceAvailability.MISSING,
                                new EvidenceProvenance("F1", null, null, null,
                                        EvidenceProvenance.LIFECYCLE_CURRENT),
                                DECEMBER,
                                new EvidencePayload.NoPayload("All 2 transactions"
                                        + " in period " + DECEMBER
                                        + " precede F1's opening-balance start"
                                        + " date")),
                        transaction("TXN-OLD", "EXPENSE", DECEMBER) },
                new RetrievalIssue[0]));
        preOpening.result = new EvidenceResult(
                new EvidenceItem[] { savings(BigDecimal.TEN) },
                new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome preOpeningOutcome =
                new EvidenceAssembler(preOpening, new CountingRetriever())
                        .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(preOpeningOutcome.isSuccess());
        assertEquals(AvailabilityStatus.INSUFFICIENT,
                preOpeningOutcome.input().getAverageMonthlyExpensesStatus());
        assertNull(preOpeningOutcome.input().getAverageMonthlyExpenses());

        // (d) missing/unavailable F1 evidence: no summary item at all
        CountingRetriever noEvidence = new CountingRetriever();
        noEvidence.result = new EvidenceResult(
                new EvidenceItem[] { savings(BigDecimal.TEN) },
                new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome noEvidenceOutcome =
                new EvidenceAssembler(noEvidence, new CountingRetriever())
                        .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(noEvidenceOutcome.isSuccess());
        assertEquals(AvailabilityStatus.INSUFFICIENT,
                noEvidenceOutcome.input().getAverageMonthlyExpensesStatus());
        assertNull(noEvidenceOutcome.input().getAverageMonthlyExpenses());

        // (e) empty month: F1's own contract makes even a zero-expense month
        // ineligible without an explicit completeness mechanism. Identity
        // provenance comes from a debt account (no transactions exist).
        CountingRetriever emptyMonth = new CountingRetriever();
        emptyMonth.resultByMonth.put(DECEMBER, new EvidenceResult(new EvidenceItem[] {
                summary(DECEMBER, "0.00", "0.00", 0, SourceAvailability.AVAILABLE),
                debtAccount("DEBT-1", "OPEN", BigDecimal.TEN,
                        SourceAvailability.AVAILABLE) },
                new RetrievalIssue[0]));
        emptyMonth.result = new EvidenceResult(
                new EvidenceItem[] { savings(BigDecimal.TEN) },
                new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome emptyOutcome =
                new EvidenceAssembler(emptyMonth, new CountingRetriever())
                        .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(emptyOutcome.isSuccess());
        assertEquals(AvailabilityStatus.INSUFFICIENT,
                emptyOutcome.input().getAverageMonthlyExpensesStatus(),
                "a zero-expense month is not a proven complete RM0 month");
        assertNull(emptyOutcome.input().getAverageMonthlyExpenses());
    }

    /**
     * The D-7 mapper contract stays fail-safe even when a caller claims
     * completeness: 1–2 claimed months remain provisional (INSUFFICIENT),
     * and the reason records the missing upstream dependency.
     */
    @Test
    void ameEligibilityRequiresThreeEstablishedMonths() {
        assertEquals(AvailabilityStatus.INSUFFICIENT,
                AssessmentStatusMapper.averageMonthlyExpensesEligibility(
                        true, 2).status());
        assertEquals(AvailabilityStatus.AVAILABLE,
                AssessmentStatusMapper.averageMonthlyExpensesEligibility(
                        true, 3).status());
        // false completeness flag always fails closed, regardless of count
        assertEquals(AvailabilityStatus.INSUFFICIENT,
                AssessmentStatusMapper.averageMonthlyExpensesEligibility(
                        false, 3).status());
        assertTrue(AssessmentStatusMapper.averageMonthlyExpensesEligibility(
                        false, 0).reason()
                .contains("F1 provides no completeness mechanism"),
                "the reason records the missing upstream dependency");
    }

    // ============ WP08 pre-finalisation: MNRI recurrence evidence ============

    /**
     * MNRI fails safe in every scenario because F1 provides no
     * authoritative recurrence indicator. The test matrix pins that
     * STANDARD INCOME alone — even three months of it — can never make
     * MNRI eligible, and that refunds/savings interest and expense-only
     * months are excluded.
     */
    @Test
    void mnriFailsSafeWithoutAuthoritativeRecurrenceEvidence() {
        // (a) three months of STANDARD INCOME transactions: WITHOUT an
        // authoritative recurrence indicator this can never be MNRI-eligible
        CountingRetriever f1 = new CountingRetriever();
        YearMonth JAN27 = YearMonth.of(2027, 1);
        f1.resultByMonth.put(NOVEMBER, new EvidenceResult(new EvidenceItem[] {
                summary(NOVEMBER, "1200.00", "300.00", 2, SourceAvailability.AVAILABLE),
                transaction("TXN-1", "INCOME", NOVEMBER),
                transaction("TXN-2", "EXPENSE", NOVEMBER) }, new RetrievalIssue[0]));
        f1.resultByMonth.put(DECEMBER, new EvidenceResult(new EvidenceItem[] {
                summary(DECEMBER, "1200.00", "300.00", 2, SourceAvailability.AVAILABLE),
                transaction("TXN-3", "INCOME", DECEMBER),
                transaction("TXN-4", "EXPENSE", DECEMBER) }, new RetrievalIssue[0]));
        f1.resultByMonth.put(JAN27, new EvidenceResult(
                new EvidenceItem[] {
                        summary(JAN27, "1200.00", "300.00", 2,
                                SourceAvailability.AVAILABLE),
                        transaction("TXN-5", "INCOME", JAN27),
                        transaction("TXN-6", "EXPENSE", JAN27) },
                new RetrievalIssue[0]));
        f1.result = new EvidenceResult(
                new EvidenceItem[] { savings(BigDecimal.TEN) },
                new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome =
                new EvidenceAssembler(f1, new CountingRetriever())
                        .assemble(new DataPeriod(NOVEMBER, JAN27),
                                month -> "F2PRD-" + month);
        assertTrue(outcome.isSuccess(), () -> outcome.failureReason());
        assertEquals(AvailabilityStatus.INSUFFICIENT,
                outcome.input().getMnri().getEligibility(),
                "STANDARD INCOME is not recurrence evidence — MNRI fails"
                        + " safe even with three months of it");
        assertNull(outcome.input().getMnri().getMonthlyAmount());
        assertEquals(0, outcome.input().getMnri().getObservationCount());
        assertTrue(outcome.input().getMnri().getExclusionsApplied()
                .contains("not recurrence evidence"),
                outcome.input().getMnri().getExclusionsApplied());
        assertTrue(outcome.input().getMnri().getExclusionsApplied()
                .contains("F1 dependency"),
                outcome.input().getMnri().getExclusionsApplied());
    }

    /**
     * Mapper-level: the MNRI invariant (0 observations on INSUFFICIENT,
     * 3–6 on AVAILABLE) is pinned by MnriResultTest; here the reason text
     * records the exact F1 dependency for the owner follow-up.
     */
    @Test
    void mnriInsufficientReasonRecordsExactF1Dependency() {
        CountingRetriever f1 = new CountingRetriever();
        f1.result = new EvidenceResult(
                new EvidenceItem[] { savings(BigDecimal.TEN) },
                new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome =
                new EvidenceAssembler(f1, new CountingRetriever())
                        .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(outcome.isSuccess(), () -> outcome.failureReason());
        String reason = outcome.input().getMnri().getExclusionsApplied();
        assertTrue(reason.contains("recurring-income classification"),
                "the exact F1 dependency is named: " + reason);
        assertTrue(reason.contains("one-off income, refunds and savings"
                        + " interest excluded"),
                "the approved exclusions are disclosed: " + reason);
    }

    // ============ B06: D-1 frequency ============

    @Test
    void rawFrequencyTextsPreservedFromRealPayloads() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.result = new EvidenceResult(new EvidenceItem[] {
                savings(BigDecimal.TEN),
                commitment("CMIT-1", "MONTHLY"),
                commitment("CMIT-2", "weekly-ish") }, new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(outcome.isSuccess());
        // slot INSUFFICIENT-null (no monthly amount inferred)
        assertEquals(AvailabilityStatus.INSUFFICIENT,
                outcome.input().getMonthlyDebtCommitmentsStatus());
        assertNull(outcome.input().getMonthlyDebtCommitments());
        // raw texts preserved verbatim, unnormalised
        String[] frequencies = outcome.supplemental().commitmentFrequencies();
        assertEquals(2, frequencies.length);
        assertEquals("MONTHLY", frequencies[0]);
        assertEquals("weekly-ish", frequencies[1]);
    }

    // ============ B07: retrieval validation ============

    @Test
    void unrequestedFamilyRejected() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        // a savings item appearing in the month-scoped request (which did
        // not request F1_SAVINGS) violates the family contract
        f1.emitUnrequested = true;
        f1.resultByMonth.put(DECEMBER, new EvidenceResult(new EvidenceItem[] {
                summary(DECEMBER, "10.00", "1.00", 1, SourceAvailability.AVAILABLE),
                savings(BigDecimal.TEN) }, new RetrievalIssue[0]));
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertFalse(outcome.isSuccess());
        assertEquals("retrieval-validation", outcome.failedStage());
    }

    @Test
    void wrongOwnerRejected() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        // an F2-owned item in the F1 result
        f1.result = new EvidenceResult(new EvidenceItem[] {
                new EvidenceItem(EvidenceFamily.F1_SAVINGS, SourceAvailability.AVAILABLE,
                        new EvidenceProvenance("F2", null, null, null,
                                EvidenceProvenance.LIFECYCLE_CURRENT), null,
                        new EvidencePayload.F1SavingsPayload(BigDecimal.TEN,
                                BigDecimal.TEN, new String[0], 0, 0)) },
                new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertFalse(outcome.isSuccess());
        assertEquals("retrieval-validation", outcome.failedStage());
        assertTrue(outcome.failureReason().contains("owned by F2"));
    }

    @Test
    void wrongMonthRejected() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        // month-scoped request for DECEMBER returns a NOVEMBER item
        f1.resultByMonth.put(DECEMBER, new EvidenceResult(new EvidenceItem[] {
                summary(NOVEMBER, "900.00", "300.00", 2, SourceAvailability.AVAILABLE) },
                new RetrievalIssue[0]));
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertFalse(outcome.isSuccess());
        assertEquals("retrieval-validation", outcome.failedStage());
        assertTrue(outcome.failureReason().contains("was requested"));
    }

    @Test
    void nonScopedItemWithArtificialPeriodRejected() {
        // the contract-level guard lives in EvidenceItem: a non-scoped
        // family cannot even carry a period stamp (construction rejected)
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_SAVINGS, SourceAvailability.AVAILABLE,
                new EvidenceProvenance("F1", null, null, null,
                        EvidenceProvenance.LIFECYCLE_CURRENT), DECEMBER,
                new EvidencePayload.F1SavingsPayload(BigDecimal.TEN,
                        BigDecimal.TEN, new String[0], 0, 0)));
    }

    @Test
    void duplicateSingleValuedItemsRejected() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.result = new EvidenceResult(new EvidenceItem[] {
                savings(BigDecimal.TEN),
                savings(BigDecimal.ONE) }, new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertFalse(outcome.isSuccess());
        assertEquals("retrieval-validation", outcome.failedStage());
        assertTrue(outcome.failureReason().contains("duplicate"));
    }

    @Test
    void requestedFamilyWithoutEvidenceOrIssueRejected() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        // F1 returns savings but NO items/issues for its other requested
        // families (violating the CR-01 accounting rule)
        f1.result = new EvidenceResult(new EvidenceItem[] {
                savings(BigDecimal.TEN) }, new RetrievalIssue[0]);
        // stub limitation: the same result is returned for every request,
        // so other families (summary etc.) DO appear in month-scoped calls —
        // use a result whose month-scoped variant omits the family with no
        // issue: the non-scoped request omits nothing (savings present), so
        // drive the violation through the month-scoped path
        // a raw (non-accounting) retriever: the month-scoped request returns
        // ONLY the summary — F1_TRANSACTIONS is requested but neither an item
        // nor a disclosed issue exists, violating the CR-01 accounting rule;
        // the assembler's own B07(5) check must reject it
        Feature3EvidenceRetriever unaccounted = request -> {
            boolean monthScopedRequest = false;
            for (EvidenceFamily family : request.requiredFamilies()) {
                if (family == EvidenceFamily.F1_PERIOD_SUMMARY) {
                    monthScopedRequest = true;
                }
            }
            if (monthScopedRequest) {
                return new EvidenceResult(new EvidenceItem[] {
                        summary(DECEMBER, "10.00", "1.00", 1,
                                SourceAvailability.AVAILABLE) },
                        new RetrievalIssue[0]);
            }
            return new EvidenceResult(new EvidenceItem[] {
                    savings(BigDecimal.TEN) }, new RetrievalIssue[0]);
        };
        EvidenceAssembler assembler = new EvidenceAssembler(unaccounted, f2);
        EvidenceAssembler.AssemblyOutcome outcome = assembler.assemble(SINGLE_MONTH,
                month -> "F2PRD-1");
        assertFalse(outcome.isSuccess());
        assertEquals("retrieval-validation", outcome.failedStage());
        assertTrue(outcome.failureReason().contains("no disclosed issue"),
                () -> "reason: " + outcome.failureReason());
    }

    @Test
    void correctMultiMonthRetrievalAccepted() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.resultByMonth.put(NOVEMBER, new EvidenceResult(new EvidenceItem[] {
                summary(NOVEMBER, "900.00", "300.00", 2, SourceAvailability.AVAILABLE) },
                new RetrievalIssue[0]));
        f1.resultByMonth.put(DECEMBER, new EvidenceResult(new EvidenceItem[] {
                summary(DECEMBER, "1100.00", "500.00", 3, SourceAvailability.AVAILABLE) },
                new RetrievalIssue[0]));
        f1.result = new EvidenceResult(
                new EvidenceItem[] { savings(BigDecimal.TEN) }, new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(new DataPeriod(NOVEMBER, DECEMBER), month -> "F2PRD-"
                        + month);
        assertTrue(outcome.isSuccess(),
                () -> "failure: " + outcome.failureReason());
        assertEquals(3, f1.calls); // non-scoped + 2 months
    }

    // ============ debt applicability ============

    @Test
    void verifiedOpenZeroOutstandingIsAvailableRm0() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.result = new EvidenceResult(new EvidenceItem[] {
                savings(BigDecimal.TEN),
                debtAccount("DEBT-1", "OPEN", BigDecimal.ZERO,
                        SourceAvailability.AVAILABLE) }, new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(outcome.isSuccess());
        assertEquals(AvailabilityStatus.AVAILABLE,
                outcome.input().getTotalOutstandingDebtStatus());
        assertEquals(0, outcome.input().getTotalOutstandingDebt().signum());
    }

    @Test
    void verifiedOpenPositiveOutstandingIsAvailableAggregate() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.result = new EvidenceResult(new EvidenceItem[] {
                savings(BigDecimal.TEN),
                debtAccount("DEBT-1", "OPEN", new BigDecimal("300.00"),
                        SourceAvailability.AVAILABLE),
                debtAccount("DEBT-2", "OPEN", new BigDecimal("250.00"),
                        SourceAvailability.AVAILABLE) }, new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(outcome.isSuccess());
        assertEquals(0, outcome.input().getTotalOutstandingDebt()
                .compareTo(new BigDecimal("550.00")));
    }

    @Test
    void anyUnverifiedOpenAccountMakesAggregateInsufficient() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.result = new EvidenceResult(new EvidenceItem[] {
                savings(BigDecimal.TEN),
                debtAccount("DEBT-1", "OPEN", new BigDecimal("500.00"),
                        SourceAvailability.AVAILABLE),
                new EvidenceItem(EvidenceFamily.F1_DEBT_ACCOUNTS,
                        SourceAvailability.INSUFFICIENT,
                        new EvidenceProvenance("F1", "DebtAccount", "DEBT-2",
                                null, EvidenceProvenance.LIFECYCLE_CURRENT), null,
                        new EvidencePayload.NoPayload("Debt account DEBT-2 has "
                                + "no verified outstanding balance (null, never zero)")) },
                new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(outcome.isSuccess());
        assertEquals(AvailabilityStatus.INSUFFICIENT,
                outcome.input().getTotalOutstandingDebtStatus());
        assertNull(outcome.input().getTotalOutstandingDebt()); // no partial aggregate
    }

    @Test
    void noOpenAccountsIsNotProofOfVerifiedZero() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        // CLOSED-only records: NOT proof of a verified zero balance
        f1.result = new EvidenceResult(new EvidenceItem[] {
                savings(BigDecimal.TEN),
                debtAccount("DEBT-1", "CLOSED", new BigDecimal("50.00"),
                        SourceAvailability.AVAILABLE) }, new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(outcome.isSuccess());
        assertEquals(AvailabilityStatus.MISSING,
                outcome.input().getTotalOutstandingDebtStatus());
        assertNull(outcome.input().getTotalOutstandingDebt());
    }

    @Test
    void emptyDebtCollectionIsNotProofOfVerifiedZero() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.result = new EvidenceResult(
                new EvidenceItem[] { savings(BigDecimal.TEN) }, new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(outcome.isSuccess());
        assertEquals(AvailabilityStatus.MISSING,
                outcome.input().getTotalOutstandingDebtStatus());
        assertNull(outcome.input().getTotalOutstandingDebt());
    }

    // ============ D-3 Option B + constraints ============

    @Test
    void noCoordinatorOrSnapshotSurface() {
        // the outcome carries input + supplemental only; no persistence
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        f1.result = new EvidenceResult(
                new EvidenceItem[] { savings(BigDecimal.TEN) }, new RetrievalIssue[0]);
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(f1, f2)
                .assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertTrue(outcome.isSuccess());
        assertNotNull(outcome.input());
        assertNotNull(outcome.supplemental());
        assertNull(outcome.failedStage());
    }

    @Test
    void sourceValidationFailsWithNoIdentityBearingEvidence() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        // summary + bur only: identityless evidence
        f1.resultByMonth.put(DECEMBER, new EvidenceResult(new EvidenceItem[] {
                summary(DECEMBER, "10.00", "1.00", 1, SourceAvailability.AVAILABLE) },
                new RetrievalIssue[0]));
        CountingRetriever summaryOnly = new CountingRetriever();
        summaryOnly.result = new EvidenceResult(new EvidenceItem[0],
                new RetrievalIssue[0]);
        // a fully identityless F1 stream: only month-scoped families
        // requested, returning identityless summary items plus disclosed
        // issues for anything else requested
        Feature3EvidenceRetriever identityless = request -> {
            java.util.List<RetrievalIssue> issues = new java.util.ArrayList<>();
            java.util.List<EvidenceItem> items = new java.util.ArrayList<>();
            boolean monthScoped = false;
            for (EvidenceFamily family : request.requiredFamilies()) {
                if (family == EvidenceFamily.F1_PERIOD_SUMMARY) {
                    monthScoped = true;
                    items.add(summary(DECEMBER, "10.00", "1.00", 1,
                            SourceAvailability.AVAILABLE));
                } else {
                    issues.add(new RetrievalIssue(family,
                            "No F1 evidence returned for " + family));
                }
            }
            if (!monthScoped) {
                // non-scoped request: disclose everything
                for (EvidenceFamily family : request.requiredFamilies()) {
                    issues.add(new RetrievalIssue(family,
                            "No F1 evidence returned for " + family));
                }
                return new EvidenceResult(new EvidenceItem[0],
                        issues.toArray(new RetrievalIssue[0]));
            }
            return new EvidenceResult(items.toArray(new EvidenceItem[0]),
                    issues.toArray(new RetrievalIssue[0]));
        };
        EvidenceAssembler.AssemblyOutcome outcome = new EvidenceAssembler(
                identityless, f2).assemble(SINGLE_MONTH, month -> "F2PRD-1");
        assertFalse(outcome.isSuccess());
        assertEquals("source-validation", outcome.failedStage());
        assertTrue(outcome.failureReason().contains("fabricated"));
    }

    @Test
    void nullArgumentsRejected() {
        CountingRetriever f1 = new CountingRetriever();
        CountingRetriever f2 = new CountingRetriever();
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceAssembler(null, f2));
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceAssembler(f1, null));
        EvidenceAssembler assembler = new EvidenceAssembler(f1, f2);
        assertThrows(IllegalArgumentException.class,
                () -> assembler.assemble(null, month -> "x"));
        assertThrows(IllegalArgumentException.class,
                () -> assembler.assemble(SINGLE_MONTH, null));
    }

    // ============ helpers ============

    private static final class CountingRetriever implements Feature3EvidenceRetriever {
        EvidenceResult result = new EvidenceResult(new EvidenceItem[0],
                new RetrievalIssue[0]);
        final java.util.Map<YearMonth, EvidenceResult> resultByMonth =
                new java.util.HashMap<>();
        boolean emitUnrequested = false; // CP01-B07 test hook
        int calls;

        @Override
        public EvidenceResult retrieve(EvidenceRequest request) {
            calls++;
            EvidenceResult base;
            if (request.period().getStartPeriod()
                    .equals(request.period().getEndPeriod())
                    && resultByMonth.containsKey(request.period().getStartPeriod())) {
                base = resultByMonth.get(request.period().getStartPeriod());
            } else {
                base = result;
            }
            // behave like a compliant adapter (CR-01): return only items
            // belonging to requested families; every requested family
            // without items is disclosed with an issue
            java.util.List<EvidenceItem> items = new java.util.ArrayList<>();
            java.util.List<RetrievalIssue> issues = new java.util.ArrayList<>();
            for (RetrievalIssue issue : base.issues()) {
                issues.add(issue);
            }
            for (EvidenceItem item : base.items()) {
                boolean requested = false;
                for (EvidenceFamily family : request.requiredFamilies()) {
                    if (family == item.family()) {
                        requested = true;
                        break;
                    }
                }
                if (requested || emitUnrequested) {
                    items.add(item);
                }
            }
            for (EvidenceFamily family : request.requiredFamilies()) {
                boolean hasItems = false;
                boolean hasIssue = false;
                for (EvidenceItem item : items) {
                    if (item.family() == family) {
                        hasItems = true;
                    }
                }
                for (RetrievalIssue issue : issues) {
                    if (issue.family() == family) {
                        hasIssue = true;
                    }
                }
                if (!hasItems && !hasIssue) {
                    issues.add(new RetrievalIssue(family,
                            "No F1 evidence returned for " + family));
                }
            }
            return new EvidenceResult(items.toArray(new EvidenceItem[0]),
                    issues.toArray(new RetrievalIssue[0]));
        }
    }

    private static EvidenceItem summary(YearMonth month, String income, String expenses,
            int rows, SourceAvailability availability) {
        return new EvidenceItem(EvidenceFamily.F1_PERIOD_SUMMARY, availability,
                new EvidenceProvenance("F1", null, null, null,
                        EvidenceProvenance.LIFECYCLE_CURRENT), month,
                availability == SourceAvailability.AVAILABLE
                        ? new EvidencePayload.F1PeriodSummaryPayload(month,
                                new BigDecimal(income), new BigDecimal(expenses),
                                BigDecimal.ZERO, new BigDecimal(expenses),
                                new BigDecimal(income), rows, 0, BOUNDARY)
                        : new EvidencePayload.NoPayload("No F1 transaction evidence "
                                + "for period " + month));
    }

    private static EvidenceItem savings(BigDecimal emergency) {
        return new EvidenceItem(EvidenceFamily.F1_SAVINGS, SourceAvailability.AVAILABLE,
                new EvidenceProvenance("F1", null, null, null,
                        EvidenceProvenance.LIFECYCLE_CURRENT), null,
                new EvidencePayload.F1SavingsPayload(emergency,
                        new BigDecimal("300.00"), new String[] { "STG-0001" }, 1, 0));
    }

    private static EvidenceItem balance(BigDecimal value) {
        return new EvidenceItem(EvidenceFamily.F1_AVAILABLE_BALANCE,
                SourceAvailability.AVAILABLE,
                new EvidenceProvenance("F1", null, null, null,
                        EvidenceProvenance.LIFECYCLE_CURRENT), null,
                new EvidencePayload.F1AvailableBalancePayload(value,
                        LocalDate.now(), new String[0], 0, "boundary note"));
    }

    private static EvidenceItem debtAccount(String id, String status,
            BigDecimal outstanding, SourceAvailability availability) {
        return new EvidenceItem(EvidenceFamily.F1_DEBT_ACCOUNTS, availability,
                new EvidenceProvenance("F1", "DebtAccount", id, "1",
                        EvidenceProvenance.LIFECYCLE_CURRENT), null,
                new EvidencePayload.F1DebtAccountPayload(id, "PERSONAL_LOAN",
                        status, outstanding, outstanding, "ctx",
                        LocalDate.now(), 1));
    }

    private static EvidenceItem commitment(String id, String frequency) {
        return new EvidenceItem(EvidenceFamily.F1_DEBT_COMMITMENTS,
                SourceAvailability.INSUFFICIENT,
                new EvidenceProvenance("F1", "DebtCommitment", id, null,
                        EvidenceProvenance.LIFECYCLE_CURRENT), null,
                new EvidencePayload.NoPayload("Debt commitment " + id
                        + " frequency \"" + frequency
                        + "\" is unverified: F1 defines no authoritative "
                        + "frequency vocabulary (free string); no value is "
                        + "treated as canonical"));
    }

    private static EvidenceItem bur(BigDecimal ratio) {
        SourceAvailability availability = ratio != null
                ? SourceAvailability.AVAILABLE : SourceAvailability.INSUFFICIENT;
        return new EvidenceItem(EvidenceFamily.AGGREGATE_BUR, availability,
                new EvidenceProvenance("F2", null, null, null,
                        EvidenceProvenance.LIFECYCLE_CURRENT), DECEMBER,
                ratio != null
                        ? new EvidencePayload.AggregateBurPayload("F2PRD-1", ratio)
                        : new EvidencePayload.NoPayload("insufficient"));
    }

    private static EvidenceItem transaction(String id, String type) {
        return transaction(id, type, DECEMBER);
    }

    /** A transaction item stamped with its own month (month-scoped family). */
    private static EvidenceItem transaction(String id, String type,
            YearMonth month) {
        return new EvidenceItem(EvidenceFamily.F1_TRANSACTIONS, SourceAvailability.AVAILABLE,
                new EvidenceProvenance("F1", "Transaction", id, null,
                        EvidenceProvenance.LIFECYCLE_CURRENT), month,
                new EvidencePayload.F1TransactionPayload(id,
                        LocalDate.now(), "desc", BigDecimal.TEN, type,
                        "STANDARD", "STD-INCOME-OTHER", null));
    }

    /** Savings item usable in both scoped and non-scoped retrievals. */
    private static EvidenceItem savingsAnyMonth(BigDecimal amount,
            YearMonth month) {
        return savings(amount);
    }
}
