package com.errorocc8.smartstudentbudgettracker.advisor.application;

import com.errorocc8.smartstudentbudgettracker.advisor.ai.AdvisoryGuidanceService;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.F1EvidenceAdapter;
import com.errorocc8.smartstudentbudgettracker.advisor.integration.F2EvidenceAdapter;
import com.errorocc8.smartstudentbudgettracker.budgetplanner.integration.F2ReadAdapter;
import com.errorocc8.smartstudentbudgettracker.service.AccountBookService;
import com.errorocc8.smartstudentbudgettracker.service.DebtAccountService;
import com.errorocc8.smartstudentbudgettracker.service.DebtCommitmentService;
import com.errorocc8.smartstudentbudgettracker.service.DebtPaymentAllocationService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialAdjustmentService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialSummaryService;
import com.errorocc8.smartstudentbudgettracker.service.PayLaterInstallmentService;
import com.errorocc8.smartstudentbudgettracker.service.SavingsService;
import com.errorocc8.smartstudentbudgettracker.service.SubscriptionService;
import com.errorocc8.smartstudentbudgettracker.service.TransactionService;

/**
 * The Feature 3 composition root (WP09-02, per WP09-01 Revision 1.1
 * [APPROVED design baseline]). Constructs and returns a correctly wired
 * {@link AdvisoryFacade} from owner-provided F1 services and the approved
 * F2 read boundary — nothing else.
 *
 * <p>Ownership boundaries (WP09-01 §3, P1 APPROVED): the class receives
 * already-constructed, ready-by-contract F1 services and an approved
 * {@link F2ReadAdapter}; it constructs only F3-owned components, never
 * invokes F1 {@code loadExisting()}/{@code initializeEmpty()}, never touches
 * F1/F2 persistence, and performs no counter registration or
 * {@code id_counters.txt} operations.</p>
 *
 * <p>D-3 Option B binding: no scoring, no {@code FinancialAssessmentResult},
 * no coordinator invocation, no snapshot capture, no persistence. No
 * readiness probing: F1 readiness is guaranteed contractually by the
 * project bootstrap (P1) and defended at request time by the adapter's
 * {@code StateIntegrityException} conversion (decision 7). Note (G-07
 * correction): the composed {@link AdvisoryFacade} constructs a default
 * {@code AdvisoryGuidanceService} (WP09 AI guidance wiring) — AI guidance
 * reaches the caller through the facade's own methods; this root performs no
 * AI wiring of its own.</p>
 *
 * <p>Stateless by design: no fields, no static mutable state, no singleton
 * access, no direct persistence access. Constructor injection only; WP05
 * fail-fast null conventions throughout; no exception from an existing
 * constructor is swallowed, replaced or suppressed.</p>
 */
public final class Feature3CompositionRoot {

    /**
     * F3-owned parameter carrier mirroring {@code F1EvidenceAdapter}'s
     * ten-slot constructor (4 required, 6 optional). Required components
     * reject null in this compact constructor; optional components may be
     * null — each optional null is disclosed downstream as family-level
     * UNAVAILABLE (accepted WP06 adapter semantics, never changed here).
     */
    public record F1AdapterServices(
            TransactionService transactions,
            FinancialSummaryService summaryService,
            AccountBookService accountBook,
            FinancialAdjustmentService adjustments,
            SavingsService savings,
            DebtAccountService debtAccounts,
            DebtCommitmentService debtCommitments,
            DebtPaymentAllocationService debtAllocations,
            PayLaterInstallmentService payLaterInstallments,
            SubscriptionService subscriptions) {

        public F1AdapterServices {
            if (transactions == null) {
                throw new IllegalArgumentException(
                        "transactions is required (F3 composition root).");
            }
            if (summaryService == null) {
                throw new IllegalArgumentException(
                        "summaryService is required (F3 composition root).");
            }
            if (accountBook == null) {
                throw new IllegalArgumentException(
                        "accountBook is required (F3 composition root).");
            }
            if (adjustments == null) {
                throw new IllegalArgumentException(
                        "adjustments is required (F3 composition root).");
            }
        }
    }

    /**
     * Constructs the approved composition chain in the fixed order:
     * F1EvidenceAdapter → F2EvidenceAdapter → EvidenceAssembler →
     * AdvisoryFacade, and returns the facade. Null top-level dependencies
     * are rejected fail-fast (WP05 convention).
     *
     * @param f1Services the ready-by-contract F1 services (required
     *        components pre-validated by the record)
     * @param f2Adapter the approved F2 read boundary (required)
     * @return the wired {@link AdvisoryFacade}; never null
     * @throws IllegalArgumentException when a top-level dependency is null
     */
    public AdvisoryFacade createFacade(F1AdapterServices f1Services,
            F2ReadAdapter f2Adapter) {
        EvidenceAssembler assembler = buildEvidenceAssembler(f1Services, f2Adapter);
        // (4) facade over the assembler — the approved presentation boundary
        return new AdvisoryFacade(assembler);
    }

