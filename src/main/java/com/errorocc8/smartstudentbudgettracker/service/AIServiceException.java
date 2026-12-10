package com.errorocc8.smartstudentbudgettracker.service;

/**
 * Signals that the AI service could not produce a safe, logged response.
 */
public class AIServiceException extends Exception {

    public AIServiceException(String message) {
        super(message);
    }

    public AIServiceException(String message, Throwable cause) {
        super(message, cause);
    }
}
