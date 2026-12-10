package com.errorocc8.smartstudentbudgettracker.advisor.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;

import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;

/**
 * WP09-03-R1 focused contract tests for F1/F3 evidence alignment:
 * <ul>
 *   <li>F1/F2 scoping predicates on {@link EvidenceFamily}</li>
 *   <li>F1 request acceptance without {@code f2BudgetPeriodId}</li>
 *   <li>Valid and invalid factual F1 payload/family pairings on {@link EvidenceItem}</li>
 *   <li>{@code F1_DEBT_COMMITMENTS} special rule (no factual payload; {@code NoPayload} + non-AVAILABLE only)</li>
 *   <li>F1 month-period and non-month-scoped period invariants on {@link EvidenceItem}</li>
 *   <li>Defensive copying on array-bearing F1 payload records</li>
 * </ul>
 */
class Wp0903R1F1EvidenceContractTest {

    private static final YearMonth DECEMBER = YearMonth.of(2026, 12);
    private static final DataPeriod SINGLE_MONTH = new DataPeriod(DECEMBER, DECEMBER);
    private static final LocalDate DEC_05 = LocalDate.of(2026, 12, 5);
    private static final LocalDate JAN_01 = LocalDate.of(2026, 1, 1);

    private static EvidenceProvenance f1Identity(String entityType, String entityId) {
        return new EvidenceProvenance("F1", entityType, entityId, null,
                EvidenceProvenance.LIFECYCLE_CURRENT);
    }

    private static EvidenceProvenance f1Identityless() {
        return new EvidenceProvenance("F1", null, null, null,
                EvidenceProvenance.LIFECYCLE_CURRENT);
    }

    private static EvidencePayload.F1TransactionPayload txPayload() {
        return new EvidencePayload.F1TransactionPayload(
                "TXN-0001", DEC_05, "Lunch", new BigDecimal("12.50"),
                "EXPENSE", "STANDARD", "STD-EXPENSE-FOOD-BEVERAGES", null);
    }

    private static EvidencePayload.F1PeriodSummaryPayload summaryPayload() {
        return new EvidencePayload.F1PeriodSummaryPayload(
                DECEMBER, new BigDecimal("1000.00"), new BigDecimal("200.00"),
                BigDecimal.ZERO, new BigDecimal("200.00"), new BigDecimal("800.00"),
                2, 0, JAN_01);
    }

    private static EvidencePayload.F1AvailableBalancePayload balancePayload() {
        return new EvidencePayload.F1AvailableBalancePayload(
                new BigDecimal("500.00"), DEC_05, new String[] { "ADJ-0001" }, 1,
                "F1's computation skips transactions before its opening-balance start date 2026-01-01");
    }

    private static EvidencePayload.F1SavingsPayload savingsPayload() {
        return new EvidencePayload.F1SavingsPayload(
                new BigDecimal("100.00"), new BigDecimal("300.00"),
                new String[] { "STG-0001" }, 1, 2);
    }

    private static EvidencePayload.F1DebtAccountPayload debtAccountPayload() {
        return new EvidencePayload.F1DebtAccountPayload(
                "DEBT-0001", "PERSONAL_LOAN", "OPEN",
                new BigDecimal("1000.00"), new BigDecimal("800.00"),
                "statement", DEC_05, 2);
    }

    private static EvidencePayload.F1DebtPaymentAllocationPayload allocationPayload() {
        return new EvidencePayload.F1DebtPaymentAllocationPayload(
                "ALLOC-0001", "TXN-0002", "DEBT-0001", null,
                new BigDecimal("100.00"));
    }

    private static EvidencePayload.F1PayLaterInstallmentPayload installmentPayload() {
        return new EvidencePayload.F1PayLaterInstallmentPayload(
                "INS-0001", "DEBT-0002", new BigDecimal("100.00"), DEC_05,
                new BigDecimal("80.00"), DEC_05, "verified in app");
    }

    private static EvidencePayload.F1SubscriptionPayload subscriptionPayload() {
        return new EvidencePayload.F1SubscriptionPayload(
                "SUB-0001", "Streaming", new BigDecimal("25.00"), "MONTHLY",
                DEC_05.plusMonths(1), "ACTIVE", null);
    }

    // ---------- 1. EvidenceFamily scoping rules ----------

