package com.errorocc8.smartstudentbudgettracker.advisor.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.MetricResult;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.SourceReference;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.AvailabilityStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.FhsStatus;
import com.errorocc8.smartstudentbudgettracker.advisor.domain.common.IndicatorCode;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;

/**
 * WP-05 exception-contract tests: inheritance, constructor and cause
 * preservation, JDK-parent compatibility, and the boundary between external
 * validation failures and internal invariant violations. Also verifies that
 * the approved status vocabularies and existing exception contracts are
 * untouched.
 */
class Wp05ExceptionContractTest {

    private static final String MESSAGE = "external input failed validation";
    private static final String CAUSE_MESSAGE = "root cause";

    // --- AdvisoryValidationException ---

    @Test
    void advisoryValidationExceptionExtendsIllegalArgumentException() {
        assertInstanceOf(IllegalArgumentException.class,
                new AdvisoryValidationException(MESSAGE));
    }

    @Test
    void advisoryValidationExceptionIsRuntimeException() {
        // unchecked: must propagate through methods without a throws clause
        assertTrue(RuntimeException.class.isAssignableFrom(AdvisoryValidationException.class));
    }

    @Test
    void advisoryValidationExceptionPreservesMessageOnly() {
        AdvisoryValidationException ex = new AdvisoryValidationException(MESSAGE);
        assertEquals(MESSAGE, ex.getMessage());
        assertNull(ex.getCause());
    }

    @Test
    void advisoryValidationExceptionPreservesMessageAndCause() {
        RuntimeException cause = new RuntimeException(CAUSE_MESSAGE);
        AdvisoryValidationException ex = new AdvisoryValidationException(MESSAGE, cause);
        assertEquals(MESSAGE, ex.getMessage());
        assertSame(cause, ex.getCause());
        assertEquals(CAUSE_MESSAGE, ex.getCause().getMessage());
    }

    @Test
    void advisoryValidationExceptionCatchableAsJdkParent() {
        RuntimeException cause = new RuntimeException(CAUSE_MESSAGE);
        try {
            throw new AdvisoryValidationException(MESSAGE, cause);
        } catch (IllegalArgumentException caught) {
            assertInstanceOf(AdvisoryValidationException.class, caught);
            assertEquals(MESSAGE, caught.getMessage());
            assertSame(cause, caught.getCause());
        }
    }

    // --- StateIntegrityException ---

    @Test
    void stateIntegrityExceptionExtendsIllegalStateException() {
        assertInstanceOf(IllegalStateException.class,
                new StateIntegrityException(MESSAGE));
    }

    @Test
    void stateIntegrityExceptionIsRuntimeException() {
        assertTrue(RuntimeException.class.isAssignableFrom(StateIntegrityException.class));
    }

    @Test
    void stateIntegrityExceptionPreservesMessageOnly() {
        StateIntegrityException ex = new StateIntegrityException(MESSAGE);
        assertEquals(MESSAGE, ex.getMessage());
        assertNull(ex.getCause());
    }

    @Test
    void stateIntegrityExceptionPreservesMessageAndCause() {
        IOException cause = new IOException(CAUSE_MESSAGE);
        StateIntegrityException ex = new StateIntegrityException(MESSAGE, cause);
        assertEquals(MESSAGE, ex.getMessage());
        assertSame(cause, ex.getCause());
    }

    @Test
    void stateIntegrityExceptionCatchableAsJdkParent() {
        try {
            throw new StateIntegrityException(MESSAGE);
        } catch (IllegalStateException caught) {
            assertInstanceOf(StateIntegrityException.class, caught);
            assertEquals(MESSAGE, caught.getMessage());
        }
    }

    // --- Distinction: external input vs internal invariant ---

    @Test
    void externalInputFailureCanBeRaisedAsAdvisoryValidationExceptionWrappingDomainRejection() {
        // The approved boundary pattern (decision 6): the domain constructor
        // keeps raising plain IllegalArgumentException; the future facade
        // wraps it for external input.
        RuntimeException domainRejection = assertThrowsLike(() ->
                new MetricResult(
                        IndicatorCode.ETIR,
                        new BigDecimal("123.45"),
                        AvailabilityStatus.MISSING,
                        new SourceReference[] { source() }));
        AdvisoryValidationException wrapped =
                new AdvisoryValidationException("GUI amount input rejected", domainRejection);
        assertInstanceOf(IllegalArgumentException.class, wrapped);
        assertSame(domainRejection, wrapped.getCause());
    }

    @Test
    void internalInvariantViolationRemainsPlainIllegalArgumentException() {
        // Internal invariant: non-AVAILABLE metric with a value stays rejected
        // by the WP-02 contract, unwrapped, and is NOT an AdvisoryValidationException.
        RuntimeException rejection = assertThrowsLike(() ->
                new MetricResult(
                        IndicatorCode.ETIR,
                        new BigDecimal("123.45"),
                        AvailabilityStatus.MISSING,
                        new SourceReference[] { source() }));
        assertInstanceOf(IllegalArgumentException.class, rejection);
        assertEquals(false, rejection instanceof AdvisoryValidationException);
    }

    private static SourceReference source() {
        return new SourceReference("SRC-TEST-001", "F1",
                SourceReference.STATUS_CURRENT);
    }

    private static RuntimeException assertThrowsLike(Runnable action) {
        try {
            action.run();
            throw new AssertionError("expected exception was not thrown");
        } catch (RuntimeException expected) {
            return expected;
        }
    }

    // --- Status vocabularies remain unchanged (never exceptions) ---

    @Test
    void evidenceAndCoverageStatusVocabulariesUnchanged() {
        assertEquals(5, AvailabilityStatus.values().length);
        assertEquals(5, DomainStatus.values().length);
        assertEquals(3, FhsStatus.values().length);
    }

    // --- Existing checked exception contracts intact ---

    @Test
    void persistenceFormatExceptionContractUnchanged() throws Exception {
        PersistenceFormatException ex = new PersistenceFormatException(MESSAGE);
        assertEquals(MESSAGE, ex.getMessage());
        assertNull(ex.getCause());
        IOException cause = new IOException(CAUSE_MESSAGE);
        PersistenceFormatException ex2 = new PersistenceFormatException(MESSAGE, cause);
        assertSame(cause, ex2.getCause());
        // still checked
        assertTrue(Exception.class.isAssignableFrom(PersistenceFormatException.class));
        assertTrue(!RuntimeException.class.isAssignableFrom(PersistenceFormatException.class));
    }

    @Test
    void aiServiceExceptionContractUnchanged() throws Exception {
        Class<?> ai = Class.forName(
                "com.errorocc8.smartstudentbudgettracker.service.AIServiceException");
        assertTrue(Exception.class.isAssignableFrom(ai));
        assertTrue(!RuntimeException.class.isAssignableFrom(ai));
        Object ex = ai.getConstructor(String.class).newInstance(MESSAGE);
        assertEquals(MESSAGE, ((Exception) ex).getMessage());
    }
}
