package com.errorocc8.smartstudentbudgettracker.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;

/**
 * Sends prompts to the ILMU AI service and logs a reply before returning it.
 * This helper does not perform financial calculations or modify financial data.
 */
public class AIHelper {

    private static final String DEFAULT_ENDPOINT = "https://api.ilmu.ai/v1/chat/completions";
    private static final String DEFAULT_MODEL = "ilmu-glm-5.3";
    private static final int DEFAULT_CONNECT_TIMEOUT_MILLIS = 10_000;
    private static final int DEFAULT_READ_TIMEOUT_MILLIS = 30_000;
    // PKG-04.3 WP04.3-B (B-01): defaults resolve lazily, never in a static
    // initializer, so constructing AIHelper before root freeze fails cleanly
    // instead of poisoning the class with ExceptionInInitializerError.
    private static Path defaultConfigPath() {
        return AppPaths.config("config.txt");
    }

    // PKG-04.3 WP04.3-D: the AI log lives under logs/; RetentionPurgeService
    // must reference the same path so the shared AILogFileLock coordination
    // contract holds (both writers changed in the same change-set).
    private static Path defaultLogPath() {
        return AppPaths.logs("ai_log.txt");
    }

    private final String endpoint;
    private final String model;
    private final Path configPath;
    private final Path logPath;
    private final int connectTimeoutMillis;
    private final int readTimeoutMillis;

    /** Creates an ILMU helper using the project's local configuration and log paths. */
    public AIHelper() {
        this(DEFAULT_ENDPOINT, DEFAULT_MODEL, defaultConfigPath(), defaultLogPath(),
                DEFAULT_CONNECT_TIMEOUT_MILLIS, DEFAULT_READ_TIMEOUT_MILLIS);
    }

    AIHelper(String endpoint, String model, Path configPath, Path logPath,
            int connectTimeoutMillis, int readTimeoutMillis) {
        this.endpoint = endpoint;
        this.model = model;
        this.configPath = configPath;
        this.logPath = logPath;
        this.connectTimeoutMillis = connectTimeoutMillis;
        this.readTimeoutMillis = readTimeoutMillis;
    }

    /**
     * Sends a prompt to ILMU and returns the reply only after the reply is logged.
     *
     * @param prompt the user-specific prompt prepared by the calling feature
     * @return the AI reply, after it has been successfully written to the log
     * @throws AIServiceException if configuration, network, response parsing, or logging fails
     */
    public String ask(String prompt) throws AIServiceException {
        if (prompt == null || prompt.isBlank()) {
            throw new AIServiceException("An AI prompt is required.");
        }

        String apiKey = loadApiKey();
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) URI.create(endpoint).toURL().openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(connectTimeoutMillis);
            connection.setReadTimeout(readTimeoutMillis);
            connection.setDoOutput(true);
            connection.setUseCaches(false);
            connection.setRequestProperty("Authorization", "Bearer " + apiKey);
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            connection.setRequestProperty("Accept", "application/json");