    @Test
    void f1MonthScopedFamiliesAreOnlyTransactionsAndPeriodSummary() {
        assertTrue(EvidenceFamily.F1_TRANSACTIONS.isF1MonthScopedRequest());
        assertTrue(EvidenceFamily.F1_PERIOD_SUMMARY.isF1MonthScopedRequest());

        EvidenceFamily[] f1NonScoped = new EvidenceFamily[] {
                EvidenceFamily.F1_AVAILABLE_BALANCE,
                EvidenceFamily.F1_SAVINGS,
                EvidenceFamily.F1_DEBT_ACCOUNTS,
                EvidenceFamily.F1_DEBT_COMMITMENTS,
                EvidenceFamily.F1_DEBT_PAYMENT_ALLOCATIONS,
                EvidenceFamily.F1_PAYLATER_INSTALLMENTS,
                EvidenceFamily.F1_SUBSCRIPTIONS
        };
        for (EvidenceFamily family : f1NonScoped) {
            assertFalse(family.isF1MonthScopedRequest(), () -> family + " must not be F1 month-scoped");
            assertFalse(family.isF2PeriodScoped(), () -> family + " must not be F2 period-scoped");
            assertFalse(family.requiresItemPeriod(), () -> family + " must not require item period");
        }
    }

    @Test
    void f1FamiliesAreNeverTreatedAsF2PeriodScoped() {
        for (EvidenceFamily family : new EvidenceFamily[] {
                EvidenceFamily.F1_TRANSACTIONS,
                EvidenceFamily.F1_PERIOD_SUMMARY,
                EvidenceFamily.F1_AVAILABLE_BALANCE,
                EvidenceFamily.F1_SAVINGS,
                EvidenceFamily.F1_DEBT_ACCOUNTS,
                EvidenceFamily.F1_DEBT_COMMITMENTS,
                EvidenceFamily.F1_DEBT_PAYMENT_ALLOCATIONS,
                EvidenceFamily.F1_PAYLATER_INSTALLMENTS,
                EvidenceFamily.F1_SUBSCRIPTIONS }) {
            assertFalse(family.isF2PeriodScoped(), () -> family + " must not be F2 period-scoped");
        }
    }

    @Test
    void f2PeriodScopingSemanticsPreservedUnchanged() {
        assertTrue(EvidenceFamily.MONTHLY_BUDGETS.isF2PeriodScoped());
        assertTrue(EvidenceFamily.INCOME_ALLOCATIONS.isF2PeriodScoped());
        assertTrue(EvidenceFamily.BUDGET_UTILISATION.isF2PeriodScoped());
        assertTrue(EvidenceFamily.AGGREGATE_BUR.isF2PeriodScoped());
        assertFalse(EvidenceFamily.BUDGET_CATEGORIES.isF2PeriodScoped());
        assertFalse(EvidenceFamily.CATEGORY_MAPPINGS.isF2PeriodScoped());
        assertFalse(EvidenceFamily.BUDGET_ALERTS.isF2PeriodScoped());

        for (EvidenceFamily f2 : new EvidenceFamily[] {
                EvidenceFamily.MONTHLY_BUDGETS,
                EvidenceFamily.INCOME_ALLOCATIONS,
                EvidenceFamily.BUDGET_UTILISATION,
                EvidenceFamily.AGGREGATE_BUR,
                EvidenceFamily.BUDGET_CATEGORIES,
                EvidenceFamily.CATEGORY_MAPPINGS,
                EvidenceFamily.BUDGET_ALERTS }) {
            assertFalse(f2.isF1MonthScopedRequest(), () -> f2 + " must not be F1 month-scoped");
            assertEquals(f2.isF2PeriodScoped(), f2.requiresItemPeriod());
        }
    }

    // ---------- 2. EvidenceRequest with F1 families ----------

    @Test
    void f1FamiliesDoNotRequireF2BudgetPeriodId() {
        EvidenceRequest req = new EvidenceRequest(
                new EvidenceFamily[] {
                        EvidenceFamily.F1_TRANSACTIONS,
                        EvidenceFamily.F1_PERIOD_SUMMARY,
                        EvidenceFamily.F1_AVAILABLE_BALANCE,
                        EvidenceFamily.F1_SAVINGS,
                        EvidenceFamily.F1_DEBT_ACCOUNTS,
                        EvidenceFamily.F1_DEBT_COMMITMENTS,
                        EvidenceFamily.F1_DEBT_PAYMENT_ALLOCATIONS,
                        EvidenceFamily.F1_PAYLATER_INSTALLMENTS,
                        EvidenceFamily.F1_SUBSCRIPTIONS
                },
                SINGLE_MONTH, null, null);
        assertEquals(9, req.requiredFamilies().length);
    }

