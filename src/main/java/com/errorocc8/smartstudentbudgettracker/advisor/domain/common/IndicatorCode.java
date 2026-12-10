package com.errorocc8.smartstudentbudgettracker.advisor.domain.common;

/**
 * The eleven Financial Assessment indicators per specification §3.1–§3.2:
 * seven calibrated (scored) indicators and four context-only indicators.
 */
public enum IndicatorCode {
    // Calibrated indicators (carry a score when evidence permits).
    /** Expense-to-Income Ratio (percentage). */
    ETIR,
    /** Budget Utilisation Ratio (percentage). */
    BUR,
    /** Budget Overrun Frequency (percentage). */
    BOF,
    /** Emergency Savings Coverage (months). */
    ESC,
    /** Debt Commitment-to-Regular-Income Ratio (percentage). */
    DCRI,
    /** Payment Arrears Score (0–100, already the aggregated severity mean). */
    PAS,
    /** Outstanding Debt-to-Income Ratio (percentage). */
    ODTI,

    // Context-only indicators (never scored).
    /** Current versus previous complete-month ETIR; qualitative context. */
    SPENDING_TREND,
    /** Emergency Savings Achievement (percentage); goal-progress context. */
    ESA,
    /** Net Cash Flow (TI + Refunds − Gross Expenses). */
    NCF,
    /** Available Balance Coverage (months). */
    ABC;

    /**
     * Whether this indicator is calibrated (scored) rather than context-only.
     *
     * @return {@code true} for the seven calibrated indicators per spec §3.1
     */
    public boolean isCalibrated() {
        return switch (this) {
            case ETIR, BUR, BOF, ESC, DCRI, PAS, ODTI -> true;
            default -> false;
        };
    }

    /**
     * The FHS domain this indicator belongs to per specification §3.1.
     *
     * @return the owning {@code DomainCode}, or null for the Financial
     *         Stability context indicators (NCF, ABC), which are not members
     *         of any FHS domain
     */
    public DomainCode getDomain() {
        return switch (this) {
            case ETIR, SPENDING_TREND -> DomainCode.SPENDING;
            case BUR, BOF -> DomainCode.BUDGET;
            case ESC, ESA -> DomainCode.SAVINGS;
            case DCRI, PAS, ODTI -> DomainCode.DEBT;
            case NCF, ABC -> null;
        };
    }
}
