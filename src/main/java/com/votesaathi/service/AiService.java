package com.votesaathi.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Optional AI writing help, used by the help chatbot and the plain-language summaries.
 * Providers are tried in order: Google Gemini (GEMINI_API_KEY, has a free tier), then OpenAI (OPENAI_API_KEY).
 * Keys are read only from environment variables; they are never stored in a file or sent to the browser.
 * With no key, or if every provider fails or is slow, callers fall back to their built-in (offline) answers.
 * Personal details (EPIC numbers, phone numbers, email addresses, OTPs) are removed before anything is sent.
 */
@Service
public class AiService {
    private static final Logger log = LoggerFactory.getLogger(AiService.class);
    private final String geminiKey, geminiModel, geminiBaseUrl, openaiKey, openaiModel, openaiBaseUrl;
    private final ObjectMapper json;
    private HttpClient http; // created on first use, so nothing network-related starts when AI is off
    private final Map<String, String> cache = new LinkedHashMap<>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, String> e) { return size() > 200; }
    };

    /** Status code and body of one HTTP call. */
    record Reply(int status, String body) {}

    public AiService(@Value("${votesaathi.ai.gemini-api-key:}") String geminiKey,
                     @Value("${votesaathi.ai.gemini-model:gemini-flash-lite-latest}") String geminiModel,
                     @Value("${votesaathi.ai.gemini-base-url:https://generativelanguage.googleapis.com/v1beta}") String geminiBaseUrl,
                     @Value("${votesaathi.ai.openai-api-key:}") String openaiKey,
                     @Value("${votesaathi.ai.model:gpt-4o-mini}") String openaiModel,
                     @Value("${votesaathi.ai.base-url:https://api.openai.com/v1}") String openaiBaseUrl, ObjectMapper json) {
        this.geminiKey = clean(geminiKey); this.geminiModel = geminiModel; this.geminiBaseUrl = geminiBaseUrl.replaceAll("/+$", "");
        this.openaiKey = clean(openaiKey); this.openaiModel = openaiModel; this.openaiBaseUrl = openaiBaseUrl.replaceAll("/+$", "");
        this.json = json;
        log.info("AI features: {}", enabled() ? String.join(", then ", providers()) : "off (no GEMINI_API_KEY or OPENAI_API_KEY), using built-in answers");
    }

    private static String clean(String k) { return k == null ? "" : k.trim(); }

    public boolean enabled() { return !geminiKey.isEmpty() || !openaiKey.isEmpty(); }

    /** The providers that will be tried, in order, for example "Gemini (gemini-flash-lite-latest)". */
    public List<String> providers() {
        List<String> p = new ArrayList<>();
        if (!geminiKey.isEmpty()) p.add("Gemini (" + geminiModel + ")");
        if (!openaiKey.isEmpty()) p.add("OpenAI (" + openaiModel + ")");
        return p;
    }

    public String model() { return !geminiKey.isEmpty() ? geminiModel : openaiModel; }

    private synchronized HttpClient client() {
        if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
        return http;
    }

    /** Sends one JSON POST. Overridden in tests so no network is needed. */
    Reply post(String url, Map<String, String> headers, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(25))
            .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body));
        headers.forEach(b::header);
        HttpResponse<String> res = client().send(b.build(), HttpResponse.BodyHandlers.ofString());
        return new Reply(res.statusCode(), res.body());
    }

    /** Removes anything that could identify a voter before text leaves the server. */
    static String scrub(String s) {
        if (s == null) return "";
        return s.replaceAll("(?i)\\b[A-Z]{3}\\d{7}\\b", "[EPIC]")
            .replaceAll("\\b(\\+91[\\s-]?)?[6-9]\\d{9}\\b", "[phone]")
            .replaceAll("[^@\\s]+@[^@\\s]+\\.[^@\\s]+", "[email]")
            .replaceAll("\\b\\d{6}\\b", "[number]");
    }

    /** One short completion, or null when AI is off or every provider fails. Results are cached by prompt. */
    public String complete(String system, String user, int maxTokens) {
        if (!enabled()) return null;
        String u = scrub(user);
        String ck = system.hashCode() + ":" + u;
        synchronized (cache) { if (cache.containsKey(ck)) return cache.get(ck); }
        String text = null;
        if (!geminiKey.isEmpty()) text = gemini(system, u, maxTokens);
        if (text == null && !openaiKey.isEmpty()) text = openai(system, u, maxTokens);
        if (text != null) synchronized (cache) { cache.put(ck, text); }
        return text;
    }

    private String gemini(String system, String user, int maxTokens) {
        try {
            Map<String, Object> gen = new LinkedHashMap<>();
            if (geminiModel.contains("2.5-flash")) {
                // Flash can skip "thinking", which would otherwise use up the output budget.
                gen.put("maxOutputTokens", maxTokens);
                gen.put("thinkingConfig", Map.of("thinkingBudget", 0));
            } else {
                gen.put("maxOutputTokens", maxTokens + 2048); // room for the model's own reasoning tokens
            }
            Map<String, Object> body = Map.of(
                "systemInstruction", Map.of("parts", List.of(Map.of("text", system))),
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", user)))),
                "generationConfig", gen);
            Reply res = post(geminiBaseUrl + "/models/" + geminiModel + ":generateContent",
                Map.of("x-goog-api-key", geminiKey), json.writeValueAsString(body));
            if (res.status() / 100 != 2) {
                String status = "";
                try { status = json.readTree(res.body()).path("error").path("status").asText(""); } catch (Exception ignored) {}
                log.warn("Gemini request failed with HTTP {} {}{}", res.status(), status,
                    res.status() == 429 ? " (free-tier rate limit reached; try again in a minute)"
                        : res.status() == 503 ? " (the model is busy; try again shortly)"
                        : res.status() == 404 ? " (model '" + geminiModel + "' is not available; set GEMINI_MODEL to another, e.g. gemini-flash-lite-latest)"
                        : res.status() == 400 || res.status() == 403 ? " (check that GEMINI_API_KEY is a valid key from aistudio.google.com/apikey)" : "");
                return null;
            }
            return geminiText(json.readTree(res.body()));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            log.warn("Gemini request failed: {}", e.getClass().getSimpleName());
            return null;
        }
    }

    /** The answer text from a Gemini generateContent response, or null if it is empty or was blocked. */
    static String geminiText(JsonNode root) {
        JsonNode c = root.path("candidates").path(0);
        String finish = c.path("finishReason").asText("");
        if (List.of("SAFETY", "RECITATION", "BLOCKLIST", "PROHIBITED_CONTENT", "SPII").contains(finish)) return null;
        StringBuilder sb = new StringBuilder();
        for (JsonNode part : c.path("content").path("parts")) {
            if (part.path("thought").asBoolean(false)) continue;
            sb.append(part.path("text").asText(""));
        }
        String text = sb.toString().trim();
        return text.isEmpty() ? null : text;
    }

    private String openai(String system, String user, int maxTokens) {
        try {
            Map<String, Object> body = Map.of("model", openaiModel, "max_completion_tokens", maxTokens,
                "messages", List.of(Map.of("role", "system", "content", system), Map.of("role", "user", "content", user)));
            Reply res = post(openaiBaseUrl + "/chat/completions", Map.of("Authorization", "Bearer " + openaiKey), json.writeValueAsString(body));
            if (res.status() / 100 != 2) {
                String code = "";
                try { code = json.readTree(res.body()).path("error").path("code").asText(""); } catch (Exception ignored) {}
                log.warn("OpenAI request failed with HTTP {} {}{}", res.status(), code,
                    "insufficient_quota".equals(code) || code.contains("credit") ? " (the OpenAI account has no credit; add some at platform.openai.com/settings/organization/billing)" : "");
                return null;
            }
            JsonNode n = json.readTree(res.body()).path("choices").path(0);
            String text = n.path("message").path("content").asText("").trim();
            if (text.isEmpty() || "content_filter".equals(n.path("finish_reason").asText())) return null;
            return text;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        } catch (Exception e) {
            log.warn("OpenAI request failed: {}", e.getClass().getSimpleName());
            return null;
        }
    }
}
