package com.errorocc8.smartstudentbudgettracker.advisor.domain.common;

/**
 * The four Financial Health Score domains — a closed set.
 *
 * <p>Per the approved Feature 3 specification §3.1 and F3-TD-01 §2.1.
 * Financial Stability is deliberately absent: it is contextual information,
 * not an FHS domain.</p>
 */
public enum DomainCode {
    /** ETIR and Spending Trend. */
    SPENDING,
    /** BUR and BOF. */
    BUDGET,
    /** ESC and Emergency Savings Achievement. */
    SAVINGS,
    /** DCRI, PAS and ODTI. */
    DEBT
}
