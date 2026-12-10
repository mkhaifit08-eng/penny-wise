package com.errorocc8.smartstudentbudgettracker.advisor.domain.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Verifies the approved indicator inventory: eleven indicators, seven
 * calibrated and four context-only (spec §3.1–§3.2, F3-TD-01 §2.1).
 */
class IndicatorCodeTest {

    @Test
    void inventoryHoldsElevenIndicators() {
        assertEquals(11, IndicatorCode.values().length);
    }

    @Test
    void calibratedSetMatchesApprovedSeven() {
        Set<IndicatorCode> calibrated = EnumSet.noneOf(IndicatorCode.class);
        for (IndicatorCode indicator : IndicatorCode.values()) {
            if (indicator.isCalibrated()) {
                calibrated.add(indicator);
            }
        }
        assertEquals(EnumSet.of(IndicatorCode.ETIR, IndicatorCode.BUR, IndicatorCode.BOF,
                IndicatorCode.ESC, IndicatorCode.DCRI, IndicatorCode.PAS, IndicatorCode.ODTI),
                calibrated);
    }

    @Test
    void contextOnlySetMatchesApprovedFour() {
        Set<IndicatorCode> contextOnly = EnumSet.noneOf(IndicatorCode.class);
        for (IndicatorCode indicator : IndicatorCode.values()) {
            if (!indicator.isCalibrated()) {
                contextOnly.add(indicator);
            }
        }
        assertEquals(EnumSet.of(IndicatorCode.SPENDING_TREND, IndicatorCode.ESA,
                IndicatorCode.NCF, IndicatorCode.ABC), contextOnly);
    }

    @Test
    void domainMembershipMatchesApprovedMapping() {
        // Spec §3.1 domain-to-indicator mapping (R-01 authority). NCF and ABC
        // are Financial Stability context indicators and belong to no FHS
        // domain.
        EnumSet<IndicatorCode> spending = EnumSet.noneOf(IndicatorCode.class);
        EnumSet<IndicatorCode> budget = EnumSet.noneOf(IndicatorCode.class);
        EnumSet<IndicatorCode> savings = EnumSet.noneOf(IndicatorCode.class);
        EnumSet<IndicatorCode> debt = EnumSet.noneOf(IndicatorCode.class);
        EnumSet<IndicatorCode> noDomain = EnumSet.noneOf(IndicatorCode.class);
        for (IndicatorCode indicator : IndicatorCode.values()) {
            DomainCode owner = indicator.getDomain();
            if (owner == null) {
                noDomain.add(indicator);
            } else {
                switch (owner) {
                    case SPENDING -> spending.add(indicator);
                    case BUDGET -> budget.add(indicator);
                    case SAVINGS -> savings.add(indicator);
                    case DEBT -> debt.add(indicator);
                }
            }
        }
        assertEquals(EnumSet.of(IndicatorCode.ETIR, IndicatorCode.SPENDING_TREND), spending);
        assertEquals(EnumSet.of(IndicatorCode.BUR, IndicatorCode.BOF), budget);
        assertEquals(EnumSet.of(IndicatorCode.ESC, IndicatorCode.ESA), savings);
        assertEquals(EnumSet.of(IndicatorCode.DCRI, IndicatorCode.PAS, IndicatorCode.ODTI), debt);
        assertEquals(EnumSet.of(IndicatorCode.NCF, IndicatorCode.ABC), noDomain);
    }

    @Test
    void domainAndFhsVocabulariesMatchApprovedValues() {
        assertEquals(4, DomainCode.values().length);
        assertEquals(5, DomainStatus.values().length);
        assertEquals(3, FhsStatus.values().length);
        assertEquals(5, AvailabilityStatus.values().length);
    }

    @Test
    void availabilityExcludesOwnerSourceStatuses() {
        for (AvailabilityStatus status : AvailabilityStatus.values()) {
            String name = status.name();
            assertFalse("SOURCE_MODIFIED".equals(name) || "SOURCE_DELETED".equals(name));
        }
    }
}
