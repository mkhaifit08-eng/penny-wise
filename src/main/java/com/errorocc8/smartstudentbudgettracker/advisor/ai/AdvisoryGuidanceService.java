package com.errorocc8.smartstudentbudgettracker.advisor.ai;

import java.io.IOException;

import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryGuidanceRequest;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryGuidanceResult;
import com.errorocc8.smartstudentbudgettracker.advisor.exception.AdvisoryValidationException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.PersistenceFormatException;
import com.errorocc8.smartstudentbudgettracker.service.AILoggingException;
import com.errorocc8.smartstudentbudgettracker.service.AIServiceException;

/**
 * Orchestrates the strictly ordered, fail-closed Feature 3 AI guidance pipeline
 * (PROP-ARCH, PROP-PROHIB, PROP-SESSION, PROP-BOUND, SG-10-BOUND, D-A, D-B, D-C).
 *
 * <p>{@link AiTransportPort} is invoked exclusively inside {@code case IN_SCOPE};
 * invalid sessions, clarifications, rejected requests, and audit logging failures
 * never reach external AI.</p>
 */
public final class AdvisoryGuidanceService {

    private static final String[] AMBIGUOUS_PROMPTS = {
            "Please clarify your question - any money or budgeting topic works, just add a bit of detail (e.g. \"how can I save more from my monthly allowance?\").",
            "Reminder: I give educational personal-finance guidance only, not regulated investment recommendations."
    };

    private static final String[] MIXED_INTENT_PROMPTS = {
            "Your message includes multiple separate questions or a topic unrelated to money and budgeting.",
            "Please submit one focused finance or budgeting question at a time so I can answer accurately."
    };

    private final RequestScopeClassifier classifier;
    private final RejectedRequestLogger rejectedRequestLogger;
    private final AdvisorySessionManager sessionManager;
    private final AdvisoryPromptBuilder promptBuilder;
    private final AiTransportPort aiTransport;
    private final ConversationHistoryStore historyStore;
    // CR01-11: optional insight-pipeline integration (detection → lifecycle →
    // persistence). Null = not wired (no insight recording). Additive
    // dependency — the existing constructors are preserved. NOTE (owner
    // review): the hook is available but not yet triggering — financial
    // insights must be detected from authoritative F1/F2 evidence (spec
    // §4.1), never from user queries; evidence-based triggering remains
    // outstanding.
    private final com.errorocc8.smartstudentbudgettracker.advisor.insight
            .InsightDetectionOrchestrator insightOrchestrator;

    public AdvisoryGuidanceService() {
        this(new RequestScopeClassifier(),
                new RejectedRequestLogger(),
                new AdvisorySessionManager(),
                new AdvisoryPromptBuilder(),
                new AIHelperTransportAdapter(),
                new ConversationHistoryStore());
    }

    public AdvisoryGuidanceService(
            RequestScopeClassifier classifier,
            RejectedRequestLogger rejectedRequestLogger,
            AdvisorySessionManager sessionManager,
            AdvisoryPromptBuilder promptBuilder,
            AiTransportPort aiTransport,
            ConversationHistoryStore historyStore) {
        this(classifier, rejectedRequestLogger, sessionManager, promptBuilder,
                aiTransport, historyStore, null);
    }

    /**
     * CR01-11: additive constructor wiring the optional insight pipeline.
     * When {@code insightOrchestrator} is non-null, in-scope guidance
     * outcomes with an assessment context are recorded through the insight
     * pipeline (detection → lifecycle → persistence, Java-authoritative per
     * spec §4.1); when null, no insight recording occurs.
     */
    public AdvisoryGuidanceService(
            RequestScopeClassifier classifier,
            RejectedRequestLogger rejectedRequestLogger,
            AdvisorySessionManager sessionManager,
            AdvisoryPromptBuilder promptBuilder,
            AiTransportPort aiTransport,
            ConversationHistoryStore historyStore,
            com.errorocc8.smartstudentbudgettracker.advisor.insight
                    .InsightDetectionOrchestrator insightOrchestrator) {
        if (classifier == null || rejectedRequestLogger == null || sessionManager == null
                || promptBuilder == null || aiTransport == null || historyStore == null) {
            throw new IllegalArgumentException("All AdvisoryGuidanceService collaborators are required.");
        }
        this.classifier = classifier;
        this.rejectedRequestLogger = rejectedRequestLogger;
        this.sessionManager = sessionManager;
        this.promptBuilder = promptBuilder;
        this.aiTransport = aiTransport;
        this.historyStore = historyStore;
        this.insightOrchestrator = insightOrchestrator;
    }

