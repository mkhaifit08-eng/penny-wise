package com.errorocc8.smartstudentbudgettracker.advisor.ai;

import com.errorocc8.smartstudentbudgettracker.service.AIServiceException;

/**
 * Application port abstracting the single central external AI transport seam
 * backed by {@code AIHelper.ask(String)}.
 */
public interface AiTransportPort {

    /** Sends one framed advisory prompt and returns the logged reply. */
    String ask(String prompt) throws AIServiceException;
}
