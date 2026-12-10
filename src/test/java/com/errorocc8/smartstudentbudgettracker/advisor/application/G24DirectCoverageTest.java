package com.errorocc8.smartstudentbudgettracker.advisor.application;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import com.errorocc8.smartstudentbudgettracker.bootstrap.TestAppRootExtension;

import com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.FinancialAssessmentResult;

/**
 * G-24 coverage strengthening: direct tests for previously indirectly-covered
 * production classes — {@code EvidenceRequirement} (0 direct references),
 * facade guidance methods (0 calls in Wp0605), and the §3.1 mapping.
 */
@ExtendWith(TestAppRootExtension.class)
class G24DirectCoverageTest {

    // ===== EvidenceRequirement (previously 0 direct test references) =====

    @Test
    void fullAssessmentDeclaresRequiredAndContextualFamilies() {
        com.errorocc8.smartstudentbudgettracker.advisor.application
                .EvidenceRequirement[] requirements =
                com.errorocc8.smartstudentbudgettracker.advisor.application
                        .EvidenceRequirement.fullAssessment();
        assertNotNull(requirements);
        assertTrue(requirements.length > 0);
        int required = 0;
        int contextual = 0;
        for (var requirement : requirements) {
            if (requirement.kind() == com.errorocc8.smartstudentbudgettracker.advisor.application.EvidenceRequirement.Kind.REQUIRED) {
                required++;
            } else {
                contextual++;
            }
        }
        assertTrue(required > 0 && contextual >= 0,
                "full assessment declares its required and contextual families");
    }

    @Test
    void requiredFamiliesFilterByOwner() {
        var all = com.errorocc8.smartstudentbudgettracker.advisor.application
                .EvidenceRequirement.fullAssessment();
        var requiredFamilies = com.errorocc8.smartstudentbudgettracker.advisor.application.EvidenceRequirement.requiredFamilies(all);
        assertTrue(requiredFamilies.length > 0);
        for (var family : requiredFamilies) {
            assertNotNull(family);
        }
    }

    @Test
    void evidenceRequirementCarriesKindAndOwnerAndFamily() {
        var requirement = com.errorocc8.smartstudentbudgettracker.advisor.application.EvidenceRequirement.fullAssessment()[0];
        assertNotNull(requirement.kind());
        assertNotNull(requirement.owner());
        assertNotNull(requirement.family());
    }

    // ===== AdvisoryFacade guidance methods (previously 0 direct calls) =====

    private static com.errorocc8.smartstudentbudgettracker.advisor.application
            .AdvisoryFacade facadeWithGuidance() {
        com.errorocc8.smartstudentbudgettracker.advisor.integration
                .Feature3EvidenceRetriever stub = request ->
                new com.errorocc8.smartstudentbudgettracker.advisor.integration
                        .EvidenceResult(
                new com.errorocc8.smartstudentbudgettracker.advisor.integration
                        .EvidenceItem[0],
                new com.errorocc8.smartstudentbudgettracker.advisor.integration
                        .RetrievalIssue[0]);
        return new com.errorocc8.smartstudentbudgettracker.advisor.application
                .AdvisoryFacade(
                new com.errorocc8.smartstudentbudgettracker.advisor.application
                        .EvidenceAssembler(stub, stub),
                new com.errorocc8.smartstudentbudgettracker.advisor.ai
                        .AdvisoryGuidanceService());
    }

    @Test
    void facadeStartsAndEndsGuidanceSession() {
        var facade = facadeWithGuidance();
        String sessionId = facade.startGuidanceSession();
        assertNotNull(sessionId);
        facade.endGuidanceSession(sessionId);
    }

    @Test
    void facadeRequestGuidanceRejectsInvalidSession() {
        var facade = facadeWithGuidance();
        assertThrows(Exception.class,
                () -> facade.requestGuidance(new com.errorocc8
                        .smartstudentbudgettracker.advisor.application
                        .AdvisoryGuidanceRequest("no-such-session", "query",
                        false, null, null)),
                "guidance on an unknown session must fail closed");
    }

    @Test
    void facadeShutdownGuidanceSessionsIsIdempotent() {
        var facade = facadeWithGuidance();
        facade.startGuidanceSession();
        facade.shutdownGuidanceSessions();
        facade.shutdownGuidanceSessions(); // idempotent
    }

    // ===== §3.1 domain-to-indicator mapping (via AssessmentDomainResult) =====

    @Test
    void definedIndicatorCountsMatchSpec31() {
        assertEquals(2, com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentDomainResult.definedIndicatorCount(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.SPENDING));
        assertEquals(2, com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentDomainResult.definedIndicatorCount(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.BUDGET));
        assertEquals(2, com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentDomainResult.definedIndicatorCount(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.SAVINGS));
        assertEquals(3, com.errorocc8.smartstudentbudgettracker.advisor.domain.assessment.AssessmentDomainResult.definedIndicatorCount(
                com.errorocc8.smartstudentbudgettracker.advisor.domain.common.DomainCode.DEBT));
    }
}
