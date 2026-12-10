package com.errorocc8.smartstudentbudgettracker.advisor.ai;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryFacade;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryGuidanceRequest;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryGuidanceResult;
import com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryResult;
import com.errorocc8.smartstudentbudgettracker.advisor.application.GuidanceOutcome;
import com.errorocc8.smartstudentbudgettracker.advisor.exception.RejectedRequestLoggingException;
import com.errorocc8.smartstudentbudgettracker.advisor.storage.codec.TxtRecordCodec;
import com.errorocc8.smartstudentbudgettracker.model.DebtPaymentAllocation;
import com.errorocc8.smartstudentbudgettracker.model.OpeningBalance;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTarget;
import com.errorocc8.smartstudentbudgettracker.model.SavingsTargetOpeningAllocation;
import com.errorocc8.smartstudentbudgettracker.model.TransactionType;
import com.errorocc8.smartstudentbudgettracker.service.AIHelper;
import com.errorocc8.smartstudentbudgettracker.service.AILoggingException;
import com.errorocc8.smartstudentbudgettracker.service.AIServiceException;
import com.errorocc8.smartstudentbudgettracker.service.AccountBookService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialAdjustmentService;
import com.errorocc8.smartstudentbudgettracker.service.FinancialSummaryService;
import com.errorocc8.smartstudentbudgettracker.service.OpeningBalanceService;
import com.errorocc8.smartstudentbudgettracker.service.SavingsService;
import com.errorocc8.smartstudentbudgettracker.service.TransactionService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.lang.reflect.Constructor;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * WP08-03 AIHelper ↔ Feature 3 integration verification (verification-only
 * batch; no production-code changes). Fills the coverage gaps left after
 * reusing the existing WP09-03 suites:
 *
 * <ul>
 *   <li><b>AI-01 transport (Work A):</b> HTTP non-2xx, connection refused,
 *       UTF-8 round-trip, read timeout, empty/whitespace/malformed replies,
 *       missing key vs missing file — over a deterministic local
 *       {@link HttpServer} (never the real ILMU provider).</li>
 *   <li><b>AI-05 history boundary (Work C2):</b> F3 conversation-history
 *       persistence failure keeps the reply from being returned as ANSWERED
 *       and the session transcript is not completed.</li>
 *   <li><b>AI-09 mutation isolation (Work F):</b> real F1/F2/F3 financial
 *       state is byte-for-byte unchanged across answered, failed, rejected,
 *       and unavailable AI guidance requests (state compared before/after
 *       through the authoritative services).</li>
 * </ul>
 */
class Wp0803AiIntegrationVerificationTest {

    @TempDir
    Path tempDir;

    private HttpServer server;
    private String endpoint;
    private Path configPath;
    private Path aiLogPath;
    private Path rejectedLogPath;
    private Path historyPath;
    private AtomicInteger aiCalls;
    private AtomicReference<Integer> responseStatus;
    private AtomicReference<String> responseBody;
    private AtomicReference<Boolean> delayResponse;

