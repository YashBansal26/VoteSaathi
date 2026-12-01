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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Optional AI writing help through the OpenAI API, used by the help chatbot and the plain-language summaries.
 * The key is read only from the OPENAI_API_KEY environment variable; it is never stored in a file or sent to the browser.
 * With no key, or if the call fails or is slow, callers fall back to their built-in (offline) answers.
 * Personal details (EPIC numbers, phone numbers, email addresses, OTPs) are removed before anything is sent.
 */
@Service
public class AiService {
    private static final Logger log = LoggerFactory.getLogger(AiService.class);
    private final String key, model, baseUrl;
    private final ObjectMapper json;
    private HttpClient http; // created on first use, so nothing network-related starts when AI is off
    private final Map<String, String> cache = new LinkedHashMap<>(64, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, String> e) { return size() > 200; }
    };

    public AiService(@Value("${votesaathi.ai.openai-api-key:}") String key, @Value("${votesaathi.ai.model:gpt-4o-mini}") String model,
                     @Value("${votesaathi.ai.base-url:https://api.openai.com/v1}") String baseUrl, ObjectMapper json) {
        this.key = key == null ? "" : key.trim(); this.model = model; this.baseUrl = baseUrl.replaceAll("/+$", ""); this.json = json;
        log.info("AI features: {}", enabled() ? "OpenAI (" + model + ")" : "off (no OPENAI_API_KEY), using built-in answers");
    }

    public boolean enabled() { return !key.isEmpty(); }
    public String model() { return model; }

    private synchronized HttpClient client() {
        if (http == null) http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
        return http;
    }

    /** Removes anything that could identify a voter before text leaves the server. */
    static String scrub(String s) {
        if (s == null) return "";
        return s.replaceAll("(?i)\\b[A-Z]{3}\\d{7}\\b", "[EPIC]")
            .replaceAll("\\b(\\+91[\\s-]?)?[6-9]\\d{9}\\b", "[phone]")
            .replaceAll("[^@\\s]+@[^@\\s]+\\.[^@\\s]+", "[email]")
            .replaceAll("\\b\\d{6}\\b", "[number]");
    }

    /** One short completion, or null when AI is off or fails. Results are cached by prompt. */
    public String complete(String system, String user, int maxTokens) {
        if (!enabled()) return null;
        String u = scrub(user);
        String ck = system.hashCode() + ":" + u;
        synchronized (cache) { if (cache.containsKey(ck)) return cache.get(ck); }
        try {
            Map<String, Object> body = Map.of("model", model, "max_completion_tokens", maxTokens,
                "messages", List.of(Map.of("role", "system", "content", system), Map.of("role", "user", "content", u)));
            HttpRequest req = HttpRequest.newBuilder(URI.create(baseUrl + "/chat/completions")).timeout(Duration.ofSeconds(25))
                .header("Authorization", "Bearer " + key).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
            HttpResponse<String> res = client().send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() / 100 != 2) {
                String code = "";
                try { code = json.readTree(res.body()).path("error").path("code").asText(""); } catch (Exception ignored) {}
                log.warn("OpenAI request failed with HTTP {} {}{}", res.statusCode(), code,
                    "insufficient_quota".equals(code) || code.contains("credit") ? " (the OpenAI account has no credit; add some at platform.openai.com/settings/organization/billing)" : "");
                return null;
            }
            JsonNode n = json.readTree(res.body()).path("choices").path(0);
            String text = n.path("message").path("content").asText("").trim();
            if (text.isEmpty() || "content_filter".equals(n.path("finish_reason").asText())) return null;
            synchronized (cache) { cache.put(ck, text); }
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
