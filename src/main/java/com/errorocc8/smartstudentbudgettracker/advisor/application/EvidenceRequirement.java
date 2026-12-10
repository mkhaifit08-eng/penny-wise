package com.errorocc8.smartstudentbudgettracker.advisor.application;

import com.errorocc8.smartstudentbudgettracker.advisor.integration.EvidenceFamily;

/**
 * The minimum evidence requirement for one assessment operation (WP06-04-01).
 *
 * <p>Encodes the approved indicator/evidence mapping (spec §3.1–3.3,
 * F3-TD-01 §5): which evidence families are REQUIRED for the indicators in
 * scope, which are CONTEXTUAL (retrieved only when their context is
 * requested), and which owners serve them. There is deliberately no
 * "everything" requirement: each operation names its minimum (Contracts
 * §5.2).</p>
 *
 * <p>Requirement kinds:</p>
 * <ul>
 *   <li>{@code REQUIRED} — the assessment cannot be attempted without
 *       retrieving this family (retrieval-level failure of a required
 *       family aborts assembly).</li>
 *   <li>{@code CONTEXTUAL} — supporting context (NCF/ABC, spending trend);
 *       retrieved only when explicitly in scope; absence degrades context
 *       only, never a domain score.</li>
 * </ul>
 *
 * <p>Plain arrays + counters; no Collections (WIX1002 §4.2).</p>
 *
 * @param kind REQUIRED or CONTEXTUAL
 * @param family the evidence family
 * @param owner owning feature ("F1" or "F2")
 * @param serving the indicator/domain short names this requirement serves
 */
public record EvidenceRequirement(Kind kind, EvidenceFamily family,
        String owner, String[] serving) {

    public enum Kind { REQUIRED, CONTEXTUAL }

    public EvidenceRequirement {
        if (kind == null || family == null || owner == null || serving == null) {
            throw new IllegalArgumentException(
                    "kind, family, owner and serving are required.");
        }
        if (!"F1".equals(owner) && !"F2".equals(owner)) {
            throw new IllegalArgumentException(
                    "owner must be F1 or F2: " + owner);
        }
        for (String s : serving) {
            if (s == null || s.isBlank()) {
                throw new IllegalArgumentException(
                        "serving entries must be non-blank.");
            }
        }
        serving = serving.clone();
    }

    /** @return defensive copy of the indicators/domains served */
    public String[] serving() {
        return serving.clone();
    }

    /**
     * The full-assessment requirement set: every REQUIRED family for the
     * four domains plus the CONTEXTUAL families (approved mapping, spec
     * §3.1–3.3). BOF's category-month inputs stay in the requirement set —
     * their insufficiency is decided at the evidence level (BLOCKED
     * definition), never by silently not retrieving.
     */
    public static EvidenceRequirement[] fullAssessment() {
        return new EvidenceRequirement[] {
            // SPENDING domain: ETIR + spending trend context
            new EvidenceRequirement(Kind.REQUIRED, EvidenceFamily.F1_PERIOD_SUMMARY,
                    "F1", new String[] { "ETIR", "NCF" }),
            // BUDGET domain: BUR (F1+F2) + BOF (F2)
            new EvidenceRequirement(Kind.REQUIRED, EvidenceFamily.AGGREGATE_BUR,
                    "F2", new String[] { "BUR" }),
            new EvidenceRequirement(Kind.REQUIRED, EvidenceFamily.BUDGET_UTILISATION,
                    "F2", new String[] { "BOF" }),
            // SAVINGS domain: ESC + ESA context
            new EvidenceRequirement(Kind.REQUIRED, EvidenceFamily.F1_SAVINGS,
                    "F1", new String[] { "ESC", "ESA" }),
            // DEBT domain: DCRI, PAS, ODTI (MNRI from F1 transactions)
            new EvidenceRequirement(Kind.REQUIRED, EvidenceFamily.F1_DEBT_ACCOUNTS,
                    "F1", new String[] { "ODTI" }),
            new EvidenceRequirement(Kind.REQUIRED, EvidenceFamily.F1_DEBT_COMMITMENTS,
                    "F1", new String[] { "DCRI" }),
            new EvidenceRequirement(Kind.REQUIRED, EvidenceFamily.F1_PAYLATER_INSTALLMENTS,
                    "F1", new String[] { "PAS" }),
            new EvidenceRequirement(Kind.REQUIRED, EvidenceFamily.F1_TRANSACTIONS,
                    "F1", new String[] { "MNRI", "PAS-payments" }),
            // current-position context
            new EvidenceRequirement(Kind.CONTEXTUAL, EvidenceFamily.F1_AVAILABLE_BALANCE,
                    "F1", new String[] { "ABC" }) };
    }

    /**
     * The required families of a requirement set, as a plain array with no
     * duplicates (used to build the retrieval requests).
     */
    public static EvidenceFamily[] requiredFamilies(EvidenceRequirement[] requirements) {
        EvidenceFamily[] out = new EvidenceFamily[requirements.length];
        int n = 0;
        for (EvidenceRequirement requirement : requirements) {
            if (requirement.kind() == Kind.REQUIRED) {
                boolean duplicate = false;
                for (int i = 0; i < n; i++) {
                    if (out[i] == requirement.family()) {
                        duplicate = true;
                        break;
                    }
                }
                if (!duplicate) {
                    out[n++] = requirement.family();
                }
            }
        }
        EvidenceFamily[] exact = new EvidenceFamily[n];
        System.arraycopy(out, 0, exact, 0, n);
        return exact;
    }
}