            byte[] requestBody = createRequestBody(prompt).getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(requestBody.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(requestBody);
            }

            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new AIServiceException("The AI service returned HTTP status " + status + ".");
            }

            String responseBody;
            try (InputStream input = connection.getInputStream()) {
                responseBody = readText(input);
            }

            String reply = extractReply(responseBody);
            logReply(reply);
            return reply;
        } catch (AIServiceException exception) {
            throw exception;
        } catch (IOException | RuntimeException exception) {
            throw new AIServiceException("The AI service is unavailable or returned an invalid response.", exception);
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private String loadApiKey() throws AIServiceException {
        if (!Files.isRegularFile(configPath)) {
            throw new AIServiceException("ILMU API configuration is missing. Create config/config.txt.");
        }

        try (var lines = Files.lines(configPath, StandardCharsets.UTF_8)) {
            String prefix = "ILMU_API_KEY=";
            String apiKey = lines
                    .map(String::trim)
                    .filter(line -> line.startsWith(prefix))
                    .map(line -> line.substring(prefix.length()).trim())
                    .filter(value -> !value.isEmpty())
                    .findFirst()
                    .orElse(null);
            if (apiKey == null) {
                throw new AIServiceException("ILMU_API_KEY is missing from config/config.txt.");
            }
            return apiKey;
        } catch (IOException exception) {
            throw new AIServiceException("ILMU API configuration could not be read.", exception);
        }
    }

    private String createRequestBody(String prompt) {
        return "{\"model\":\"" + escapeJson(model)
                + "\",\"messages\":[{\"role\":\"user\",\"content\":\""
                + escapeJson(prompt) + "\"}],\"stream\":false}";
    }

    private String readText(InputStream input) throws IOException {
        StringBuilder text = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                text.append(line);
            }
        }
        return text.toString();
    }

    private String extractReply(String json) throws AIServiceException {
        int choicesIndex = json.indexOf("\"choices\"");
        int messageIndex = choicesIndex < 0 ? -1 : json.indexOf("\"message\"", choicesIndex);
        int contentIndex = messageIndex < 0 ? -1 : json.indexOf("\"content\"", messageIndex);
        if (contentIndex < 0) {
            throw new AIServiceException("The AI service response did not contain a reply.");
        }

        int colonIndex = json.indexOf(':', contentIndex);
        if (colonIndex < 0) {
            throw new AIServiceException("The AI service response was malformed.");
        }
        int valueIndex = colonIndex + 1;
        while (valueIndex < json.length() && Character.isWhitespace(json.charAt(valueIndex))) {
            valueIndex++;
        }
        if (valueIndex >= json.length() || json.charAt(valueIndex) != '"') {
            throw new AIServiceException("The AI service reply was not plain text.");
        }

        StringBuilder reply = new StringBuilder();
        for (int index = valueIndex + 1; index < json.length(); index++) {
            char current = json.charAt(index);
            if (current == '"') {
                String result = reply.toString().trim();
                if (result.isEmpty()) {
                    throw new AIServiceException("The AI service returned an empty reply.");
                }
                return result;
            }
            if (current != '\\') {
                reply.append(current);
                continue;
            }
            if (++index >= json.length()) {
                throw new AIServiceException("The AI service response contained an invalid escape.");
            }
            char escaped = json.charAt(index);
            switch (escaped) {
                case '"' -> reply.append('"');
                case '\\' -> reply.append('\\');
                case '/' -> reply.append('/');
                case 'b' -> reply.append('\b');
                case 'f' -> reply.append('\f');
                case 'n' -> reply.append('\n');
                case 'r' -> reply.append('\r');
                case 't' -> reply.append('\t');
                case 'u' -> {
                    if (index + 4 >= json.length()) {
                        throw new AIServiceException("The AI service response contained an invalid Unicode escape.");
                    }
                    try {
                        reply.append((char) Integer.parseInt(json.substring(index + 1, index + 5), 16));
                    } catch (NumberFormatException exception) {
                        throw new AIServiceException("The AI service response contained an invalid Unicode escape.", exception);
                    }
                    index += 4;
                }
                default -> throw new AIServiceException("The AI service response contained an invalid escape.");
            }
        }
        throw new AIServiceException("The AI service response contained an unterminated reply.");
    }

    private void logReply(String reply) throws AILoggingException {
        try {
            AILogFileLock.withExclusiveLock(logPath, () -> {
                String logEntry = "[" + Instant.now() + "]\n" + reply
                        + System.lineSeparator() + System.lineSeparator();
                Path parent = logPath.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                Files.writeString(logPath, logEntry, StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
            });
        } catch (IOException exception) {
            throw new AILoggingException("The AI reply could not be saved, so it cannot be displayed.", exception);
        }
    }

    /** Package-private test hook (WP04.3-E): the resolved log path. */
    Path logPathForVerification() {
        return logPath;
    }

    /** Package-private test hook (WP04.3-E): appends a bare line through the same locked write path. */
    void appendToLogForVerification(String line) throws AILoggingException {
        try {
            AILogFileLock.withExclusiveLock(logPath, () -> {
                Path parent = logPath.getParent();
                if (parent != null) {
                    Files.createDirectories(parent);
                }
                Files.writeString(logPath, line + System.lineSeparator(),
                        StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE,
                        StandardOpenOption.APPEND);
            });
        } catch (IOException exception) {
            throw new AILoggingException("Test append failed.", exception);
        }
    }

    private String escapeJson(String value) {
        StringBuilder escaped = new StringBuilder();
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            switch (current) {
                case '"' -> escaped.append("\\\"");
                case '\\' -> escaped.append("\\\\");
                case '\b' -> escaped.append("\\b");
                case '\f' -> escaped.append("\\f");
                case '\n' -> escaped.append("\\n");
                case '\r' -> escaped.append("\\r");
                case '\t' -> escaped.append("\\t");
                default -> {
                    if (current < 0x20) {
                        escaped.append(String.format("\\u%04x", (int) current));
                    } else {
                        escaped.append(current);
                    }
                }
            }
        }
        return escaped.toString();
    }
}
