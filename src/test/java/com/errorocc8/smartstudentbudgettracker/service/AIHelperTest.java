package com.errorocc8.smartstudentbudgettracker.service;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AIHelperTest {

    private static final String MODEL = "ilmu-glm-5.3";
    private static final String SUCCESS_RESPONSE = "{\"choices\":[{\"message\":{\"content\":\"Try saving\\nthis month.\"}}]}";

    @TempDir
    Path tempDirectory;

    private HttpServer server;
    private Path configPath;
    private Path logPath;
    private AtomicReference<String> authorization;
    private AtomicReference<String> requestBody;
    private String endpoint;

    @BeforeEach
    void setUp() throws IOException {
        configPath = tempDirectory.resolve("config.txt");
        logPath = tempDirectory.resolve("ai_log.txt");
        Files.writeString(configPath, "ILMU_API_KEY=test-secret\n", StandardCharsets.UTF_8);
        authorization = new AtomicReference<>();
        requestBody = new AtomicReference<>();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1/chat/completions", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            send(exchange, 200, SUCCESS_RESPONSE);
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
    void sendsPromptAndLogsReplyBeforeReturningIt() throws Exception {
        AIHelper helper = helper(configPath, logPath);

        String reply = helper.ask("Give a short tip for this month.");

        assertEquals("Try saving\nthis month.", reply);
        assertEquals("Bearer test-secret", authorization.get());
        assertTrue(requestBody.get().contains("\"model\":\"" + MODEL + "\""));
        assertTrue(requestBody.get().contains("Give a short tip for this month."));
        assertTrue(Files.readString(logPath).contains(reply));
    }

    @Test
    void escapesQuotesAndNewlinesInPrompt() throws Exception {
        AIHelper helper = helper(configPath, logPath);

        helper.ask("Say \"hello\"\nthen stop.");

        assertTrue(requestBody.get().contains("Say \\\"hello\\\"\\nthen stop."));
    }

    @Test
    void failsClearlyWhenConfigIsMissing() {
        AIHelper helper = helper(tempDirectory.resolve("missing-config.txt"), logPath);

        AIServiceException exception = assertThrows(AIServiceException.class,
                () -> helper.ask("Give a short tip."));

        assertTrue(exception.getMessage().contains("configuration is missing"));
        assertFalse(Files.exists(logPath));
    }

    @Test
    void withholdsReplyWhenLoggingFails() throws IOException {
        Path notDirectory = tempDirectory.resolve("file");
        Files.writeString(notDirectory, "occupied");
        AIHelper helper = helper(configPath, notDirectory.resolve("ai_log.txt"));

        AIServiceException exception = assertThrows(AIServiceException.class,
                () -> helper.ask("Give a short tip."));

        assertTrue(exception.getMessage().contains("cannot be displayed"));
    }

    @Test
    void rejectsMalformedResponseWithoutWritingALog() throws IOException {
        server.removeContext("/v1/chat/completions");
        server.createContext("/v1/chat/completions", exchange -> send(exchange, 200, "{\"choices\":[]}"));
        AIHelper helper = helper(configPath, logPath);

        assertThrows(AIServiceException.class, () -> helper.ask("Give a short tip."));
        assertFalse(Files.exists(logPath));
    }

    private AIHelper helper(Path config, Path log) {
        return new AIHelper(endpoint, MODEL, config, log, 2_000, 2_000);
    }

    private static void send(com.sun.net.httpserver.HttpExchange exchange, int status, String body)
            throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (var output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }
}
