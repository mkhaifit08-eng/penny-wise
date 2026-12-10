package com.errorocc8.smartstudentbudgettracker.advisor.goal;

import java.math.BigDecimal;
import java.util.Objects;

import com.errorocc8.smartstudentbudgettracker.model.SavingsTarget;
import com.errorocc8.smartstudentbudgettracker.service.SavingsService;

/**
 * The production Feature 1 savings-target read adapter (final production
 * readiness programme, approved F1 Savings Target read contract).
 *
 * <p>Reads the actual balance of a Feature 1 Custom Saving Target through
 * the real {@link SavingsService}. Feature 1 remains the sole authority:
 * this adapter is strictly read-only and never writes F1 state.</p>
 *
 * <p>Disclosure rules (unchanged from the Level-1 seam): a missing target
 * or an unavailable balance is reported as null / not-linked — never
 * zero-substituted and never fabricated. A genuine RM0.00 balance is
 * returned as an actual zero because the target exists and its balance is
 * readable.</p>
 */
public final class F1SavingsTargetServiceAdapter implements SavingsTargetBoundary {

    private final SavingsService savingsService;

    public F1SavingsTargetServiceAdapter(SavingsService savingsService) {
        this.savingsService = Objects.requireNonNull(savingsService,
                "savingsService must not be null.");
    }

    @Override
    public BigDecimal readLinkedBalance(String f1TargetId) {
        if (f1TargetId == null || f1TargetId.isBlank()) {
            return null;
        }
        if (!isLinked(f1TargetId)) {
            return null;
        }
        try {
            // The target exists and is active; its balance is readable.
            return savingsService.getTargetBalance(f1TargetId);
        } catch (RuntimeException unavailable) {
            // Disk or state failure: disclose unavailability, never a value.
            return null;
        }
    }

    @Override
    public boolean isLinked(String f1TargetId) {
        if (f1TargetId == null || f1TargetId.isBlank()) {
            return false;
        }
        try {
            for (SavingsTarget target : savingsService.getTargets()) {
                if (target != null && f1TargetId.equals(target.id())
                        && target.active()) {
                    return true;
                }
            }
            return false;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }
}
