package com.errorocc8.smartstudentbudgettracker.advisor.storage.id;

/**
 * The authorised composition point for C-4 counter registration (C4-WP02
 * Ruling 7): registers the 12 canonical counters exactly once, with the
 * approved prefixes and minimum widths, and rejects duplicates (the
 * {@link IdCounterManager#register} fail-closed rules apply). Feature
 * integration points reuse this initializer; no service constructor and
 * no feature registers counters independently.
 *
 * <p>Registry per the approved C-4 contract §4 (as amended by C4-WP02
 * Ruling 1):</p>
 * <ul>
 *   <li>F1: {@code F1_TRANSACTION}/TXN/4, {@code F1_INCOME_CATEGORY}/INC-CAT/4,
 *       {@code F1_EXPENSE_CATEGORY}/EXP-CAT/4</li>
 *   <li>F2: {@code F2_CATEGORY}/F2CAT/6, {@code F2_PERIOD}/F2PRD/6,
 *       {@code F2_BUDGET}/F2BUD/6, {@code F2_ALLOCATION}/F2ALC/6,
 *       {@code F2_MAPPING}/F2MAP/6, {@code F2_ALERT}/F2ALR/6,
 *       {@code F2_REVISION}/F2REV/6</li>
 *   <li>F3: {@code F3_ASSESSMENT}/F3ASM/6, {@code F3_SNAPSHOT}/F3SNP/6</li>
 * </ul>
 *
 * <p>Feature-specific IDs outside this registry (F1 subscription/debt/
 * adjustment/pay-later IDs, F3 insight UUIDs and session UUIDs) are
 * deliberately NOT registered (C4-WP02 Ruling 6).</p>
 */
public final class SharedCounterRegistry {

    private SharedCounterRegistry() {
    }

    /**
     * Registers all 12 canonical counters on the given manager exactly
     * once. Re-registering on a manager that already carries any of these
     * names or prefixes fails closed through the manager's own duplicate
     * checks.
     *
     * @param manager the shared counter manager to register on
     * @throws IllegalArgumentException on null manager or any duplicate
     *         registration (propagated from the manager)
     */
    public static void registerAll(IdCounterManager manager) {
        if (manager == null) {
            throw new IllegalArgumentException("manager must not be null.");
        }
        // Feature 1 (Amzar) — width 4.
        manager.register("F1_TRANSACTION", "TXN", 4);
        manager.register("F1_INCOME_CATEGORY", "INC-CAT", 4);
        manager.register("F1_EXPENSE_CATEGORY", "EXP-CAT", 4);
        // Feature 2 (Fawwaz) — width 6.
        manager.register("F2_CATEGORY", "F2CAT", 6);
        manager.register("F2_PERIOD", "F2PRD", 6);
        manager.register("F2_BUDGET", "F2BUD", 6);
        manager.register("F2_ALLOCATION", "F2ALC", 6);
        manager.register("F2_MAPPING", "F2MAP", 6);
        manager.register("F2_ALERT", "F2ALR", 6);
        manager.register("F2_REVISION", "F2REV", 6);
        // Feature 3 (Khairul) — width 6, F3ASM per C4-WP02 Ruling 1.
        manager.register("F3_ASSESSMENT", "F3ASM", 6);
        manager.register("F3_SNAPSHOT", "F3SNP", 6);
    }
}