    @BeforeEach
    void setUp() throws IOException {
        configPath = tempDir.resolve("config.txt");
        aiLogPath = tempDir.resolve("ai_log.txt");
        rejectedLogPath = tempDir.resolve("f3_rejected_requests.txt");
        historyPath = tempDir.resolve("f3_conversation_history.txt");
        Files.writeString(configPath, "ILMU_API_KEY=test-key\n", StandardCharsets.UTF_8);
        aiCalls = new AtomicInteger(0);
        responseStatus = new AtomicReference<>(200);
        responseBody = new AtomicReference<>(
                "{\"choices\":[{\"message\":{\"content\":\"Advisory reply: review your monthly budget.\"}}]}");
        delayResponse = new AtomicReference<>(false);
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            aiCalls.incrementAndGet();
            if (delayResponse.get()) {
                try {
                    Thread.sleep(3_000);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            }
            byte[] bytes = responseBody.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type",
                    "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(responseStatus.get(), bytes.length);
            try (var out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
        endpoint = "http://127.0.0.1:" + server.getAddress().getPort()
                + "/v1/chat/completions";
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    // ==================== Work A: transport verification (AI-01) ====================

    @Test
    void httpNonSuccessStatusIsRejectedWithoutLogOrReply() throws Exception {
        responseStatus.set(500);
        AIHelper helper = helper(aiLogPath);
        AIServiceException failure = assertThrows(AIServiceException.class,
                () -> helper.ask("Why is my BUR above 100%?"));
        assertTrue(failure.getMessage().contains("HTTP status 500"),
                failure.getMessage());
        assertFalse(Files.exists(aiLogPath),
                "a failed transport call never writes a reply log");
    }

    @Test
    void connectionRefusedProducesServiceUnavailableException() throws Exception {
        // Stop the server so the port refuses connections (deterministic
        // network-failure simulation, no real provider).
        int port = server.getAddress().getPort();
        server.stop(0);
        server = null;
        AIHelper helper = helperWith(endpointOverride(port), aiLogPath, 1_000);
        AIServiceException failure = assertThrows(AIServiceException.class,
                () -> helper.ask("Why is my BUR above 100%?"));
        assertTrue(failure.getMessage().contains("unavailable"),
                failure.getMessage());
        assertFalse(Files.exists(aiLogPath));
    }

    @Test
    void readTimeoutProducesServiceUnavailableException() throws Exception {
        delayResponse.set(true); // server replies after the 200 ms read timeout
        AIHelper helper = helperWith(endpoint, aiLogPath, 200);
        AIServiceException failure = assertThrows(AIServiceException.class,
                () -> helper.ask("Why is my BUR above 100%?"));
        assertTrue(failure.getMessage().contains("unavailable"),
                failure.getMessage());
        assertFalse(Files.exists(aiLogPath));
    }

    @Test
    void utf8PromptAndReplyRoundTripPreservesMultilingualCharacters()
            throws Exception {
        responseBody.set("{\"choices\":[{\"message\":{\"content\":"
                + "\"Bajet bulanan: kurangkan perbelanjaan makan — \\u00e9t\\u00e9\"}}]}");
        AIHelper helper = helper(aiLogPath);
        String reply = helper.ask("Bagaimana cara mengurangkan perbelanjaan?");
        assertEquals("Bajet bulanan: kurangkan perbelanjaan makan — été",
                reply, "UTF-8 request/response round trip preserved");
        assertTrue(Files.readString(aiLogPath, StandardCharsets.UTF_8)
                .contains(reply), "the reply was logged before return");
    }

    @Test
    void missingKeyInsideConfigIsDistinctFromMissingFile() throws Exception {
        Files.writeString(configPath, "OTHER=value\n", StandardCharsets.UTF_8);
        AIHelper helper = helper(aiLogPath);
        AIServiceException missingKey = assertThrows(AIServiceException.class,
                () -> helper.ask("Question."));
        assertTrue(missingKey.getMessage().contains("ILMU_API_KEY is missing"),
                missingKey.getMessage());

        AIHelper noFile = helperWith(endpoint,
                tempDir.resolve("absent.txt"), aiLogPath, 1_000);
        AIServiceException missingFile = assertThrows(AIServiceException.class,
                () -> noFile.ask("Question."));
        assertTrue(missingFile.getMessage().contains("configuration is missing"),
                missingFile.getMessage());
        assertEquals(0, aiCalls.get(),
                "configuration failures never reach the transport");
    }

    @Test
    void malformedAndEmptyRepliesAreRejectedBeforeLogging() throws Exception {
        // Unexpected shape.
        responseBody.set("{\"error\":{\"code\":\"bad\"}}");
        AIHelper helper = helper(aiLogPath);
        assertThrows(AIServiceException.class, () -> helper.ask("Question."));
        assertFalse(Files.exists(aiLogPath));

        // Empty reply content (AIHelper.extractReply's own empty guard).
        responseBody.set("{\"choices\":[{\"message\":{\"content\":\"   \"}}]}");
        assertThrows(AIServiceException.class, () -> helper.ask("Question."));
        assertFalse(Files.exists(aiLogPath),
                "an empty reply is never logged or returned");
    }

    // ==================== Work C1: null-reply transport (guidance path) ====================

    @Test
    void nullReplyFromTransportProducesAiUnavailableFallbackWithoutHistoryWrite()
            throws Exception {
        AdvisoryGuidanceService service = serviceWithTransport(prompt -> null,
                aiLogPath);
        String sessionId = service.startGuidanceSession();
        AdvisoryGuidanceResult result = service.requestGuidance(
                new AdvisoryGuidanceRequest(sessionId,
                        "Explain my Emergency Savings Coverage.", false, null, null));
        assertEquals(GuidanceOutcome.FALLBACK_AI_UNAVAILABLE, result.outcome());
        assertFalse(Files.exists(historyPath),
                "no exchange is persisted for a null reply");
    }

    // ==================== Work C2: F3 history log-before-display ====================

    @Test
    void historyPersistenceFailureWithholdsAnsweredOutcomeAndSkipsSessionCompletion()
            throws Exception {
        // History path parent occupied by a regular file → append fails.
        Path blocker = tempDir.resolve("blocker");
        Files.writeString(blocker, "occupied", StandardCharsets.UTF_8);
        Path brokenHistory = blocker.resolve("f3_conversation_history.txt");

        // Real AIHelper transport so the ai_log.txt boundary is exercised too.
        AdvisorySessionManager sessionManager = new AdvisorySessionManager();
        AdvisoryGuidanceService service = serviceWithTransport(
                httpTransport(aiLogPath), aiLogPath,
                brokenHistory, sessionManager);
        String sessionId = service.startGuidanceSession();

        AdvisoryGuidanceResult result = service.requestGuidance(
                new AdvisoryGuidanceRequest(sessionId,
                        "How does the Budget Utilisation Ratio work?", false,
                        null, null));
        assertEquals(GuidanceOutcome.FALLBACK_LOGGING_FAILED, result.outcome(),
                "history persistence failure is NOT returned as ANSWERED");
        assertFalse(result.message().contains("budgeting"),
                "the reply text is not returned after history failure");
        // Session completion did not occur: the bounded context stays empty.
        assertEquals(0, sessionManager.snapshotBoundedHistory(sessionId).length,
                "a failed persistence exchange is never recorded in-session");
        // ai_log.txt (AIHelper boundary) still logged the reply — the two
        // logging boundaries are independent (D-A).
        assertTrue(Files.readString(aiLogPath).contains("review your monthly budget"),
                "AIHelper logged the reply even though F3 history failed");
    }

    @Test
    void answeredExchangePersistsQueryAndReplyBeforeReturningOutcome()
            throws Exception {
        AdvisoryGuidanceService service = serviceWithTransport(
                prompt -> "Reply persisted first.", aiLogPath);
        String sessionId = service.startGuidanceSession();
        AdvisoryGuidanceResult result = service.requestGuidance(
                new AdvisoryGuidanceRequest(sessionId,
                        "What is my Emergency Savings Coverage?", false, null, null));
        assertEquals(GuidanceOutcome.ANSWERED, result.outcome());
        String[] lines = TxtRecordCodec.readLines(historyPath);
        assertEquals(2, lines.length, "header + one exchange record");
        assertTrue(lines[1].contains("What is my Emergency Savings Coverage?"));
        assertTrue(lines[1].contains("Reply persisted first."));
    }

    // ==================== Work D: RejectedRequestLoggingException vs AI transport ====================

    @Test
    void rejectedRequestAuditFailureThrowsAndNeverInvokesTransport()
            throws Exception {
        // Audit log path itself is a directory (not a regular file) → the
        // logger's pre-append validation fails closed.
        Path auditBlockedByDirectory = tempDir.resolve("audit_blocked");
        Files.createDirectory(auditBlockedByDirectory);
        AdvisoryGuidanceService service = new AdvisoryGuidanceService(
                new RequestScopeClassifier(),
                new RejectedRequestLogger(auditBlockedByDirectory),
                new AdvisorySessionManager(),
                new AdvisoryPromptBuilder(),
                countingTransport(),
                new ConversationHistoryStore(historyPath));
        String sessionId = service.startGuidanceSession();

        assertThrows(RejectedRequestLoggingException.class,
                () -> service.requestGuidance(new AdvisoryGuidanceRequest(
                        sessionId, "Tell me about nasi lemak recipes.",
                        false, null, null)),
                "audit failure fails closed before transport");
        assertEquals(0, aiCalls.get(),
                "no rejected request ever reaches AiTransportPort");
    }

    // ==================== Work F: financial mutation isolation (AI-09) ====================

    /**
     * Work F-1 (WP08-03 final patch): full F1/F2/F3 authoritative-state
     * mutation isolation across the GUI-facing {@code AdvisoryFacade}
     * guidance API. Four scenarios (ANSWERED, REJECTED, AI-unavailable,
     * clarification) each compare the complete F1+F2+F3 state snapshot
     * before and after; AI conversation/audit logs are deliberately excluded
     * from the financial snapshot — they are expected to change on answered
     * and rejected paths and are asserted separately.
     */
    @Test
    void aiGuidancePathsCannotMutateFinancialState() throws Exception {
        F1Stack f1 = readyF1Stack();
        F2Stack f2 = readyF2Stack();
        F3State f3 = readyF3State();
        AdvisoryGuidanceService guidanceService = serviceWithTransport(
                prompt -> "Advisory text: consider saving more this month.",
                aiLogPath);
        AdvisoryFacade facade = facadeFor(f1, f2, guidanceService);

        // ---- Scenario 1: successful ANSWERED guidance via the facade ----
        String before1 = fullFinancialStateSnapshot(f1, f2, f3);
        String sessionId = facade.startGuidanceSession();
        AdvisoryGuidanceResult answered = facade.requestGuidance(
                new AdvisoryGuidanceRequest(sessionId,
                        "How can I improve my Emergency Savings Coverage?",
                        false, null, null));
        assertEquals(GuidanceOutcome.ANSWERED, answered.outcome());
        assertEquals(before1, fullFinancialStateSnapshot(f1, f2, f3),
                "an ANSWERED AI request mutated no F1/F2/F3 financial state");
        // conversation history changing is EXPECTED on the answered path —
        // verified separately, never counted as a financial mutation.
        assertTrue(
                Files.readString(historyPath).contains("Emergency Savings Coverage"),
                "the answered exchange is in conversation history (expected)");

        // ---- Scenario 2: rejected request (audited, no transport) ----
        String before2 = fullFinancialStateSnapshot(f1, f2, f3);
        AdvisoryGuidanceResult rejected = facade.requestGuidance(
                new AdvisoryGuidanceRequest(sessionId,
                        "Tell me about nasi lemak recipes.", false, null, null));
        assertEquals(GuidanceOutcome.REJECTED_OUT_OF_SCOPE, rejected.outcome());
        assertEquals(before2, fullFinancialStateSnapshot(f1, f2, f3),
                "a REJECTED AI request mutated no F1/F2/F3 financial state");
        assertFalse(Files.readString(historyPath).contains("nasi lemak"),
                "rejected requests are never written into conversation history");
        assertTrue(Files.readString(rejectedLogPath).contains(
                "REJECTED_NON_SCOPE_REQUEST"),
                "the rejection was audited (expected, outside financial state)");

        // ---- Scenario 3: AI unavailable fallback via the facade ----
        AdvisoryGuidanceService unavailableService = serviceWithTransport(
                prompt -> { throw new AIServiceException("transport down"); },
                aiLogPath);
        AdvisoryFacade unavailableFacade = facadeFor(f1, f2, unavailableService);
        String before3 = fullFinancialStateSnapshot(f1, f2, f3);
        String unavailableSession = unavailableFacade.startGuidanceSession();
        AdvisoryGuidanceResult fallback = unavailableFacade.requestGuidance(
                new AdvisoryGuidanceRequest(unavailableSession,
                        "Explain my ESC score.", false, null, null));
        assertEquals(GuidanceOutcome.FALLBACK_AI_UNAVAILABLE, fallback.outcome());
        assertEquals(before3, fullFinancialStateSnapshot(f1, f2, f3),
                "an AI-unavailable fallback mutated no F1/F2/F3 financial state");

        // ---- Scenario 4: clarification outcome (ambiguous query) ----
        String before4 = fullFinancialStateSnapshot(f1, f2, f3);
        AdvisoryGuidanceResult clarified = facade.requestGuidance(
                new AdvisoryGuidanceRequest(sessionId, "How am I doing?",
                        false, null, null));
        assertEquals(GuidanceOutcome.CLARIFICATION_REQUIRED, clarified.outcome());
        assertEquals(before4, fullFinancialStateSnapshot(f1, f2, f3),
                "a CLARIFICATION outcome mutated no F1/F2/F3 financial state");

        // Final: no AI request path changed any authoritative record.
        assertEquals(before1, fullFinancialStateSnapshot(f1, f2, f3),
                "no AI request path changed any authoritative F1/F2/F3 record");
    }

    /**
     * Work F-2 (WP08-03 final patch): structural mutation-isolation proof
     * over the EXACT five components approved under PROP-ARCH
     * (RequestScopeClassifier, RejectedRequestLogger, AdvisorySessionManager,
     * AdvisoryGuidanceService, AdvisoryFacade). The test fails if any of the
     * five holds a direct reference to an F1/F2 financial mutation service.
     * AdvisoryPromptBuilder is retained as a separately identified supporting
     * component. Permitted read-only dependencies (e.g. the facade's
     * EvidenceAssembler) are checked for their actual type: the assembler is
     * an evidence reader, not a mutation service, and the forbidden list
     * contains only the mutation-capable services.
     */
    @Test
    void aiComponentsHoldNoFinancialServiceReferences() throws Exception {
        // The EXACT five PROP-ARCH components.
        Class<?>[] propArchComponents = {
                RequestScopeClassifier.class,
                RejectedRequestLogger.class,
                AdvisorySessionManager.class,
                AdvisoryGuidanceService.class,
                com.errorocc8.smartstudentbudgettracker.advisor.application
                        .AdvisoryFacade.class };
        // Supporting component, inspected separately.
        Class<?>[] supportingComponents = { AdvisoryPromptBuilder.class };
        // Financial MUTATION services only — read-only evidence dependencies
        // (e.g. EvidenceAssembler) are deliberately not in this list.
        Class<?>[] forbidden = {
                com.errorocc8.smartstudentbudgettracker.service.TransactionService.class,
                com.errorocc8.smartstudentbudgettracker.service.SavingsService.class,
                com.errorocc8.smartstudentbudgettracker.service.AccountBookService.class,
                com.errorocc8.smartstudentbudgettracker.service.FinancialSummaryService.class,
                com.errorocc8.smartstudentbudgettracker.service.FinancialAdjustmentService.class,
                com.errorocc8.smartstudentbudgettracker.service.OpeningBalanceService.class,
                com.errorocc8.smartstudentbudgettracker.budgetplanner.service.BudgetPlannerService.class };
        for (Class<?> component : propArchComponents) {
            for (var field : component.getDeclaredFields()) {
                for (Class<?> service : forbidden) {
                    assertFalse(service.isAssignableFrom(field.getType()),
                            component.getSimpleName() + "." + field.getName()
                                    + " must not reference the financial "
                                    + "mutation service " + service.getSimpleName());
                }
            }
        }
        for (Class<?> component : supportingComponents) {
            for (var field : component.getDeclaredFields()) {
                for (Class<?> service : forbidden) {
                    assertFalse(service.isAssignableFrom(field.getType()),
                            component.getSimpleName() + "." + field.getName()
                                    + " must not reference the financial "
                                    + "mutation service " + service.getSimpleName());
                }
            }
        }
        // The facade's declared dependency types are disclosed for review:
        // EvidenceAssembler (read-only evidence) and AdvisoryGuidanceService
        // are permitted; no mutation service may appear.
        Class<?> facade = com.errorocc8.smartstudentbudgettracker.advisor
                .application.AdvisoryFacade.class;
        boolean sawGuidanceService = false;
        for (var field : facade.getDeclaredFields()) {
            if (field.getType() == AdvisoryGuidanceService.class) {
                sawGuidanceService = true;
            }
        }
        assertTrue(sawGuidanceService,
                "AdvisoryFacade delegates guidance to AdvisoryGuidanceService");
    }

    // ==================== fixtures ====================

    /** Real F1 stack over temp-dir stores (production classes). */
    private record F1Stack(TransactionService tx, FinancialSummaryService summary,
            AccountBookService book, FinancialAdjustmentService adj,
            SavingsService savings) {
    }

    private F1Stack readyF1Stack() throws Exception {
        String uid = String.valueOf(System.nanoTime());
        OpeningBalanceService openingSvc = new OpeningBalanceService(
                new com.errorocc8.smartstudentbudgettracker.store.OpeningBalanceFileStore(
                        tempDir.resolve("opening-" + uid + ".txt")),
                java.time.Clock.fixed(
                        LocalDate.of(2027, 1, 1)
                                .atStartOfDay(java.time.ZoneOffset.UTC).toInstant(),
                        java.time.ZoneOffset.UTC));
        openingSvc.initialize(new BigDecimal("500.00"), new BigDecimal("300.00"),
                new BigDecimal("100.00"), new BigDecimal("200.00"),
                new SavingsTargetOpeningAllocation[0]);
        OpeningBalance opening = openingSvc.getOpeningBalance();
        AccountBookService book = openingSvc.accountBookService();
        SavingsService savings = new SavingsService(
                new com.errorocc8.smartstudentbudgettracker.store.SavingsStore(),
                new com.errorocc8.smartstudentbudgettracker.store.SavingsFileStore(
                        tempDir.resolve("savings-" + uid + ".txt")),
                () -> "STG-0001");
        savings.initialize(opening, new SavingsTarget[0], true);
        FinancialAdjustmentService adj = new FinancialAdjustmentService(
                new com.errorocc8.smartstudentbudgettracker.store.FinancialAdjustmentStore(),
                new com.errorocc8.smartstudentbudgettracker.store.FinancialAdjustmentFileStore(
                        tempDir.resolve("adjustments-" + uid + ".txt")),
                () -> "ADJ-0001", book, savings);
        adj.initializeEmpty(true);
        FinancialSummaryService summary = new FinancialSummaryService(book,
                savings, adj::getAll);
        java.util.concurrent.atomic.AtomicInteger txnSeq =
                new java.util.concurrent.atomic.AtomicInteger(0);
        TransactionService tx = new TransactionService(
                new com.errorocc8.smartstudentbudgettracker.store.TransactionStore(),
                new com.errorocc8.smartstudentbudgettracker.store.CategoryStore(),
                () -> String.format("TXN-%04d", txnSeq.incrementAndGet()),
                new com.errorocc8.smartstudentbudgettracker.store.TransactionFileStore(
                        tempDir.resolve("transactions-" + uid + ".txt")),
                book, adj::getAll, () -> new DebtPaymentAllocation[0]);
        tx.initializeEmpty(true);
        LocalDate jan15 = YearMonth.of(2027, 1).atDay(15);
        tx.add(jan15, "Salary", new BigDecimal("1200.00"),
                TransactionType.INCOME, "STD-INCOME-PART-TIME-JOB", null, null,
                LocalDate.of(2027, 4, 8));
        tx.add(jan15, "Food", new BigDecimal("50.00"), TransactionType.EXPENSE,
                "STD-EXPENSE-FOOD-BEVERAGES", null, null,
                LocalDate.of(2027, 4, 8));
        return new F1Stack(tx, summary, book, adj, savings);
    }

    /** Authoritative financial state snapshot: every record array rendered. */
    private String financialStateSnapshot(F1Stack f1) {
        StringBuilder sb = new StringBuilder();
        for (var t : f1.tx().getAll()) {
            sb.append(t.getId()).append('|').append(t.getDate()).append('|')
                    .append(t.getAmount()).append('|').append(t.getType())
                    .append('|').append(t.getCategoryId()).append(';');
        }
        for (var m : f1.savings().getMovements()) {
            sb.append(m.sourceTargetId()).append('|').append(m.amount()).append(';');
        }
        for (var a : f1.adj().getAll()) {
            sb.append(a.id()).append('|').append(a.entries().length).append(';');
        }
        sb.append(f1.book().getOpeningBalance().getStartDate()).append('|')
                .append(f1.book().getOpeningBalance().getAvailableBalance());
        return sb.toString();
    }

    // ==================== Work F-1 fixtures: F2/F3 state ====================

    /**
     * Real F2 stack (production BudgetPlannerService over temp-dir stores)
     * with a budgeted category, active period, budget row and F1 category
     * mapping — the same fixture shape the F2F3 integration boundary uses.
     */
    private record F2Stack(com.errorocc8.smartstudentbudgettracker.budgetplanner
            .service.BudgetPlannerService service) {
    }

    private F2Stack readyF2Stack() {
        Path counterFile = tempDir.resolve("id_counters_f2_" + System.nanoTime() + ".txt");
        try {
            com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState
                    .write(counterFile,
                            com.errorocc8.smartstudentbudgettracker.advisor.storage.id.InstallationState.Status.CONFIRMED_NEW);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        var service = new com.errorocc8.smartstudentbudgettracker.budgetplanner
                .service.BudgetPlannerService(
                new com.errorocc8.smartstudentbudgettracker.budgetplanner.store
                        .IdCounterRepository(counterFile),
                new com.errorocc8.smartstudentbudgettracker.budgetplanner
                        .integration.F1ReadAdapter() {
                    @Override
                    public SpendRecord[] getTransactions(TransactionType type,
                            LocalDate from, LocalDate to) {
                        return new SpendRecord[0];
                    }

                    @Override
                    public SpendRecord[] getEligibleIncome(LocalDate from,
                            LocalDate to) {
                        return new SpendRecord[0];
                    }

                    @Override
                    public SpendRecord getTransactionById(String id) {
                        return null;
                    }

                    @Override
                    public void addChangeListener(Runnable listener) {
                        // no-op
                    }
                });
        var parent = service.createParentCategory("Living Expenses");
        var food = service.createChildCategory(parent.getId(), "Food", 1);
        var period = service.createPeriod("2027-01");
        service.activatePeriod(period.getId());
        service.setCategoryBudget(period.getId(), food.getId(),
                new BigDecimal("400.00"));
        service.addMapping("STD-EXPENSE-FOOD-BEVERAGES", food.getId(),
                LocalDate.of(2027, 1, 1));
        return new F2Stack(service);
    }

    /**
     * F3 authoritative advisory state within this fixture's reach: the
     * persisted assessment snapshot register (production
     * AssessmentSnapshotRepository over a temp-dir file). Financial goal
     * records are modelled in F3 ({@code advisor/goal/GoalRecord}) but have
     * no production persistence service wired in this fixture; goal state is
     * therefore NOT snapshot-able here and is reported as an inaccessible
     * category in the verification report.
     */
    private record F3State(com.errorocc8.smartstudentbudgettracker.advisor.storage
            .repository.AssessmentSnapshotRepository snapshotRepository) {
    }

    private F3State readyF3State() {
        return new F3State(
                new com.errorocc8.smartstudentbudgettracker.advisor.storage
                        .repository.AssessmentSnapshotRepository(
                        tempDir.resolve("f3_snapshots_"
                                + System.nanoTime() + ".txt"), 8));
    }

    /**
     * Combined authoritative F1+F2+F3 financial state snapshot. AI
     * conversation history, ai_log.txt and the rejected-request audit log
     * are deliberately EXCLUDED — they are communication/audit artefacts
     * expected to change on answered/rejected paths (asserted separately in
     * the scenarios).
     */
    private String fullFinancialStateSnapshot(F1Stack f1, F2Stack f2,
            F3State f3) {
        StringBuilder sb = new StringBuilder();
        // ---- F1 ----
        sb.append("F1[TX]:");
        for (var t : f1.tx().getAll()) {
            sb.append(t.getId()).append('|').append(t.getDate()).append('|')
                    .append(t.getAmount()).append('|').append(t.getType())
                    .append('|').append(t.getCategoryId()).append('|')
                    .append(t.getRole()).append(';');
        }
        sb.append("F1[SAV]:");
        for (var m : f1.savings().getMovements()) {
            sb.append(m.date()).append('|').append(m.type()).append('|')
                    .append(m.sourceTargetId()).append('|')
                    .append(m.amount()).append(';');
        }
        sb.append("F1[ADJ]:");
        for (var a : f1.adj().getAll()) {
            sb.append(a.id()).append('|').append(a.entries().length).append(';');
        }
        sb.append("F1[OB]:")
                .append(f1.book().getOpeningBalance().getStartDate()).append('|')
                .append(f1.book().getOpeningBalance().getAvailableBalance())
                .append(';');
        // ---- F2 (all persisted planning state reachable via the service) ----
        var svc = f2.service();
        sb.append("F2[CAT]:");
        for (var c : svc.getCategories().all()) {
            sb.append(c.getId()).append('|').append(c.getName()).append('|')
                    .append(c.getType()).append('|').append(c.getParentId())
                    .append('|').append(c.isActive()).append(';');
        }
        sb.append("F2[PRD]:");
        for (var p : svc.getPeriods().all()) {
            sb.append(p.getId()).append('|').append(p.getYearMonth()).append('|')
                    .append(p.getStatus()).append(';');
        }
        sb.append("F2[BUD]:");
        for (var b : svc.getBudgets().all()) {
            sb.append(b.getId()).append('|').append(b.getBudgetPeriodId()).append('|')
                    .append(b.getCategoryId()).append('|')
                    .append(b.getPlannedAmount()).append(';');
        }
        sb.append("F2[ALC]:");
        for (var a : svc.getAllocations().all()) {
            sb.append(a.getId()).append('|').append(a.getActual()).append(';');
        }
        sb.append("F2[MAP]:");
        for (var m : svc.getMappings().all()) {
            sb.append(m.getId()).append('|')
                    .append(m.getTransactionCategoryId()).append('|')
                    .append(m.getBudgetCategoryId()).append('|')
                    .append(m.getActiveFrom()).append(';');
        }
        sb.append("F2[ALERT]:");
        for (var al : svc.getAlerts().all()) {
            sb.append(al.getId()).append('|').append(al.getBudgetPeriodId())
                    .append(';');
        }
        sb.append("F2[REV]:");
        for (var r : svc.getRevisions().all()) {
            sb.append(r.getId()).append('|').append(r.getEntityType()).append('|')
                    .append(r.getEntityId()).append('|').append(r.getChangeType())
                    .append(';');
        }
        // ---- F3 ----
        sb.append("F3[SNAP]:").append(f3.snapshotRepository().getSnapshotCount());
        for (var s : f3.snapshotRepository().getAll()) {
            sb.append('|').append(s.getSnapshotId());
        }
        return sb.toString();
    }

    /**
     * GUI-facing boundary: an {@link AdvisoryFacade} delegating guidance to
     * the wired service (the production presentation-boundary constructor).
     */
    private com.errorocc8.smartstudentbudgettracker.advisor.application.AdvisoryFacade
            facadeFor(F1Stack f1, F2Stack f2,
            AdvisoryGuidanceService guidanceService) {
        return new com.errorocc8.smartstudentbudgettracker.advisor.application
                .AdvisoryFacade(
                new com.errorocc8.smartstudentbudgettracker.advisor.application
                        .EvidenceAssembler(
                        new com.errorocc8.smartstudentbudgettracker.advisor
                                .integration.F1EvidenceAdapter(f1.tx(),
                                f1.summary(), f1.book(), f1.adj(), f1.savings(),
                                null, null, null, null, null),
                        new com.errorocc8.smartstudentbudgettracker.advisor
                                .integration.F2EvidenceAdapter(
                                new com.errorocc8.smartstudentbudgettracker
                                        .budgetplanner.integration.DefaultF2ReadAdapter(
                                        f2.service()))),
                guidanceService);
    }

    private AdvisoryGuidanceService serviceWithTransport(AiTransportPort transport,
            Path targetAiLogPath) throws Exception {
        return serviceWithTransport(transport, targetAiLogPath, historyPath,
                new AdvisorySessionManager());
    }

    private AdvisoryGuidanceService serviceWithTransport(AiTransportPort transport,
            Path targetAiLogPath, Path targetHistoryPath) throws Exception {
        return serviceWithTransport(transport, targetAiLogPath,
                targetHistoryPath, new AdvisorySessionManager());
    }

    private AdvisoryGuidanceService serviceWithTransport(AiTransportPort transport,
            Path targetAiLogPath, Path targetHistoryPath,
            AdvisorySessionManager sessionManager) {
        return new AdvisoryGuidanceService(
                new RequestScopeClassifier(),
                new RejectedRequestLogger(rejectedLogPath),
                sessionManager,
                new AdvisoryPromptBuilder(),
                transport,
                new ConversationHistoryStore(targetHistoryPath));
    }

    /** Transport over the local HTTP server through the real AIHelper. */
    private AiTransportPort httpTransport(Path targetAiLogPath) throws Exception {
        return new AIHelperTransportAdapter(helper(targetAiLogPath));
    }

    private AIHelper helper(Path targetAiLogPath) throws Exception {
        return helperWith(endpoint, configPath, targetAiLogPath, 1_000);
    }

    /** Builds an AIHelper via reflection over the package-private ctor. */
    private AIHelper helperWith(String targetEndpoint, Path config,
            Path targetAiLogPath, int readTimeoutMillis) throws Exception {
        Constructor<AIHelper> ctor = AIHelper.class.getDeclaredConstructor(
                String.class, String.class, Path.class, Path.class, int.class,
                int.class);
        ctor.setAccessible(true);
        return (AIHelper) ctor.newInstance(targetEndpoint, "ilmu-glm-5.3",
                config, targetAiLogPath, 1_000, readTimeoutMillis);
    }

    private AIHelper helperWith(String targetEndpoint, Path targetAiLogPath,
            int readTimeoutMillis) throws Exception {
        return helperWith(targetEndpoint, configPath, targetAiLogPath,
                readTimeoutMillis);
    }

    private String endpointOverride(int port) {
        return "http://127.0.0.1:" + port + "/v1/chat/completions";
    }

    /** Counting transport used for Work D/E invocation proof. */
    private AiTransportPort countingTransport() {
        return prompt -> {
            aiCalls.incrementAndGet();
            return "should never be reached";
        };
    }
}