    public String startGuidanceSession() {
        return sessionManager.startSession();
    }

    public void endGuidanceSession(String sessionId) {
        sessionManager.endSession(sessionId);
    }

    public void closeOnShutdown() {
        sessionManager.closeOnShutdown();
    }

    /**
     * Executes one AI guidance request through boundary/session validation, deterministic scope
     * classification, fail-closed rejection audit, bounded session context, AI transport, and
     * display/transcript gating.
     */
    public AdvisoryGuidanceResult requestGuidance(AdvisoryGuidanceRequest request) {
        if (request == null) {
            throw new AdvisoryValidationException("request must not be null.");
        }
        // Fail closed on null/blank/unknown/closed/superseded sessionId before accessing context or AI.
        sessionManager.requireActiveSession(request.sessionId());

        // Classify query deterministically (throws AdvisoryValidationException on null/blank/control chars).
        ScopeClassificationResult classification = classifier.classify(request.query());

        return switch (classification.decision()) {
            case REJECTED_OUT_OF_SCOPE -> {
                // Fail-closed audit: throws RejectedRequestLoggingException if disk logging fails; AI unreachable.
                rejectedRequestLogger.logRejectedRequest(
                        classification.reasonCode(), classification.validatorRuleVersion());
                    yield AdvisoryGuidanceResult.rejectedOutOfScope(
                        "I can only help with money, budgeting, and personal-finance questions - that request is outside my advisory scope and was not sent to AI.",
                        classification.reasonCode().name());
            }
            case CLARIFICATION_AMBIGUOUS -> AdvisoryGuidanceResult.clarificationRequired(
                    "Your question needs a bit more detail before I can answer within SSBT advisory scope.",
                    AMBIGUOUS_PROMPTS);
            case CLARIFICATION_MIXED_INTENT -> AdvisoryGuidanceResult.clarificationRequired(
                    "Please separate independent questions or remove non-SSBT topics before submitting.",
                    MIXED_INTENT_PROMPTS);
            case IN_SCOPE -> handleInScope(request);
        };
    }

    private AdvisoryGuidanceResult handleInScope(AdvisoryGuidanceRequest request) {
        // CR01-11 owner review: the insight pipeline hook is wired but must
        // NOT record insights from user queries — financial insights are
        // detected only from authoritative F1/F2 evidence (spec §4.1: Java
        // validates data and evaluates triggers; a user query is not trigger
        // evidence). Recording an SPENDING_BEHAVIOUR_INSIGHT per in-scope
        // query would invent a financial insight. Evidence-based triggering
        // (wiring the orchestrator to the assessment/monitoring evidence
        // path) remains outstanding — see the CR-01 final report.
        String normalizedQuery = request.query().trim();
        GuidanceTurn[] history = sessionManager.snapshotBoundedHistory(request.sessionId());
        String prompt = promptBuilder.buildPrompt(
                normalizedQuery,
                history,
                request.educationLevelConsent(),
                request.educationLevel(),
                request.assessmentContext());

        String reply;
        try {
            // Single external transport seam; D-C finish_reason check is deferred for v1 (known limitation).
            reply = aiTransport.ask(prompt);
        } catch (AILoggingException loggingFailure) {
            // D-B: strictly separates ai_log.txt write failures from transport failures without string matching.
            return AdvisoryGuidanceResult.fallbackLoggingFailed(
                    "The AI reply could not be logged to ai_log.txt, so it cannot be displayed.");
        } catch (AIServiceException serviceFailure) {
            return AdvisoryGuidanceResult.fallbackAiUnavailable(
                    "The AI advisor service is temporarily unavailable; core budget and assessment features remain usable.");
        }

        if (reply == null || reply.isBlank()) {
            return AdvisoryGuidanceResult.fallbackAiUnavailable(
                    "The AI advisor returned an empty reply; core financial operations remain unaffected.");
        }

        // Linearization/commit boundary before transcript persistence (monitor never held across file I/O):
        // rejects explicitly ended or replaced sessions before writing history, while permitting graceful
        // completion for the single session interrupted by application shutdown.
        AdvisorySessionManager.CompletionReservation completionReservation =
                sessionManager.beginExchangeCompletion(request.sessionId());

        try {
            historyStore.appendExchange(request.sessionId(), normalizedQuery, reply);
        } catch (IOException | PersistenceFormatException persistenceFailure) {
            return AdvisoryGuidanceResult.fallbackLoggingFailed(
                    "The AI reply could not be saved to Feature 3 conversation history.");
        }

        sessionManager.completeExchange(completionReservation, normalizedQuery, reply);
        return AdvisoryGuidanceResult.answered(reply, new String[0]);
    }
}
