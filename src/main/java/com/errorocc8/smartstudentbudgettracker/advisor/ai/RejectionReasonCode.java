package com.errorocc8.smartstudentbudgettracker.advisor.ai;

/**
 * Coarse out-of-scope reason codes persisted in the 4-column rejected-request audit log
 * (PROP-SCHEMA, PROP-BOUND, PROP-PROHIB). Never stores raw query text.
 */
public enum RejectionReasonCode {
    NON_SSBT_TOPIC,
    PROHIBITED_REGULATED_ADVICE,
    SECURITY_OR_PROMPT_INJECTION,
    PROHIBITED_MUTATION_BYPASS,
    INPUT_BOUND_EXCEEDED
}