    // ---------- 3. Valid F1 factual payloads ----------

    @Test
    void allEightFactualF1PayloadFamilyMappingsAccepted() {
        EvidenceItem[] items = new EvidenceItem[] {
                new EvidenceItem(EvidenceFamily.F1_TRANSACTIONS, SourceAvailability.AVAILABLE,
                        f1Identity("Transaction", "TXN-0001"), DECEMBER, txPayload()),
                new EvidenceItem(EvidenceFamily.F1_PERIOD_SUMMARY, SourceAvailability.AVAILABLE,
                        f1Identityless(), DECEMBER, summaryPayload()),
                new EvidenceItem(EvidenceFamily.F1_AVAILABLE_BALANCE, SourceAvailability.AVAILABLE,
                        f1Identityless(), null, balancePayload()),
                new EvidenceItem(EvidenceFamily.F1_SAVINGS, SourceAvailability.AVAILABLE,
                        f1Identityless(), null, savingsPayload()),
                new EvidenceItem(EvidenceFamily.F1_DEBT_ACCOUNTS, SourceAvailability.AVAILABLE,
                        f1Identity("DebtAccount", "DEBT-0001"), null, debtAccountPayload()),
                new EvidenceItem(EvidenceFamily.F1_DEBT_PAYMENT_ALLOCATIONS, SourceAvailability.AVAILABLE,
                        f1Identity("DebtPaymentAllocation", "ALLOC-0001"), null, allocationPayload()),
                new EvidenceItem(EvidenceFamily.F1_PAYLATER_INSTALLMENTS, SourceAvailability.AVAILABLE,
                        f1Identity("PayLaterInstallment", "INS-0001"), null, installmentPayload()),
                new EvidenceItem(EvidenceFamily.F1_SUBSCRIPTIONS, SourceAvailability.AVAILABLE,
                        f1Identity("Subscription", "SUB-0001"), null, subscriptionPayload())
        };
        assertEquals(8, items.length);
    }

    // ---------- 4. Invalid F1 payload/family pairings rejected ----------

