package com.knox.ai;

import com.knox.core.Config;

import java.net.URI;
import java.net.http.*;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Client for the Google Gemini API.
 * <p>
 * Uses the REST API directly via {@code java.net.http.HttpClient} for maximum
 * portability (no SDK dependency issues). Maintains conversation history
 * for contextual responses.
 */
public class GeminiClient {

    private static final Logger LOG = Logger.getLogger(GeminiClient.class.getName());
    private static final String API_BASE =
            "https://generativelanguage.googleapis.com/v1beta/models/";

    private final HttpClient httpClient;
    private final String apiKey;
    private final String model;
    private final List<ConversationTurn> history = new ArrayList<>();

    private record ConversationTurn(String role, String text) {}

    /**
     * Creates a new Gemini client.
     *
     * @return the client, or {@code null} if no API key is configured
     */
    public static GeminiClient create() {
        String key = Config.getGeminiApiKey();
        if (key == null || key.isBlank() || key.equals("your_gemini_api_key_here")) {
            LOG.warning("GOOGLE_API_KEY not set — AI features disabled. " +
                        "Set the environment variable to enable Gemini integration.");
            return null;
        }
        return new GeminiClient(key, Config.GEMINI_MODEL);
    }

    private GeminiClient(String apiKey, String model) {
        this.apiKey = apiKey;
        this.model = model;
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(Config.AI_TIMEOUT_SECONDS))
                .build();
        LOG.info("GeminiClient initialized with model: " + model);
    }

    /**
     * Sends a user prompt to Gemini and returns the response text.
     *
     * @param userPrompt the user's question or message
     * @return the AI response, or an error message
     */
    public String ask(String userPrompt) {
        try {
            // Add to history
            history.add(new ConversationTurn("user", userPrompt));
            trimHistory();

            // Build the request body
            String requestBody = buildRequestBody(userPrompt);

            String url = API_BASE + model + ":generateContent?key=" + apiKey;

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .header("Content-Type", "application/json")
                    .timeout(Duration.ofSeconds(Config.AI_TIMEOUT_SECONDS))
                    .POST(BodyPublishers.ofString(requestBody))
                    .build();

            LOG.info("Sending request to Gemini...");
            HttpResponse<String> response = httpClient.send(request, BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                LOG.warning("Gemini API error " + response.statusCode() + ": " + response.body());
                return "Sorry, the AI service returned an error. Please try again.";
            }

            String responseText = extractResponseText(response.body());
            history.add(new ConversationTurn("model", responseText));
            return responseText;

        } catch (java.net.http.HttpTimeoutException e) {
            LOG.warning("Gemini request timed out.");
            return "Sorry, the AI is taking too long to respond. Please try again.";
        } catch (Exception e) {
            LOG.log(Level.WARNING, "Gemini API call failed.", e);
            return "Sorry, I couldn't reach the AI service. Check your internet connection.";
        }
    }

    // ── Request Building ─────────────────────────────────────────

    private String buildRequestBody(String userPrompt) {
        StringBuilder contents = new StringBuilder();

        // System instruction
        contents.append("{\"contents\":[");

        // Include conversation history for context
        boolean first = true;
        for (ConversationTurn turn : history) {
            if (!first) contents.append(",");
            first = false;
            contents.append("{\"role\":\"").append(turn.role()).append("\",")
                    .append("\"parts\":[{\"text\":\"")
                    .append(escapeJson(turn.text()))
                    .append("\"}]}");
        }

        contents.append("],");

        // System instruction
        contents.append("\"systemInstruction\":{\"parts\":[{\"text\":\"")
                .append(escapeJson(Config.GEMINI_SYSTEM_PROMPT))
                .append("\"}]},");

        // Generation config
        contents.append("\"generationConfig\":{")
                .append("\"temperature\":0.7,")
                .append("\"maxOutputTokens\":500")
                .append("}}");

        return contents.toString();
    }

    // ── Response Parsing ─────────────────────────────────────────

    /**
     * Extracts the text content from Gemini's JSON response.
     * Uses simple string parsing to avoid heavy JSON library dependency here.
     */
    private String extractResponseText(String jsonResponse) {
        try {
            // Look for "text" field in the candidates array
            // Response format: {"candidates":[{"content":{"parts":[{"text":"..."}]}}]}
            int textIdx = jsonResponse.indexOf("\"text\"");
            if (textIdx < 0) {
                return "I received a response but couldn't understand it.";
            }

            int colonIdx = jsonResponse.indexOf(':', textIdx);
            int startQuote = jsonResponse.indexOf('"', colonIdx + 1);
            if (startQuote < 0) {
                return "I received a response but couldn't parse it.";
            }

            // Find the matching end quote (handling escaped quotes)
            int endQuote = findEndQuote(jsonResponse, startQuote + 1);
            if (endQuote < 0) {
                return "I received a response but it was incomplete.";
            }

            String text = jsonResponse.substring(startQuote + 1, endQuote);
            // Unescape JSON
            return text.replace("\\n", "\n")
                       .replace("\\\"", "\"")
                       .replace("\\\\", "\\")
                       .replace("\\t", "\t");

        } catch (Exception e) {
            LOG.log(Level.WARNING, "Failed to parse Gemini response.", e);
            return "I received a response but couldn't process it.";
        }
    }

    private int findEndQuote(String s, int fromIndex) {
        for (int i = fromIndex; i < s.length(); i++) {
            if (s.charAt(i) == '\\') {
                i++; // skip escaped character
            } else if (s.charAt(i) == '"') {
                return i;
            }
        }
        return -1;
    }

    // ── Utilities ────────────────────────────────────────────────

    private void trimHistory() {
        while (history.size() > Config.AI_MAX_HISTORY * 2) {
            history.remove(0);
        }
    }

    private String escapeJson(String text) {
        return text.replace("\\", "\\\\")
                   .replace("\"", "\\\"")
                   .replace("\n", "\\n")
                   .replace("\r", "\\r")
                   .replace("\t", "\\t");
    }
}