    /**
     * Package-private lifecycle composition seam (WP08-02-CORRECTION-02, O-3):
     * constructs the identical approved F1 → F2 → EvidenceAssembler chain and
     * wires the lifecycle-gated assessment publication port into
     * {@link AdvisoryFacade} without adding fields or altering the single
     * public {@link #createFacade(F1AdapterServices, F2ReadAdapter)} contract.
     */
    AdvisoryFacade createFacade(
            F1AdapterServices f1Services,
            F2ReadAdapter f2Adapter,
            AdvisoryFacade.AssessmentPublicationPort publicationPort) {
        if (publicationPort == null) {
            throw new IllegalArgumentException(
                    "publicationPort is required (F3 composition root, O-3).");
        }
        EvidenceAssembler assembler = buildEvidenceAssembler(f1Services, f2Adapter);
        return new AdvisoryFacade(assembler, new AdvisoryGuidanceService(), publicationPort);
    }

    /**
     * WP08-05 corrective F-02: composition seam wiring the CR01-11 trigger
     * hook into the facade. The hook receives the evaluation's persisted
     * InsightRecord[] plus the assessment period and delegates to
     * {@code ActionPlanTriggerIntegration.evaluateTriggers}. Automatic
     * Draft generation remains DISABLED for every category while R-01
     * mappings are unapproved (the evaluator returns skip reasons; no
     * Draft is created).
     */
    AdvisoryFacade createFacade(
            F1AdapterServices f1Services,
            F2ReadAdapter f2Adapter,
            AdvisoryFacade.AssessmentPublicationPort publicationPort,
            com.errorocc8.smartstudentbudgettracker.advisor.action.ActionPlanTriggerIntegration
                    triggerIntegration) {
        EvidenceAssembler assembler = buildEvidenceAssembler(f1Services, f2Adapter);
        java.util.function.BiFunction<com.errorocc8.smartstudentbudgettracker.advisor.insight.InsightRecord[],
                com.errorocc8.smartstudentbudgettracker.advisor.storage.persistence.DataPeriod,
                String[]> hook = null;
        if (triggerIntegration != null) {
            hook = (generated, period) -> {
                try {
                    return triggerIntegration.evaluateTriggers(generated,
                            period.getStartPeriod().toString());
                } catch (java.io.IOException | com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException e) {
                    throw new IllegalStateException(
                            "Action plan trigger persistence failed: "
                            + e.getMessage(), e);
                }
            };
        }
        // A null publication port is legal for composition paths whose
        // publishAssessment must fail closed (O-3: the gate lives in
        // AdvisoryFacade.publishAssessment / the persistence service, not in
        // composition). Custom test factories rely on this.
        if (publicationPort == null) {
            return triggerIntegration == null
                    ? new AdvisoryFacade(assembler, new AdvisoryGuidanceService())
                    : new AdvisoryFacade(assembler, new AdvisoryGuidanceService(),
                            hook);
        }
        return new AdvisoryFacade(assembler, new AdvisoryGuidanceService(),
                publicationPort, hook);
    }

    private static EvidenceAssembler buildEvidenceAssembler(
            F1AdapterServices f1Services,
            F2ReadAdapter f2Adapter) {
        if (f1Services == null) {
            throw new IllegalArgumentException(
                    "f1Services is required (F3 composition root, D-4).");
        }
        if (f2Adapter == null) {
            throw new IllegalArgumentException(
                    "f2Adapter is required (F3 composition root, D-4).");
        }
        // (1) F1 adapter from the owner-provided, ready-by-contract services
        F1EvidenceAdapter f1Adapter = new F1EvidenceAdapter(
                f1Services.transactions(),
                f1Services.summaryService(),
                f1Services.accountBook(),
                f1Services.adjustments(),
                f1Services.savings(),
                f1Services.debtAccounts(),
                f1Services.debtCommitments(),
                f1Services.debtAllocations(),
                f1Services.payLaterInstallments(),
                f1Services.subscriptions());
        // (2) F2 adapter over the frozen read boundary
        F2EvidenceAdapter f2EvidenceAdapter =
                new F2EvidenceAdapter(f2Adapter);
        // (3) assembler over both adapters
        return new EvidenceAssembler(f1Adapter, f2EvidenceAdapter);
    }
}