    @Test
    void mismatchedF1FactualPayloadFamilyPairingsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_TRANSACTIONS, SourceAvailability.AVAILABLE,
                f1Identity("Transaction", "TXN-0001"), DECEMBER, summaryPayload()));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_PERIOD_SUMMARY, SourceAvailability.AVAILABLE,
                f1Identityless(), DECEMBER, txPayload()));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_AVAILABLE_BALANCE, SourceAvailability.AVAILABLE,
                f1Identityless(), null, savingsPayload()));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_SAVINGS, SourceAvailability.AVAILABLE,
                f1Identityless(), null, balancePayload()));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_DEBT_ACCOUNTS, SourceAvailability.AVAILABLE,
                f1Identity("DebtAccount", "DEBT-0001"), null, allocationPayload()));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_DEBT_PAYMENT_ALLOCATIONS, SourceAvailability.AVAILABLE,
                f1Identity("DebtPaymentAllocation", "ALLOC-0001"), null, debtAccountPayload()));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_PAYLATER_INSTALLMENTS, SourceAvailability.AVAILABLE,
                f1Identity("PayLaterInstallment", "INS-0001"), null, subscriptionPayload()));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_SUBSCRIPTIONS, SourceAvailability.AVAILABLE,
                f1Identity("Subscription", "SUB-0001"), null, installmentPayload()));
    }

    @Test
    void crossFeatureF1AndF2PayloadFamilyMismatchesRejected() {
        EvidencePayload.MonthlyBudgetPayload f2Budget = new EvidencePayload.MonthlyBudgetPayload(
                "F2BUD-000001", "F2PRD-000012", "F2CAT-000003", BigDecimal.TEN, false);
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_PERIOD_SUMMARY, SourceAvailability.AVAILABLE,
                f1Identityless(), DECEMBER, f2Budget));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.MONTHLY_BUDGETS, SourceAvailability.AVAILABLE,
                new EvidenceProvenance("F2", "CategoryBudget", "F2BUD-000001", null,
                        EvidenceProvenance.LIFECYCLE_CURRENT),
                DECEMBER, summaryPayload()));
    }

    // ---------- 5. F1_DEBT_COMMITMENTS special rule ----------

    @Test
    void debtCommitmentsHasNoFactualPayloadAndAcceptsInsufficientNoPayload() {
        // No F1DebtCommitmentPayload DTO exists on EvidencePayload
        for (Class<?> nested : EvidencePayload.class.getDeclaredClasses()) {
            assertFalse("F1DebtCommitmentPayload".equals(nested.getSimpleName()),
                    "F1DebtCommitmentPayload must not be invented");
        }
        // Valid: INSUFFICIENT + NoPayload + null period
        EvidenceItem valid = new EvidenceItem(
                EvidenceFamily.F1_DEBT_COMMITMENTS,
                SourceAvailability.INSUFFICIENT,
                f1Identity("DebtCommitment", "CMIT-0001"),
                null,
                new EvidencePayload.NoPayload(
                        "Debt commitment CMIT-0001 frequency \"MONTHLY\" is unverified"));
        assertEquals(SourceAvailability.INSUFFICIENT, valid.availability());

        // Invalid: AVAILABLE + NoPayload rejected
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_DEBT_COMMITMENTS,
                SourceAvailability.AVAILABLE,
                f1Identity("DebtCommitment", "CMIT-0001"),
                null,
                new EvidencePayload.NoPayload("cannot be available")));

        // Invalid: ANY factual payload rejected for F1_DEBT_COMMITMENTS
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_DEBT_COMMITMENTS,
                SourceAvailability.AVAILABLE,
                f1Identity("DebtCommitment", "CMIT-0001"),
                null,
                debtAccountPayload()));
    }

    // ---------- 6. F1 period rules and availability invariants ----------

    @Test
    void f1MonthScopedFamiliesRequireNonNullPeriod() {
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_TRANSACTIONS, SourceAvailability.AVAILABLE,
                f1Identity("Transaction", "TXN-0001"), null, txPayload()));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_PERIOD_SUMMARY, SourceAvailability.AVAILABLE,
                f1Identityless(), null, summaryPayload()));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_PERIOD_SUMMARY, SourceAvailability.MISSING,
                f1Identityless(), null, new EvidencePayload.NoPayload("no rows")));
    }

    @Test
    void f1NonMonthScopedFamiliesRejectNonNullPeriod() {
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_AVAILABLE_BALANCE, SourceAvailability.AVAILABLE,
                f1Identityless(), DECEMBER, balancePayload()));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_SAVINGS, SourceAvailability.AVAILABLE,
                f1Identityless(), DECEMBER, savingsPayload()));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_DEBT_ACCOUNTS, SourceAvailability.AVAILABLE,
                f1Identity("DebtAccount", "DEBT-0001"), DECEMBER, debtAccountPayload()));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_DEBT_COMMITMENTS, SourceAvailability.INSUFFICIENT,
                f1Identity("DebtCommitment", "CMIT-0001"), DECEMBER,
                new EvidencePayload.NoPayload("unverified")));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_DEBT_PAYMENT_ALLOCATIONS, SourceAvailability.AVAILABLE,
                f1Identity("DebtPaymentAllocation", "ALLOC-0001"), DECEMBER, allocationPayload()));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_PAYLATER_INSTALLMENTS, SourceAvailability.AVAILABLE,
                f1Identity("PayLaterInstallment", "INS-0001"), DECEMBER, installmentPayload()));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.F1_SUBSCRIPTIONS, SourceAvailability.AVAILABLE,
                f1Identity("Subscription", "SUB-0001"), DECEMBER, subscriptionPayload()));
    }

    @Test
    void nonAvailableF1ItemMustCarryNoPayloadNotFactualPayload() {
        for (SourceAvailability nonAvailable : new SourceAvailability[] {
                SourceAvailability.MISSING,
                SourceAvailability.INSUFFICIENT,
                SourceAvailability.STALE,
                SourceAvailability.UNAVAILABLE,
                SourceAvailability.NOT_APPLICABLE }) {
            assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                    EvidenceFamily.F1_SAVINGS, nonAvailable,
                    f1Identityless(), null, savingsPayload()));
            EvidenceItem valid = new EvidenceItem(
                    EvidenceFamily.F1_SAVINGS, nonAvailable,
                    f1Identityless(), null, new EvidencePayload.NoPayload("reason"));
            assertEquals(nonAvailable, valid.availability());
        }
    }

    @Test
    void availableBalancePayloadNullAdjustmentIdsNormalizesToEmptyArray() {
        EvidencePayload.F1AvailableBalancePayload payload =
                new EvidencePayload.F1AvailableBalancePayload(
                        new BigDecimal("100.00"), DEC_05, null, 0, "note");
        assertEquals(0, payload.adjustmentIds().length);
    }
}
