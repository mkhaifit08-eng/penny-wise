package com.errorocc8.smartstudentbudgettracker.advisor.application;

import java.time.YearMonth;
import java.util.function.Function;

import com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod;

/**
 * One application-level advisory request (FAC-3): exactly the two inputs the
 * assembly pipeline needs, elevated to a named type so the GUI contract
 * stays stable while internals evolve (ARCHITECTURE §2/§4.3).
 *
 * <p>The month-key function is CALLER-supplied (CR-03 Option A rule 2): the
 * facade never generates, infers or fabricates F2 budget-period ids — the
 * caller owns the derivation of {@code DataPeriod} and {@code f2BudgetPeriodIds}
 * from the same month key. No speculative fields exist (FAC-4 deferred the
 * capabilities query; operation kinds arrive with later work packages).</p>
 *
 * <p>Null components are rejected with {@code AdvisoryValidationException}
 * at the facade boundary (WP05 convention), not at record construction —
 * the record is a passive carrier so tests can construct partial requests
 * to prove the boundary validation.</p>
 *
 * @param period the F3 domain period (single or multi-month)
 * @param f2BudgetPeriodIds the F2 budget-period record id per month key
 */
public record AdvisoryRequest(DataPeriod period,
        Function<YearMonth, String> f2BudgetPeriodIds) {
}
