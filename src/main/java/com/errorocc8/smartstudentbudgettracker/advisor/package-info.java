/**
 * Feature 3 — Financial Advisor root package.
 *
 * <h2>Error Propagation Contract (WP-05, owner-approved)</h2>
 *
 * This is the binding contract for how failures move through Feature 3's
 * layers (GUI &rarr; application/orchestration &rarr; domain &rarr;
 * integration adapters &rarr; persistence). It formalises the approved
 * distinction tables in FEATURE_3_ARCHITECTURE.md &sect;10.1 and
 * INTEGRATION_ARCHITECTURE.md &sect;7.2/9.2 without introducing new business
 * rules.
 *
 * <h3>Layer responsibilities</h3>
 * <ul>
 *   <li><b>Presentation boundary (future AdvisoryFacade, WP-06):</b> converts
 *       every backend outcome into a result object carrying status and
 *       reason. The GUI must display backend status and must never
 *       manufacture success (spec &sect;16.3). Invalid external input is
 *       converted to {@code AdvisoryValidationException} here and surfaced as
 *       a validation-error result — never an application crash.</li>
 *   <li><b>Application services:</b> the only place where
 *       {@code AIServiceException} is caught and mapped to a disclosed
 *       non-AI fallback (spec &sect;20.5, CF-10 — core financial operations
 *       unaffected); the only place where persistence exceptions are caught
 *       and mapped to a truthful "computed-but-not-persisted" outcome
 *       (ARCHITECTURE &sect;9.3). Exceptions are never translated into
 *       success anywhere.</li>
 *   <li><b>Domain services:</b> statuses propagate upward unchanged, with the
 *       reason preserved at each level (INSUFFICIENT_DATA indicator &rarr;
 *       domain &rarr; FHS &rarr; display; ARCHITECTURE &sect;5). Domain
 *       objects never convert statuses into exceptions.</li>
 *   <li><b>Integration adapters (F1/F2 retrieval):</b> a retrieval failure is
 *       mapped to missing or insufficient evidence status — never to a
 *       fabricated value, never to zero substitution (contracts &sect;11).
 *       {@code AIHelper} throws {@code AIServiceException}; the exception
 *       identity is preserved until the application layer.</li>
 *   <li><b>Persistence:</b> {@code PersistenceFormatException} (checked),
 *       {@code IOException} and {@code StateIntegrityException} propagate
 *       with their exception identity to the application layer. Fail-closed
 *       behaviour is mandatory; prior valid state is preserved and the
 *       affected operation is never reported successful.</li>
 * </ul>
 *
 * <h3>Distinction table (must be preserved verbatim)</h3>
 * <table border="1">
 *   <caption>Failure families and their approved representations</caption>
 *   <tr><th>Outcome</th><th>Representation</th></tr>
 *   <tr><td>Invalid external input</td><td>{@code AdvisoryValidationException}
 *       (unchecked, extends IllegalArgumentException) at the boundary;
 *       validation-error result at the facade</td></tr>
 *   <tr><td>Missing evidence</td><td>{@code AvailabilityStatus.MISSING} — a
 *       status value, never an exception, never zero</td></tr>
 *   <tr><td>Insufficient evidence</td><td>{@code AvailabilityStatus.INSUFFICIENT}
 *       / {@code DomainStatus.INSUFFICIENT_DATA} — status values</td></tr>
 *   <tr><td>Not applicable</td><td>{@code AvailabilityStatus.NOT_APPLICABLE} /
 *       {@code DomainStatus.NOT_APPLICABLE} — status values</td></tr>
 *   <tr><td>Stale evidence</td><td>{@code AvailabilityStatus.STALE} /
 *       {@code DomainStatus.STALE}; source excluded until revalidated
 *       (FA-AC-04)</td></tr>
 *   <tr><td>Persistence failure</td><td>checked {@code PersistenceFormatException}
 *       or {@code IOException}; disclosed not-persisted outcome, no false
 *       success</td></tr>
 *   <tr><td>State integrity failure</td><td>{@code StateIntegrityException}
 *       (unchecked, extends IllegalStateException); fail closed, recovery
 *       required</td></tr>
 *   <tr><td>AI service failure</td><td>checked {@code AIServiceException};
 *       disclosed fallback; core operations unaffected (CF-10)</td></tr>
 *   <tr><td>Business-rule rejection</td><td>rejection outcome with reason,
 *       no mutation (e.g. an illegal D-6 source-status transition)</td></tr>
 *   <tr><td>Stale-state conflict</td><td>stale-state-conflict outcome with
 *       refresh-plus-reconfirm guidance (&sect;17.3) — never a stack-trace
 *       event, never silently accepted</td></tr>
 *   <tr><td>Unknown execution status</td><td>surfaced verbatim as UNKNOWN —
 *       never mapped to success, never to failure (contracts &sect;11,
 *       invariant 15)</td></tr>
 * </table>
 *
 * <h3>Propagation rules</h3>
 * <ol>
 *   <li>Status values are never converted to exceptions, and exceptions are
 *       never converted to status values — with exactly two authorised
 *       mappings: an integration retrieval failure becomes missing or
 *       insufficient evidence, and {@code AIServiceException} becomes a
 *       disclosed fallback outcome.</li>
 *   <li>Exceptions keep their identity until the application layer, which is
 *       the only authorised catch-and-map point.</li>
 *   <li>The three status groups — source status (CURRENT / SOURCE_MODIFIED /
 *       SOURCE_DELETED), processing status and coverage status — are never
 *       collapsed (contracts &sect;8).</li>
 *   <li>Missing, insufficient, not-applicable and stale evidence are domain
 *       status values and must never become exceptions.</li>
 *   <li>Feature 3 records returned outcomes from other features; it never
 *       declares another feature's financial operation successful (IA
 *       &sect;8.4) and never mutates another feature's source status or
 *       files.</li>
 * </ol>
 */
package com.errorocc8.smartstudentbudgettracker.advisor;
