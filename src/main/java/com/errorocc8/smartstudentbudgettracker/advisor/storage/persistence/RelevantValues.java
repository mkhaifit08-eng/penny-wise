package com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence;

import java.math.BigDecimal;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.ContextualEvidence;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MetricResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;

/**
 * Raw evidence captured at assessment time (WP04-02A): validated F1/F2
 * evidence and raw calculated metric values only — final domain scores and
 * FHS live in {@code FinancialAssessmentResult} and are never stored here.
 * All nested objects are the existing immutable domain types; provenance is
 * retained inside each metric/evidence object. AME is captured once and
 * shared. Where upstream evidence is unavailable, callers supply validated
 * results carrying an explicit availability status — nothing is fabricated.
 */
public final class RelevantValues {

    private final SpendingEvidence spending;
    private final BudgetEvidence budget;
    private final SavingsEvidence savings;
    private final DebtEvidence debt;
    private final StabilityEvidence stability;

    /** @throws IllegalArgumentException if any group is null */
    public RelevantValues(SpendingEvidence spending, BudgetEvidence budget,
            SavingsEvidence savings, DebtEvidence debt, StabilityEvidence stability) {
        if (spending == null || budget == null || savings == null || debt == null
                || stability == null) {
            throw new IllegalArgumentException(
                    "All five evidence groups are required; absent evidence is carried"
                            + " inside a group with an explicit availability status.");
        }
        this.spending = spending;
        this.budget = budget;
        this.savings = savings;
        this.debt = debt;
        this.stability = stability;
    }

    public SpendingEvidence getSpending() {
        return spending;
    }

    public BudgetEvidence getBudget() {
        return budget;
    }

    public SavingsEvidence getSavings() {
        return savings;
    }

    public DebtEvidence getDebt() {
        return debt;
    }

    public StabilityEvidence getStability() {
        return stability;
    }

    /** ETIR (MetricResult) and Spending Trend (ContextualEvidence). */
    public static final class SpendingEvidence {

        private final MetricResult etir;
        private final ContextualEvidence spendingTrend;

        public SpendingEvidence(MetricResult etir, ContextualEvidence spendingTrend) {
            if (etir == null || spendingTrend == null) {
                throw new IllegalArgumentException(
                        "ETIR and Spending Trend evidence are required.");
            }
            if (etir.getIndicator() != com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.ETIR) {
                throw new IllegalArgumentException("ETIR evidence requires indicator ETIR.");
            }
            if (spendingTrend.getIndicator()
                    != com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.SPENDING_TREND) {
                throw new IllegalArgumentException(
                        "Spending Trend evidence requires indicator SPENDING_TREND.");
            }
            this.etir = etir;
            this.spendingTrend = spendingTrend;
        }

        public MetricResult getEtir() {
            return etir;
        }

        public ContextualEvidence getSpendingTrend() {
            return spendingTrend;
        }
    }

    /** BUR (MetricResult) and BOF (MetricResult). */
    public static final class BudgetEvidence {

        private final MetricResult bur;
        private final MetricResult bof;

        public BudgetEvidence(MetricResult bur, MetricResult bof) {
            if (bur == null || bof == null) {
                throw new IllegalArgumentException("BUR and BOF evidence are required.");
            }
            if (bur.getIndicator() != com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.BUR) {
                throw new IllegalArgumentException("BUR evidence requires indicator BUR.");
            }
            if (bof.getIndicator() != com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.BOF) {
                throw new IllegalArgumentException("BOF evidence requires indicator BOF.");
            }
            this.bur = bur;
            this.bof = bof;
        }

        public MetricResult getBur() {
            return bur;
        }

        public MetricResult getBof() {
            return bof;
        }
    }

    /** ESC (MetricResult), ESA (ContextualEvidence), AME captured once. */
    public static final class SavingsEvidence {

        private final MetricResult esc;
        private final ContextualEvidence esa;
        private final BigDecimal averageMonthlyExpenses;
        private final AvailabilityStatus averageMonthlyExpensesStatus;

