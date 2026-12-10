package com.errorocc8.smartstudentbudgettracker.advisor.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryGuidanceRequest;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryGuidanceResult;
import com.errorocc8.smartstudentbudgettracker.advisor.application.GuidanceOutcome;
import com.errorocc8.smartstudentbudgettracker.advisor.exception.AdvisoryValidationException;
import com.errorocc8.smartstudentbudgettracker.advisor.exception.RejectedRequestLoggingException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec;
import com.errorocc8.smartstudentbudgettracker.service.AIHelper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * End-to-end integration tests for {@link AdvisoryGuidanceService},
 * {@link RequestScopeClassifier}, {@link RejectedRequestLogger},
 * {@link AdvisorySessionManager}, {@link ConversationHistoryStore},
 * {@link AIHelper}, and {@code AILoggingException}.
 */
class Wp0903AdvisoryGuidanceIntegrationTest {

    @TempDir
    Path tempDir;

    private HttpServer server;
    private String endpoint;
    private Path configPath;
    private Path aiLogPath;
    private Path rejectedLogPath;
    private Path historyPath;
    private AtomicInteger aiCalls;
    private AtomicReference<String> lastPromptBody;

    @BeforeEach
    void setUp() throws IOException {
        configPath = tempDir.resolve("config.txt");
        aiLogPath = tempDir.resolve("ai_log.txt");
        rejectedLogPath = tempDir.resolve("f3_rejected_requests.txt");
        historyPath = tempDir.resolve("f3_conversation_history.txt");
        Files.writeString(configPath, "ILMU_API_KEY=test-key\n", StandardCharsets.UTF_8);

        aiCalls = new AtomicInteger(0);
        lastPromptBody = new AtomicReference<>();

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            aiCalls.incrementAndGet();
            lastPromptBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            send(exchange, 200,
                    "{\"choices\":[{\"message\":{\"content\":\"Review your food spending against your target budget.\"}}]}");
        });
        server.start();
        endpoint = "http://127.0.0.1:" + server.getAddress().getPort() + "/v1/chat/completions";
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void orchestratesEndToEndSessionIsolationConsentGatingAndSeparateLogs() throws Exception {
        AdvisoryGuidanceService service = createService(aiLogPath);
        String sessionId = service.startGuidanceSession();

        // Consent false ignores educationLevel.
        AdvisoryGuidanceResult first = service.requestGuidance(new AdvisoryGuidanceRequest(
                sessionId,
                "Why is my Budget Utilisation Ratio above 100% this month?",
                false,
                "Undergraduate Year 1",
                null));
        assertEquals(GuidanceOutcome.ANSWERED, first.outcome());
        assertTrue(first.message().contains("food spending"));
        assertFalse(lastPromptBody.get().contains("Undergraduate Year 1"));
        assertEquals(1, aiCalls.get());

        // Second turn carries active-session context and consented educationLevel.
        AdvisoryGuidanceResult second = service.requestGuidance(new AdvisoryGuidanceRequest(
                sessionId,
                "What steps can help reduce my spending next month?",
                true,
                "Undergraduate Year 1",
                null));
        assertEquals(GuidanceOutcome.ANSWERED, second.outcome());
        assertTrue(lastPromptBody.get().contains("Undergraduate Year 1"));
        assertTrue(lastPromptBody.get().contains("Why is my Budget Utilisation Ratio above 100% this month?"));
        assertEquals(2, aiCalls.get());

        // Starting a new session closes old session and isolates prompt history.
        String session2 = service.startGuidanceSession();
        assertThrows(AdvisoryValidationException.class, () -> service.requestGuidance(
                new AdvisoryGuidanceRequest(sessionId, "Explain my ESC score.", false, null, null)));

        AdvisoryGuidanceResult third = service.requestGuidance(new AdvisoryGuidanceRequest(
                session2, "Explain how Emergency Savings Coverage works.", false, null, null));
        assertEquals(GuidanceOutcome.ANSWERED, third.outcome());
        assertFalse(lastPromptBody.get().contains("Budget Utilisation Ratio"));

        // Verify ai_log.txt kept reply-only while F3 history kept query+reply.
        String aiLog = Files.readString(aiLogPath, StandardCharsets.UTF_8);
        assertTrue(aiLog.contains("Review your food spending"));
        assertFalse(aiLog.contains("Budget Utilisation Ratio above 100%"));
        String[] historyLines = TxtRecordCodec.readLines(historyPath);
        assertEquals(4, historyLines.length);
        assertFalse(Files.exists(rejectedLogPath));
    }

    @Test
    void rejectedAndClarifiedRequestsNeverReachAiHelperAndFailClosedOnAuditFailure() throws Exception {
        AdvisoryGuidanceService service = createService(aiLogPath);
        String sessionId = service.startGuidanceSession();

        // Ambiguous & mixed-intent clarification -> zero audit log, zero AI calls.
        AdvisoryGuidanceResult ambiguous = service.requestGuidance(
                new AdvisoryGuidanceRequest(sessionId, "How am I doing?", false, null, null));
        assertEquals(GuidanceOutcome.CLARIFICATION_REQUIRED, ambiguous.outcome());
        assertEquals(0, aiCalls.get());
        assertFalse(Files.exists(rejectedLogPath));

        // Mixed safe + prohibited (PROP-PROHIB) -> whole-request rejection, 4-column log, zero AI calls.
        AdvisoryGuidanceResult mixedProhib = service.requestGuidance(new AdvisoryGuidanceRequest(
                sessionId,
                "Explain my Emergency Savings Coverage and tell me which unit trust to buy.",
                false, null, null));
        assertEquals(GuidanceOutcome.REJECTED_OUT_OF_SCOPE, mixedProhib.outcome());
        assertEquals("PROHIBITED_REGULATED_ADVICE", mixedProhib.rejectionReasonCode());
        assertEquals(0, aiCalls.get());
        assertEquals(2, TxtRecordCodec.readLines(rejectedLogPath).length);

        // Fail-closed audit logging failure -> throws RejectedRequestLoggingException; AIHelper unreachable.
        Path brokenRejectedPath = tempDir.resolve("occupied_dir.txt");
        Files.createDirectory(brokenRejectedPath);
        AdvisoryGuidanceService failClosedService = new AdvisoryGuidanceService(
                new RequestScopeClassifier(),
                new RejectedRequestLogger(brokenRejectedPath),
                new AdvisorySessionManager(),
                new AdvisoryPromptBuilder(),
                new AIHelperTransportAdapter(createHelperForConfig(configPath, aiLogPath)),
                new ConversationHistoryStore(historyPath));
        String failSession = failClosedService.startGuidanceSession();

        assertThrows(RejectedRequestLoggingException.class, () -> failClosedService.requestGuidance(
                new AdvisoryGuidanceRequest(failSession, "Give me a nasi lemak recipe.", false, null, null)));
        assertEquals(0, aiCalls.get());
    }

    @Test
    void mapsAiLoggingExceptionSeparatelyFromTransportFailuresWithoutStringMatching() throws Exception {
        Path blockingFile = tempDir.resolve("not_a_dir");
        Files.writeString(blockingFile, "occupied", StandardCharsets.UTF_8);
        AdvisoryGuidanceService loggingFailService = createService(blockingFile.resolve("ai_log.txt"));
        String s1 = loggingFailService.startGuidanceSession();

        AdvisoryGuidanceResult logFailResult = loggingFailService.requestGuidance(new AdvisoryGuidanceRequest(
                s1, "Why is my BUR above 100%?", false, null, null));
        assertEquals(GuidanceOutcome.FALLBACK_LOGGING_FAILED, logFailResult.outcome());

        AdvisoryGuidanceService missingConfigService = new AdvisoryGuidanceService(
                new RequestScopeClassifier(),
                new RejectedRequestLogger(rejectedLogPath),
                new AdvisorySessionManager(),
                new AdvisoryPromptBuilder(),
                new AIHelperTransportAdapter(createHelperForConfig(tempDir.resolve("absent_config.txt"), aiLogPath)),
                new ConversationHistoryStore(historyPath));
        String s2 = missingConfigService.startGuidanceSession();

        AdvisoryGuidanceResult unavailableResult = missingConfigService.requestGuidance(new AdvisoryGuidanceRequest(
                s2, "Why is my BUR above 100%?", false, null, null));
        assertEquals(GuidanceOutcome.FALLBACK_AI_UNAVAILABLE, unavailableResult.outcome());
    }

    @Test
    void productionAiSourcesUseZeroJavaCollectionsFramework() throws IOException {
        Path aiDir = Path.of("src", "main", "java", "com", "errorocc8",
                "smartstudentbudgettracker", "advisor", "ai");
        try (var files = Files.list(aiDir)) {
            for (Path javaFile : files.toArray(Path[]::new)) {
                String source = Files.readString(javaFile, StandardCharsets.UTF_8);
                assertFalse(source.contains("java.util.List"), javaFile + " must not use java.util.List");
                assertFalse(source.contains("java.util.ArrayList"), javaFile + " must not use ArrayList");
                assertFalse(source.contains("java.util.Map"), javaFile + " must not use java.util.Map");
                assertFalse(source.contains("java.util.HashMap"), javaFile + " must not use HashMap");
                assertFalse(source.contains("java.util.Set"), javaFile + " must not use java.util.Set");
                assertFalse(source.contains("java.util.Collections"), javaFile + " must not use Collections");
            }
        }
    }

    private AdvisoryGuidanceService createService(Path targetAiLogPath) throws Exception {
        return new AdvisoryGuidanceService(
                new RequestScopeClassifier(),
                new RejectedRequestLogger(rejectedLogPath),
                new AdvisorySessionManager(),
                new AdvisoryPromptBuilder(),
                new AIHelperTransportAdapter(createHelperForConfig(configPath, targetAiLogPath)),
                new ConversationHistoryStore(historyPath));
    }

    private AIHelper createHelperForConfig(Path cfgPath, Path targetAiLogPath) throws Exception {
        Constructor<AIHelper> ctor = AIHelper.class.getDeclaredConstructor(
                String.class, String.class, Path.class, Path.class, int.class, int.class);
        ctor.setAccessible(true);
        return ctor.newInstance(endpoint, "ilmu-glm-5.3", cfgPath, targetAiLogPath, 2_000, 2_000);
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var out = exchange.getResponseBody()) {
            out.write(bytes);
        }
    }
}
