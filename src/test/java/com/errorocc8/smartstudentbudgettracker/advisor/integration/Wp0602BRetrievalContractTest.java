package com.errorocc8.smartstudentbudgettracker.advisor.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;

/**
 * WP06-02B + WP06-02B-CR-01 focused tests: request validation and
 * defensive copies (B-02), typed mapping queries with per-query dates
 * (B-03), family/payload compatibility (B-01), provenance validation
 * (B-04), payload integrity, provenance, period compatibility,
 * retrieval-level failure disclosure, no fabricated values, and the
 * read-only boundary.
 */
class Wp0602BRetrievalContractTest {

    private static final YearMonth DECEMBER = YearMonth.of(2026, 12);
    private static final DataPeriod SINGLE_MONTH = new DataPeriod(DECEMBER, DECEMBER);
    private static final String F2_PERIOD = "F2PRD-000012";
    private static final LocalDate DEC_01 = LocalDate.of(2026, 12, 1);
    private static final LocalDate DEC_17 = LocalDate.of(2026, 12, 17);

    private static EvidenceProvenance provenance() {
        return new EvidenceProvenance("F2", "CategoryBudget", "F2BUD-000001",
                "F2REV-000005", EvidenceProvenance.LIFECYCLE_CURRENT);
    }

    private static EvidenceProvenance identitylessProvenance() {
        return new EvidenceProvenance("F2", null, null, null,
                EvidenceProvenance.LIFECYCLE_CURRENT);
    }

    private static EvidenceRequest request(EvidenceFamily... families) {
        return new EvidenceRequest(families, SINGLE_MONTH, F2_PERIOD, null);
    }

    // ---------- A. EvidenceRequest validation ----------

    @Test
    void validRequestWithPeriodScopedFamiliesAccepted() {
        EvidenceRequest req = request(EvidenceFamily.MONTHLY_BUDGETS,
                EvidenceFamily.AGGREGATE_BUR);
        assertTrue(req.requires(EvidenceFamily.MONTHLY_BUDGETS));
        assertTrue(req.requires(EvidenceFamily.AGGREGATE_BUR));
        assertEquals(F2_PERIOD, req.f2BudgetPeriodId());
        assertEquals(DECEMBER, req.period().getStartPeriod());
    }