        public SavingsEvidence(MetricResult esc, ContextualEvidence esa,
                BigDecimal averageMonthlyExpenses, AvailabilityStatus averageMonthlyExpensesStatus) {
            if (esc == null || esa == null || averageMonthlyExpensesStatus == null) {
                throw new IllegalArgumentException(
                        "ESC, ESA and AME status evidence are required.");
            }
            if (esc.getIndicator() != com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.ESC) {
                throw new IllegalArgumentException("ESC evidence requires indicator ESC.");
            }
            if (esa.getIndicator() != com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.ESA) {
                throw new IllegalArgumentException("ESA evidence requires indicator ESA.");
            }
            if (averageMonthlyExpensesStatus == AvailabilityStatus.AVAILABLE) {
                if (averageMonthlyExpenses == null || averageMonthlyExpenses.signum() < 0) {
                    throw new IllegalArgumentException(
                            "An AVAILABLE AME requires a non-negative value.");
                }
            } else if (averageMonthlyExpenses != null) {
                throw new IllegalArgumentException(
                        "A non-AVAILABLE AME must not carry a value.");
            }
            this.esc = esc;
            this.esa = esa;
            this.averageMonthlyExpenses = averageMonthlyExpenses;
            this.averageMonthlyExpensesStatus = averageMonthlyExpensesStatus;
        }

        public MetricResult getEsc() {
            return esc;
        }

        public ContextualEvidence getEsa() {
            return esa;
        }

        /** @return the shared AME value or null when not available */
        public BigDecimal getAverageMonthlyExpenses() {
            return averageMonthlyExpenses;
        }

        public AvailabilityStatus getAverageMonthlyExpensesStatus() {
            return averageMonthlyExpensesStatus;
        }
    }

    /** DCRI, PAS, ODTI (MetricResults) and MNRI (MnriResult). */
    public static final class DebtEvidence {

        private final MetricResult dcri;
        private final MetricResult pas;
        private final MetricResult odti;
        private final com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MnriResult mnri;

        public DebtEvidence(MetricResult dcri, MetricResult pas, MetricResult odti,
                com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MnriResult mnri) {
            if (dcri == null || pas == null || odti == null || mnri == null) {
                throw new IllegalArgumentException(
                        "DCRI, PAS, ODTI and MNRI evidence are required.");
            }
            if (dcri.getIndicator() != com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.DCRI
                    || pas.getIndicator() != com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.PAS
                    || odti.getIndicator() != com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.ODTI) {
                throw new IllegalArgumentException(
                        "Debt evidence requires indicators DCRI, PAS and ODTI.");
            }
            this.dcri = dcri;
            this.pas = pas;
            this.odti = odti;
            this.mnri = mnri;
        }

        public MetricResult getDcri() {
            return dcri;
        }

        public MetricResult getPas() {
            return pas;
        }

        public MetricResult getOdti() {
            return odti;
        }

        public com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MnriResult getMnri() {
            return mnri;
        }
    }

    /** NCF and ABC (ContextualEvidence). */
    public static final class StabilityEvidence {

        private final ContextualEvidence ncf;
        private final ContextualEvidence abc;

        public StabilityEvidence(ContextualEvidence ncf, ContextualEvidence abc) {
            if (ncf == null || abc == null) {
                throw new IllegalArgumentException("NCF and ABC evidence are required.");
            }
            if (ncf.getIndicator() != com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.NCF) {
                throw new IllegalArgumentException("NCF evidence requires indicator NCF.");
            }
            if (abc.getIndicator() != com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode.ABC) {
                throw new IllegalArgumentException("ABC evidence requires indicator ABC.");
            }
            this.ncf = ncf;
            this.abc = abc;
        }

        public ContextualEvidence getNcf() {
            return ncf;
        }

        public ContextualEvidence getAbc() {
            return abc;
        }
    }
}
