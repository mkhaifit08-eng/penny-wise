package com.errorocc8.smartstudentbudgettracker.advisor.action;

/**
 * The ActionRequest minimum contract (spec §17.1): every cross-module
 * mutation request carries the eight required fields.
 *
 * <p>Confirmed semantics (spec §6.4): a successful dispatch is not silently
 * rolled back — reversal is a new action requiring separate confirmation;
 * one ActionID represents one execution and cannot be reused for a different
 * change.</p>
 *
 * @param actionId stable unique identifier for one intended execution
 * @param ownerModule the module responsible for validating and applying the change
 * @param actionType owner-recognised operation type
 * @param sourceReference relevant source record identifier(s)
 * @param expectedState previous value or revision expected by the requester
 * @param proposedChange requested new value or operation
 * @param userConfirmation evidence that the required confirmation occurred
 *        in the owning module (CA-21 Option C)
 * @param impactSummary user-readable explanation of the expected effect
 */
public record ActionRequest(String actionId, String ownerModule, String actionType,
        String sourceReference, String expectedState, String proposedChange,
        boolean userConfirmation, String impactSummary) {

    public ActionRequest {
        if (actionId == null || actionId.isBlank()) {
            throw new IllegalArgumentException("actionId is required.");
        }
        if (ownerModule == null || ownerModule.isBlank()) {
            throw new IllegalArgumentException("ownerModule is required.");
        }
        if (actionType == null || actionType.isBlank()) {
            throw new IllegalArgumentException("actionType is required.");
        }
        if (sourceReference == null || sourceReference.isBlank()) {
            throw new IllegalArgumentException("sourceReference is required.");
        }
        if (expectedState == null || expectedState.isBlank()) {
            throw new IllegalArgumentException("expectedState is required.");
        }
        if (proposedChange == null || proposedChange.isBlank()) {
            throw new IllegalArgumentException("proposedChange is required.");
        }
        if (impactSummary == null || impactSummary.isBlank()) {
            throw new IllegalArgumentException("impactSummary is required.");
        }
    }
}