    @Test
    void nullFamiliesRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceRequest(null, SINGLE_MONTH, F2_PERIOD, null));
    }

    @Test
    void nullFamilyElementRejected() {
        assertThrows(IllegalArgumentException.class, () -> request(
                new EvidenceFamily[] { EvidenceFamily.MONTHLY_BUDGETS, null }));
    }

    @Test
    void duplicateFamiliesRejected() {
        assertThrows(IllegalArgumentException.class, () -> request(
                EvidenceFamily.MONTHLY_BUDGETS, EvidenceFamily.MONTHLY_BUDGETS));
    }

    @Test
    void periodScopedFamilyWithoutF2PeriodIdRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceRequest(new EvidenceFamily[] { EvidenceFamily.MONTHLY_BUDGETS },
                        SINGLE_MONTH, " ", null));
    }

    @Test
    void nullPeriodRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceRequest(new EvidenceFamily[] { EvidenceFamily.AGGREGATE_BUR },
                        null, F2_PERIOD, null));
    }

    // ---------- B-02. Defensive copies ----------

    @Test
    void externalFamilyMutationCannotAlterConstructedRequest() {
        EvidenceFamily[] families = new EvidenceFamily[] {
                EvidenceFamily.MONTHLY_BUDGETS, EvidenceFamily.AGGREGATE_BUR };
        EvidenceRequest req = new EvidenceRequest(families, SINGLE_MONTH, F2_PERIOD, null);
        families[0] = EvidenceFamily.BUDGET_ALERTS;
        assertTrue(req.requires(EvidenceFamily.MONTHLY_BUDGETS));
        assertFalse(req.requires(EvidenceFamily.BUDGET_ALERTS));
        EvidenceFamily[] copy = req.requiredFamilies();
        copy[0] = EvidenceFamily.BUDGET_ALERTS;
        assertTrue(req.requires(EvidenceFamily.MONTHLY_BUDGETS));
        assertNotSame(copy, req.requiredFamilies());
    }

    @Test
    void externalMappingQueryMutationCannotAlterConstructedRequest() {
        CategoryMappingQuery[] queries = new CategoryMappingQuery[] {
                new CategoryMappingQuery("EXP-CAT-01", DEC_01),
                new CategoryMappingQuery("EXP-CAT-07", DEC_17) };
        EvidenceRequest req = new EvidenceRequest(
                new EvidenceFamily[] { EvidenceFamily.CATEGORY_MAPPINGS },
                SINGLE_MONTH, null, queries);
        queries[0] = new CategoryMappingQuery("EXP-CAT-99", DEC_17);
        queries[1] = null;
        assertEquals("EXP-CAT-01", req.mappingQueries()[0].transactionCategoryId());
        assertEquals(DEC_01, req.mappingQueries()[0].resolutionDate());
        assertEquals("EXP-CAT-07", req.mappingQueries()[1].transactionCategoryId());
        CategoryMappingQuery[] copy = req.mappingQueries();
        copy[0] = null;
        assertEquals(2, req.mappingQueries().length);
        assertNotSame(copy, req.mappingQueries());
    }

    // ---------- B-03. Typed mapping queries ----------

    @Test
    void mappingQueryRequiresTransactionCategoryId() {
        assertThrows(IllegalArgumentException.class,
                () -> new CategoryMappingQuery(null, DEC_01));
        assertThrows(IllegalArgumentException.class,
                () -> new CategoryMappingQuery(" ", DEC_01));
    }

    @Test
    void mappingQueryRequiresResolutionDate() {
        assertThrows(IllegalArgumentException.class,
                () -> new CategoryMappingQuery("EXP-CAT-01", null));
    }

    @Test
    void mappingRequestRequiresQueriesWhenFamilyRequested() {
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceRequest(new EvidenceFamily[] { EvidenceFamily.CATEGORY_MAPPINGS },
                        SINGLE_MONTH, F2_PERIOD, null));
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceRequest(new EvidenceFamily[] { EvidenceFamily.CATEGORY_MAPPINGS },
                        SINGLE_MONTH, F2_PERIOD, new CategoryMappingQuery[0]));
    }

    @Test
    void mappingRequestRejectsNullQueryEntries() {
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceRequest(new EvidenceFamily[] { EvidenceFamily.CATEGORY_MAPPINGS },
                        SINGLE_MONTH, F2_PERIOD,
                        new CategoryMappingQuery[] { null }));
    }

    @Test
    void mappingQueriesCarryIndividualActualDatesWithinSameMonth() {
        CategoryMappingQuery first = new CategoryMappingQuery("EXP-CAT-01", DEC_01);
        CategoryMappingQuery second = new CategoryMappingQuery("EXP-CAT-07", DEC_17);
        EvidenceRequest req = new EvidenceRequest(
                new EvidenceFamily[] { EvidenceFamily.CATEGORY_MAPPINGS },
                SINGLE_MONTH, null, new CategoryMappingQuery[] { first, second });
        assertEquals(2, req.mappingQueries().length);
        assertEquals(DEC_01, req.mappingQueries()[0].resolutionDate());
        assertEquals(DEC_17, req.mappingQueries()[1].resolutionDate());
        assertNotSame(DEC_01, req.mappingQueries()[1].resolutionDate());
    }

    @Test
    void mappingDateIsNotDefaultedToFirstOfMonth() {
        // an arbitrary mid-month date must survive construction untouched
        CategoryMappingQuery midMonth = new CategoryMappingQuery("EXP-CAT-03",
                LocalDate.of(2026, 12, 23));
        assertEquals(LocalDate.of(2026, 12, 23), midMonth.resolutionDate());
    }

    @Test
    void mappingDateIsNotInferredFromDataPeriod() {
        // DataPeriod covers Nov–Dec, but the query date is Feb — the request
        // must not rewrite or reject it; date semantics belong to the query
        DataPeriod novDec = new DataPeriod(YearMonth.of(2026, 11), DECEMBER);
        EvidenceRequest req = new EvidenceRequest(
                new EvidenceFamily[] { EvidenceFamily.CATEGORY_MAPPINGS },
                novDec, null,
                new CategoryMappingQuery[] { new CategoryMappingQuery("EXP-CAT-01",
                        LocalDate.of(2026, 2, 9)) });
        assertEquals(LocalDate.of(2026, 2, 9),
                req.mappingQueries()[0].resolutionDate());
    }

    @Test
    void mappingQueriesIgnoredWhenFamilyNotRequested() {
        EvidenceRequest req = new EvidenceRequest(
                new EvidenceFamily[] { EvidenceFamily.AGGREGATE_BUR },
                SINGLE_MONTH, F2_PERIOD,
                new CategoryMappingQuery[] { new CategoryMappingQuery("EXP-CAT-01", DEC_01) });
        assertEquals(0, req.mappingQueries().length);
    }

    // ---------- B-01. Family/payload compatibility ----------

    @Test
    void allValidFamilyPayloadMappingsAccepted() {
        EvidenceItem[] items = new EvidenceItem[] {
            new EvidenceItem(EvidenceFamily.MONTHLY_BUDGETS, SourceAvailability.AVAILABLE,
                    provenance(), DECEMBER, new EvidencePayload.MonthlyBudgetPayload(
                            "F2BUD-000001", F2_PERIOD, "F2CAT-000003", BigDecimal.TEN, false)),
            new EvidenceItem(EvidenceFamily.INCOME_ALLOCATIONS, SourceAvailability.AVAILABLE,
                    provenance(), DECEMBER, new EvidencePayload.IncomeAllocationPayload(
                            "F2ALC-000001", F2_PERIOD, "F2CAT-000003",
                            BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ZERO)),
            new EvidenceItem(EvidenceFamily.BUDGET_UTILISATION, SourceAvailability.AVAILABLE,
                    provenance(), DECEMBER, new EvidencePayload.BudgetUtilisationPayload(
                            F2_PERIOD, "F2CAT-000003", BigDecimal.TEN, BigDecimal.ONE,
                            BigDecimal.TEN, BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO,
                            false, false)),
            new EvidenceItem(EvidenceFamily.AGGREGATE_BUR, SourceAvailability.AVAILABLE,
                    identitylessProvenance(), DECEMBER,
                    new EvidencePayload.AggregateBurPayload(F2_PERIOD, new BigDecimal("72.00"))),
            new EvidenceItem(EvidenceFamily.BUDGET_CATEGORIES, SourceAvailability.AVAILABLE,
                    provenance(), null, new EvidencePayload.BudgetCategoryPayload(
                            "F2CAT-000003", "Food", "F2CAT-000001", false, true, Integer.valueOf(2))),
            new EvidenceItem(EvidenceFamily.CATEGORY_MAPPINGS, SourceAvailability.AVAILABLE,
                    identitylessProvenance(), null, new EvidencePayload.CategoryMappingPayload(
                            "EXP-CAT-01", DEC_01, "F2CAT-000003")),
            new EvidenceItem(EvidenceFamily.BUDGET_ALERTS, SourceAvailability.AVAILABLE,
                    identitylessProvenance(), null,
                    new EvidencePayload.AlertPayload("F2ALR-000001", F2_PERIOD)) };
        assertEquals(7, items.length);
    }

    @Test
    void representativeInvalidFamilyPayloadMappingsRejected() {
        EvidencePayload.MonthlyBudgetPayload budget = new EvidencePayload.MonthlyBudgetPayload(
                "F2BUD-000001", F2_PERIOD, "F2CAT-000003", BigDecimal.TEN, false);
        EvidencePayload.AggregateBurPayload bur = new EvidencePayload.AggregateBurPayload(
                F2_PERIOD, BigDecimal.TEN);
        EvidencePayload.IncomeAllocationPayload alloc = new EvidencePayload.IncomeAllocationPayload(
                "F2ALC-000001", F2_PERIOD, "F2CAT-000003", BigDecimal.TEN, BigDecimal.ONE,
                BigDecimal.ZERO);
        EvidencePayload.BudgetUtilisationPayload util = new EvidencePayload.BudgetUtilisationPayload(
                F2_PERIOD, "F2CAT-000003", BigDecimal.TEN, BigDecimal.ONE, BigDecimal.TEN,
                BigDecimal.ONE, BigDecimal.ZERO, BigDecimal.ZERO, false, false);
        EvidencePayload.BudgetCategoryPayload cat = new EvidencePayload.BudgetCategoryPayload(
                "F2CAT-000003", "Food", "F2CAT-000001", false, true, Integer.valueOf(2));
        EvidencePayload.CategoryMappingPayload map = new EvidencePayload.CategoryMappingPayload(
                "EXP-CAT-01", DEC_01, "F2CAT-000003");
        EvidencePayload.AlertPayload alert = new EvidencePayload.AlertPayload(
                "F2ALR-000001", F2_PERIOD);
        // each wrong pairing is rejected
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.MONTHLY_BUDGETS, SourceAvailability.AVAILABLE,
                provenance(), DECEMBER, bur));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.AGGREGATE_BUR, SourceAvailability.AVAILABLE,
                identitylessProvenance(), DECEMBER, budget));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.INCOME_ALLOCATIONS, SourceAvailability.AVAILABLE,
                provenance(), DECEMBER, util));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.BUDGET_CATEGORIES, SourceAvailability.AVAILABLE,
                provenance(), null, budget));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.CATEGORY_MAPPINGS, SourceAvailability.AVAILABLE,
                identitylessProvenance(), null, alert));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.BUDGET_ALERTS, SourceAvailability.AVAILABLE,
                identitylessProvenance(), DECEMBER, map));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.BUDGET_UTILISATION, SourceAvailability.AVAILABLE,
                provenance(), DECEMBER, alloc));
    }

    @Test
    void noPayloadRemainsValidForEveryFamily() {
        for (EvidenceFamily family : EvidenceFamily.values()) {
            EvidenceItem item = new EvidenceItem(family, SourceAvailability.MISSING,
                    provenance(), family.requiresItemPeriod() ? DECEMBER : null,
                    new EvidencePayload.NoPayload("reason"));
            assertEquals(family, item.family());
        }
    }

    // ---------- B-04. EvidenceProvenance validation ----------

    @Test
    void provenanceRejectsInvalidOwnerFeature() {
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceProvenance("F3", "CategoryBudget", "F2BUD-000001", null,
                        EvidenceProvenance.LIFECYCLE_CURRENT));
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceProvenance(null, "CategoryBudget", "F2BUD-000001", null,
                        EvidenceProvenance.LIFECYCLE_CURRENT));
    }

    @Test
    void provenanceRejectsInvalidLifecycleStatus() {
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceProvenance("F2", "CategoryBudget", "F2BUD-000001", null,
                        "MODIFIED"));
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceProvenance("F2", "CategoryBudget", "F2BUD-000001", null, null));
    }

    @Test
    void provenanceRejectsHalfFilledIdentity() {
        // present type with null id
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceProvenance("F2", "CategoryBudget", null, null,
                        EvidenceProvenance.LIFECYCLE_CURRENT));
        // null type with present id
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceProvenance("F2", null, "F2BUD-000001", null,
                        EvidenceProvenance.LIFECYCLE_CURRENT));
        // blank type with present id
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceProvenance("F2", " ", "F2BUD-000001", null,
                        EvidenceProvenance.LIFECYCLE_CURRENT));
    }

    @Test
    void provenanceAllowsIdentitylessOnlyWhenBothStrictlyNull() {
        new EvidenceProvenance("F1", null, null, null,
                EvidenceProvenance.LIFECYCLE_SOURCE_MODIFIED);
        new EvidenceProvenance("F2", null, null, "F2REV-000009",
                EvidenceProvenance.LIFECYCLE_CURRENT);
    }

    @Test
    void provenanceRejectsBlankTypeWithNullId() {
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceProvenance("F2", " ", null, null,
                        EvidenceProvenance.LIFECYCLE_CURRENT));
    }

    @Test
    void provenanceRejectsNullTypeWithBlankId() {
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceProvenance("F2", null, "  ", null,
                        EvidenceProvenance.LIFECYCLE_CURRENT));
    }

    @Test
    void provenanceRejectsBothBlankStrings() {
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceProvenance("F2", " ", " ", null,
                        EvidenceProvenance.LIFECYCLE_CURRENT));
    }

    @Test
    void provenanceDoesNotNormaliseSuppliedBlankValues() {
        // a blank value is a validation failure, never silently discarded
        String blank = " ";
        try {
            new EvidenceProvenance("F2", blank, null, null,
                    EvidenceProvenance.LIFECYCLE_CURRENT);
            throw new AssertionError("expected blank-type rejection");
        } catch (IllegalArgumentException expected) {
            assertEquals(" ", blank); // untouched by construction
        }
    }

    @Test
    void provenanceRetainsNullableRevisionId() {
        assertEquals("F2REV-000005", provenance().revisionId());
        assertNull(new EvidenceProvenance("F2", "CategoryBudget", "F2BUD-000001",
                null, EvidenceProvenance.LIFECYCLE_CURRENT).revisionId());
        assertNull(new EvidenceProvenance("F2", null, null, null,
                EvidenceProvenance.LIFECYCLE_CURRENT).revisionId());
    }

    @Test
    void provenancePreservesEntityTypeAndIdSeparately() {
        EvidenceProvenance p = provenance();
        assertEquals("CategoryBudget", p.entityType());
        assertEquals("F2BUD-000001", p.entityId());
        assertEquals("F2REV-000005", p.revisionId());
        assertEquals("F2", p.ownerFeature());
    }

    @Test
    void provenanceLifecycleVocabularyMatchesSourceReference() {
        assertEquals("CURRENT", EvidenceProvenance.LIFECYCLE_CURRENT);
        assertEquals("SOURCE_MODIFIED", EvidenceProvenance.LIFECYCLE_SOURCE_MODIFIED);
        assertEquals("SOURCE_DELETED", EvidenceProvenance.LIFECYCLE_SOURCE_DELETED);
    }

    @Test
    void itemExposesCaptureRevisionId() {
        EvidenceItem item = new EvidenceItem(EvidenceFamily.MONTHLY_BUDGETS,
                SourceAvailability.AVAILABLE, provenance(), DECEMBER,
                new EvidencePayload.MonthlyBudgetPayload("F2BUD-000001", F2_PERIOD,
                        "F2CAT-000003", BigDecimal.TEN, false));
        assertEquals("F2REV-000005", item.revisionId());
    }

    // ---------- C. Typed payload integrity + missing vs zero ----------

    @Test
    void missingBudgetPlannedAmountIsNullNotZero() {
        EvidenceItem item = new EvidenceItem(EvidenceFamily.MONTHLY_BUDGETS,
                SourceAvailability.MISSING, provenance(), DECEMBER,
                new EvidencePayload.NoPayload("Unbudgeted — no F2 budget row"));
        EvidencePayload.NoPayload payload =
                (EvidencePayload.NoPayload) item.payload();
        assertEquals("Unbudgeted — no F2 budget row", payload.reason());
        assertTrue(item.payload() instanceof EvidencePayload.NoPayload);
    }

    @Test
    void zeroSpendingBudgetRemainsDistinguishableFromMissing() {
        EvidenceItem item = new EvidenceItem(EvidenceFamily.MONTHLY_BUDGETS,
                SourceAvailability.AVAILABLE, provenance(), DECEMBER,
                new EvidencePayload.MonthlyBudgetPayload("F2BUD-000001", F2_PERIOD,
                        "F2CAT-000003", new BigDecimal("0.00"), true));
        EvidencePayload.MonthlyBudgetPayload payload =
                (EvidencePayload.MonthlyBudgetPayload) item.payload();
        assertEquals(0, payload.plannedAmount().signum());
        assertTrue(payload.zeroSpendingBudget());
        assertTrue(payload.plannedAmount() != null);
    }

    @Test
    void allocationTargetAndActualRemainSeparate() {
        EvidencePayload.IncomeAllocationPayload payload =
                new EvidencePayload.IncomeAllocationPayload("F2ALC-000001", F2_PERIOD,
                        "F2CAT-000003", new BigDecimal("500.00"),
                        new BigDecimal("620.00"), new BigDecimal("20.00"));
        assertEquals(0, payload.target().compareTo(new BigDecimal("500.00")));
        assertEquals(0, payload.actual().compareTo(new BigDecimal("620.00")));
        assertNotSame(payload.target(), payload.actual());
    }

    @Test
    void aggregateBurPayloadConsumedVerbatim() {
        EvidencePayload.AggregateBurPayload payload =
                new EvidencePayload.AggregateBurPayload(F2_PERIOD, new BigDecimal("87.50"));
        assertEquals(0, payload.bur().compareTo(new BigDecimal("87.50")));
        assertNull(new EvidencePayload.AggregateBurPayload(F2_PERIOD, null).bur());
    }

    @Test
    void utilisationPayloadPreservesAllFieldsVerbatim() {
        EvidencePayload.BudgetUtilisationPayload payload =
                new EvidencePayload.BudgetUtilisationPayload(F2_PERIOD, "F2CAT-000003",
                        new BigDecimal("400.00"), new BigDecimal("350.00"),
                        new BigDecimal("87.50"), new BigDecimal("50.00"),
                        BigDecimal.ZERO, BigDecimal.ZERO, false, false);
        assertEquals(0, payload.utilisationPercent().compareTo(new BigDecimal("87.50")));
        assertFalse(payload.unbudgeted());
        assertFalse(payload.zeroSpendingBudget());
    }

    @Test
    void categoryPayloadCarriesRelationshipsAndRank() {
        EvidencePayload.BudgetCategoryPayload payload =
                new EvidencePayload.BudgetCategoryPayload("F2CAT-000003", "Food",
                        "F2CAT-000001", false, true, Integer.valueOf(2));
        assertEquals("F2CAT-000001", payload.parentId());
        assertEquals(Integer.valueOf(2), payload.priorityRank());
    }

    @Test
    void mappingPayloadNullMeansUnmappedNeverFabricated() {
        EvidencePayload.CategoryMappingPayload payload =
                new EvidencePayload.CategoryMappingPayload("EXP-CAT-99",
                        DEC_17, null);
        assertNull(payload.mappedBudgetCategoryId());
    }

    // ---------- D. EvidenceItem invariants ----------

    @Test
    void availableItemRequiresFactualPayload() {
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.MONTHLY_BUDGETS, SourceAvailability.AVAILABLE,
                provenance(), DECEMBER, new EvidencePayload.NoPayload("x")));
    }

    @Test
    void nonAvailableItemRequiresNoPayload() {
        assertThrows(IllegalArgumentException.class, () -> {
            Object item = new EvidenceItem(
                    EvidenceFamily.MONTHLY_BUDGETS, SourceAvailability.MISSING,
                    provenance(), DECEMBER, new EvidencePayload.MonthlyBudgetPayload(
                            "F2BUD-000001", F2_PERIOD, "F2CAT-000003", null, false));
            @SuppressWarnings("unused")
            Object ignore = item;
        });
    }

    @Test
    void periodScopedFamilyRequiresPeriod() {
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.MONTHLY_BUDGETS, SourceAvailability.AVAILABLE,
                provenance(), null, new EvidencePayload.MonthlyBudgetPayload(
                        "F2BUD-000001", F2_PERIOD, "F2CAT-000003",
                        BigDecimal.ONE, false)));
    }

    @Test
    void nonPeriodScopedFamilyMustNotCarryPeriod() {
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.BUDGET_CATEGORIES, SourceAvailability.AVAILABLE,
                provenance(), DECEMBER, new EvidencePayload.BudgetCategoryPayload(
                        "F2CAT-000003", "Food", "F2CAT-000001", false, true, null)));
    }

    @Test
    void nullConstructorArgumentsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                null, SourceAvailability.AVAILABLE, provenance(), DECEMBER,
                new EvidencePayload.BudgetCategoryPayload("a", "b", null, true, true, null)));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.BUDGET_CATEGORIES, null, provenance(), null,
                new EvidencePayload.BudgetCategoryPayload("a", "b", null, true, true, null)));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.BUDGET_CATEGORIES, SourceAvailability.AVAILABLE,
                null, null, new EvidencePayload.BudgetCategoryPayload("a", "b", null, true, true, null)));
        assertThrows(IllegalArgumentException.class, () -> new EvidenceItem(
                EvidenceFamily.BUDGET_CATEGORIES, SourceAvailability.AVAILABLE,
                provenance(), null, null));
    }

    // ---------- E. Retrieval issues and result ----------

    @Test
    void retrievalIssueRequiresFamilyAndReason() {
        assertThrows(IllegalArgumentException.class,
                () -> new RetrievalIssue(null, "reason"));
        assertThrows(IllegalArgumentException.class,
                () -> new RetrievalIssue(EvidenceFamily.BUDGET_ALERTS, " "));
        assertThrows(IllegalArgumentException.class,
                () -> new RetrievalIssue(EvidenceFamily.BUDGET_ALERTS, null));
    }

    @Test
    void unavailableEvidenceCarriesExplanatoryReason() {
        RetrievalIssue issue = new RetrievalIssue(EvidenceFamily.BUDGET_ALERTS,
                "Alert contract unverified (WP06-01 Q2 pending)");
        assertEquals(EvidenceFamily.BUDGET_ALERTS, issue.family());
        assertTrue(issue.reason().contains("unverified"));
    }

    @Test
    void resultRejectsNullArraysAndElements() {
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceResult(null, new RetrievalIssue[0]));
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceResult(new EvidenceItem[0], null));
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceResult(new EvidenceItem[] { null }, new RetrievalIssue[0]));
        assertThrows(IllegalArgumentException.class,
                () -> new EvidenceResult(new EvidenceItem[0], new RetrievalIssue[] { null }));
    }

    @Test
    void resultDefensiveCopiesPreventExternalMutation() {
        EvidenceItem[] items = new EvidenceItem[] {
                new EvidenceItem(EvidenceFamily.MONTHLY_BUDGETS, SourceAvailability.AVAILABLE,
                        provenance(), DECEMBER, new EvidencePayload.MonthlyBudgetPayload(
                                "F2BUD-000001", F2_PERIOD, "F2CAT-000003", BigDecimal.TEN, false)) };
        RetrievalIssue[] issues = new RetrievalIssue[] {
                new RetrievalIssue(EvidenceFamily.BUDGET_ALERTS, "unverified") };
        EvidenceResult result = new EvidenceResult(items, issues);
        items[0] = null;
        issues[0] = null;
        assertEquals(1, result.items().length);
        assertEquals(1, result.issues().length);
        assertNotSame(result.items(), result.items());
    }

    @Test
    void resultRepresentsFamilyViaItemOrIssue() {
        EvidenceResult withItem = new EvidenceResult(new EvidenceItem[] {
                new EvidenceItem(EvidenceFamily.MONTHLY_BUDGETS, SourceAvailability.AVAILABLE,
                        provenance(), DECEMBER, new EvidencePayload.MonthlyBudgetPayload(
                                "F2BUD-000001", F2_PERIOD, "F2CAT-000003", BigDecimal.TEN, false)) },
                new RetrievalIssue[0]);
        EvidenceResult withIssue = new EvidenceResult(new EvidenceItem[0],
                new RetrievalIssue[] { new RetrievalIssue(EvidenceFamily.BUDGET_ALERTS, "unverified") });
        assertTrue(withItem.represents(EvidenceFamily.MONTHLY_BUDGETS));
        assertFalse(withItem.represents(EvidenceFamily.BUDGET_ALERTS));
        assertTrue(withIssue.represents(EvidenceFamily.BUDGET_ALERTS));
        assertFalse(withIssue.represents(EvidenceFamily.MONTHLY_BUDGETS));
    }

    // ---------- F. Fixture retriever: contract behaviour ----------

    @Test
    void fixtureRetrieverDisclosesUnservedFamilyAsIssueNotSilence() {
        Feature3EvidenceRetriever retriever = new FixtureRetriever();
        EvidenceResult result = retriever.retrieve(request(
                EvidenceFamily.AGGREGATE_BUR, EvidenceFamily.BUDGET_ALERTS));
        assertTrue(result.represents(EvidenceFamily.AGGREGATE_BUR));
        assertTrue(result.represents(EvidenceFamily.BUDGET_ALERTS));
        assertEquals(1, result.issues().length);
        assertEquals(EvidenceFamily.BUDGET_ALERTS, result.issues()[0].family());
    }

    /** Minimal fixture proving the interface is implementable read-only. */
    private static final class FixtureRetriever implements Feature3EvidenceRetriever {
        @Override
        public EvidenceResult retrieve(EvidenceRequest request) {
            EvidenceItem[] items = new EvidenceItem[0];
            RetrievalIssue[] issues = new RetrievalIssue[0];
            if (request.requires(EvidenceFamily.AGGREGATE_BUR)) {
                items = new EvidenceItem[] { new EvidenceItem(
                        EvidenceFamily.AGGREGATE_BUR, SourceAvailability.AVAILABLE,
                        identitylessProvenance(),
                        request.period().getStartPeriod(),
                        new EvidencePayload.AggregateBurPayload(request.f2BudgetPeriodId(),
                                new BigDecimal("72.00"))) };
            }
            if (request.requires(EvidenceFamily.BUDGET_ALERTS)) {
                issues = new RetrievalIssue[] { new RetrievalIssue(
                        EvidenceFamily.BUDGET_ALERTS,
                        "Alert contract unverified (WP06-01 Q2 pending)") };
            }
            return new EvidenceResult(items, issues);
        }
    }

    // ---------- G. Read-only boundary and compliance ----------

    @Test
    void retrieverInterfaceExposesNoMutationPath() {
        for (Method method : Feature3EvidenceRetriever.class.getMethods()) {
            String name = method.getName().toLowerCase();
            assertFalse(name.startsWith("set") || name.startsWith("add")
                    || name.startsWith("remove") || name.startsWith("delete")
                    || name.startsWith("update") || name.startsWith("create")
                    || name.startsWith("save") || name.startsWith("write"),
                    () -> "mutation-shaped method on retrieval interface: " + method);
        }
    }

    @Test
    void integrationPackageUsesNoJavaCollections(@TempDir Path unused) throws Exception {
        Path packageDir = Path.of("src", "main", "java", "com", "errorocc8",
                "smartstudentbudgettracker", "advisor", "integration");
        assertTrue(Files.isDirectory(packageDir));
        try (Stream<Path> files = Files.walk(packageDir)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String source = Files.readString(file);
                for (String banned : new String[] {
                        "java.util.ArrayList", "java.util.LinkedList", "java.util.HashMap",
                        "java.util.HashSet", "java.util.List", "java.util.Map",
                        "java.util.Set", "ArrayList<", "HashMap<", "List<", "Map<" }) {
                    assertFalse(source.contains(banned),
                            () -> banned + " found in " + file);
                }
            }
        }
    }

    @Test
    void multiMonthDataPeriodDoesNotCollapseIntoOneF2PeriodAssumption() {
        DataPeriod threeMonths = new DataPeriod(YearMonth.of(2026, 10),
                YearMonth.of(2026, 12));
        EvidenceRequest req = new EvidenceRequest(
                new EvidenceFamily[] { EvidenceFamily.MONTHLY_BUDGETS },
                threeMonths, F2_PERIOD, null);
        assertEquals(F2_PERIOD, req.f2BudgetPeriodId());
        assertEquals(YearMonth.of(2026, 10), req.period().getStartPeriod());
        assertEquals(YearMonth.of(2026, 12), req.period().getEndPeriod());
    }
}
