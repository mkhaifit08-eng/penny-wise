/**
 * Feature 3 integration layer: the F3-owned evidence retrieval contract.
 *
 * <p>Boundary rules (contract-following principle, WP06-02B owner decision):
 * implementations retrieve validated information from Feature 1 and Feature 2
 * through their existing read boundaries only. They must never expose another
 * feature's service or store types, never offer a mutation path, and never
 * fabricate or default unavailable evidence. The F2 read adapter this layer
 * will consume remains PROPOSAL-labelled until the WP06-01 joint sign-off;
 * it is not treated as an approved contract.</p>
 *
 * <p>Revision persistence limitation (documented for owner review, WP04
 * contract unchanged): the WP04 snapshot schema stores
 * {@link com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference
 * SourceReference} identity and lifecycle status but no revision
 * identifiers. Revision IDs captured through
 * {@link com.errorocc8.smartstudentbudgettracker.advisor.integration.EvidenceProvenance
 * EvidenceProvenance} therefore do not survive application restarts unless a
 * new F3-owned persistence record (PROPOSED: a revision-capture section in a
 * future F3 file, or an owner-approved schema extension) is added. Until
 * approved, currentness verification is valid within one application run
 * only.</p>
 */
package com.errorocc8.smartstudentbudgettracker.advisor.integration;
