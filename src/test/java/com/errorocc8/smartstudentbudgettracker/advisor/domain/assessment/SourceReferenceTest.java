package com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

/**
 * Verifies SourceReference validation, the owner-owned status vocabulary
 * and identity/status separation (contracts §10, spec §19.3).
 */
class SourceReferenceTest {

    @Test
    void validConstructionRetainsValues() {
        SourceReference reference = new SourceReference("TX-001", "F1", "CURRENT");
        assertEquals("TX-001", reference.getSourceId());
        assertEquals("F1", reference.getOwnerFeature());
        assertEquals("CURRENT", reference.getSourceStatus());
    }

    @Test
    void allThreeApprovedStatusesAreAccepted() {
        new SourceReference("A", "F2", "CURRENT");
        new SourceReference("A", "F1", "SOURCE_MODIFIED");
        new SourceReference("A", "F2", "SOURCE_DELETED");
    }

    @Test
    void nullOrBlankIdIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new SourceReference(null, "F1", "CURRENT"));
        assertThrows(IllegalArgumentException.class,
                () -> new SourceReference("  ", "F1", "CURRENT"));
    }

    @Test
    void nonFeatureOwnerIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new SourceReference("A", "F3", "CURRENT"));
        assertThrows(IllegalArgumentException.class,
                () -> new SourceReference("A", null, "CURRENT"));
    }

    @Test
    void unapprovedStatusIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> new SourceReference("A", "F1", "AVAILABLE"));
        assertThrows(IllegalArgumentException.class,
                () -> new SourceReference("A", "F1", null));
        assertThrows(IllegalArgumentException.class,
                () -> new SourceReference("A", "F1", "DELETED"));
    }
}
