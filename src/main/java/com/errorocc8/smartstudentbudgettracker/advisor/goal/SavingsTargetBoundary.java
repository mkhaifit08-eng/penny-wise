package com.errorocc8.smartstudentbudgettracker.advisor.goal;

import java.math.BigDecimal;

/**
 * The F1 savings-target integration boundary (spec §8.3): a SAVINGS goal
 * integrates one-to-one with a Feature 1 Custom Saving Target — the goal
 * *reads* the linked balance and never owns or duplicates it.
 *
 * <p>No production Feature 1 API for this boundary is approved/available yet
 * (C-2 adjacency); tests supply controlled test doubles. Emergency and
 * Unallocated Savings are not ordinary custom goals; Emergency Fund Goal
 * withdrawals require Feature 1 confirmation (spec §8.3).</p>
 */
public interface SavingsTargetBoundary {

    /**
     * @param f1TargetId the Feature 1 Custom Saving Target identifier
     * @return the current linked savings balance, or null when the target is
     *         unknown/unavailable (never zero-substituted)
     */
    BigDecimal readLinkedBalance(String f1TargetId);

    /**
     * @param f1TargetId the Feature 1 Custom Saving Target identifier
     * @return true when the target exists and is linked
     */
    boolean isLinked(String f1TargetId);
}
