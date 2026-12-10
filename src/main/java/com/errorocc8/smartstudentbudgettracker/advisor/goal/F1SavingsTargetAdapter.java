package com.errorocc8.smartstudentbudgettracker.advisor.goal;

import java.math.BigDecimal;

/**
 * The Level-1 production adapter for {@link SavingsTargetBoundary}
 * (WP08-05B GM-03): until the real F1 Custom Saving Target API contract is
 * confirmed and connected (Amzar; Level-2 dependency), this adapter reports
 * the linked balance as **unavailable** by returning null — never zero and
 * never a simulated value (the F1 API must not be simulated as available).
 * The implementation is deliberately one isolated class so the real
 * contract swaps in without touching the service or store.
 */
public final class F1SavingsTargetAdapter implements SavingsTargetBoundary {

    @Override
    public BigDecimal readLinkedBalance(String f1TargetId) {
        // Level-1: F1 Custom Saving Target production contract pending
        // (PENDING DEPENDENCY). Unavailability is reported as null — a
        // missing linked target is never interpreted as a zero balance.
        return null;
    }

    @Override
    public boolean isLinked(String f1TargetId) {
        // Level-1: without the F1 contract, no target can be confirmed as
        // linked — report not-linked rather than assuming availability.
        return false;
    }
}
