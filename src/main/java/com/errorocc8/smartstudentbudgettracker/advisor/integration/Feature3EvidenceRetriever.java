package com.errorocc8.smartstudentbudgettracker.advisor.integration;

/**
 * Feature 3's evidence retrieval abstraction (FEATURE_3_ARCHITECTURE §4.3,
 * interface PROPOSED; concrete cross-feature signatures follow the F1/F2
 * read boundaries per the WP06-02B contract-following decision).
 *
 * <p>Implementations retrieve exactly the evidence families named in the
 * request through the owning features' existing read-only boundaries. The
 * contract guarantees:</p>
 *
 * <ul>
 *   <li>No implementation exposes another feature's service or store
 *       types, and no implementation offers a mutation path
 *       (INTEGRATION_ARCHITECTURE §6.3).</li>
 *   <li>No unrestricted fetch-everything operation exists
 *       (Contracts §5.2 minimum retrieval).</li>
 *   <li>Every requested family is represented in the result — by items,
 *       by a disclosed {@link RetrievalIssue}, or both.</li>
 *   <li>Unavailable or missing evidence is never fabricated, defaulted to
 *       zero, or reported as successful retrieval (Contracts §11;
 *       "missing data is not zero").</li>
 *   <li>Retrieval-level failures are distinct from domain assessment
 *       statuses and from exceptions (WP-05 propagation contract).</li>
 *   <li>Every item preserves owner identity, entity type, entity id,
 *       revision id and capture-time lifecycle status.</li>
 * </ul>
 *
 * <p>Implementations return result values for retrieval-level conditions;
 * they do not throw for missing or unavailable evidence. Exceptions are
 * reserved for state-integrity faults and are not swallowed or translated
 * into statuses.</p>
 */
public interface Feature3EvidenceRetriever {

    /**
     * Retrieves the evidence families named in the request.
     *
     * @param request validated evidence requirement
     * @return result carrying items and retrieval issues; never null
     * @throws IllegalArgumentException if the request is structurally
     *         invalid (requests are validated at construction, so this
     *         guards future extension points)
     * @throws com.errorocc8.smartstudentbudgettracker.advisor.exception
     *         .StateIntegrityException if the underlying boundary is in a
     *         fail-closed state that makes retrieval unsafe
     */
    EvidenceResult retrieve(EvidenceRequest request);
}
